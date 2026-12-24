package us.hebi.mobilefx.controls.motion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Compares the decay of UIScrollView with measurements on iOS 27 and the spline with the formulas of Scroller. Both
 * cover a given distance from the speed of the release to a stop at the end.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class FlingTest {

    @Test
    public void decayLikeUIScrollView() {
        // tau 0.4995 s at every speed, over at about 10 pt/s after 1.7 s (304 pt/s) to 3.3 s (7766 pt/s)
        var fling = Fling.decay(0.4995, 10);
        assertEquals(990 * 0.4995, fling.computeDistance(1000), 1E-9, "v * tau less what the end speed leaves");
        assertEquals(-fling.computeDistance(1000), fling.computeDistance(-1000), 0);
        assertEquals(0, fling.computeDistance(5), 0, "slower than the end speed");
        assertEquals(1.7, fling.computeDuration(fling.computeDistance(304)), 0.05);
        assertEquals(3.3, fling.computeDuration(fling.computeDistance(7766)), 0.05);

        double way = fling.computeDistance(1000), seconds = fling.computeDuration(way), h = 1E-6;
        assertEquals(1000, fling.computePosition(way, h) / h, 0.01, "starts at the speed of the release");
        assertEquals(10, (way - fling.computePosition(way, seconds - h)) / h, 0.01, "ends at the end speed");
        double speed = (fling.computePosition(way, 0.4995 + h) - fling.computePosition(way, 0.4995)) / h;
        assertEquals(1000 / Math.E, speed, 0.01, "1/e after the time constant");
        assertFlingOver(fling, way);
        assertFlingOver(fling, -34);
    }

    @Test
    public void splineLikeScroller() {
        // Scroller.getSplineFlingDistance and getSplineFlingDuration at a density of 1
        double rate = Math.log(0.78) / Math.log(0.9);
        double deceleration = 0.015 * 9.80665 * 39.37 * 160 * 0.84;
        var fling = Fling.spline(0.015, 8000);
        for (double speed : new double[]{50, 300, 1000, 2700, 8000}) {
            double l = Math.log(0.35 * speed / deceleration);
            double distance = deceleration * Math.exp(rate / (rate - 1) * l);
            assertEquals(distance, fling.computeDistance(speed), 1E-9 * distance, speed + " px/s");
            assertEquals(Math.exp(l / (rate - 1)), fling.computeDuration(fling.computeDistance(speed)), 1E-9, speed + " px/s");
            assertEquals(-distance, fling.computeDistance(-speed), 1E-9 * distance);
        }
        assertEquals(194.3, fling.computeDistance(1000), 0.05);
        assertEquals(0.555, fling.computeDuration(fling.computeDistance(1000)), 0.0005);
        assertEquals(fling.computeDistance(8000), fling.computeDistance(20000), 0, "no faster than the maximum");
        assertEquals(0, fling.computeDistance(0), 0);

        // SPLINE_POSITION, as its static initializer fills it
        double way = fling.computeDistance(1000), seconds = fling.computeDuration(way);
        for (double alpha = 0; alpha <= 1; alpha += 0.05) {
            double min = 0, max = 1, x = 0.5;
            for (int i = 0; i < 60; i++) {
                x = (min + max) / 2;
                double time = 3 * x * (1 - x) * ((1 - x) * 0.5 * 0.35 + x * 0.35) + x * x * x;
                if (time > alpha) {
                    max = x;
                } else {
                    min = x;
                }
            }
            double position = 3 * x * (1 - x) * ((1 - x) * 0.5 + x) + x * x * x;
            assertEquals(position, fling.computePosition(way, alpha * seconds) / way, 1E-3, "at " + alpha);
        }
        double h = 1E-4;
        assertEquals(1000, fling.computePosition(way, h) / h, 10, "starts at the speed of the release");
        assertFlingOver(fling, way);
        assertFlingOver(fling, -34);
    }

    // covers the distance without turning back, has arrived after the time, and takes longer for a longer distance
    private static void assertFlingOver(Fling fling, double way) {
        double seconds = fling.computeDuration(way);
        assertEquals(0, fling.computePosition(way, 0), 1E-9);
        double previous = 0;
        for (double t = 0; t < seconds; t += seconds / 200) {
            double position = fling.computePosition(way, t) / way;
            assertTrue(position >= previous && position <= 1, fling + " at " + t + " s: " + position);
            previous = position;
        }
        assertEquals(way, fling.computePosition(way, seconds), 1E-9 * Math.abs(way));
        assertEquals(way, fling.computePosition(way, seconds + 1), 0);
        assertTrue(fling.computeDuration(2 * way) > seconds, fling + " twice the way in " + fling.computeDuration(2 * way) + " s");
        assertEquals(0, fling.computeDuration(0), 0);
    }

}
