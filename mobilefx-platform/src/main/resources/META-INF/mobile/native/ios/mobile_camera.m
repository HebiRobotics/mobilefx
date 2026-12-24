// iOS natives of MobileCamera, linked into the image. The back camera is recorded into an H.264 mp4, with AAC from the
// microphone if requested, and a preview layer is shown in the view of a NativeViewHandle. The microphone is only part
// of the session while a video with audio is recorded.
// Videos use AVCaptureVideoDataOutput instead of AVCaptureMovieFileOutput, since only the data output passes on the PTS
// of each frame. Capture and writer run on one serial queue, which calls back into the image for every written frame.
// UIKit runs on the main thread.

#import <UIKit/UIKit.h>
#import <AVFoundation/AVFoundation.h>
#import <ImageIO/ImageIO.h>
#include <stdatomic.h>
#include <stdio.h>
#include "mobile_platform.h"

// An entry point of the image, declared here since the image header is generated after this file compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);

// Entry points of the image, passed by mobile_camera_start
typedef void (*OnStarted)(void *thread, int width, int height, int fps, int rotationDegrees, int audio);
typedef void (*OnFrame)(void *thread, long long timestampNanos, int source);
typedef void (*OnFailed)(void *thread, char *reason);
typedef void (*OnStill)(void *thread, long long request, char *errorOrNull);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnStarted onStarted;
static OnFrame onFrame;
static OnFailed onFailed;
static OnStill onStill;

typedef enum {
    VIDEO_IDLE,
    VIDEO_WAITING, // writer set up, starts with the next frame
    VIDEO_RECORDING
} VideoState;

static const int BIT_RATE = 8000000; // [bit/s] ~60 MB per minute
static const int AUDIO_BIT_RATE = 64000; // [bit/s] mono speech
static const int AUDIO_SAMPLE_RATE = 48000; // [Hz] what the built-in microphones deliver
static const int64_t FINISH_TIMEOUT_NS = 5000000000LL;
static const double JPEG_QUALITY = 0.95; // [0-1] also when a still is turned upright

static dispatch_queue_t captureQueue; // frames and the writer
static dispatch_queue_t sessionQueue; // starting and stopping, since AVCaptureSession throws when stopped from the frame queue
static AVCaptureSession *session;
static AVCaptureDevice *camera;
static AVCaptureDeviceInput *cameraInput; // session queue
static AVCaptureVideoDataOutput *output;
static AVCapturePhotoOutput *photoOutput; // session queue
static NSMutableSet *stillDelegates; // the captures in flight, as the photo output holds its delegates weakly
static AVCaptureDeviceInput *audioInput; // session queue
static AVCaptureAudioDataOutput *audioOutput;
static id frameDelegate;
static id errorObserver;
static id interruptionObserver;
static UIView *previewView; // main thread
static atomic_bool previewOpen; // whether a preview view is open
static AVCaptureVideoPreviewLayer *sessionLayer; // session queue, the layer of the session once a preview was open
static AVCaptureVideoPreviewLayer *previewLayer; // main thread, the layer of the running session, also for later views
static BOOL previewFill; // main thread, setPreviewFill
static UIWindowScene *observedScene; // main thread, with its observer while the camera runs
static id geometryObserver;
static volatile UIInterfaceOrientation interfaceOrientation = UIInterfaceOrientationPortrait;
// counts the requested starts and stops, so a start that was followed by a stop does not run or show its layer
static atomic_int requests;

// capture queue only
static VideoState videoState;
static AVAssetWriter *writer;
static AVAssetWriterInput *writerInput;
static AVAssetWriterInput *audioWriterInput;
static int videoFps;
static int videoRotation;
static int timestampSource; // ordinal of MobileCamera.TimestampSource, CLOCK if the session runs on the host clock

// "camera-error <code>" or "camera-interrupted <code>" to the failure listener, from a thread the
// image did not start
static void sendFailure(const char *event, long code) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        char text[64];
        snprintf(text, sizeof(text), "%s %ld", event, code);
        onFailed(thread, text);
    }
}

// Reports a still from a thread that the image did not start. The error text is NULL if the file is complete
static void sendStill(long long request, const char *error) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onStill(thread, request, (char *) error);
    }
}

static int64_t toNanos(CMTime time) {
    return (int64_t) ((__int128) time.value * 1000000000 / time.timescale);
}

// Clockwise rotation from the landscape buffers of the sensor (AVCaptureVideoOrientationLandscapeRight)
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

