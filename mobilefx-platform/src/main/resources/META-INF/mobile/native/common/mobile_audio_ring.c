#include "mobile_audio_ring.h"

#include <stdatomic.h>
#include <string.h>

// One writer and one reader: the writer owns head, the reader tail, both counting samples and wrapping
// with the unsigned difference
static int16_t ring[MOBILE_AUDIO_RING_SAMPLES];
static int ring_channels = 1;
static int ring_rate = 48000;
static _Atomic uint32_t head = 0;
static _Atomic uint32_t tail = 0;
static _Atomic long long dropped = 0;
static _Atomic int interrupted = 0;

// The sample index and capture time of the last write's first frame, under a sequence count that is odd while
// the writer changes them
static _Atomic uint32_t stamp_sequence = 0;
static _Atomic uint32_t stamp_index = 0;
static _Atomic long long stamp_nanos = 0;

// The reader's
static long long read_nanos = 0;

void mobile_audio_ring_reset(int channels, int sample_rate) {
    ring_channels = channels == 2 ? 2 : 1;
    ring_rate = sample_rate > 0 ? sample_rate : 48000;
    read_nanos = 0;
    atomic_store_explicit(&head, 0, memory_order_relaxed);
    atomic_store_explicit(&tail, 0, memory_order_relaxed);
    atomic_store_explicit(&stamp_index, 0, memory_order_relaxed);
    atomic_store_explicit(&stamp_nanos, 0, memory_order_relaxed);
    atomic_store_explicit(&dropped, 0, memory_order_relaxed);
    atomic_store_explicit(&interrupted, 0, memory_order_release);
}

void mobile_audio_ring_write(const int16_t *samples, size_t frames, long long first_nanos) {
    if (samples == NULL || frames == 0) {
        return;
    }
    uint32_t h = atomic_load_explicit(&head, memory_order_relaxed);
    uint32_t t = atomic_load_explicit(&tail, memory_order_acquire);

    uint32_t sequence = atomic_load_explicit(&stamp_sequence, memory_order_relaxed);
    atomic_store_explicit(&stamp_sequence, sequence + 1, memory_order_relaxed);
    atomic_thread_fence(memory_order_release);
    atomic_store_explicit(&stamp_index, h, memory_order_relaxed);
    atomic_store_explicit(&stamp_nanos, first_nanos, memory_order_relaxed);
    atomic_store_explicit(&stamp_sequence, sequence + 2, memory_order_release);

    size_t room = (MOBILE_AUDIO_RING_SAMPLES - (h - t)) / (size_t) ring_channels;
    size_t fit = frames < room ? frames : room;
    size_t count = fit * (size_t) ring_channels;
    size_t start = h & (MOBILE_AUDIO_RING_SAMPLES - 1);
    size_t first = count < MOBILE_AUDIO_RING_SAMPLES - start ? count : MOBILE_AUDIO_RING_SAMPLES - start;
    memcpy(&ring[start], samples, first * sizeof(int16_t));
    memcpy(ring, samples + first, (count - first) * sizeof(int16_t));
    atomic_store_explicit(&head, h + (uint32_t) count, memory_order_release);
    if (fit < frames) {
        atomic_fetch_add_explicit(&dropped, (long long) (frames - fit), memory_order_relaxed);
    }
}

void mobile_audio_ring_interrupt(void) {
    atomic_store_explicit(&interrupted, 1, memory_order_release);
}

// The time of the frame at sample index t from the last write's stamp, exact while no frames were dropped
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

int mobile_audio_read(int16_t *dst, int max_frames) {
    if (dst == NULL || max_frames <= 0) {
        return 0;
    }
    uint32_t t = atomic_load_explicit(&tail, memory_order_relaxed);
    uint32_t h = atomic_load_explicit(&head, memory_order_acquire);
    size_t frames = (h - t) / (size_t) ring_channels;
    if (frames > (size_t) max_frames) {
        frames = (size_t) max_frames;
    }
    if (frames == 0) {
        return 0;
    }
    read_nanos = nanos_at(t);
    size_t count = frames * (size_t) ring_channels;
    size_t start = t & (MOBILE_AUDIO_RING_SAMPLES - 1);
    size_t first = count < MOBILE_AUDIO_RING_SAMPLES - start ? count : MOBILE_AUDIO_RING_SAMPLES - start;
    memcpy(dst, &ring[start], first * sizeof(int16_t));
    memcpy(dst + first, ring, (count - first) * sizeof(int16_t));
    atomic_store_explicit(&tail, t + (uint32_t) count, memory_order_release);
    return (int) frames;
}

long long mobile_audio_read_nanos(void) {
    return read_nanos;
}

long long mobile_audio_dropped_frames(void) {
    return atomic_load_explicit(&dropped, memory_order_relaxed);
}

int mobile_audio_interrupted(void) {
    return atomic_load_explicit(&interrupted, memory_order_acquire);
}
