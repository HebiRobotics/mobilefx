#include "sampler_audio_buffer.h"

#include <stdatomic.h>
#include <stdint.h>
#include <string.h>

#if defined(__aarch64__) || defined(__arm__)
#define CPU_PAUSE() __asm__ __volatile__("yield")
#elif defined(__x86_64__) || defined(__i386__)
#define CPU_PAUSE() __asm__ __volatile__("pause")
#else
#define CPU_PAUSE() ((void) 0)
#endif

// C11 WriterReaderPhaser-style front/back double buffer:
// - start_epoch bit 63 selects the current phase parity (0 = even, 1 = odd).
// - Writers increment start_epoch (acq_rel), read active_idx (acquire), copy into buffers[idx],
//   and increment the matching parity end_epoch (release). Strictly wait-free.
// - The FXAT flips active_idx (release), toggles start_epoch bit 63 (acq_rel), and spins briefly
//   only if a real-time callback is currently mid-memcpy (~1 us) before reading the old buffer.

static float buffers[2][SAMPLER_AUDIO_BUFFER_CAPACITY];
static size_t counts[2];

static _Atomic uint32_t active_idx = 0;
static _Atomic uint64_t start_epoch = 0;
static _Atomic uint64_t even_end_epoch = 0;
static _Atomic uint64_t odd_end_epoch = 0;

static const uint64_t PHASE_BIT = UINT64_C(1) << 63;

void sampler_audio_buffer_reset(void) {
    counts[0] = 0;
    counts[1] = 0;
    atomic_store_explicit(&active_idx, 0, memory_order_release);
}

void sampler_audio_buffer_write(const float *samples, size_t count) {
    if (samples == NULL || count == 0) {
        return;
    }
    uint64_t crit = atomic_fetch_add_explicit(&start_epoch, 1, memory_order_acq_rel);
    uint32_t idx = atomic_load_explicit(&active_idx, memory_order_acquire);

    size_t cur = counts[idx];
    size_t room = SAMPLER_AUDIO_BUFFER_CAPACITY - cur;
    size_t to_copy = count < room ? count : room;
    if (to_copy > 0) {
        memcpy(&buffers[idx][cur], samples, to_copy * sizeof(float));
        counts[idx] = cur + to_copy;
    }

    if ((crit & PHASE_BIT) == 0) {
        atomic_fetch_add_explicit(&even_end_epoch, 1, memory_order_release);
    } else {
        atomic_fetch_add_explicit(&odd_end_epoch, 1, memory_order_release);
    }
}

int sampler_audio_buffer_swap_copy(float *dst, int max_samples) {
    if (dst == NULL || max_samples <= 0) {
        return 0;
    }
    // 1. Publish the other buffer as active (release pairs with writer's acquire load).
    uint32_t ready = atomic_load_explicit(&active_idx, memory_order_relaxed);
    atomic_store_explicit(&active_idx, 1u - ready, memory_order_release);

    // 2. Flip phase parity and wait for any in-flight writer that entered before the flip.
    //    Each phase counts from zero, as the end epochs do (only this thread flips, so the phase read is stable).
    int was_even = (atomic_load_explicit(&start_epoch, memory_order_relaxed) & PHASE_BIT) == 0;
    atomic_store_explicit(was_even ? &odd_end_epoch : &even_end_epoch, 0, memory_order_release);
    uint64_t before = atomic_exchange_explicit(&start_epoch, was_even ? PHASE_BIT : 0, memory_order_acq_rel);
    uint64_t expected = before & ~PHASE_BIT;
    _Atomic uint64_t *end_epoch = was_even ? &even_end_epoch : &odd_end_epoch;
    while (atomic_load_explicit(end_epoch, memory_order_acquire) != expected) {
        CPU_PAUSE();
    }

    // 3. Exclusive ownership of buffers[ready]: copy out and reset for the next swap.
    size_t n = counts[ready];
    if (n > (size_t) max_samples) {
        // Keep the newest samples if the caller's destination is smaller.
        size_t skip = n - (size_t) max_samples;
        memcpy(dst, &buffers[ready][skip], (size_t) max_samples * sizeof(float));
        n = (size_t) max_samples;
    } else if (n > 0) {
        memcpy(dst, buffers[ready], n * sizeof(float));
    }
    counts[ready] = 0;
    return (int) n;
}