@interface MobileCameraFrameDelegate : NSObject <AVCaptureVideoDataOutputSampleBufferDelegate, AVCaptureAudioDataOutputSampleBufferDelegate>
@end

@implementation MobileCameraFrameDelegate

- (void)captureOutput:(AVCaptureOutput *)captureOutput didOutputSampleBuffer:(CMSampleBufferRef)buffer
       fromConnection:(AVCaptureConnection *)connection {
    if (videoState == VIDEO_IDLE) {
        return;
    }
    // the session of the writer starts at the first video frame, and any audio before that is dropped
    if ([captureOutput isKindOfClass:AVCaptureAudioDataOutput.class]) {
        if (videoState == VIDEO_RECORDING && audioWriterInput != nil && audioWriterInput.readyForMoreMediaData) {
            [audioWriterInput appendSampleBuffer:buffer];
        }
        return;
    }
    CMTime pts = CMSampleBufferGetPresentationTimeStamp(buffer);
    if (videoState == VIDEO_WAITING) {
        if (![writer startWriting]) {
            NSLog(@"mobile-camera: could not start the writer: %@", writer.error);
            videoState = VIDEO_IDLE;
            sendFailure("camera-error", writer.error.code);
            return;
        }
        [writer startSessionAtSourceTime:pts];
        NSLog(@"mobile-camera: frame times on the %@ clock", timestampSource == 0 ? @"host" : @"session");
    }
    // only frames that made it into the file get a time, so the times match the mp4 one to one
    if (!writerInput.readyForMoreMediaData || ![writerInput appendSampleBuffer:buffer]) {
        return;
    }
    void *thread = mobile_platform_thread();
    if (videoState == VIDEO_WAITING) {
        videoState = VIDEO_RECORDING;
        CMVideoDimensions size = CMVideoFormatDescriptionGetDimensions(CMSampleBufferGetFormatDescription(buffer));
        if (thread != NULL) {
            onStarted(thread, size.width, size.height, videoFps, videoRotation, audioWriterInput != nil);
        }
    }
    if (thread != NULL) {
        onFrame(thread, toNanos(pts), timestampSource);
    }
}

@end

// Applies the EXIF orientation of the JPEG to the pixels and resets the tag, since viewers such as JavaFX's Image
// ignore the tag. The other metadata stays. Returns nil if ImageIO cannot redraw the photo. This decodes the whole
// photo, which is about 48 MB at 12 MP, and would be 190 MB if 48 MP capture is ever enabled
static NSData *uprightJpeg(NSData *jpeg) {
    CGImageSourceRef source = CGImageSourceCreateWithData((__bridge CFDataRef)jpeg, NULL);
    if (source == NULL) {
        return nil;
    }
    NSData *upright = nil;
    NSDictionary *properties = CFBridgingRelease(CGImageSourceCopyPropertiesAtIndex(source, 0, NULL));
    NSNumber *orientation = properties[(__bridge NSString *)kCGImagePropertyOrientation];
    NSNumber *width = properties[(__bridge NSString *)kCGImagePropertyPixelWidth];
    NSNumber *height = properties[(__bridge NSString *)kCGImagePropertyPixelHeight];
    if (orientation == nil || orientation.intValue == kCGImagePropertyOrientationUp) {
        upright = jpeg;
    } else if (width != nil && height != nil) {
        NSDictionary *options = @{
            (__bridge NSString *)kCGImageSourceCreateThumbnailFromImageAlways: @YES,
            (__bridge NSString *)kCGImageSourceCreateThumbnailWithTransform: @YES,
            (__bridge NSString *)kCGImageSourceThumbnailMaxPixelSize: @(MAX(width.intValue, height.intValue)),
        };
        CGImageRef image = CGImageSourceCreateThumbnailAtIndex(source, 0, (__bridge CFDictionaryRef)options);
        if (image != NULL) {
            NSMutableData *data = [NSMutableData data];
            CGImageDestinationRef destination = CGImageDestinationCreateWithData((__bridge CFMutableDataRef)data,
                    (__bridge CFStringRef)@"public.jpeg", 1, NULL);
            if (destination != NULL) {
                NSNumber *uprightWidth = @(CGImageGetWidth(image));
                NSNumber *uprightHeight = @(CGImageGetHeight(image));
                NSMutableDictionary *encoding = [properties mutableCopy];
                encoding[(__bridge NSString *)kCGImageDestinationLossyCompressionQuality] = @(JPEG_QUALITY);
                encoding[(__bridge NSString *)kCGImagePropertyOrientation] = @(kCGImagePropertyOrientationUp);
                encoding[(__bridge NSString *)kCGImagePropertyPixelWidth] = uprightWidth;
                encoding[(__bridge NSString *)kCGImagePropertyPixelHeight] = uprightHeight;
                NSMutableDictionary *tiff = [encoding[(__bridge NSString *)kCGImagePropertyTIFFDictionary] mutableCopy];
                if (tiff != nil) {
                    tiff[(__bridge NSString *)kCGImagePropertyTIFFOrientation] = @(kCGImagePropertyOrientationUp);
                    encoding[(__bridge NSString *)kCGImagePropertyTIFFDictionary] = tiff;
                }
                NSMutableDictionary *exif = [encoding[(__bridge NSString *)kCGImagePropertyExifDictionary] mutableCopy];
                if (exif != nil) {
                    if (exif[(__bridge NSString *)kCGImagePropertyExifPixelXDimension] != nil) {
                        exif[(__bridge NSString *)kCGImagePropertyExifPixelXDimension] = uprightWidth;
                    }
                    if (exif[(__bridge NSString *)kCGImagePropertyExifPixelYDimension] != nil) {
                        exif[(__bridge NSString *)kCGImagePropertyExifPixelYDimension] = uprightHeight;
                    }
                    encoding[(__bridge NSString *)kCGImagePropertyExifDictionary] = exif;
                }
                CGImageDestinationAddImage(destination, image, (__bridge CFDictionaryRef)encoding);
                if (CGImageDestinationFinalize(destination)) {
                    upright = data;
                }
                CFRelease(destination);
            }
            CGImageRelease(image);
        }
    }
    CFRelease(source);
    return upright;
}

