package us.hebi.mobilefx.controls.motion;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.util.Duration;

import java.util.function.DoubleConsumer;

/**
 * Moves a value with a {@link Spring}, solved in every pulse. A new target starts from the current
 * position and velocity, so a finger or the next tap can redirect a running motion without a jump
 * or a stop. The cycle lasts until the spring comes to rest, so the shell can still jump it to its end.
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
     * @param velocity [units/s] replaces the current one, such as the finger's at the release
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
     * Moves from here to the target along a curve in a fixed time instead, as a Views animator does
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
     * Goes on from here with the same spring and target, called from onValue. For example for a stop the
     * value may not pass. The transition keeps running and its cycle keeps its end, so the motion
     * from here has to come to rest no later than the old one would have.
     */
    public void continueFrom(double value, double velocity) {
        startDisplacement = value - target;
        startVelocity = velocity;
        startSeconds = seconds;
        this.value = value;
        this.velocity = velocity;
    }

    /**
     * Places the value without motion and stops a running one, such as while a finger holds it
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
    // into the cycle, and where the current motion started in it
    private double seconds;
    private double startSeconds;
    // along instead of the spring, from where it started
    private Interpolator curve;
    private double from;

    // of the cycle, for the velocity along a curve
    private static final double CURVE_STEP = 1e-3;

}
