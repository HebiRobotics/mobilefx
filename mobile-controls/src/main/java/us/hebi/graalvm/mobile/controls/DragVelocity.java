package us.hebi.graalvm.mobile.controls;

/**
 * The speed of a finger when it lifts: its way over the drag events of the last tenth of a second,
 * as {@link Scrolling} and the window of Android's VelocityTracker take it. JavaFX's events carry
 * no time, so the times are the handler's, and drags that queued up behind a busy FX thread are
 * handled microseconds apart. Hence a sample lasts a few milliseconds and keeps the newest position
 * handled in them. A finger that rests before it lifts has no way left in the window.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class DragVelocity {

    /**
     * @param nanos    when the press was handled, System.nanoTime
     * @param position [px] of the finger along the axis
     */
    void press(long nanos, double position) {
        count = 0;
        add(nanos, position);
    }

    /**
     * A drag, and the release, which is what tells a rest from a flick
     */
    void add(long nanos, double position) {
        int newest = (start + count - 1) % SAMPLES;
        if (count > 0 && nanos - times[newest] < SAMPLE_NANOS) {
            positions[newest] = position;
            return;
        }
        // a ring, the oldest is overwritten when full
        newest = (start + count) % SAMPLES;
        times[newest] = nanos;
        positions[newest] = position;
        if (count < SAMPLES) {
            count++;
        } else {
            start = (start + 1) % SAMPLES;
        }
        while (nanos - times[start] > WINDOW_NANOS) {
            start = (start + 1) % SAMPLES;
            count--;
        }
    }

    /**
     * @return [px/s] of the finger as of the last event, 0 once it rested for the window
     */
    double get() {
        if (count < 2) {
            return 0;
        }
        int newest = (start + count - 1) % SAMPLES;
        return (positions[newest] - positions[start]) / ((times[newest] - times[start]) * 1E-9);
    }

    private final long[] times = new long[SAMPLES];
    private final double[] positions = new double[SAMPLES];
    private int start;
    private int count;

    // Scrolling's, and VelocityTracker's horizon
    private static final long WINDOW_NANOS = 100_000_000;
    // half a frame at 120 Hz, a touch screen reports every 4 to 8 ms
    private static final long SAMPLE_NANOS = 4_000_000;
    // a window of samples
    private static final int SAMPLES = 32;

}
