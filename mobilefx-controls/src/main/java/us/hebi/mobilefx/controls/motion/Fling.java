package us.hebi.mobilefx.controls.motion;

import javafx.animation.Interpolator;

/**
 * How something keeps moving by itself after the finger lifts, in pixels: the distance for a release velocity, the
 * duration of a distance, and the position at a time on it. Asking for the distance first lets a wheel pick the row
 * next to its end and take the same curve onto that row.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public abstract class Fling {

    /**
     * UIScrollView's deceleration: the speed falls to 1/e in the time constant, and the motion ends once it is down to
     * the end speed
     */
    public static Fling decay(double timeConstantSeconds, double endPixelsPerSecond) {
        if (!(timeConstantSeconds > 0) || !(endPixelsPerSecond > 0)) {
            throw new IllegalArgumentException("time constant " + timeConstantSeconds + " s, end " + endPixelsPerSecond + " px/s");
        }
        // the way the end speed would still cover
        double tail = timeConstantSeconds * endPixelsPerSecond;
        return new Fling() {
            @Override
            public double computeDistance(double pixelsPerSecond) {
                return Math.signum(pixelsPerSecond) * Math.max(0, Math.abs(pixelsPerSecond) - endPixelsPerSecond) * timeConstantSeconds;
            }

            @Override
            public double computeDuration(double pixels) {
                return timeConstantSeconds * Math.log1p(Math.abs(pixels) / tail);
            }

            @Override
            public double computePosition(double pixels, double seconds) {
                double way = (Math.abs(pixels) + tail) * -Math.expm1(-seconds / timeConstantSeconds);
                return Math.signum(pixels) * Math.min(Math.abs(pixels), way);
            }

            @Override
            public String toString() {
                return "decay(" + timeConstantSeconds + ", " + endPixelsPerSecond + ")";
            }
        };
    }

    /**
     * The fling of Android's Scroller and OverScroller (AOSP). Distance and duration grow with a power of the speed.
     * The way follows the spline of their SPLINE_POSITION table, which starts at the speed of the release
     *
     * @param friction           ViewConfiguration's scroll friction
     * @param maxPixelsPerSecond a faster release counts as this fast
     */
    public static Fling spline(double friction, double maxPixelsPerSecond) {
        if (!(friction > 0) || !(maxPixelsPerSecond > 0)) {
            throw new IllegalArgumentException("friction " + friction + ", max " + maxPixelsPerSecond + " px/s");
        }
        // [px/s2] Scroller's mFlingFriction * mPhysicalCoeff
        double deceleration = friction * GRAVITY_INCHES * PIXELS_PER_INCH * PHYSICAL_TUNING;
        return new Fling() {
            @Override
            public double computeDistance(double pixelsPerSecond) {
                double speed = Math.min(Math.abs(pixelsPerSecond), maxPixelsPerSecond);
                return Math.signum(pixelsPerSecond) * deceleration
                        * Math.pow(INFLEXION * speed / deceleration, DECELERATION_RATE / (DECELERATION_RATE - 1));
            }

            @Override
            public double computeDuration(double pixels) {
                return Math.pow(Math.abs(pixels) / deceleration, 1 / DECELERATION_RATE);
            }

            @Override
            public double computePosition(double pixels, double seconds) {
                double duration = computeDuration(pixels);
                return seconds >= duration ? pixels : pixels * SPLINE.interpolate(0.0, 1.0, Math.max(0, seconds) / duration);
            }

            @Override
            public String toString() {
                return "spline(" + friction + ", " + maxPixelsPerSecond + ")";
            }
        };
    }

    /**
     * @return [px] how far a release at the speed goes on, with the sign of the speed
     */
    public abstract double computeDistance(double pixelsPerSecond);

    /**
     * @return how long a way of the pixels takes, either sign
     */
    public abstract double computeDuration(double pixels);

    /**
     * @return [px] the position after the given time for a fling over a distance. After the duration from
     *         {@link #computeDuration} this is the whole distance.
     */
    public abstract double computePosition(double pixels, double seconds);

    private Fling() {
    }

    // Scroller.java: DECELERATION_RATE, INFLEXION, and the Bezier that START_TENSION 0.5 and END_TENSION 1 make of it
    private static final double DECELERATION_RATE = Math.log(0.78) / Math.log(0.9);
    private static final double INFLEXION = 0.35;
    private static final Interpolator SPLINE = Interpolator.SPLINE(0.5 * INFLEXION, 0.5, INFLEXION, 1);
    // computeDeceleration: g in inches at the 160 px per inch of a dp, times its "look and feel tuning"
    private static final double GRAVITY_INCHES = 9.80665 * 39.37;
    private static final double PIXELS_PER_INCH = 160;
    private static final double PHYSICAL_TUNING = 0.84;

}
