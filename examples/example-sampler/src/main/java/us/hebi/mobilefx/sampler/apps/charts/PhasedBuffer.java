package us.hebi.mobilefx.sampler.apps.charts;

import org.HdrHistogram.WriterReaderPhaser;

import java.util.function.Supplier;

/**
 * Reusable front/back double buffer backed by {@link WriterReaderPhaser}.
 * <p>
 * Producers mutate {@link #getActive()} inside {@link #enter()} / {@link #exit(long)} without blocking or acquiring any
 * monitor (wait-free). The consumer calls {@link #swap()} once per frame to flip front/back buffers and gain exclusive
 * ownership of the previous front buffer once all in-flight writers have exited.
 */
final class PhasedBuffer<T> {

    PhasedBuffer(Supplier<T> factory) {
        this.active = factory.get();
        this.inactive = factory.get();
    }

    /** Enters a wait-free writer critical section. Must be paired with {@link #exit(long)} in a {@code finally} block. */
    long enter() {
        return phaser.writerCriticalSectionEnter();
    }

    /** Returns the current front buffer for mutation inside {@link #enter()} / {@link #exit(long)}. */
    T getActive() {
        return active;
    }

    /** Exits the wait-free writer critical section. */
    void exit(long criticalValue) {
        phaser.writerCriticalSectionExit(criticalValue);
    }

    /**
     * Flips front and back buffers on the consumer thread and waits for any in-flight writers on the old front buffer
     * to finish. The returned buffer is exclusively owned by the consumer until the next {@link #swap()} call.
     */
    T swap() {
        phaser.readerLock();
        try {
            T ready = active;
            active = inactive;
            inactive = ready;
            phaser.flipPhase();
            return ready;
        } finally {
            phaser.readerUnlock();
        }
    }

    private final WriterReaderPhaser phaser = new WriterReaderPhaser();
    private volatile T active;
    private T inactive;

}
