#include "mobile_audio_ring.h"

#include <stdatomic.h>
#include <string.h>

// One writer and one reader. The writer owns head, and the reader owns tail. Both count samples and may overflow, since
// only the unsigned difference is used
typedef struct {
    int16_t samples[MOBILE_AUDIO_RING_SAMPLES];
    _Atomic uint32_t head;
    _Atomic uint32_t tail;
    _Atomic long long dropped;
} audio_ring;

// The ring of MobileAudio.read, and the ring of a recording, which the writer fills only while recording is set
static audio_ring stream_ring;
static audio_ring file_ring;
static _Atomic int recording = 0;

static int ring_channels = 1;
static int ring_rate = 48000;
static _Atomic int interrupted = 0;

// The sample index and the capture time of the first frame of the last write to the stream ring. The sequence count is
// odd while the writer changes them
static _Atomic uint32_t stamp_sequence = 0;
static _Atomic uint32_t stamp_index = 0;
static _Atomic long long stamp_nanos = 0;

// Only used by the reader
static long long read_nanos = 0;

void mobile_audio_ring_reset(int channels, int sample_rate) {
    ring_channels = channels == 2 ? 2 : 1;
    ring_rate = sample_rate > 0 ? sample_rate : 48000;
    read_nanos = 0;
    atomic_store_explicit(&stream_ring.head, 0, memory_order_relaxed);
    atomic_store_explicit(&stream_ring.tail, 0, memory_order_relaxed);
    atomic_store_explicit(&stream_ring.dropped, 0, memory_order_relaxed);
    // the dropped frames of the file ring count for the whole recording, which continues after a restart
    atomic_store_explicit(&file_ring.head, 0, memory_order_relaxed);
    atomic_store_explicit(&file_ring.tail, 0, memory_order_relaxed);
    atomic_store_explicit(&stamp_index, 0, memory_order_relaxed);
    atomic_store_explicit(&stamp_nanos, 0, memory_order_relaxed);
    atomic_store_explicit(&interrupted, 0, memory_order_release);
}

// Appends what fits and counts the rest as dropped
static void ring_write(audio_ring *ring, const int16_t *samples, size_t frames) {
    uint32_t h = atomic_load_explicit(&ring->head, memory_order_relaxed);
    uint32_t t = atomic_load_explicit(&ring->tail, memory_order_acquire);
    size_t room = (MOBILE_AUDIO_RING_SAMPLES - (h - t)) / (size_t) ring_channels;
    size_t fit = frames < room ? frames : room;
    size_t count = fit * (size_t) ring_channels;
    size_t start = h & (MOBILE_AUDIO_RING_SAMPLES - 1);
    size_t first = count < MOBILE_AUDIO_RING_SAMPLES - start ? count : MOBILE_AUDIO_RING_SAMPLES - start;
    memcpy(&ring->samples[start], samples, first * sizeof(int16_t));
    memcpy(ring->samples, samples + first, (count - first) * sizeof(int16_t));
    atomic_store_explicit(&ring->head, h + (uint32_t) count, memory_order_release);
    if (fit < frames) {
        atomic_fetch_add_explicit(&ring->dropped, (long long) (frames - fit), memory_order_relaxed);
    }
}

void mobile_audio_ring_write(const int16_t *samples, size_t frames, long long first_nanos) {
    if (samples == NULL || frames == 0) {
        return;
    }
    uint32_t h = atomic_load_explicit(&stream_ring.head, memory_order_relaxed);
    uint32_t sequence = atomic_load_explicit(&stamp_sequence, memory_order_relaxed);
    atomic_store_explicit(&stamp_sequence, sequence + 1, memory_order_relaxed);
    atomic_thread_fence(memory_order_release);
    atomic_store_explicit(&stamp_index, h, memory_order_relaxed);
    atomic_store_explicit(&stamp_nanos, first_nanos, memory_order_relaxed);
    atomic_store_explicit(&stamp_sequence, sequence + 2, memory_order_release);

    ring_write(&stream_ring, samples, frames);
    if (atomic_load_explicit(&recording, memory_order_acquire)) {
        ring_write(&file_ring, samples, frames);
    }
}

