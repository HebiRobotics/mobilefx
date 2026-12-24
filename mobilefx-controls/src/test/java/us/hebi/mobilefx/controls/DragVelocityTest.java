package us.hebi.mobilefx.controls;

import javafx.geometry.Orientation;
import us.hebi.mobilefx.testing.FxTest;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The speed of a finger when it lifts, estimated from the JavaFX drag events or from the touch samples of the system.
 * <p>
 * The tests with drag events cover a steady finger, one that speeds up after a rest, one that slows down, and drags
 * that arrive in bunches, as on the phones while a wheel turns. Swipes logged on the iPhone 14 Pro and the S20 are
 * compared to the reference speeds in wheel-drags.txt.
 * <p>
 * For the touch samples, Android uses the slope at the end of the parabola from VelocityTracker, and iOS uses the line
 * through the last 40 ms. The speed is 0 if the last move was more than 40 ms before the lift.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class DragVelocityTest {

    @FxTest
    public void steadyFinger() {
        for (Motion.Style style : Motion.Style.values()) {
            var finger = new DragVelocity(Orientation.VERTICAL);
            finger.press(0, 0, true);
            assertEquals(0, finger.getReleaseVelocity(0, style), 0, style + " without a drag");
            finger.addSample(millis(8), 8);
            assertEquals(1000, finger.getReleaseVelocity(millis(8), style), 1E-6, style + " after one drag, from the press");
            for (int i = 2; i <= 18; i++) {
                finger.addSample(millis(8 * i), 8 * i);
            }
            assertEquals(1000, finger.getReleaseVelocity(millis(144), style), 1E-6, style.name());
            assertEquals(1000, finger.getReleaseVelocity(millis(144 + 50), style), 1E-6, style + " lifted 50 ms after the last drag");
            assertEquals(0, finger.getReleaseVelocity(millis(144 + 150), style), 0, style + " rested before the lift");
        }
    }

    @FxTest
    public void swipeAfterARest() {
        // Pressed for 50 ms, then 100 px in 100 ms from a standstill. This is 2000 px/s at the lift, 1600 px/s over the
        // last 40 ms, and 1000 px/s over the whole move.
        var accelerating = new DragVelocity(Orientation.VERTICAL);
        accelerating.press(0, 0, true);
        for (double moved : new double[]{8, 16, 24, 32, 40, 48, 56, 64, 72, 80, 88, 96, 100}) {
            accelerating.addSample(millis(50 + moved), 100 * (moved / 100) * (moved / 100));
        }
        assertEquals(1647, accelerating.getReleaseVelocity(millis(150), Motion.Style.IOS), 1, "the line through the last 40 ms");
        assertEquals(1101, accelerating.getReleaseVelocity(millis(150), Motion.Style.ANDROID), 1, "the line through the move");

        // The same press, then 100 px in 32 ms. The press is inside the time window, but it does not count as a move.
        var fast = new DragVelocity(Orientation.VERTICAL);
        fast.press(0, 0, true);
        for (int i = 1; i <= 4; i++) {
            fast.addSample(millis(50 + 8 * i), 25 * i);
        }
        for (Motion.Style style : Motion.Style.values()) {
            assertEquals(3125, fast.getReleaseVelocity(millis(82), style), 1E-6, style.name());
        }
    }

    @FxTest
    public void slowingFinger() {
        // Slows down from 1120 px/s to 750 px/s over the last 40 ms, like the finger in the test drags on the iPhone.
        // UIPickerView started to coast at 903 to 940 pt/s there.
        var finger = new DragVelocity(Orientation.VERTICAL);
        finger.press(0, 0, true);
        for (int i = 1; i <= 15; i++) {
            double t = 8 * i, slowing = Math.max(0, t - 80);
            finger.addSample(millis(t), 1.12 * t - 0.5 * (0.37 / 40) * slowing * slowing);
        }
        double ios = finger.getReleaseVelocity(millis(120), Motion.Style.IOS);
        assertTrue(ios > 900 && ios < 940, "iOS " + ios);
        assertEquals(935, ios, 1E-6, "the mean of the last 40 ms");
        assertEquals(1063, finger.getReleaseVelocity(millis(120), Motion.Style.ANDROID), 1, "the line through the last 100 ms");
    }

    @FxTest
    public void bunchedDrags() {
        for (Motion.Style style : Motion.Style.values()) {
            // 600 px/s with the drags as they arrived on the phones while a wheel turned. Two drags come a millisecond
            // apart, and the next two start 31 ms after the first one, in one case 43.4 ms.
            var bunched = new DragVelocity(Orientation.VERTICAL);
            bunched.press(0, 0, true);
            double t = 60;
            for (int i = 0; i < 7; i++) {
                bunched.addSample(millis(t), 0.6 * t - 5);
                bunched.addSample(millis(t + 1), 0.6 * (t + 1));
                t += i == 4 ? 43.4 : 31;
            }
            assertEquals(600, bunched.getReleaseVelocity(millis(t - 30), style), 1E-6, style + " over a hole of 43.4 ms");

            // The last two samples are at the same place, but 25.8 ms are too short to count as a rest.
            var flat = new DragVelocity(Orientation.VERTICAL);
            flat.press(0, 0, true);
            flat.addSample(millis(30), 10);
            flat.addSample(millis(60), 30);
            flat.addSample(millis(90), 50);
            flat.addSample(millis(115.8), 50);
            assertEquals(493, flat.getReleaseVelocity(millis(117), style), 1, style + " with a flat pair at the end");

            // A finger at 1000 px/s with a sample every 4 ms. Three samples at a time are handled together, either at
            // the same time or 20 microseconds apart.
            for (long gap : new long[]{0, 20_000}) {
                var queued = new DragVelocity(Orientation.VERTICAL);
                queued.press(0, 0, true);
                for (int i = 1; i <= 36; i++) {
                    int last = (i + 2) / 3 * 3;
                    queued.addSample(millis(4 * last) - (last - i) * gap, 4 * i);
                }
                assertEquals(1000, queued.getReleaseVelocity(millis(144) + gap, style), 1E-6, style + ", " + gap + " ns apart");
            }

            // If the whole drag was queued up and handled at once, only the distance from the press is known, not the
            // speed.
            var stalled = new DragVelocity(Orientation.VERTICAL);
            stalled.press(0, 0, true);
            for (int i = 1; i <= 10; i++) {
                stalled.addSample(millis(150) + i * 20_000, 20 * i);
            }
            assertEquals(0, stalled.getReleaseVelocity(millis(151), style), 0, style + " with one sample long after the press");
        }
    }

    @FxTest
    public void swipesLoggedOnThePhones() throws Exception {
        int swipes = 0;
        try (var reader = new BufferedReader(new InputStreamReader(
                DragVelocityTest.class.getResourceAsStream("wheel-drags.txt"), StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] head = line.substring(0, line.indexOf('|')).trim().split(" ");
                String[] events = line.substring(line.indexOf('|') + 1).trim().split(" ");
                var style = head[0].equals("s20") ? Motion.Style.ANDROID : Motion.Style.IOS;
                String name = head[0] + " " + head[1];
                var finger = new DragVelocity(Orientation.VERTICAL);
                for (int i = 0; i < events.length; i++) {
                    String[] event = events[i].split(":");
                    long nanos = millis(Double.parseDouble(event[0]));
                    double y = Double.parseDouble(event[1]);
                    if (i == 0) {
                        finger.press(nanos, y, true);
                    } else {
                        finger.addSample(nanos, y);
                    }
                }
                double speed = Math.abs(finger.getReleaseVelocity(millis(Double.parseDouble(head[4])), style));
                if (head[2].equals("snap")) {
                    assertTrue(speed < Motion.WHEEL_MIN_FLING, name + " coasts at " + speed + " px/s where UIPickerView snapped");
                } else {
                    double reference = Double.parseDouble(head[2]);
                    assertEquals(reference, speed, reference * Double.parseDouble(head[3]) / 100, name);
                    if (style.isIos()) {
                        assertTrue(speed >= Motion.WHEEL_MIN_FLING, name + " snaps at " + speed + " px/s where UIPickerView coasted");
                    }
                }
                swipes++;
            }
        }
        assertEquals(15, swipes);
    }

    @FxTest
    public void systemSamplesOfASteadyFinger() {
        double[] track = new double[2 * 19];
        for (int i = 0; i <= 18; i++) {
            track[2 * i] = 8 * i;
            track[2 * i + 1] = 8 * i;
        }
        for (Motion.Style style : Motion.Style.values()) {
            assertEquals(0, computeReleaseVelocity(style, 0, 0, 0), 0, style + " without a move");
            assertEquals(1000, computeReleaseVelocity(style, 8, 0, 0, 8, 8), 1E-6, style + " after one move, from the press");
            assertEquals(1000, computeReleaseVelocity(style, 144, track), 1E-6, style.name());
            assertEquals(1000, computeReleaseVelocity(style, 144 + 30, track), 1E-6, style + " lifted 30 ms after the last move");
            assertEquals(0, computeReleaseVelocity(style, 144 + 50, track), 0, style + " rested for 50 ms before the lift");

            // the same finger also moves to the left at half the speed
            var touch = touch(144, track);
            for (int i = 0; i < touch.x.length; i++) {
                touch.x[i] = 200 - 4 * i;
            }
            assertEquals(-500, DragVelocity.getReleaseVelocity(touch, Orientation.HORIZONTAL, style), 1E-6, style + " along x");
            var none = new TouchSamples(UPTIME_NANOS, new long[0], new double[0], new double[0]);
            assertEquals(0, DragVelocity.getReleaseVelocity(none, Orientation.VERTICAL, style), 0, style + " without a sample");
        }
    }

    @FxTest
    public void systemSamplesOfASwipeAfterARest() {
        // Same finger as in swipeAfterARest, with 2000 px/s at the lift and 1600 px/s over the last 40 ms. The press is
        // 58 ms before the first move, so it does not count for either speed.
        double[] moved = {8, 16, 24, 32, 40, 48, 56, 64, 72, 80, 88, 96, 100};
        double[] accelerating = new double[2 + 2 * moved.length];
        for (int i = 0; i < moved.length; i++) {
            accelerating[2 + 2 * i] = 50 + moved[i];
            accelerating[3 + 2 * i] = 100 * (moved[i] / 100) * (moved[i] / 100);
        }
        assertEquals(2000, computeReleaseVelocity(Motion.Style.ANDROID, 150, accelerating), 1E-6, "the parabola's end");
        assertEquals(1647, computeReleaseVelocity(Motion.Style.IOS, 150, accelerating), 1, "the line through the last 40 ms");

        for (Motion.Style style : Motion.Style.values()) {
            assertEquals(3125, computeReleaseVelocity(style, 82, 0, 0, 58, 25, 66, 50, 74, 75, 82, 100), 1E-6, style + ", 100 px in 32 ms");
        }
    }

    @FxTest
    public void systemSamplesOfASlowingFinger() {
        // same finger as in slowingFinger, where UIPickerView started to coast at 903 to 940 pt/s
        double[] track = new double[2 * 16];
        for (int i = 1; i <= 15; i++) {
            double t = 8 * i, slowing = Math.max(0, t - 80);
            track[2 * i] = t;
            track[2 * i + 1] = 1.12 * t - 0.5 * (0.37 / 40) * slowing * slowing;
        }
        double ios = computeReleaseVelocity(Motion.Style.IOS, 120, track);
        assertTrue(ios > 900 && ios < 940, "iOS " + ios);
        assertEquals(935, ios, 1E-6, "the mean of the last 40 ms");
        // expected value from numpy.polyfit with degree 2 over the 13 samples of the last 100 ms
        assertEquals(904.73, computeReleaseVelocity(Motion.Style.ANDROID, 120, track), 0.01);
    }

    @FxTest
    public void systemSamplesWithTheLiftsRepeat() {
        // On the iPhone, the last sample has the time of the lift and repeats the position of the move 8 ms earlier.
        // If the repeat counted as a move, 1000 pt/s would be read as 650 and 3000 pt/s as 2400.
        assertEquals(1000, computeReleaseVelocity(Motion.Style.IOS, 48, 0, 0, 8, 8, 16, 16, 24, 24, 32, 32, 40, 40, 48, 40), 1E-6,
                "the repeat is no move");
        assertEquals(1000, computeReleaseVelocity(Motion.Style.IOS, 48, 0, 0, 8, 8, 16, 16, 24, 24, 32, 32, 40, 40, 48, 48), 1E-6,
                "a move at the lift counts");
        double slowed = computeReleaseVelocity(Motion.Style.IOS, 56, 0, 0, 8, 8, 16, 16, 24, 24, 32, 32, 40, 40, 48, 40, 56, 40);
        assertEquals(857.14, slowed, 0.01, "a finger that stopped for two samples slowed down");
    }

    @FxTest
    public void systemSamplesAfterAStop() {
        // After 40 ms without a move, VelocityTracker drops all earlier samples. The line on iOS only covers the last
        // 40 ms.
        for (Motion.Style style : Motion.Style.values()) {
            assertEquals(0, computeReleaseVelocity(style, 81, 0, 0, 8, 40, 16, 80, 24, 120, 32, 160, 40, 200, 81, 201), 0,
                    style + " with the one move since the stop");
            assertEquals(125, computeReleaseVelocity(style, 89, 0, 0, 8, 40, 16, 80, 24, 120, 32, 160, 40, 200, 81, 201, 89, 202), 1E-6,
                    style + " with two");
        }
    }

    @FxTest
    public void systemSamplesInWholeMilliseconds() {
        // The adb swipes from wheel-drags.txt [dp/s, ms], sampled at 240 Hz like a finger on the S20. Before Android
        // 14 the times of a MotionEvent are whole milliseconds, so every swipe is tested at several offsets within a
        // millisecond.
        double[][] swipes = {{150, 1000}, {167, 600}, {333, 300}, {667, 150}, {1333, 75}, {3000, 50}};
        for (double[] swipe : swipes) {
            for (double phase = 0; phase < 1; phase += 0.125) {
                int samples = (int) (swipe[1] * 0.24) + 1;
                double[] track = new double[2 * samples];
                for (int i = 0; i < samples; i++) {
                    double t = i / 0.24;
                    track[2 * i] = Math.floor(t + phase);
                    track[2 * i + 1] = -swipe[0] * t / 1000;
                }
                double speed = -computeReleaseVelocity(Motion.Style.ANDROID, track[2 * samples - 2] + 4, track);
                assertEquals(swipe[0], speed, swipe[0] * (swipe[1] > 50 ? 0.02 : 0.07), swipe[0] + " dp/s, phase " + phase);
            }
        }
    }

    @FxTest
    public void swipeLoggedAtTheScreensRate() throws Exception {
        // G350 is the only swipe in wheel-drags.txt that can replace the touch samples of the system. The wheel was at
        // the end and did not get redrawn, so the drags were handled every 8 ms, as the screen sent them. In the other
        // swipes some drags are missing and the rest were handled in bunches.
        double[] track = null;
        double lifted = 0;
        try (var reader = new BufferedReader(new InputStreamReader(
                DragVelocityTest.class.getResourceAsStream("wheel-drags.txt"), StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.startsWith("iphone G350 snap ")) {
                    continue;
                }
                lifted = Double.parseDouble(line.substring(0, line.indexOf('|')).trim().split(" ")[4]);
                String[] events = line.substring(line.indexOf('|') + 1).trim().split(" ");
                track = new double[2 * events.length];
                for (int i = 0; i < events.length; i++) {
                    track[2 * i] = Double.parseDouble(events[i].split(":")[0]);
                    track[2 * i + 1] = Double.parseDouble(events[i].split(":")[1]);
                }
            }
        }
        assertNotNull(track, "G350");
        double speed = computeReleaseVelocity(Motion.Style.IOS, lifted, track);
        assertEquals(204, speed, 1, "the line through its last 40 ms");
        assertTrue(speed < Motion.WHEEL_MIN_FLING, "coasts at " + speed + " px/s where UIPickerView snapped");
    }

    @FxTest
    public void systemSamplesInPlaceOfTheHandlersTimes() {
        // A finger at 1000 px/s. All drags were handled at once and long after the press, so they contain no speed.
        var finger = new DragVelocity(Orientation.VERTICAL);
        finger.press(0, 0, true);
        double[] track = new double[2 * 19];
        for (int i = 1; i <= 18; i++) {
            finger.addSample(millis(150), 8 * i);
            track[2 * i] = 8 * i;
            track[2 * i + 1] = 8 * i;
        }
        var touch = new TouchSamples[1];
        try {
            SystemServices.setSystemTouchSamples(() -> touch[0]);
            for (Motion.Style style : Motion.Style.values()) {
                assertEquals(0, finger.getReleaseVelocity(millis(150), style), 0, style + " without a touch from the system");
                touch[0] = touch(144, track);
                assertEquals(1000, finger.getReleaseVelocity(millis(150), style), 1E-6, style + " from the system's samples");
                // another finger went down before the release was handled
                touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{200}, new double[]{400});
                assertEquals(0, finger.getReleaseVelocity(millis(150), style), 0, style + " with a finger that is down");
                touch[0] = null;
            }
        } finally {
            SystemServices.setSystemTouchSamples(null);
        }
        assertEquals(0, finger.getReleaseVelocity(millis(150), Motion.Style.IOS), 0, "without a source");
    }

    private static double computeReleaseVelocity(Motion.Style style, double liftMillis, double... millisAndPositions) {
        return DragVelocity.getReleaseVelocity(touch(liftMillis, millisAndPositions), Orientation.VERTICAL, style);
    }

    /**
     * Creates the touch samples of the system for a finger that moved along y and lifted
     *
     * @param liftMillis         [ms] from the press to the lift
     * @param millisAndPositions pairs of [ms] and [px] relative to the press, for the press and every move
     */
    private static TouchSamples touch(double liftMillis, double... millisAndPositions) {
        int samples = millisAndPositions.length / 2;
        long[] nanos = new long[samples];
        double[] x = new double[samples];
        double[] y = new double[samples];
        for (int i = 0; i < samples; i++) {
            nanos[i] = UPTIME_NANOS + millis(millisAndPositions[2 * i]);
            x[i] = 200;
            y[i] = 400 + millisAndPositions[2 * i + 1];
        }
        return new TouchSamples(UPTIME_NANOS + millis(liftMillis), nanos, x, y);
    }

    private static long millis(double millis) {
        return Math.round(millis * 1E6);
    }

    // when the finger went down on the clock of the system for touches, about a day and a half after the phone started
    private static final long UPTIME_NANOS = 123_456_789_000_000L;

}
