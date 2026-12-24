package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import us.hebi.mobilefx.testing.FxTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's curves against points of the native tables (S20, Android 13), with the start and
 * duration of the curve that fits them
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
public class MotionTest {

    @FxTest
    public void emphasizedLikeTheSharedAxis() {
        // android-axis-open-incoming-x: emphasized, 452 ms from 30 ms
        assertNative(Motion.EMPHASIZED, 30, 452, new double[][]{
                {63.1, 0.0481}, {96.5, 0.2559}, {113.1, 0.5509}, {146.3, 0.7846}, {196.2, 0.8947},
                {246.1, 0.9444}, {329.2, 0.9823}, {428.9, 0.9984}});
        assertEquals(0.4, Motion.EMPHASIZED.interpolate(0.0, 1.0, 0.166666), 1E-6, "the joint of the two segments");
        assertEquals(0, Motion.EMPHASIZED.interpolate(0.0, 1.0, 0), 1E-9);
        assertEquals(1, Motion.EMPHASIZED.interpolate(0.0, 1.0, 1), 1E-9);
    }

    @FxTest
    public void switchAndSheetSettle() {
        // android-switch-on-thumb: half cosine, 250 ms from 14 ms
        assertNative(Motion.ACCELERATE_DECELERATE, 14, 250, new double[][]{
                {47.6, 0.0424}, {96.5, 0.2428}, {146.1, 0.5439}, {196.1, 0.8283}, {246.0, 0.9873}});
        // android-sheet-hide-settle: quintic out, 401 ms from 14 ms
        assertNative(Motion.QUINTIC_OUT, 14, 401, new double[][]{
                {29.8, 0.1843}, {62.8, 0.4791}, {112.6, 0.7580}, {162.4, 0.9020}, {212.3, 0.9673}});
    }

    @FxTest
    public void settleDurationLikeViewDragHelper() {
        assertEquals(0, Motion.computeSettleDuration(0, 1000, 360, 800).toMillis());
        assertEquals(256 * 1.5, Motion.computeSettleDuration(400, 0, 360, 800).toMillis(), 1E-9, "longer for a longer way");
        assertEquals(256 * 1.5, Motion.computeSettleDuration(-400, 20, 360, 800).toMillis(), 1E-9, "below a fling");
        assertEquals(600, Motion.computeSettleDuration(100, 100, 360, 800).toMillis(), "at most 600 ms");
        double fast = Motion.computeSettleDuration(100, 4000, 360, 800).toMillis();
        assertTrue(fast < Motion.computeSettleDuration(100, 2000, 360, 800).toMillis() && fast > 100, "faster with a faster finger: " + fast);
    }

    @FxTest
    public void pageTargetBeforeOrAfterTheFinger() {
        // iOS: wherever the deceleration would stop, at most the page before or after
        assertEquals(3, Motion.computePageTarget(Motion.Style.IOS, 2.4, 100, 300, 50), "clamped to the ceiling");
        assertEquals(2, Motion.computePageTarget(Motion.Style.IOS, 2.6, -100, 300, 50), "clamped to the floor");
        assertEquals(3, Motion.computePageTarget(Motion.Style.IOS, 2.4, 2, 300, 50), "projected past the half");
        assertEquals(2, Motion.computePageTarget(Motion.Style.IOS, 2.6, -2, 300, 50), "projected back past the half");
        assertEquals(2, Motion.computePageTarget(Motion.Style.IOS, 2.4, 0, 300, 50), "at rest the nearer page");
        // Android: a fling goes on that way, a slower release to the nearer page
        assertEquals(3, Motion.computePageTarget(Motion.Style.ANDROID, 2.2, 0.2, 300, 50), "a fling of 60 px/s");
        assertEquals(2, Motion.computePageTarget(Motion.Style.ANDROID, 2.8, -0.2, 300, 50), "a fling back");
        assertEquals(2, Motion.computePageTarget(Motion.Style.ANDROID, 2.2, 0.1, 300, 50), "30 px/s is below a fling");
        assertEquals(3, Motion.computePageTarget(Motion.Style.ANDROID, 2.8, -0.1, 300, 50), "nor back");
        assertEquals(3, Motion.computePageTarget(Motion.Style.ANDROID, 2.6, 0, 300, 50), "at rest the nearer page");
    }

    // the numbers behind the constants that other tests take from Motion and Gestures, so a retune shows here
    @FxTest
    public void durationsTheOtherTestsReadBack() {
        // RadioButton on the S20: the ring about 110 ms, the gap about 125 ms of about 330 ms in all
        assertEquals(110, Motion.RADIO_FILL.toMillis());
        assertEquals(125, Motion.RADIO_GAP.toMillis());
        assertEquals(330, Motion.RADIO_GAP_DELAY.add(Motion.RADIO_GAP).toMillis());
        assertEquals(275, Motion.SIDE_SHEET_CLOSE.toMillis());
        assertEquals(500, Motion.TAB_INDICATOR.toMillis());
        assertEquals(500, Motion.SNACKBAR_IN.toMillis());
        assertEquals(250, Motion.SNACKBAR_OUT.toMillis());
        assertEquals(450, Gestures.LONG_PRESS.toMillis());
    }

    private static void assertNative(Interpolator curve, double startMillis, double durationMillis, double[][] points) {
        for (double[] point : points) {
            double fraction = (point[0] - startMillis) / durationMillis;
            assertEquals(point[1], curve.interpolate(0.0, 1.0, fraction), 0.02, curve + " at " + point[0] + " ms");
        }
    }

}
