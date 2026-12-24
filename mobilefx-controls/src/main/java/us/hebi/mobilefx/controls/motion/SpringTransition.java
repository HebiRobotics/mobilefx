package us.hebi.mobilefx.controls.motion;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.util.Duration;

import java.util.function.DoubleConsumer;

/**
 * Moves a value with a {@link Spring}, which is solved on every pulse. A new target starts from the current position
 * and velocity, so a finger or another tap can redirect a running motion without a jump or a stop. The cycle lasts
 * until the spring comes to rest, so {@code jumpTo("end")} works like in any other transition.
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
public class SpringTransition extends Transition {

    /**
     * @param precision distance to the target that counts as reaching it, in the units of the value
     * @param onValue   receives the value in every pulse
     */
    public SpringTransition(double precision, DoubleConsumer onValue) {
        this.precision = precision;
        this.onValue = onValue;
        setInterpolator(Interpolator.LINEAR);
    }

    public void animateTo(double target, Spring spring) {
        animateTo(target, spring, velocity);
    }

    /**
     * @param velocity [units/s] replaces the current velocity, for example with the one of the finger at the release
     */
    public void animateTo(double target, Spring spring, double velocity) {
        stop();
        this.spring = spring;
        curve = null;
        this.target = target;
        startDisplacement = value - target;
        startVelocity = velocity;
        startSeconds = 0;
        double settle = spring.computeSettleTime(startDisplacement, startVelocity, precision);
        if (settle <= 0) {
            setValue(target);
            return;
        }
        setCycleDuration(Duration.seconds(settle));
        playFromStart();
    }

    /**
     * Moves from the current value to the target along a curve in a fixed time, similar to animators in Views
     */
    public void animateTo(double target, Duration duration, Interpolator curve) {
        stop();
        this.curve = curve;
        this.target = target;
        from = value;
        if (from == target || duration.lessThanOrEqualTo(Duration.ZERO)) {
            setValue(target);
            return;
        }
        setCycleDuration(duration);
        playFromStart();
    }

    /**
     * Continues from the given value and velocity with the same spring and target. This is meant to be called from
     * onValue, for example at a limit that the value may not pass. The transition keeps running and the end of the
     * cycle does not change, so the new motion has to come to rest no later than the old one would have.
     */
    public void continueFrom(double value, double velocity) {
        startDisplacement = value - target;
        startVelocity = velocity;
        startSeconds = seconds;
        this.value = value;
        this.velocity = velocity;
    }

    /**
     * Sets the value without an animation and stops a running one, for example while a finger holds the part
     */
    public void setValue(double value) {
        stop();
        this.value = value;
        this.target = value;
        velocity = 0;
        onValue.accept(value);
    }

    public double getValue() {
        return value;
    }

    /**
     * @return [units/s] as of the last pulse
     */
    public double getVelocity() {
        return velocity;
    }

    @Override
    protected void interpolate(double fraction) {
        if (fraction >= 1) {
            value = target;
            velocity = 0;
        } else if (curve != null) {
            double next = Math.min(1, fraction + CURVE_STEP);
            value = from + (target - from) * curve.interpolate(0.0, 1.0, fraction);
            velocity = (target - from) * (curve.interpolate(0.0, 1.0, next) - curve.interpolate(0.0, 1.0, fraction))
                    / ((next - fraction) * getCycleDuration().toSeconds());
        } else {
            seconds = fraction * getCycleDuration().toSeconds();
            value = target + spring.computeDisplacement(startDisplacement, startVelocity, seconds - startSeconds);
            velocity = spring.computeVelocity(startDisplacement, startVelocity, seconds - startSeconds);
        }
        onValue.accept(value);
    }

    private final double precision;
    private final DoubleConsumer onValue;
    private Spring spring;
    private double target;
    private double value;
    private double velocity;
    private double startDisplacement;
    private double startVelocity;
    // time in the cycle, and the time at which the current motion started
    private double seconds;
    private double startSeconds;
    // used instead of the spring, and the value at which the motion along the curve started
    private Interpolator curve;
    private double from;

    // fraction of the cycle for computing the velocity along a curve
    private static final double CURVE_STEP = 1e-3;

}
