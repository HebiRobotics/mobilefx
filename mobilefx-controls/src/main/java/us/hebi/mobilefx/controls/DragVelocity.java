package us.hebi.mobilefx.controls;

import javafx.geometry.Orientation;

/**
 * The speed of a finger when it lifts. Where the app passes the system's own samples of the finger
 * ({@link SystemServices#setSystemTouchSamples}), it computes what the platform computes from them. On Android that is
 * VelocityTracker with its default strategy (LSQ2, AOSP's VelocityTracker.cpp). On iOS it is the least-squares line
 * through the last 40 ms, the speed UIPickerView was measured to coast with.
 * <p>
 * Without the samples it is the slope of the least-squares line through the drags of the last tenth of a second.
 * JavaFX's events carry no time, so the times are the handler's. These come in bunches whenever the FX thread is
 * busy, logged on the phones as two drags a millisecond apart every 30 ms while a wheel turned. So a sample lasts a
 * few milliseconds and keeps the newest position handled in it. A gap between two drags is not a stop. The line runs
 * through the whole window instead of its end. On iOS it uses the last 40 ms once they hold enough samples. The
 * parabola of Android's VelocityTracker (LSQ2) needs the touches' own times, since its slope at the end follows the
 * bunching.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class DragVelocity {

    /**
     * @param axis that the positions run along, the x or the y of the system's samples
     */
    DragVelocity(Orientation axis) {
        this.axis = axis;
    }

    /**
     * @param nanos    when the press was handled, System.nanoTime
     * @param position [px] of the finger along the axis
     * @param byTouch  whether a touch made it (MouseEvent.isSynthesized). The system's samples report a touch's lift.
     *                 Otherwise, such as from the device console, a release would get the last real finger's speed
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
     * @param nanos when the release was handled. It is not a sample, as it repeats the last position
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
     * @return [scene px/s] of a finger that lifted, from the system's samples of it, 0 when it rested before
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
        // UIKit repeats the finger's last place in a sample at the lift, logged on the iPhone, which is not a move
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
        // none for samples of a single time, such as two that whole milliseconds rounded to one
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
        // the source's Sxx, Sxy, Sxx2, Sx2y and Sx2x2
        double xx = sxx - sx * sx / n;
        double xy = sxy - sx * sy / n;
        double xx2 = sx3 - sx * sxx / n;
        double x2y = sx2y - sxx * sy / n;
        double x2x2 = sx4 - sxx * sxx / n;
        double denominator = xx * x2x2 - xx2 * xx2;
        return denominator == 0 ? 0 : (xy * x2x2 - x2y * xx2) / denominator;
    }

    // drags of the window before the newest one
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

    // VelocityTracker's HORIZON. Also how long a finger may rest before its lift counts as one from rest, since
    // handler times cannot tell the 40 ms of VelocityTracker's ASSUME_POINTER_STOPPED_TIME from a busy frame
    private static final long WINDOW_NANOS = 100_000_000;
    // The system's times can: ASSUME_POINTER_STOPPED_TIME and HISTORY_SIZE. On iOS the pause is assumed to be the
    // window of the line, as a finger at rest was not measured there
    private static final long PAUSE_NANOS = 40_000_000;
    private static final int HISTORY = 20;
    // UIPickerView's coast speed equals the finger's mean speed over about its last 40 ms, measured. Four samples
    // are enough once the drags arrive at the screen's rate.
    private static final long IOS_WINDOW_NANOS = 40_000_000;
    private static final int IOS_SAMPLES = 4;
    // the repeated sample came 0 to 0.12 ms before the lift, a move 8.33 ms
    private static final long LIFT_SAMPLE_NANOS = 1_000_000;
    // half a frame at 120 Hz, a touch screen reports every 4 to 8 ms
    private static final long SAMPLE_NANOS = 4_000_000;
    // a window of samples
    private static final int SAMPLES = 32;

}
