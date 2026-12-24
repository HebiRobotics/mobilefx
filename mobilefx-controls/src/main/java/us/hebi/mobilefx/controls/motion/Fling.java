package us.hebi.mobilefx.controls.motion;

import javafx.animation.Interpolator;

/**
 * Describes how content keeps moving after the finger lifts: the distance for a release velocity, the duration for a
 * distance, and the position at a given time. All distances are in pixels. The distance is known before the motion
 * starts, so a wheel can pick the row closest to the end and use the same curve to stop exactly on that row.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public abstract class Fling {

    /**
     * Creates a fling with an exponential decay, like the deceleration of UIScrollView. The speed falls to 1/e within
     * the time constant, and the motion ends once the speed is down to the end speed.
     */
    public static Fling decay(double timeConstantSeconds, double endPixelsPerSecond) {
        if (!(timeConstantSeconds > 0) || !(endPixelsPerSecond > 0)) {
            throw new IllegalArgumentException("time constant " + timeConstantSeconds + " s, end " + endPixelsPerSecond + " px/s");
        }
        // the distance that is still left at the end speed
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
     * Creates the fling of Scroller and OverScroller in Android (AOSP). The distance and the duration grow with a power
     * of the speed. The position follows a spline that matches the SPLINE_POSITION table of these classes and starts at
     * the release speed.
     *
     * @param friction           the scroll friction, see ViewConfiguration
     * @param maxPixelsPerSecond the maximum speed, faster releases are limited to it
     */
    public static Fling spline(double friction, double maxPixelsPerSecond) {
        if (!(friction > 0) || !(maxPixelsPerSecond > 0)) {
            throw new IllegalArgumentException("friction " + friction + ", max " + maxPixelsPerSecond + " px/s");
        }
        // [px/s2] mFlingFriction * mPhysicalCoeff in Scroller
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
     * @return [px] the distance that a release at the given speed covers, with the sign of the speed
     */
    public abstract double computeDistance(double pixelsPerSecond);

    /**
     * @return the duration for a distance, which can be positive or negative
     */
    public abstract double computeDuration(double pixels);

    /**
     * @return [px] the position after the given time for a fling over a distance. After the duration from
     *         {@link #computeDuration} this is the whole distance.
     */
    public abstract double computePosition(double pixels, double seconds);

    private Fling() {
    }

    // Scroller.java: DECELERATION_RATE, INFLEXION, and the Bezier curve that results from START_TENSION 0.5 and
    // END_TENSION 1
    private static final double DECELERATION_RATE = Math.log(0.78) / Math.log(0.9);
    private static final double INFLEXION = 0.35;
    private static final Interpolator SPLINE = Interpolator.SPLINE(0.5 * INFLEXION, 0.5, INFLEXION, 1);
    // computeDeceleration: g in inches at the 160 px per inch of a dp, times its "look and feel tuning"
    private static final double GRAVITY_INCHES = 9.80665 * 39.37;
    private static final double PIXELS_PER_INCH = 160;
    private static final double PHYSICAL_TUNING = 0.84;

}
