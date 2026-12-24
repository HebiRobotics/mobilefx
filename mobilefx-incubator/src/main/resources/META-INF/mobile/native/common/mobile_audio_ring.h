// The rings between the audio thread of the system and the readers: one for MobileAudio.read, and one for the thread of
// a recording. Shared by Android and iOS. The audio thread never blocks, allocates, or touches the image.
#ifndef MOBILE_AUDIO_RING_H
#define MOBILE_AUDIO_RING_H

#include <stddef.h>
#include <stdint.h>

// Samples of each ring, a power of two: 1.4 s of 48 kHz mono
#define MOBILE_AUDIO_RING_SAMPLES 65536

// Empties both rings and sets the rate and the number of interleaved channels, 1 or 2. Only while no stream runs
void mobile_audio_ring_reset(int channels, int sample_rate);

// The audio thread, wait-free: appends what fits and counts the rest as dropped. While recording, this also writes to
// the file ring. first_nanos is the capture time of the first frame on MobilePlatform.clockNanos()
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
int mobile_audio_is_interrupted(void);

// Called with the lock of MobileAudio: empties the file ring and lets the writer fill it
void mobile_audio_record_begin(void);

// The writer stops filling the file ring. The frames stay for mobile_audio_record_read until the next reset
void mobile_audio_record_end(void);

// Copies up to max_frames out of the file ring and returns their number
int mobile_audio_record_read(int16_t *dst, int max_frames);

// Called by the reader. Discards the frames in the file ring and returns how many there were
long long mobile_audio_record_discard(void);

// The frames the file ring had no room for since mobile_audio_record_begin, across resets
long long mobile_audio_record_dropped(void);

#endif
