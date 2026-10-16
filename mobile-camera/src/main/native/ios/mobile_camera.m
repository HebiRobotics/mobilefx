// iOS natives of MobileCamera, linked into the image: the back camera into an H.264 mp4, with AAC
// from the microphone when asked for, and a preview layer in a view above the app's that the Java
// side places. The microphone joins the session only while such a video records.
// AVCaptureVideoDataOutput instead of AVCaptureMovieFileOutput because only the data output hands
// over the PTS per frame. Capture and writer run on one serial queue, which calls back into the
// image per written frame, UIKit on the main thread.

#import <UIKit/UIKit.h>
#import <AVFoundation/AVFoundation.h>
#include <dlfcn.h>
#include <mach/mach_time.h>
#include <stdio.h>
#include <jni.h>
#include "mobile_platform.h"

// Substrate 0.0.65 links the Swift overlay libswiftCoreMedia ahead of CoreMedia.framework, so
// CoreMedia functions bind to the overlay and are NULL on the phone (camera thread jumped to 0).
// The few that are needed come from the CoreMedia that AVFoundation loads, the rest is avoided.
// TODO: not checked whether the link without Substrate still needs this
static CMTime (*getPresentationTime)(CMSampleBufferRef);
static CMFormatDescriptionRef (*getFormatDescription)(CMSampleBufferRef);
static CMVideoDimensions (*getDimensions)(CMVideoFormatDescriptionRef);

typedef enum {
    VIDEO_IDLE,
    VIDEO_WAITING, // writer set up, starts with the next frame
    VIDEO_RECORDING
} VideoState;

static const int BIT_RATE = 8000000; // [bit/s] ~60 MB per minute
static const int AUDIO_BIT_RATE = 64000; // [bit/s] mono speech
static const int AUDIO_SAMPLE_RATE = 48000; // [Hz] what the built-in microphones deliver
static const int64_t FINISH_TIMEOUT_NS = 5000000000LL;

static JavaVM *imageVM;
static jclass cameraClass; // MobileCamera, a global ref in the image
static jmethodID onStartedMethod;
static jmethodID onFrameMethod;
static jmethodID onFailedMethod;
static jmethodID onRequestAnsweredMethod;

static dispatch_queue_t captureQueue; // frames and the writer
static dispatch_queue_t sessionQueue; // starting and stopping, AVCaptureSession throws when stopped from the frame queue
static AVCaptureSession *session;
static AVCaptureDevice *camera;
static AVCaptureVideoDataOutput *output;
static AVCaptureDeviceInput *audioInput; // session queue
static AVCaptureAudioDataOutput *audioOutput;
static id frameDelegate;
static id errorObserver;
static id interruptionObserver;
static UIView *previewView;
static AVCaptureVideoPreviewLayer *previewLayer;
static CGRect previewFrame;
static volatile UIInterfaceOrientation interfaceOrientation = UIInterfaceOrientationPortrait;

// capture queue only
static VideoState videoState;
static AVAssetWriter *writer;
static AVAssetWriterInput *writerInput;
static AVAssetWriterInput *audioWriterInput;
static int videoFps;
static int videoRotation;

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178)
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_camera(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return JNI_VERSION_1_8;
}

// Before the first block for another thread, which reads them. NO leaves the caller's exception pending
static BOOL findUpcalls(JNIEnv *env, jclass type) {
    if (cameraClass == NULL) {
        onStartedMethod = (*env)->GetStaticMethodID(env, type, "onStarted", "(IIIIZ)V");
        onFrameMethod = onStartedMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onFrame", "(J)V");
        onFailedMethod = onFrameMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onFailed", "(Ljava/lang/String;)V");
        onRequestAnsweredMethod = onFailedMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onRequestAnswered", "(ZZ)V");
        if (onRequestAnsweredMethod == NULL) {
            return NO;
        }
        cameraClass = (*env)->NewGlobalRef(env, type);
    }
    return YES;
}

// The image's JNIEnv on a queue's thread, which stays attached: a detach would take it from every
// other caller of mobile_platform_thread()
static JNIEnv *imageEnv(void) {
    JNIEnv *env;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &env, JNI_VERSION_1_8) != JNI_OK) {
        NSLog(@"mobile-camera: could not attach to the image");
        return NULL;
    }
    return env;
}

