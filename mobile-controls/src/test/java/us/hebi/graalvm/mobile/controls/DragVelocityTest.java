package us.hebi.graalvm.mobile.controls;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The speed at the lift of finger tracks: steady, speeding up after a rest, slowing down, handled
 * in bunches with holes in between as the phones deliver the drags of a turning wheel, and the
 * swipes logged on the iPhone 14 Pro and the S20 (wheel-drags.txt) against what the platform made
 * of them
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class DragVelocityTest {

    @Test
    public void steadyFinger() {
        for (Motion.Style style : Motion.Style.values()) {
            var finger = new DragVelocity();
            finger.press(0, 0);
            assertEquals(0, finger.lift(0, style), 0, style + " without a drag");
            finger.add(millis(8), 8);
            assertEquals(1000, finger.lift(millis(8), style), 1E-6, style + " after one drag, from the press");
            for (int i = 2; i <= 18; i++) {
                finger.add(millis(8 * i), 8 * i);
            }
            assertEquals(1000, finger.lift(millis(144), style), 1E-6, style.name());
            assertEquals(1000, finger.lift(millis(144 + 50), style), 1E-6, style + " lifted 50 ms after the last drag");
            assertEquals(0, finger.lift(millis(144 + 150), style), 0, style + " rested before the lift");
        }
    }

    @Test
    public void swipeAfterARest() {
        // pressed for 50 ms, then 100 px in 100 ms from a standstill: 2000 px/s at the lift, 1600 px/s over the
        // last 40 ms, 1000 px/s over the move
        var accelerating = new DragVelocity();
        accelerating.press(0, 0);
        for (double moved : new double[]{8, 16, 24, 32, 40, 48, 56, 64, 72, 80, 88, 96, 100}) {
            accelerating.add(millis(50 + moved), 100 * (moved / 100) * (moved / 100));
        }
        assertEquals(1647, accelerating.lift(millis(150), Motion.Style.IOS), 1, "the line through the last 40 ms");
        assertEquals(1101, accelerating.lift(millis(150), Motion.Style.ANDROID), 1, "the line through the move");

        // the same press, then 100 px in 32 ms: the press lies in the window and is no part of the move
        var fast = new DragVelocity();
        fast.press(0, 0);
        for (int i = 1; i <= 4; i++) {
            fast.add(millis(50 + 8 * i), 25 * i);
        }
        for (Motion.Style style : Motion.Style.values()) {
            assertEquals(3125, fast.lift(millis(82), style), 1E-6, style.name());
        }
    }

    @Test
    public void slowingFinger() {
        // 1120 px/s that fall to 750 px/s over the last 40 ms, as the finger of the iPhone's test drags: UIPickerView
        // coasted from 903 to 940 pt/s then
        var finger = new DragVelocity();
        finger.press(0, 0);
        for (int i = 1; i <= 15; i++) {
            double t = 8 * i, slowing = Math.max(0, t - 80);
            finger.add(millis(t), 1.12 * t - 0.5 * (0.37 / 40) * slowing * slowing);
        }
        double ios = finger.lift(millis(120), Motion.Style.IOS);
        assertTrue(ios > 900 && ios < 940, "iOS " + ios);
        assertEquals(935, ios, 1E-6, "the mean of the last 40 ms");
        assertEquals(1063, finger.lift(millis(120), Motion.Style.ANDROID), 1, "the line through the last 100 ms");
    }

    @Test
    public void bunchedDrags() {
        for (Motion.Style style : Motion.Style.values()) {
            // 600 px/s as a turning wheel had its drags on the phones: two a millisecond apart, the second with
            // where the finger is by then, and nothing for 31 ms, once for 43.4 ms
            var bunched = new DragVelocity();
            bunched.press(0, 0);
            double t = 60;
            for (int i = 0; i < 7; i++) {
                bunched.add(millis(t), 0.6 * t - 5);
                bunched.add(millis(t + 1), 0.6 * (t + 1));
                t += i == 4 ? 43.4 : 31;
            }
            assertEquals(600, bunched.lift(millis(t - 30), style), 1E-6, style + " over a hole of 43.4 ms");

            // the last two samples 25.8 ms apart at the same place are no rest
            var flat = new DragVelocity();
            flat.press(0, 0);
            flat.add(millis(30), 10);
            flat.add(millis(60), 30);
            flat.add(millis(90), 50);
            flat.add(millis(115.8), 50);
            assertEquals(493, flat.lift(millis(117), style), 1, style + " with a flat pair at the end");

            // a finger at 1000 px/s that the screen reports every 4 ms, three of them handled back to back, at
            // the same time or microseconds apart
            for (long gap : new long[]{0, 20_000}) {
                var queued = new DragVelocity();
                queued.press(0, 0);
                for (int i = 1; i <= 36; i++) {
                    int last = (i + 2) / 3 * 3;
                    queued.add(millis(4 * last) - (last - i) * gap, 4 * i);
                }
                assertEquals(1000, queued.lift(millis(144) + gap, style), 1E-6, style + ", " + gap + " ns apart");
            }

            // a whole drag that queued up tells no speed of its own, only the way since the press
            var stalled = new DragVelocity();
            stalled.press(0, 0);
            for (int i = 1; i <= 10; i++) {
                stalled.add(millis(150) + i * 20_000, 20 * i);
            }
            assertEquals(0, stalled.lift(millis(151), style), 0, style + " with one sample long after the press");
        }
    }

    @Test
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
                var finger = new DragVelocity();
                for (int i = 0; i < events.length; i++) {
                    String[] event = events[i].split(":");
                    long nanos = millis(Double.parseDouble(event[0]));
                    double y = Double.parseDouble(event[1]);
                    if (i == 0) {
                        finger.press(nanos, y);
                    } else {
                        finger.add(nanos, y);
                    }
                }
                double speed = Math.abs(finger.lift(millis(Double.parseDouble(head[4])), style));
                if (head[2].equals("snap")) {
                    assertTrue(speed < Motion.WHEEL_MIN_FLING, name + " coasts at " + speed + " px/s where UIPickerView snapped");
                } else {
                    double reference = Double.parseDouble(head[2]);
                    assertEquals(reference, speed, reference * Double.parseDouble(head[3]) / 100, name);
                    if (style == Motion.Style.IOS) {
                        assertTrue(speed >= Motion.WHEEL_MIN_FLING, name + " snaps at " + speed + " px/s where UIPickerView coasted");
                    }
                }
                swipes++;
            }
        }
        assertEquals(15, swipes);
    }

    private static long millis(double millis) {
        return Math.round(millis * 1E6);
    }

}
