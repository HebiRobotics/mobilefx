// iOS 48 kHz mono float microphone capture via AVAudioEngine.
// A sink node gets each IO buffer (10 ms asked), where a tap got 4800 frames whatever its bufferSize; its block writes
// wait-free into the C front/back buffer with zero GraalVM isolate contact.
@import AVFoundation;
#include "mobile_platform.h"
#include "sampler_audio_buffer.h"

extern void mobile_platform_permission_result(void *thread, long long request, int granted);

static AVAudioEngine *audioEngine = nil;

void sampler_audio_stop(void) {
    if (audioEngine != nil) {
        [audioEngine stop];
        audioEngine = nil;
    }
    sampler_audio_buffer_reset();
}

int sampler_audio_start(int sample_rate) {
    sampler_audio_stop();
    AVAudioSession *session = [AVAudioSession sharedInstance];
    NSError *error = nil;
    [session setCategory:AVAudioSessionCategoryPlayAndRecord
             withOptions:AVAudioSessionCategoryOptionDefaultToSpeaker | AVAudioSessionCategoryOptionMixWithOthers
                   error:&error];
    if (sample_rate > 0) {
        [session setPreferredSampleRate:(double) sample_rate error:nil];
    }
    [session setPreferredIOBufferDuration:0.01 error:nil];
    [session setActive:YES error:&error];
    if (error != nil) {
        return 0;
    }

    AVAudioEngine *engine = [[AVAudioEngine alloc] init];
    AVAudioInputNode *input = engine.inputNode;
    AVAudioFormat *hwFormat = [input outputFormatForBus:0];
    if (hwFormat == nil || hwFormat.sampleRate <= 0 || hwFormat.channelCount == 0
            || hwFormat.commonFormat != AVAudioPCMFormatFloat32 || hwFormat.isInterleaved) {
        return 0;
    }

    // deinterleaved floats, so the first buffer is the first channel
    AVAudioSinkNode *sink = [[AVAudioSinkNode alloc] initWithReceiverBlock:^OSStatus(const AudioTimeStamp *timestamp,
            AVAudioFrameCount frameCount, const AudioBufferList *inputData) {
        (void) timestamp;
        if (inputData == NULL || inputData->mNumberBuffers == 0 || inputData->mBuffers[0].mData == NULL) {
            return noErr;
        }
        size_t count = MIN((size_t) frameCount, inputData->mBuffers[0].mDataByteSize / sizeof(float));
        if (count > 0) {
            sampler_audio_buffer_write((const float *) inputData->mBuffers[0].mData, count);
        }
        return noErr;
    }];
    [engine attachNode:sink];
    [engine connect:input to:sink format:hwFormat];

    [engine prepare];
    if (![engine startAndReturnError:&error] || error != nil) {
        return 0;
    }
    audioEngine = engine;
    return (int) hwFormat.sampleRate;
}

int sampler_audio_drain(float *dst, int max_samples) {
    return sampler_audio_buffer_swap_copy(dst, max_samples);
}

// PermissionStatus ordinals: 0 = GRANTED, 1 = DENIED, 2 = BLOCKED
int sampler_audio_permission_status(void) {
    AVAudioSessionRecordPermission perm = [AVAudioSession sharedInstance].recordPermission;
    if (perm == AVAudioSessionRecordPermissionGranted) {
        return 0;
    }
    if (perm == AVAudioSessionRecordPermissionUndetermined) {
        return 1;
    }
    return 2;
}

int sampler_audio_request_permission(long long request) {
    AVAudioSessionRecordPermission perm = [AVAudioSession sharedInstance].recordPermission;
    if (perm == AVAudioSessionRecordPermissionGranted) {
        return 1;
    }
    if (perm == AVAudioSessionRecordPermissionDenied) {
        return 0;
    }
    [[AVAudioSession sharedInstance] requestRecordPermission:^(BOOL granted) {
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            mobile_platform_permission_result(thread, request, granted ? 1 : 0);
        }
    }];
    return -1;
}
