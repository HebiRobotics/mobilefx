// iOS natives of MobileAudio, linked into the image: AVAudioEngine sends the input to a sink node. The sink node gets
// each IO buffer (10 ms requested), while a tap always got 4800 frames regardless of its bufferSize. The block of the
// sink node converts the floats to 16-bit PCM and writes them into the ring, without touching the image.
// The session belongs to the app. Its category, mode, options, preferred rate, and buffer change only while a stream is
// open. An engine configuration change or an interruption marks the ring interrupted, so the next read opens the stream
// again. The functions run on threads of the app, which have no autorelease pool.
@import AVFoundation;
#include <mach/mach_time.h>
#include <math.h>
#include "mobile_platform.h"
#include "mobile_audio_ring.h"

// An entry point of the image, declared here since the image header is generated after this file compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);

// Frames converted per ring write, on the audio thread only
#define CHUNK_FRAMES 512

static AVAudioEngine *audioEngine = nil;
static id configurationObserver = nil;
static id interruptionObserver = nil;
static int16_t chunk[CHUNK_FRAMES * 2];

// The session as the app had it before the first open stream
static BOOL sessionSaved = NO;
static AVAudioSessionCategory savedCategory = nil;
static AVAudioSessionMode savedMode = nil;
static AVAudioSessionCategoryOptions savedOptions = 0;
static double savedSampleRate = 0;
static NSTimeInterval savedBufferDuration = 0;
static BOOL sessionActivated = NO; // the stream activated the session, and deactivates it when it stops

static int16_t to_pcm16(float sample) {
    float scaled = sample * 32768.0f;
    return (int16_t) fmaxf(-32768.0f, fminf(32767.0f, scaled));
}

int mobile_audio_is_available(void) {
    @autoreleasepool {
        return [AVAudioSession sharedInstance].isInputAvailable ? 1 : 0;
    }
}

static void stop_stream(void) {
    NSNotificationCenter *center = [NSNotificationCenter defaultCenter];
    if (configurationObserver != nil) {
        [center removeObserver:configurationObserver];
        configurationObserver = nil;
    }
    if (interruptionObserver != nil) {
        [center removeObserver:interruptionObserver];
        interruptionObserver = nil;
    }
    if (audioEngine != nil) {
        [audioEngine stop];
        audioEngine = nil;
    }
    AVAudioSession *session = [AVAudioSession sharedInstance];
    if (sessionActivated) {
        // lets the audio of another app resume after the capture interrupted it
        [session setActive:NO withOptions:AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation error:nil];
        sessionActivated = NO;
    }
    if (sessionSaved) {
        [session setCategory:savedCategory mode:savedMode options:savedOptions error:nil];
        [session setPreferredSampleRate:savedSampleRate error:nil];
        [session setPreferredIOBufferDuration:savedBufferDuration error:nil];
        sessionSaved = NO;
        savedCategory = nil;
        savedMode = nil;
    }
}

void mobile_audio_stop(void) {
    @autoreleasepool {
        stop_stream();
    }
}

static long long host_nanos(uint64_t hostTime) {
    static mach_timebase_info_data_t timebase;
    if (timebase.denom == 0) {
        mach_timebase_info(&timebase);
    }
    return (long long) ((__int128) hostTime * timebase.numer / timebase.denom);
}

