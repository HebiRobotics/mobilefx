package us.hebi.mobilefx.controls;

import javafx.geometry.Orientation;

/**
 * The speed of a finger when it lifts. If the app passes the touch samples of the system
 * ({@link SystemServices#setSystemTouchSamples}), the speed is computed from them in the same way as on the platform:
 * <ul>
 * <li>Android: like VelocityTracker with the default strategy (LSQ2, VelocityTracker.cpp in AOSP)</li>
 * <li>iOS: the slope of the least-squares line through the last 40 ms, which is the measured speed that UIPickerView
 * coasts with</li>
 * </ul>
 * Without the samples, the speed is the slope of the least-squares line through the drags of the last tenth of a
 * second. On iOS it uses the last 40 ms if they contain enough samples.
 * <p>
 * JavaFX events have no timestamps, so the times of the drags are the times of the handlers. The handlers run in
 * bunches whenever the FX thread is busy. For example, the phones logged two drags a millisecond apart every 30 ms
 * while a wheel turned. This is handled as follows:
 * <ul>
 * <li>A sample lasts a few milliseconds and keeps the newest position handled in that time.</li>
 * <li>A gap between two drags does not count as a stop.</li>
 * <li>The line runs through the whole window instead of only the end.</li>
 * <li>The parabola of VelocityTracker (LSQ2) is only used with the samples of the system, because the slope at the end
 * would follow the bunching.</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class DragVelocity {

    /**
     * @param axis that the positions run along, the x or the y of the system samples
     */
    DragVelocity(Orientation axis) {
        this.axis = axis;
    }

    /**
     * @param nanos    when the press was handled, System.nanoTime
     * @param position [px] of the finger along the axis
     * @param byTouch  whether the press came from a touch (MouseEvent.isSynthesized). The system samples describe the
     *                 last real finger, so they are not used for other presses, such as from the device console.
     */
    void press(long nanos, double position, boolean byTouch) {
        this.byTouch = byTouch;
        count = 0;
        pressNanos = lastNanos = nanos;
        pressPosition = position;
    }

    void addSample(long nanos, double position) {
        lastNanos = nanos;
        int newest = (start + count - 1) % SAMPLES;
        if (count > 0 && nanos - times[newest] < SAMPLE_NANOS) {
            positions[newest] = position;
            return;
        }
        // a ring, so the oldest is overwritten when full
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
     * @param nanos when the release was handled. The release is not a sample, because it repeats the last position.
     * @return [px/s] of the finger, 0 when it rested before it lifted
     */
    double getReleaseVelocity(long nanos, Motion.Style style) {
        TouchSamples touch = byTouch ? MobileTheme.getSystemTouchSamples() : null;
        // a finger that is still down is not the finger of this release
        if (touch != null && touch.liftNanos != 0) {
            return getReleaseVelocity(touch, axis, style);
        }
        if (count == 0 || nanos - lastNanos > WINDOW_NANOS) {
            return 0;
        }
        if (style.isIos() && countSamples(IOS_WINDOW_NANOS) >= IOS_SAMPLES) {
            return computeLineVelocity(IOS_WINDOW_NANOS);
        }
        return computeLineVelocity(WINDOW_NANOS);
    }

    /**
     * @return [scene px/s] of a finger that lifted, from the system samples of it, 0 when it rested before
     */
    static double getReleaseVelocity(TouchSamples touch, Orientation axis, Motion.Style style) {
        long[] nanos = touch.nanos;
        double[] positions = axis == Orientation.HORIZONTAL ? touch.x : touch.y;
        int newest = nanos.length - 1;
        if (newest < 0 || touch.liftNanos - nanos[newest] > PAUSE_NANOS) {
            return 0;
        }
        int n = 1;
        if (style.isAndroid()) {
            // what VelocityTracker keeps: no more than HISTORY_SIZE samples of its HORIZON since the last pause
            while (n <= newest && n < HISTORY && nanos[newest] - nanos[newest - n] <= WINDOW_NANOS
                    && nanos[newest - n + 1] - nanos[newest - n] <= PAUSE_NANOS) {
                n++;
            }
            // LeastSquaresVelocityTrackerStrategy::getVelocity lowers the degree for two samples and returns none for
            // one
            return n > 2 ? computeParabolaSlope(nanos, positions, n) : computeLineSlope(nanos, positions, newest, n);
        }
        // When the finger lifts, UIKit sends the last position again. This sample is not a move, so it is left out
        // (logged on the iPhone).
        if (newest > 0 && touch.liftNanos - nanos[newest] < LIFT_SAMPLE_NANOS
                && touch.x[newest] == touch.x[newest - 1] && touch.y[newest] == touch.y[newest - 1]) {
            newest--;
        }
        while (n <= newest && nanos[newest] - nanos[newest - n] <= IOS_WINDOW_NANOS) {
            n++;
        }
        return computeLineSlope(nanos, positions, newest, n);
    }

    // [px/s] the slope of the least-squares line through the newest n samples
    private static double computeLineSlope(long[] nanos, double[] positions, int newest, int n) {
        if (n < 2) {
            return 0;
        }
        double sx = 0, sy = 0, sxx = 0, sxy = 0;
        for (int i = newest - n + 1; i <= newest; i++) {
            double x = -(nanos[newest] - nanos[i]) * 1E-9;
            double y = positions[i];
            sx += x;
            sy += y;
            sxx += x * x;
            sxy += x * y;
        }
        // 0 if all samples have the same time, such as two that were rounded to the same millisecond
        double denominator = sxx - sx * sx / n;
        return denominator == 0 ? 0 : (sxy - sx * sy / n) / denominator;
    }

    // solveUnweightedLeastSquaresDeg2: at the newest sample, of the least-squares parabola through the newest n
    private static double computeParabolaSlope(long[] nanos, double[] positions, int n) {
        int newest = nanos.length - 1;
        double sx = 0, sy = 0, sxx = 0, sxy = 0, sx3 = 0, sx4 = 0, sx2y = 0;
        for (int i = newest - n + 1; i <= newest; i++) {
            double x = -(nanos[newest] - nanos[i]) * 1E-9;
            double y = positions[i];
            sx += x;
            sy += y;
            sxx += x * x;
            sxy += x * y;
            sx3 += x * x * x;
            sx4 += x * x * x * x;
            sx2y += x * x * y;
        }
        // Sxx, Sxy, Sxx2, Sx2y, and Sx2x2 in the source
        double xx = sxx - sx * sx / n;
        double xy = sxy - sx * sy / n;
        double xx2 = sx3 - sx * sxx / n;
        double x2y = sx2y - sxx * sy / n;
        double x2x2 = sx4 - sxx * sxx / n;
        double denominator = xx * x2x2 - xx2 * xx2;
        return denominator == 0 ? 0 : (xy * x2x2 - x2y * xx2) / denominator;
    }

    // the number of drags in the window that ends at the newest one
    private int countSamples(long windowNanos) {
        int newest = (start + count - 1) % SAMPLES;
        int n = 0;
        while (n < count && times[newest] - times[(start + count - 1 - n) % SAMPLES] <= windowNanos) {
            n++;
        }
        return n;
    }

    private double computeLineVelocity(long windowNanos) {
        int newest = (start + count - 1) % SAMPLES;
        int n = countSamples(windowNanos);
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

    private final Orientation axis;
    private final long[] times = new long[SAMPLES];
    private final double[] positions = new double[SAMPLES];
    private int start;
    private int count;
    private long pressNanos;
    private double pressPosition;
    private boolean byTouch;
    // of the last drag, also one that only moved the newest sample
    private long lastNanos;

    // HORIZON of VelocityTracker. A lift after a longer rest counts as a lift without speed. The 40 ms of
    // ASSUME_POINTER_STOPPED_TIME in VelocityTracker don't work here, because handler times cannot tell them from a
    // busy frame.
    private static final long WINDOW_NANOS = 100_000_000;
    // The times of the system can tell a rest: ASSUME_POINTER_STOPPED_TIME and HISTORY_SIZE. On iOS the pause is
    // assumed to be the window of the line, because a finger at rest was not measured there.
    private static final long PAUSE_NANOS = 40_000_000;
    private static final int HISTORY = 20;
    // Measured: the speed that UIPickerView coasts with equals the mean speed of the finger over about the last 40 ms.
    // Four samples are enough once the drags arrive at the rate of the screen.
    private static final long IOS_WINDOW_NANOS = 40_000_000;
    private static final int IOS_SAMPLES = 4;
    // the repeated sample came 0 to 0.12 ms before the lift, a move 8.33 ms
    private static final long LIFT_SAMPLE_NANOS = 1_000_000;
    // half a frame at 120 Hz, a touch screen reports every 4 to 8 ms
    private static final long SAMPLE_NANOS = 4_000_000;
    // a window of samples
    private static final int SAMPLES = 32;

}