void mobile_audio_ring_interrupt(void) {
    atomic_store_explicit(&interrupted, 1, memory_order_release);
}

// The time of the frame at sample index t, based on the stamp of the last write. Exact while no frames were dropped
static long long nanos_at(uint32_t t) {
    uint32_t before;
    uint32_t index;
    long long nanos;
    do {
        before = atomic_load_explicit(&stamp_sequence, memory_order_acquire);
        index = atomic_load_explicit(&stamp_index, memory_order_relaxed);
        nanos = atomic_load_explicit(&stamp_nanos, memory_order_relaxed);
        atomic_thread_fence(memory_order_acquire);
    } while ((before & 1) != 0 || before != atomic_load_explicit(&stamp_sequence, memory_order_relaxed));
    long long frames = (long long) (int32_t) (t - index) / ring_channels;
    return nanos + frames * 1000000000LL / ring_rate;
}

// Copies up to max_frames and returns their number. first_index gets the sample index of the first frame
static int ring_read(audio_ring *ring, int16_t *dst, int max_frames, uint32_t *first_index) {
    if (dst == NULL || max_frames <= 0) {
        return 0;
    }
    uint32_t t = atomic_load_explicit(&ring->tail, memory_order_relaxed);
    uint32_t h = atomic_load_explicit(&ring->head, memory_order_acquire);
    size_t frames = (h - t) / (size_t) ring_channels;
    if (frames > (size_t) max_frames) {
        frames = (size_t) max_frames;
    }
    if (frames == 0) {
        return 0;
    }
    *first_index = t;
    size_t count = frames * (size_t) ring_channels;
    size_t start = t & (MOBILE_AUDIO_RING_SAMPLES - 1);
    size_t first = count < MOBILE_AUDIO_RING_SAMPLES - start ? count : MOBILE_AUDIO_RING_SAMPLES - start;
    memcpy(dst, &ring->samples[start], first * sizeof(int16_t));
    memcpy(dst + first, ring->samples, (count - first) * sizeof(int16_t));
    atomic_store_explicit(&ring->tail, t + (uint32_t) count, memory_order_release);
    return (int) frames;
}

int mobile_audio_read(int16_t *dst, int max_frames) {
    uint32_t t = 0;
    int frames = ring_read(&stream_ring, dst, max_frames, &t);
    if (frames > 0) {
        read_nanos = nanos_at(t);
    }
    return frames;
}

long long mobile_audio_read_nanos(void) {
    return read_nanos;
}

long long mobile_audio_dropped_frames(void) {
    return atomic_load_explicit(&stream_ring.dropped, memory_order_relaxed);
}

int mobile_audio_is_interrupted(void) {
    return atomic_load_explicit(&interrupted, memory_order_acquire);
}

void mobile_audio_record_begin(void) {
    // the writer does not touch the file ring while recording is 0, so the reader may change both ends
    uint32_t h = atomic_load_explicit(&file_ring.head, memory_order_acquire);
    atomic_store_explicit(&file_ring.tail, h, memory_order_relaxed);
    atomic_store_explicit(&file_ring.dropped, 0, memory_order_relaxed);
    atomic_store_explicit(&recording, 1, memory_order_release);
}

void mobile_audio_record_end(void) {
    atomic_store_explicit(&recording, 0, memory_order_release);
}

int mobile_audio_record_read(int16_t *dst, int max_frames) {
    uint32_t t = 0;
    return ring_read(&file_ring, dst, max_frames, &t);
}

long long mobile_audio_record_discard(void) {
    uint32_t t = atomic_load_explicit(&file_ring.tail, memory_order_relaxed);
    uint32_t h = atomic_load_explicit(&file_ring.head, memory_order_acquire);
    atomic_store_explicit(&file_ring.tail, h, memory_order_release);
    return (long long) ((h - t) / (uint32_t) ring_channels);
}

long long mobile_audio_record_dropped(void) {
    return atomic_load_explicit(&file_ring.dropped, memory_order_relaxed);
}
