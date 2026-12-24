package us.hebi.mobilefx.controls;

import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Compares the closed form solutions with the springs that were measured in UIKit, and checks that a new target neither
 * jumps nor loses speed
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
public class SpringTest {

    @FxTest
    public void settlesLikeUIKit() {
        // 99 % of a unit step, as measured on iOS 27
        assertEquals(0.315, crossing(new Spring(0.24, 1.12), 0.01), 0.005, "navigation push");
        assertEquals(0.363, crossing(Motion.SHEET, 0.01), 0.003, "sheet");
        assertEquals(0.316, crossing(Motion.SWITCH, 0.01), 0.003, "switch knob");
        assertEquals(0.28, crossing(Motion.WHEEL_SNAP, 0.01), 0.003, "wheel picker snap, at rest after 0.24 to 0.32 s");
        for (Spring spring : new Spring[]{Motion.PAGE, Motion.SHEET, Motion.SWITCH, Motion.EDGE_SWIPE}) {
            double settle = spring.computeSettleTime(-1, 0, 0.001);
            assertTrue(settle > 0.3 && settle < 0.8, spring + " settles in " + settle + " s");
            for (double t = settle; t < 3; t += 0.001) {
                assertTrue(Math.abs(spring.computeDisplacement(-1, 0, t)) <= 0.001, spring + " stays settled at " + t);
            }
        }
    }

    @FxTest
    public void noOvershootWhenDamped() {
        for (Spring spring : new Spring[]{Motion.PAGE, Motion.SHEET, Motion.SWITCH, new Spring(0.5, 3)}) {
            // from rest, and with a velocity away from the target
            for (double v0 : new double[]{0, -5}) {
                for (double t = 0; t < 3; t += 0.001) {
                    assertTrue(spring.computeDisplacement(-1, v0, t) <= 1E-12, spring + " overshoots at " + t + " s, v0 " + v0);
                }
            }
        }
        double peak = 0;
        for (double t = 0; t < 1; t += 0.001) {
            peak = Math.max(peak, Motion.EDGE_SWIPE.computeDisplacement(-1, 0, t));
        }
        assertTrue(peak > 0.001 && peak < 0.02, "the edge swipe overshoots a little: " + peak);
    }

    @FxTest
    public void searchSpringPeaksAtAQuarterSecond() {
        // 1.5 % past the target, measured on iOS 27 as 1.5 to 3.9 pt of 106
        double peakTime = 0;
        double peak = 0;
        for (double t = 0; t < 1; t += 0.001) {
            double over = -Motion.SEARCH.computeDisplacement(1, 0, t);
            if (over > peak) {
                peak = over;
                peakTime = t;
            }
        }
        assertEquals(0.015, peak, 0.001);
        assertEquals(0.25, peakTime, 0.002);
    }

    @FxTest
    public void velocityIsTheDerivative() {
        for (Spring spring : new Spring[]{Motion.PAGE, Motion.SHEET, Motion.EDGE_SWIPE}) {
            for (double t : new double[]{0, 0.01, 0.05, 0.1, 0.2, 0.4}) {
                double h = 1E-6;
                double slope = (spring.computeDisplacement(-300, 2000, t + h) - spring.computeDisplacement(-300, 2000, t - Math.min(t, h))) / (h + Math.min(t, h));
                assertEquals(slope, spring.computeVelocity(-300, 2000, t), Math.abs(slope) * 1E-4 + 1E-3, spring + " at " + t + " s");
            }
            assertEquals(-300, spring.computeDisplacement(-300, 2000, 0), 1E-9);
            assertEquals(2000, spring.computeVelocity(-300, 2000, 0), 1E-9);
        }
    }

    @FxTest
    public void retargetKeepsPositionAndVelocity() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var shown = new double[1];
            var spring = new SpringTransition(0.01, value -> shown[0] = value);
            spring.setValue(0);
            spring.animateTo(100, Motion.SHEET);
            double cycle = spring.getCycleDuration().toSeconds();
            SpringTransitions.interpolate(spring, 0.08 / cycle);
            double x = spring.getValue(), v = spring.getVelocity();
            assertEquals(x, shown[0]);
            assertTrue(x > 10 && x < 90 && v > 100, "mid-flight: " + x + " at " + v + " px/s");

            // back to the start, e.g. a dismiss while presenting
            spring.animateTo(0, Motion.SHEET);
            SpringTransitions.interpolate(spring, 0);
            assertEquals(x, spring.getValue(), 1E-9);
            assertEquals(v, spring.getVelocity(), 1E-9);
            double dt = 0.001;
            SpringTransitions.interpolate(spring, dt / spring.getCycleDuration().toSeconds());
            assertEquals(x + v * dt, spring.getValue(), 0.05, "keeps moving on at first");

            // the velocity of a finger replaces the current one
            spring.animateTo(0, Motion.SHEET, -500);
            SpringTransitions.interpolate(spring, 0);
            assertEquals(-500, spring.getVelocity(), 1E-9);

            SpringTransitions.interpolate(spring, 1);
            assertEquals(0, shown[0]);
            assertEquals(0, spring.getVelocity());
            spring.stop();
        });
    }

    // first time the unit step comes within the remainder of its target
    private static double crossing(Spring spring, double remainder) {
        for (double t = 0; t < 2; t += 0.0001) {
            if (Math.abs(spring.computeDisplacement(-1, 0, t)) <= remainder) {
                return t;
            }
        }
        return Double.NaN;
    }

}
