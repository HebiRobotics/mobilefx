package us.hebi.graalvm.mobile.controls;

/**
 * The speed of a finger when it lifts: the slope of the least-squares line through the drags of
 * its last tenth of a second. JavaFX's events carry no time, so the times are the handler's, which
 * come in bunches whenever the FX thread is busy: logged on the phones as two drags a millisecond
 * apart every 30 ms while a wheel turned. Hence a sample lasts a few milliseconds and keeps the
 * newest position handled in them, a hole between two drags is no stop, and the line runs through
 * the whole window instead of its end. On iOS it takes the last 40 ms once they hold enough samples,
 * which is the speed UIPickerView was measured to coast with. The parabola of Android's
 * VelocityTracker (LSQ2) needs the touches' own times: its slope at the end follows the bunching.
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
        pressNanos = lastNanos = nanos;
        pressPosition = position;
    }

    void add(long nanos, double position) {
        lastNanos = nanos;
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
     * @param nanos when the release was handled, which is no sample as it repeats the last position
     * @return [px/s] of the finger, 0 when it rested before it lifted
     */
    double lift(long nanos, Motion.Style style) {
        if (count == 0 || nanos - lastNanos > WINDOW_NANOS) {
            return 0;
        }
        if (style == Motion.Style.IOS && samples(IOS_WINDOW_NANOS) >= IOS_SAMPLES) {
            return line(IOS_WINDOW_NANOS);
        }
        return line(WINDOW_NANOS);
    }

    // drags of the window before the newest one
    private int samples(long windowNanos) {
        int newest = (start + count - 1) % SAMPLES;
        int n = 0;
        while (n < count && times[newest] - times[(start + count - 1 - n) % SAMPLES] <= windowNanos) {
            n++;
        }
        return n;
    }

    private double line(long windowNanos) {
        int newest = (start + count - 1) % SAMPLES;
        int n = samples(windowNanos);
        if (n < 2) {
            // The press is where the finger was before it moved, maybe for a while, so it counts only for a
            // flick of a single drag
            long sincePress = times[newest] - pressNanos;
            return sincePress <= 0 || sincePress > windowNanos ? 0 : (positions[newest] - pressPosition) / (sincePress * 1E-9);
        }
        double sx = 0, sy = 0, sxx = 0, sxy = 0;
        for (int i = count - n; i < count; i++) {
            int index = (start + i) % SAMPLES;
            double x = -(times[newest] - times[index]) * 1E-9;
            double y = positions[index];
            sx += x;
            sy += y;
            sxx += x * x;
            sxy += x * y;
        }
        return (sxy - sx * sy / n) / (sxx - sx * sx / n);
    }

    private final long[] times = new long[SAMPLES];
    private final double[] positions = new double[SAMPLES];
    private int start;
    private int count;
    private long pressNanos;
    private double pressPosition;
    // of the last drag, also one that only moved the newest sample
    private long lastNanos;

    // Also how long a finger may rest before its lift is one from rest: handler times cannot tell the 40 ms of
    // VelocityTracker's ASSUME_POINTER_STOPPED_TIME from a busy frame
    private static final long WINDOW_NANOS = 100_000_000;
    // UIPickerView's coast speed equals the finger's mean speed over about its last 40 ms, measured. Four samples
    // are there once the drags arrive at the screen's rate.
    private static final long IOS_WINDOW_NANOS = 40_000_000;
    private static final int IOS_SAMPLES = 4;
    // half a frame at 120 Hz, a touch screen reports every 4 to 8 ms
    private static final long SAMPLE_NANOS = 4_000_000;
    // a window of samples
    private static final int SAMPLES = 32;

}
