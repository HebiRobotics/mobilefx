// Lock-free, wait-free-writer front/back float buffer for 48 kHz real-time audio capture.
// Shared by Android (AAudio) and iOS (AVAudioEngine). The real-time audio thread never blocks,
// never allocates, and never attaches to the GraalVM isolate.
#ifndef SAMPLER_AUDIO_BUFFER_H
#define SAMPLER_AUDIO_BUFFER_H

#include <stddef.h>

#define SAMPLER_AUDIO_BUFFER_CAPACITY 16384

// Resets both front and back buffers. Call while capture is stopped.
void sampler_audio_buffer_reset(void);

// Real-time audio thread: wait-free append into the active front buffer.
void sampler_audio_buffer_write(const float *samples, size_t count);

// FX application thread: flips front/back buffers via an atomic phase flip, waits for any
// in-flight real-time callback on the old buffer, copies into dst (up to max_samples), resets
// the ready buffer, and returns the number of samples copied.
int sampler_audio_buffer_swap_copy(float *dst, int max_samples);

#endif
