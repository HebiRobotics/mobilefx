// iOS natives of AacSink, linked into the image. An ExtAudioFile writes AAC-LC into an MPEG-4 file. The thread of the
// recording passes the interleaved 16-bit PCM from the ring to the converter of the file. This thread has no
// autorelease pool. The index of the file is written when the ExtAudioFile is disposed, so a killed app leaves no
// playable file.
@import AudioToolbox;
@import Foundation;
#include <stdio.h>
#include <stdlib.h>

typedef struct {
    ExtAudioFileRef file;
    UInt32 channels;
} aac_encoder;

static void put_error(char *error, int error_size, const char *what, OSStatus status) {
    snprintf(error, (size_t) error_size, "%s: %d", what, (int) status);
}

// Opens an encoder into a new or replaced file at path. Returns NULL with the error text in error if it did not open.
// The bit rate is set on the converter of the file. A converter that refuses the rate uses its default
void *mobile_audio_aac_open(const char *path, int sample_rate, int channels, int bit_rate, char *error, int error_size) {
    @autoreleasepool {
        NSURL *url = [NSURL fileURLWithPath:[NSString stringWithUTF8String:path]];
        AudioStreamBasicDescription aac = {0};
        aac.mSampleRate = sample_rate;
        aac.mFormatID = kAudioFormatMPEG4AAC;
        aac.mFormatFlags = kMPEG4Object_AAC_LC;
        aac.mChannelsPerFrame = (UInt32) channels;
        aac.mFramesPerPacket = 1024;
        ExtAudioFileRef file = NULL;
        OSStatus status = ExtAudioFileCreateWithURL((__bridge CFURLRef) url, kAudioFileM4AType, &aac, NULL,
                kAudioFileFlags_EraseFile, &file);
        if (status != noErr) {
            put_error(error, error_size, "ExtAudioFileCreateWithURL", status);
            return NULL;
        }
        AudioStreamBasicDescription pcm = {0};
        pcm.mSampleRate = sample_rate;
        pcm.mFormatID = kAudioFormatLinearPCM;
        pcm.mFormatFlags = kAudioFormatFlagIsSignedInteger | kAudioFormatFlagIsPacked;
        pcm.mBitsPerChannel = 16;
        pcm.mChannelsPerFrame = (UInt32) channels;
        pcm.mFramesPerPacket = 1;
        pcm.mBytesPerFrame = (UInt32) channels * sizeof(int16_t);
        pcm.mBytesPerPacket = pcm.mBytesPerFrame;
        status = ExtAudioFileSetProperty(file, kExtAudioFileProperty_ClientDataFormat, sizeof(pcm), &pcm);
        if (status != noErr) {
            ExtAudioFileDispose(file);
            put_error(error, error_size, "ExtAudioFileSetProperty(ClientDataFormat)", status);
            return NULL;
        }
        aac_encoder *encoder = calloc(1, sizeof(aac_encoder));
        if (encoder == NULL) {
            ExtAudioFileDispose(file);
            snprintf(error, (size_t) error_size, "no memory for the AAC encoder");
            return NULL;
        }
        encoder->file = file;
        encoder->channels = (UInt32) channels;
        AudioConverterRef converter = NULL;
        UInt32 size = sizeof(converter);
        if (ExtAudioFileGetProperty(file, kExtAudioFileProperty_AudioConverter, &size, &converter) == noErr && converter != NULL) {
            UInt32 bits = (UInt32) bit_rate;
            if (AudioConverterSetProperty(converter, kAudioConverterEncodeBitRate, sizeof(bits), &bits) == noErr) {
                // the file accepts a changed converter only when its configuration is set again
                CFArrayRef config = NULL;
                ExtAudioFileSetProperty(file, kExtAudioFileProperty_ConverterConfig, sizeof(config), &config);
            }
        }
        return encoder;
    }
}

// Encodes interleaved frames. Returns 0, or -1 with the error text in error
int mobile_audio_aac_write(void *encoder, const int16_t *samples, int frames, char *error, int error_size) {
    @autoreleasepool {
        aac_encoder *aac = (aac_encoder *) encoder;
        AudioBufferList list;
        list.mNumberBuffers = 1;
        list.mBuffers[0].mNumberChannels = aac->channels;
        list.mBuffers[0].mDataByteSize = (UInt32) frames * aac->channels * sizeof(int16_t);
        list.mBuffers[0].mData = (void *) samples;
        OSStatus status = ExtAudioFileWrite(aac->file, (UInt32) frames, &list);
        if (status != noErr) {
            put_error(error, error_size, "ExtAudioFileWrite", status);
            return -1;
        }
        return 0;
    }
}

// Completes the file and frees the encoder, also after a failed write. Returns 0, or -1 with the error text in error
int mobile_audio_aac_finish(void *encoder, char *error, int error_size) {
    @autoreleasepool {
        aac_encoder *aac = (aac_encoder *) encoder;
        OSStatus status = ExtAudioFileDispose(aac->file);
        free(aac);
        if (status != noErr) {
            put_error(error, error_size, "ExtAudioFileDispose", status);
            return -1;
        }
        return 0;
    }
}