// One per still, released once the photo output is done with it
@interface MobileCameraStillDelegate : NSObject <AVCapturePhotoCaptureDelegate>
- (instancetype)initWithPath:(NSString *)path request:(long long)request;
@end

@implementation MobileCameraStillDelegate {
    NSString *_path;
    long long _request;
    BOOL _answered;
}

- (instancetype)initWithPath:(NSString *)path request:(long long)request {
    if ((self = [super init])) {
        _path = path;
        _request = request;
    }
    return self;
}

- (void)captureOutput:(AVCapturePhotoOutput *)output didFinishProcessingPhoto:(AVCapturePhoto *)photo
                error:(NSError *)error {
    @autoreleasepool {
        NSError *failure = error;
        NSData *data = failure == nil ? photo.fileDataRepresentation : nil;
        if (failure == nil && data == nil) {
            failure = [NSError errorWithDomain:@"mobile-camera" code:-1 userInfo:@{NSLocalizedDescriptionKey: @"no photo data"}];
        }
        if (failure == nil) {
            data = uprightJpeg(data);
            if (data == nil) {
                failure = [NSError errorWithDomain:@"mobile-camera" code:-2 userInfo:@{NSLocalizedDescriptionKey: @"could not turn the photo upright"}];
            }
        }
        if (failure == nil) {
            [data writeToFile:_path options:NSDataWritingAtomic error:&failure];
        }
        if (failure != nil) {
            NSLog(@"mobile-camera: no still for %@: %@", _path, failure);
        }
        _answered = YES;
        sendStill(_request, failure == nil ? NULL : failure.localizedDescription.UTF8String);
    }
}