static void clearException(JNIEnv *env) {
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

// "camera-error <code>" or "camera-interrupted <code>" to the failure listener
static void sendFailureWith(JNIEnv *env, const char *event, long code) {
    char text[64];
    snprintf(text, sizeof(text), "%s %ld", event, code);
    jstring reason = (*env)->NewStringUTF(env, text);
    (*env)->CallStaticVoidMethod(env, cameraClass, onFailedMethod, reason);
    clearException(env);
    (*env)->DeleteLocalRef(env, reason);
}

// From a thread the image did not start
static void sendFailure(const char *event, long code) {
    JNIEnv *env = imageEnv();
    if (env != NULL) {
        sendFailureWith(env, event, code);
    }
}

static int64_t toNanos(CMTime time) {
    return (int64_t) ((__int128) time.value * 1000000000 / time.timescale);
}

// The host time clock that stamps the capture buffers is mach_absolute_time
static int64_t hostTimeNanos(void) {
    static mach_timebase_info_data_t timebase;
    if (timebase.denom == 0) {
        mach_timebase_info(&timebase);
    }
    return (int64_t) ((__int128) mach_absolute_time() * timebase.numer / timebase.denom);
}

static BOOL loadCoreMedia(void) {
    getPresentationTime = dlsym(RTLD_DEFAULT, "CMSampleBufferGetPresentationTimeStamp");
    getFormatDescription = dlsym(RTLD_DEFAULT, "CMSampleBufferGetFormatDescription");
    getDimensions = dlsym(RTLD_DEFAULT, "CMVideoFormatDescriptionGetDimensions");
    return getPresentationTime != NULL && getFormatDescription != NULL && getDimensions != NULL;
}

// Clockwise rotation from the sensor's landscape buffers (AVCaptureVideoOrientationLandscapeRight)
static int rotationOf(UIInterfaceOrientation orientation) {
    switch (orientation) {
        case UIInterfaceOrientationLandscapeRight: return 0;
        case UIInterfaceOrientationPortraitUpsideDown: return 270;
        case UIInterfaceOrientationLandscapeLeft: return 180;
        default: return 90;
    }
}

static AVCaptureVideoOrientation videoOrientationOf(UIInterfaceOrientation orientation) {
    switch (orientation) {
        case UIInterfaceOrientationLandscapeRight: return AVCaptureVideoOrientationLandscapeRight;
        case UIInterfaceOrientationLandscapeLeft: return AVCaptureVideoOrientationLandscapeLeft;
        case UIInterfaceOrientationPortraitUpsideDown: return AVCaptureVideoOrientationPortraitUpsideDown;
        default: return AVCaptureVideoOrientationPortrait;
    }
}

static UIWindow *keyWindow(void) {
    UIWindow *window = UIApplication.sharedApplication.keyWindow;
    return window != nil ? window : UIApplication.sharedApplication.windows.firstObject;
}

@interface MobileCameraFrameDelegate : NSObject <AVCaptureVideoDataOutputSampleBufferDelegate, AVCaptureAudioDataOutputSampleBufferDelegate>
@end

@implementation MobileCameraFrameDelegate

- (void)captureOutput:(AVCaptureOutput *)captureOutput didOutputSampleBuffer:(CMSampleBufferRef)buffer
       fromConnection:(AVCaptureConnection *)connection {
    if (videoState == VIDEO_IDLE) {
        return;
    }
    // the writer's session starts at the first video frame, audio before it is dropped
    if ([captureOutput isKindOfClass:AVCaptureAudioDataOutput.class]) {
        if (videoState == VIDEO_RECORDING && audioWriterInput != nil && audioWriterInput.readyForMoreMediaData) {
            [audioWriterInput appendSampleBuffer:buffer];
        }
        return;
    }
    CMTime pts = getPresentationTime(buffer);
    if (videoState == VIDEO_WAITING) {
        if (![writer startWriting]) {
            NSLog(@"mobile-camera: could not start the writer: %@", writer.error);
            videoState = VIDEO_IDLE;
            sendFailure("camera-error", writer.error.code);
            return;
        }
        [writer startSessionAtSourceTime:pts];
    }
    // only frames that made it into the file get a time, so the times match the mp4 one to one
    if (!writerInput.readyForMoreMediaData || ![writerInput appendSampleBuffer:buffer]) {
        return;
    }
    JNIEnv *env = imageEnv();
    if (videoState == VIDEO_WAITING) {
        videoState = VIDEO_RECORDING;
        CMVideoDimensions size = getDimensions(getFormatDescription(buffer));
        if (env != NULL) {
            (*env)->CallStaticVoidMethod(env, cameraClass, onStartedMethod, (jint) size.width, (jint) size.height,
                    (jint) videoFps, (jint) videoRotation, (jboolean) (audioWriterInput != nil));
            clearException(env);
        }
    }
    if (env != NULL) {
        (*env)->CallStaticVoidMethod(env, cameraClass, onFrameMethod, (jlong) toNanos(pts));
        clearException(env);
    }
}

@end

static void observeSession(void) {
    NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
    errorObserver = [center addObserverForName:AVCaptureSessionRuntimeErrorNotification object:session queue:nil
                    usingBlock:^(NSNotification *note) {
        NSError *error = note.userInfo[AVCaptureSessionErrorKey];
        NSLog(@"mobile-camera: session error %@", error);
        sendFailure("camera-error", error.code);
    }];
    // e.g. a phone call, or the app going to the background
    interruptionObserver = [center addObserverForName:AVCaptureSessionWasInterruptedNotification object:session queue:nil
                    usingBlock:^(NSNotification *note) {
        NSNumber *reason = note.userInfo[AVCaptureSessionInterruptionReasonKey];
        sendFailure("camera-interrupted", reason.longValue);
    }];
}

static void configureFrameRate(int fps) {
    CMTime frameDuration = {.value = 1, .timescale = fps, .flags = kCMTimeFlags_Valid, .epoch = 0};
    NSError *error;
    if ([camera lockForConfiguration:&error]) {
        camera.activeVideoMinFrameDuration = frameDuration;
        camera.activeVideoMaxFrameDuration = frameDuration;
        [camera unlockForConfiguration];
    } else {
        NSLog(@"mobile-camera: could not set %d fps: %@", fps, error);
    }
}

// Session queue. Returns NO and reports when there is no usable camera.
static BOOL createSession(void) {
    if (!loadCoreMedia()) {
        NSLog(@"mobile-camera: CoreMedia functions not found");
        sendFailure("camera-error", -2);
        return NO;
    }
    camera = [AVCaptureDevice defaultDeviceWithDeviceType:AVCaptureDeviceTypeBuiltInWideAngleCamera
                                                mediaType:AVMediaTypeVideo position:AVCaptureDevicePositionBack];
    NSError *error;
    AVCaptureDeviceInput *input = camera == nil ? nil : [AVCaptureDeviceInput deviceInputWithDevice:camera error:&error];
    if (input == nil) {
        NSLog(@"mobile-camera: no back camera: %@", error);
        sendFailure("camera-error", error.code);
        return NO;
    }
    session = [[AVCaptureSession alloc] init];
    [session beginConfiguration];
    session.sessionPreset = AVCaptureSessionPreset1920x1080;
    [session addInput:input];
    output = [[AVCaptureVideoDataOutput alloc] init];
    output.alwaysDiscardsLateVideoFrames = NO;
    frameDelegate = [[MobileCameraFrameDelegate alloc] init];
    [output setSampleBufferDelegate:frameDelegate queue:captureQueue];
    [session addOutput:output];
    [session commitConfiguration];
    configureFrameRate(30);
    observeSession();
    return YES;
}

// Session queue. Adds the microphone to the running session, NO when it is not there.
static BOOL addAudio(void) {
    AVCaptureDevice *microphone = [AVCaptureDevice defaultDeviceWithMediaType:AVMediaTypeAudio];
    NSError *error;
    AVCaptureDeviceInput *input = microphone == nil ? nil : [AVCaptureDeviceInput deviceInputWithDevice:microphone error:&error];
    if (input == nil) {
        NSLog(@"mobile-camera: no microphone: %@", error);
        return NO;
    }
    AVCaptureAudioDataOutput *data = [[AVCaptureAudioDataOutput alloc] init];
    [session beginConfiguration];
    BOOL added = [session canAddInput:input] && [session canAddOutput:data];
    if (added) {
        [session addInput:input];
        [data setSampleBufferDelegate:frameDelegate queue:captureQueue];
        [session addOutput:data];
        audioInput = input;
        audioOutput = data;
    } else {
        NSLog(@"mobile-camera: the session takes no microphone");
    }
    [session commitConfiguration];
    return added;
}

// Session queue, so that the microphone is in use only while a video records
static void removeAudio(void) {
    if (session == nil || audioInput == nil) {
        return;
    }
    [session beginConfiguration];
    [session removeInput:audioInput];
    [session removeOutput:audioOutput];
    [session commitConfiguration];
    audioInput = nil;
    audioOutput = nil;
}

// Main thread
static void layoutPreview(void) {
    if (previewView == nil) {
        return;
    }
    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    previewView.frame = previewFrame;
    previewView.hidden = previewFrame.size.width <= 0 || previewFrame.size.height <= 0;
    previewLayer.frame = previewView.bounds;
    if (previewLayer.connection.isVideoOrientationSupported) {
        previewLayer.connection.videoOrientation = videoOrientationOf(interfaceOrientation);
    }
    [CATransaction commit];
}

static void updateInterfaceOrientation(void) {
    UIWindow *window = keyWindow();
    if (@available(iOS 13.0, *)) {
        if (window != nil && window.windowScene != nil) {
            interfaceOrientation = window.windowScene.interfaceOrientation;
        }
    }
}

JNIEXPORT jboolean JNICALL Java_us_hebi_mobile_camera_MobileCamera_isAvailableNative(JNIEnv *env, jclass type) {
    @autoreleasepool { // a thread of the image has none
        return [AVCaptureDevice defaultDeviceWithDeviceType:AVCaptureDeviceTypeBuiltInWideAngleCamera
                                                  mediaType:AVMediaTypeVideo position:AVCaptureDevicePositionBack] != nil;
    }
}

// Answers on the calling thread when the user decided before, otherwise on a queue of AVFoundation
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_MobileCamera_requestNative(JNIEnv *env, jclass type, jboolean microphone) {
    if (!findUpcalls(env, type)) {
        return;
    }
    @autoreleasepool { // a thread of the image has none
        AVMediaType media = microphone ? AVMediaTypeAudio : AVMediaTypeVideo;
        AVAuthorizationStatus status = [AVCaptureDevice authorizationStatusForMediaType:media];
        if (status == AVAuthorizationStatusNotDetermined) {
            [AVCaptureDevice requestAccessForMediaType:media completionHandler:^(BOOL granted) {
                JNIEnv *image = imageEnv();
                if (image != NULL) {
                    (*image)->CallStaticVoidMethod(image, cameraClass, onRequestAnsweredMethod, microphone, (jboolean) granted);
                    clearException(image);
                }
            }];
        } else {
            (*env)->CallStaticVoidMethod(env, cameraClass, onRequestAnsweredMethod, microphone,
                    (jboolean) (status == AVAuthorizationStatusAuthorized));
        }
    }
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_MobileCamera_startNative(JNIEnv *env, jclass type) {
    if (!findUpcalls(env, type)) {
        return;
    }
    if (captureQueue == nil) {
        captureQueue = dispatch_queue_create("mobile-camera", DISPATCH_QUEUE_SERIAL);
        sessionQueue = dispatch_queue_create("mobile-camera-session", DISPATCH_QUEUE_SERIAL);
    }
    dispatch_async(sessionQueue, ^{
        if (session == nil && !createSession()) {
            return;
        }
        if (!session.running) {
            [session startRunning]; // blocks until running, hence not on the main thread
        }
        AVCaptureSession *running = session;
        dispatch_async(dispatch_get_main_queue(), ^{
            if (previewView == nil) {
                previewView = [[UIView alloc] init];
                previewView.userInteractionEnabled = NO; // touches go through to the app's view
                previewView.clipsToBounds = YES;
                previewLayer = [AVCaptureVideoPreviewLayer layerWithSession:running];
                previewLayer.videoGravity = AVLayerVideoGravityResizeAspect; // the whole frame, letterboxed
                [previewView.layer addSublayer:previewLayer];
                [keyWindow() addSubview:previewView];
            }
            updateInterfaceOrientation();
            layoutPreview();
        });
    });
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_MobileCamera_stopNative(JNIEnv *env, jclass type) {
    if (captureQueue == nil) {
        return;
    }
    dispatch_async(sessionQueue, ^{
        // From the session queue, so it reaches the main thread after the preview of a start that ran before
        dispatch_async(dispatch_get_main_queue(), ^{
            [previewView removeFromSuperview];
            previewView = nil;
            previewLayer = nil;
        });
        if (session == nil) {
            return;
        }
        @try {
            [session stopRunning];
        } @catch (NSException *e) {
            NSLog(@"mobile-camera: stopRunning failed: %@ %@", e.name, e.reason);
        }
        [NSNotificationCenter.defaultCenter removeObserver:errorObserver];
        [NSNotificationCenter.defaultCenter removeObserver:interruptionObserver];
        errorObserver = nil;
        interruptionObserver = nil;
        audioInput = nil;
        audioOutput = nil;
        session = nil;
        output = nil;
        frameDelegate = nil;
        camera = nil;
        // a recording that was not stopped gets its file finished all the same
        dispatch_async(captureQueue, ^{
            VideoState state = videoState;
            videoState = VIDEO_IDLE;
            if (state == VIDEO_RECORDING) {
                [writerInput markAsFinished];
                [audioWriterInput markAsFinished];
                AVAssetWriter *finishing = writer;
                [finishing finishWritingWithCompletionHandler:^{
                    if (finishing.status != AVAssetWriterStatusCompleted) {
                        NSLog(@"mobile-camera: writer ended with %@", finishing.error);
                    }
                }];
            } else if (state == VIDEO_WAITING) {
                [writer cancelWriting];
            }
            writer = nil;
            writerInput = nil;
            audioWriterInput = nil;
        });
    });
}

// Points, which are scene px on iOS
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_MobileCamera_setPreviewBoundsNative(
        JNIEnv *env, jclass type, jdouble x, jdouble y, jdouble width, jdouble height) {
    CGRect frame = CGRectMake(x, y, width, height);
    dispatch_async(dispatch_get_main_queue(), ^{
        previewFrame = frame;
        updateInterfaceOrientation(); // a rotation lays the placeholder out again
        layoutPreview();
    });
}

// Capture queue
static void createWriter(NSURL *url, int fps, int rotation, BOOL audio) {
    if (session == nil) {
        sendFailure("camera-error", -1);
        return;
    }
    configureFrameRate(fps);
    [NSFileManager.defaultManager removeItemAtURL:url error:nil];
    NSError *error;
    writer = [AVAssetWriter assetWriterWithURL:url fileType:AVFileTypeMPEG4 error:&error];
    if (writer == nil) {
        NSLog(@"mobile-camera: no writer for %@: %@", url, error);
        sendFailure("camera-error", error.code);
        return;
    }
    CMVideoDimensions size = getDimensions(camera.activeFormat.formatDescription);
    NSDictionary *settings = @{
            AVVideoCodecKey: AVVideoCodecTypeH264,
            AVVideoWidthKey: @(size.width),
            AVVideoHeightKey: @(size.height),
            AVVideoCompressionPropertiesKey: @{
                    AVVideoAverageBitRateKey: @(BIT_RATE),
                    AVVideoExpectedSourceFrameRateKey: @(fps),
                    AVVideoMaxKeyFrameIntervalKey: @(fps)
            }
    };
    writerInput = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeVideo outputSettings:settings];
    writerInput.expectsMediaDataInRealTime = YES;
    writerInput.transform = CGAffineTransformMakeRotation(rotation * M_PI / 180);
    [writer addInput:writerInput];
    if (audio) {
        NSDictionary *audioSettings = @{
                AVFormatIDKey: @(kAudioFormatMPEG4AAC),
                AVNumberOfChannelsKey: @1,
                AVSampleRateKey: @(AUDIO_SAMPLE_RATE),
                AVEncoderBitRateKey: @(AUDIO_BIT_RATE)
        };
        audioWriterInput = [AVAssetWriterInput assetWriterInputWithMediaType:AVMediaTypeAudio outputSettings:audioSettings];
        audioWriterInput.expectsMediaDataInRealTime = YES;
        if ([writer canAddInput:audioWriterInput]) {
            [writer addInput:audioWriterInput];
        } else {
            NSLog(@"mobile-camera: the writer takes no audio");
            audioWriterInput = nil;
        }
    }
    videoFps = fps;
    videoRotation = rotation;
    videoState = VIDEO_WAITING;
}

// Without the microphone permission the video has no audio, onStarted says so
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_MobileCamera_startRecordingNative(
        JNIEnv *env, jclass type, jstring path, jint fps, jboolean audio) {
    if (!findUpcalls(env, type)) {
        return;
    }
    // the queues exist from the first start of the camera
    if (captureQueue == nil) {
        sendFailureWith(env, "camera-error", -1);
        return;
    }
    @autoreleasepool { // a thread of the image has none
        // JNI's UTF-8 is a modified one, which a name with an emoji differs in
        const jchar *chars = (*env)->GetStringChars(env, path, NULL);
        NSURL *url = [NSURL fileURLWithPath:[NSString stringWithCharacters:chars length:(*env)->GetStringLength(env, path)]];
        (*env)->ReleaseStringChars(env, path, chars);
        int rotation = rotationOf(interfaceOrientation);
        BOOL withAudio = audio && [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeAudio] == AVAuthorizationStatusAuthorized;
        if (!withAudio) {
            dispatch_async(captureQueue, ^{
                createWriter(url, fps, rotation, NO);
            });
            return;
        }
        // the session changes on its own queue, stopRecordingNative waits for it before the capture queue
        dispatch_async(sessionQueue, ^{
            BOOL added = session != nil && addAudio();
            dispatch_async(captureQueue, ^{
                createWriter(url, fps, rotation, added);
            });
        });
    }
}

// Blocks the caller until the file is complete. A background task keeps the app alive for it
// when this runs because the app went to the background.
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_MobileCamera_stopRecordingNative(JNIEnv *env, jclass type) {
    if (captureQueue == nil) {
        return;
    }
    @autoreleasepool { // a thread of the image has none
        UIApplication *app = UIApplication.sharedApplication;
        __block UIBackgroundTaskIdentifier task = [app beginBackgroundTaskWithName:@"mobile-camera-recording" expirationHandler:^{
            [app endBackgroundTask:task];
            task = UIBackgroundTaskInvalid;
        }];
        // a start with audio sets up the writer from the session queue
        dispatch_sync(sessionQueue, ^{
        });
        dispatch_sync(captureQueue, ^{
            VideoState state = videoState;
            videoState = VIDEO_IDLE;
            if (state == VIDEO_RECORDING) {
                [writerInput markAsFinished];
                [audioWriterInput markAsFinished];
                dispatch_semaphore_t done = dispatch_semaphore_create(0);
                [writer finishWritingWithCompletionHandler:^{
                    dispatch_semaphore_signal(done);
                }];
                if (dispatch_semaphore_wait(done, dispatch_time(DISPATCH_TIME_NOW, FINISH_TIMEOUT_NS)) != 0) {
                    NSLog(@"mobile-camera: the writer did not finish in time");
                } else if (writer.status != AVAssetWriterStatusCompleted) {
                    NSLog(@"mobile-camera: writer ended with %@", writer.error);
                }
            } else if (state == VIDEO_WAITING) {
                [writer cancelWriting];
            }
            writer = nil;
            writerInput = nil;
            audioWriterInput = nil;
        });
        dispatch_async(sessionQueue, ^{
            removeAudio();
        });
        dispatch_async(dispatch_get_main_queue(), ^{
            if (task != UIBackgroundTaskInvalid) {
                [app endBackgroundTask:task];
                task = UIBackgroundTaskInvalid;
            }
        });
    }
}

// The host time clock that stamps the capture buffers, i.e. mach_absolute_time in ns
JNIEXPORT jlong JNICALL Java_us_hebi_mobile_camera_MobileCamera_getClockNanosNative(JNIEnv *env, jclass type) {
    return hostTimeNanos();
}