// The actual sample rate, 0 when the engine did not start. A mono microphone gives both channels the same samples.
// processing is the ordinal of AudioFormat.Processing: RAW in the measurement mode, VOICE in the voice chat mode
static int start_stream(int sample_rate, int channels, int processing) {
    stop_stream();
    AVAudioSession *session = [AVAudioSession sharedInstance];
    savedCategory = session.category;
    savedMode = session.mode;
    savedOptions = session.categoryOptions;
    savedSampleRate = session.preferredSampleRate;
    savedBufferDuration = session.preferredIOBufferDuration;
    sessionSaved = YES;
    NSError *error = nil;
    if (![session setCategory:AVAudioSessionCategoryPlayAndRecord
                         mode:processing == 0 ? AVAudioSessionModeMeasurement : AVAudioSessionModeVoiceChat
                      options:AVAudioSessionCategoryOptionDefaultToSpeaker | AVAudioSessionCategoryOptionMixWithOthers
                        error:&error]) {
        stop_stream();
        return 0;
    }
    [session setPreferredSampleRate:(double) sample_rate error:nil];
    [session setPreferredIOBufferDuration:0.01 error:nil];
    if (![session setActive:YES error:&error]) {
        stop_stream();
        return 0;
    }
    sessionActivated = YES;

    AVAudioEngine *engine = [[AVAudioEngine alloc] init];
    AVAudioInputNode *input = engine.inputNode;
    // echo cancellation, noise suppression, and gain control come from the voice processing unit, not the mode
    if (processing != 0 && ![input setVoiceProcessingEnabled:YES error:&error]) {
        stop_stream();
        return 0;
    }
    AVAudioFormat *hwFormat = [input outputFormatForBus:0];
    if (hwFormat == nil || hwFormat.sampleRate <= 0 || hwFormat.channelCount == 0
            || hwFormat.commonFormat != AVAudioPCMFormatFloat32 || hwFormat.isInterleaved) {
        stop_stream();
        return 0;
    }
    int rate = (int) hwFormat.sampleRate;
    mobile_audio_ring_reset(channels, rate);
    host_nanos(0); // reads the timebase before the audio thread needs it

    // deinterleaved floats, one buffer per channel
    int wanted = channels;
    AVAudioSinkNode *sink = [[AVAudioSinkNode alloc] initWithReceiverBlock:^OSStatus(const AudioTimeStamp *timestamp,
            AVAudioFrameCount frameCount, const AudioBufferList *inputData) {
        if (inputData == NULL || inputData->mNumberBuffers == 0 || inputData->mBuffers[0].mData == NULL) {
            return noErr;
        }
        const float *first = (const float *) inputData->mBuffers[0].mData;
        const float *second = inputData->mNumberBuffers > 1 && inputData->mBuffers[1].mData != NULL
                ? (const float *) inputData->mBuffers[1].mData : first;
        size_t frames = MIN((size_t) frameCount, inputData->mBuffers[0].mDataByteSize / sizeof(float));
        // the host time is the capture time of the first frame, on the clock of MobilePlatform.clockNanos()
        long long nanos = timestamp != NULL && (timestamp->mFlags & kAudioTimeStampHostTimeValid) != 0
                ? host_nanos(timestamp->mHostTime) : host_nanos(mach_absolute_time()) - (long long) frames * 1000000000LL / rate;
        for (size_t done = 0; done < frames; done += CHUNK_FRAMES) {
            size_t count = MIN((size_t) CHUNK_FRAMES, frames - done);
            for (size_t i = 0; i < count; i++) {
                if (wanted == 2) {
                    chunk[2 * i] = to_pcm16(first[done + i]);
                    chunk[2 * i + 1] = to_pcm16(second[done + i]);
                } else {
                    chunk[i] = to_pcm16(first[done + i]);
                }
            }
            mobile_audio_ring_write(chunk, count, nanos + (long long) done * 1000000000LL / rate);
        }
        return noErr;
    }];
    [engine attachNode:sink];
    [engine connect:input to:sink format:hwFormat];

    [engine prepare];
    if (![engine startAndReturnError:&error]) {
        stop_stream();
        return 0;
    }
    audioEngine = engine;
    NSNotificationCenter *center = [NSNotificationCenter defaultCenter];
    configurationObserver = [center addObserverForName:AVAudioEngineConfigurationChangeNotification object:engine
            queue:nil usingBlock:^(NSNotification *note) {
        (void) note;
        mobile_audio_ring_interrupt();
    }];
    interruptionObserver = [center addObserverForName:AVAudioSessionInterruptionNotification object:session
            queue:nil usingBlock:^(NSNotification *note) {
        if ([note.userInfo[AVAudioSessionInterruptionTypeKey] unsignedIntegerValue] == AVAudioSessionInterruptionTypeBegan) {
            mobile_audio_ring_interrupt();
        }
    }];
    return rate;
}

// The actual sample rate, 0 when the engine did not start. processing is the ordinal of AudioFormat.Processing
int mobile_audio_start(int sample_rate, int channels, int processing) {
    @autoreleasepool {
        return start_stream(sample_rate, channels, processing);
    }
}

// PermissionStatus ordinals: 0 = GRANTED, 1 = DENIED, 2 = BLOCKED
int mobile_audio_permission(void) {
    @autoreleasepool {
        AVAudioSessionRecordPermission permission = [AVAudioSession sharedInstance].recordPermission;
        if (permission == AVAudioSessionRecordPermissionGranted) {
            return 0;
        }
        if (permission == AVAudioSessionRecordPermissionUndetermined) {
            return 1;
        }
        return 2;
    }
}

// The earlier answer, otherwise -1 and mobile_platform_permission_result follows on the main thread
int mobile_audio_request_permission(long long request) {
    @autoreleasepool {
        AVAudioSessionRecordPermission permission = [AVAudioSession sharedInstance].recordPermission;
        if (permission == AVAudioSessionRecordPermissionGranted) {
            return 1;
        }
        if (permission == AVAudioSessionRecordPermissionDenied) {
            return 0;
        }
        [[AVAudioSession sharedInstance] requestRecordPermission:^(BOOL granted) {
            dispatch_async(dispatch_get_main_queue(), ^{
                void *thread = mobile_platform_thread();
                if (thread != NULL) {
                    mobile_platform_permission_result(thread, request, granted ? 1 : 0);
                }
            });
        }];
        return -1;
    }
}
