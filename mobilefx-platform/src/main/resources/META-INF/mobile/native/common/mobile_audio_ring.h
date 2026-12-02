// The ring between the system's audio thread and MobileAudio.read, shared by Android and iOS. The audio
// thread never blocks, allocates or touches the image.
#ifndef MOBILE_AUDIO_RING_H
#define MOBILE_AUDIO_RING_H

#include <stddef.h>
#include <stdint.h>

// Samples, a power of two: 1.4 s of 48 kHz mono
#define MOBILE_AUDIO_RING_SAMPLES 65536

// Empties the ring for frames of 1 or 2 interleaved channels at a rate. Only while no stream runs
void mobile_audio_ring_reset(int channels, int sample_rate);

// The audio thread, wait-free: appends what fits and counts the rest as dropped. first_nanos is the capture
// time of the first frame on MobilePlatform.clockNanos()
void mobile_audio_ring_write(const int16_t *samples, size_t frames, long long first_nanos);

// Any thread: the system ended the stream (a disconnect, a route change, an interruption) until the next reset
void mobile_audio_ring_interrupt(void);

// MobileAudio.read: copies up to max_frames and returns their number
int mobile_audio_read(int16_t *dst, int max_frames);

// The capture time of the first frame of the last read that returned frames
long long mobile_audio_read_nanos(void);

// The frames the ring had no room for since the last reset
long long mobile_audio_dropped_frames(void);

// Whether mobile_audio_ring_interrupt was called since the last reset
int mobile_audio_interrupted(void);

#endif