- (void)captureOutput:(AVCapturePhotoOutput *)output didFinishCaptureForResolvedSettings:(AVCaptureResolvedPhotoSettings *)settings
                error:(NSError *)error {
    if (!_answered) {
        sendStill(_request, error != nil ? error.localizedDescription.UTF8String : "no photo");
    }
    @synchronized (stillDelegates) {
        [stillDelegates removeObject:self];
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

// Session queue, between beginConfiguration and commitConfiguration. Connecting a layer on the main thread while the
// session records can block it for seconds
static void connectPreviewLayer(void) {
    AVCaptureVideoPreviewLayer *layer = [AVCaptureVideoPreviewLayer layerWithSessionWithNoConnection:session];
    AVCaptureInputPort *port = [cameraInput portsWithMediaType:AVMediaTypeVideo sourceDeviceType:nil
                                    sourceDevicePosition:AVCaptureDevicePositionUnspecified].firstObject;
    AVCaptureConnection *connection = port == nil ? nil : [AVCaptureConnection connectionWithInputPort:port videoPreviewLayer:layer];
    if (connection == nil || ![session canAddConnection:connection]) {
        NSLog(@"mobile-camera: the session takes no preview");
        layer.session = nil;
        return;
    }
    [session addConnection:connection];
    sessionLayer = layer;
}

// Session queue. Returns NO and reports when there is no usable camera.
static BOOL createSession(void) {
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
    cameraInput = input;
    output = [[AVCaptureVideoDataOutput alloc] init];
    output.alwaysDiscardsLateVideoFrames = NO;
    frameDelegate = [[MobileCameraFrameDelegate alloc] init];
    [output setSampleBufferDelegate:frameDelegate queue:captureQueue];
    [session addOutput:output];
    photoOutput = [[AVCapturePhotoOutput alloc] init];
    if ([session canAddOutput:photoOutput]) {
        [session addOutput:photoOutput];
    } else {
        NSLog(@"mobile-camera: the session takes no photo output");
        photoOutput = nil;
    }
    if (atomic_load(&previewOpen)) {
        connectPreviewLayer();
    }
    [session commitConfiguration];
    configureFrameRate(30);
    observeSession();
    return YES;
}

// Session queue. Adds the microphone to the running session. NO when there is no microphone.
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

// Ordinal of MobileCamera.TimestampSource. Runs on the session queue
static int getTimestampSource(void) {
    if (session == nil) {
        return 1;
    }
    CMClockRef clock;
    if (@available(iOS 15.4, *)) {
        clock = session.synchronizationClock;
    } else {
        clock = session.masterClock;
    }
    return clock != NULL && CFEqual(clock, CMClockGetHostTimeClock()) ? 0 : 1;
}

static void updateInterfaceOrientation(void) {
    UIWindowScene *scene = mobile_platform_app_window().windowScene;
    if (scene == nil) {
        return;
    }
    if (@available(iOS 16.0, *)) {
        interfaceOrientation = scene.effectiveGeometry.interfaceOrientation;
    } else {
        interfaceOrientation = scene.interfaceOrientation;
    }
}

// The preview layer fills its view, upright for the interface. A rotation lays it out again
@interface MobileCameraPreviewView : UIView
@end

@implementation MobileCameraPreviewView

- (void)layoutSubviews {
    [super layoutSubviews];
    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    if (previewLayer.superlayer == self.layer) { // a later preview may have taken it
        previewLayer.frame = self.bounds;
    }
    updateInterfaceOrientation();
    if (previewLayer.connection.isVideoOrientationSupported) {
        previewLayer.connection.videoOrientation = videoOrientationOf(interfaceOrientation);
    }
    [CATransaction commit];
}

@end

@interface MobileCameraGeometryObserver : NSObject
@end

@implementation MobileCameraGeometryObserver

- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change context:(void *)context {
    updateInterfaceOrientation();
    [previewView setNeedsLayout];
}

@end

// Main thread, while the camera runs. A turn from one landscape side to the other keeps the size of the preview, so it
// causes no layout. This needs iOS 16, and on older versions the preview stays upside down after such a turn
static void observeGeometry(void) {
    UIWindowScene *scene = mobile_platform_app_window().windowScene;
    if (observedScene != nil || scene == nil) {
        return;
    }
    if (@available(iOS 16.0, *)) {
        geometryObserver = [[MobileCameraGeometryObserver alloc] init];
        [scene addObserver:geometryObserver forKeyPath:@"effectiveGeometry" options:0 context:NULL];
        observedScene = scene;
    }
}

static void unobserveGeometry(void) {
    if (observedScene != nil) {
        [observedScene removeObserver:geometryObserver forKeyPath:@"effectiveGeometry"];
        observedScene = nil;
        geometryObserver = nil;
    }
}

static AVLayerVideoGravity previewGravity(void) {
    return previewFill ? AVLayerVideoGravityResizeAspectFill : AVLayerVideoGravityResizeAspect;
}

// Main thread. Moves the layer of the running session to the newest preview
static void showPreviewLayer(void) {
    if (previewView == nil || previewLayer == nil) {
        return;
    }
    previewLayer.videoGravity = previewGravity(); // the whole frame letterboxed, or cropped to fill
    [previewView.layer addSublayer:previewLayer];
    [previewView setNeedsLayout];
}

int mobile_camera_is_available(void) {
    @autoreleasepool { // a thread of the image has none
        return [AVCaptureDevice defaultDeviceWithDeviceType:AVCaptureDeviceTypeBuiltInWideAngleCamera
                                                  mediaType:AVMediaTypeVideo position:AVCaptureDevicePositionBack] != nil;
    }
}

// The ordinal of PermissionStatus: not determined is DENIED, restricted and denied are BLOCKED
int mobile_camera_permission(int microphone) {
    @autoreleasepool { // a thread of the image has none
        AVAuthorizationStatus status = [AVCaptureDevice authorizationStatusForMediaType:microphone ? AVMediaTypeAudio : AVMediaTypeVideo];
        switch (status) {
            case AVAuthorizationStatusAuthorized:
                return 0;
            case AVAuthorizationStatusNotDetermined:
                return 1;
            default:
                return 2;
        }
    }
}

// The answer when the user decided before, otherwise -1 and mobile_platform_permission_result follows on the
// main thread
int mobile_camera_request_permission(int microphone, long long request) {
    @autoreleasepool { // a thread of the image has none
        AVMediaType media = microphone ? AVMediaTypeAudio : AVMediaTypeVideo;
        AVAuthorizationStatus status = [AVCaptureDevice authorizationStatusForMediaType:media];
        if (status == AVAuthorizationStatusNotDetermined) {
            [AVCaptureDevice requestAccessForMediaType:media completionHandler:^(BOOL granted) {
                dispatch_async(dispatch_get_main_queue(), ^{
                    void *thread = mobile_platform_thread();
                    if (thread != NULL) {
                        mobile_platform_permission_result(thread, request, granted);
                    }
                });
            }];
            return -1;
        }
        return status == AVAuthorizationStatusAuthorized;
    }
}

// Always 1. A start that fails reports from the session queue
int mobile_camera_start(OnStarted startedUpcall, OnFrame frameUpcall, OnFailed failedUpcall, OnStill stillUpcall) {
    onStarted = startedUpcall;
    onFrame = frameUpcall;
    onFailed = failedUpcall;
    onStill = stillUpcall;
    if (captureQueue == nil) {
        captureQueue = dispatch_queue_create("mobile-camera", DISPATCH_QUEUE_SERIAL);
        sessionQueue = dispatch_queue_create("mobile-camera-session", DISPATCH_QUEUE_SERIAL);
        stillDelegates = [NSMutableSet set];
    }
    int request = atomic_fetch_add(&requests, 1) + 1;
    dispatch_async(sessionQueue, ^{
        if (atomic_load(&requests) != request) {
            return;
        }
        if (session == nil && !createSession()) {
            return;
        }
        if (!session.running) {
            [session startRunning]; // blocks until running, hence not on the main thread
        }
        AVCaptureVideoPreviewLayer *layer = sessionLayer;
        dispatch_async(dispatch_get_main_queue(), ^{
            if (atomic_load(&requests) != request) {
                return;
            }
            previewLayer = layer;
            updateInterfaceOrientation();
            observeGeometry();
            showPreviewLayer();
        });
    });
    return 1;
}

void mobile_camera_stop(void) {
    if (captureQueue == nil) {
        return;
    }
    atomic_fetch_add(&requests, 1);
    dispatch_async(sessionQueue, ^{
        // The main thread removes the layer, but the session queue dispatches the removal after stopRunning. This
        // way the removal runs after the code that shows the layer of an earlier start
        if (session != nil) {
            @try {
                [session stopRunning];
            } @catch (NSException *e) {
                NSLog(@"mobile-camera: stopRunning failed: %@ %@", e.name, e.reason);
            }
        }
        AVCaptureVideoPreviewLayer *layer = sessionLayer;
        sessionLayer = nil;
        dispatch_async(dispatch_get_main_queue(), ^{
            unobserveGeometry();
            [layer removeFromSuperlayer];
            layer.session = nil;
            previewLayer = nil;
        });
        if (session == nil) {
            return;
        }
        [NSNotificationCenter.defaultCenter removeObserver:errorObserver];
        [NSNotificationCenter.defaultCenter removeObserver:interruptionObserver];
        errorObserver = nil;
        interruptionObserver = nil;
        audioInput = nil;
        audioOutput = nil;
        session = nil;
        output = nil;
        photoOutput = nil;
        frameDelegate = nil;
        camera = nil;
        cameraInput = nil;
        // a recording that was not stopped still gets its file finished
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

// Called by MobileCamera.setPreviewFill from any thread
void mobile_camera_set_preview_fill(int fill) {
    dispatch_async(dispatch_get_main_queue(), ^{
        previewFill = fill != 0;
        [CATransaction begin];
        [CATransaction setDisableActions:YES];
        previewLayer.videoGravity = previewGravity();
        [CATransaction commit];
    });
}

// Called by MobileCamera.getPreview from any thread: the id of a new preview view,
// which shows the running session and every later one. A session without a layer gets a layer
int mobile_camera_create_preview(void) {
    return mobile_platform_native_view_add(^UIView *{
        previewView = [[MobileCameraPreviewView alloc] init];
        atomic_store(&previewOpen, true);
        previewView.userInteractionEnabled = NO; // touches go through to the view of the app
        previewView.clipsToBounds = YES;
        showPreviewLayer();
        if (sessionQueue != nil) {
            dispatch_async(sessionQueue, ^{
                if (session == nil || sessionLayer != nil || !atomic_load(&previewOpen)) {
                    return;
                }
                [session beginConfiguration];
                connectPreviewLayer();
                [session commitConfiguration];
                AVCaptureVideoPreviewLayer *layer = sessionLayer;
                dispatch_async(dispatch_get_main_queue(), ^{
                    previewLayer = layer;
                    showPreviewLayer();
                });
            });
        }
        return previewView;
    }, ^(UIView *view) {
        if (view == previewView) {
            previewView = nil;
            atomic_store(&previewOpen, false);
        }
    });
}

// Capture queue
static void createWriter(NSURL *url, int fps, int rotation, BOOL audio, int source) {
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
    CMVideoDimensions size = CMVideoFormatDescriptionGetDimensions(camera.activeFormat.formatDescription);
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
    timestampSource = source;
    videoState = VIDEO_WAITING;
}

// Without the microphone permission the video has no audio, and onStarted says so. Returns 0 before the first start of
// the camera. The image reports this as INTERNAL
int mobile_camera_start_recording(char *path, int fps, int audio) {
    // the queues exist from the first start of the camera
    if (captureQueue == nil) {
        return 0;
    }
    @autoreleasepool { // a thread of the image has none
        NSURL *url = [NSURL fileURLWithPath:[NSString stringWithUTF8String:path]];
        int rotation = rotationOf(interfaceOrientation);
        BOOL withAudio = audio && [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeAudio] == AVAuthorizationStatusAuthorized;
        // The session is only changed on the session queue. mobile_camera_stop_recording waits for the session queue
        // first and then for the capture queue
        dispatch_async(sessionQueue, ^{
            BOOL added = withAudio && session != nil && addAudio();
            int source = getTimestampSource();
            dispatch_async(captureQueue, ^{
                createWriter(url, fps, rotation, added, source);
            });
        });
    }
    return 1;
}

// Called by MobileCamera.takePicture from any thread. Returns 0 before the first start of the camera, which makes the
// future fail. Otherwise onStill answers
int mobile_camera_take_still(char *path, long long request) {
    if (captureQueue == nil) {
        return 0;
    }
    @autoreleasepool { // a thread of the image has none
        NSString *file = [NSString stringWithUTF8String:path];
        UIInterfaceOrientation orientation = interfaceOrientation;
        dispatch_async(sessionQueue, ^{
            if (session == nil || !session.running || photoOutput == nil) {
                sendStill(request, "not running");
                return;
            }
            AVCaptureConnection *connection = [photoOutput connectionWithMediaType:AVMediaTypeVideo];
            if (connection.isVideoOrientationSupported) {
                connection.videoOrientation = videoOrientationOf(orientation);
            }
            MobileCameraStillDelegate *delegate = [[MobileCameraStillDelegate alloc] initWithPath:file request:request];
            @synchronized (stillDelegates) {
                [stillDelegates addObject:delegate];
            }
            AVCapturePhotoSettings *settings = [AVCapturePhotoSettings photoSettingsWithFormat:@{AVVideoCodecKey: AVVideoCodecTypeJPEG,
                    AVVideoCompressionPropertiesKey: @{AVVideoQualityKey: @(JPEG_QUALITY)}}];
            [photoOutput capturePhotoWithSettings:settings delegate:delegate];
        });
    }
    return 1;
}

// Blocks the caller until the file is complete. If the app goes to the background meanwhile, a background task keeps
// the app running until the file is complete.
void mobile_camera_stop_recording(void) {
    if (captureQueue == nil) {
        return;
    }
    @autoreleasepool { // a thread of the image has none
        UIApplication *app = UIApplication.sharedApplication;
        __block UIBackgroundTaskIdentifier task = [app beginBackgroundTaskWithName:@"mobile-camera-recording" expirationHandler:^{
            [app endBackgroundTask:task];
            task = UIBackgroundTaskInvalid;
        }];
        // waits for a start that is still setting up the writer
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
