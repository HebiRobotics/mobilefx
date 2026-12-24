package us.hebi.mobilefx.controls.motion;

/**
 * A damped spring with unit mass, with the same parameters as spring(response:dampingFraction:) in SwiftUI. The
 * response is the period of the undamped spring. A damping fraction of 1 is critical damping, which stops without an
 * overshoot. The motion is solved in closed form, so it can be computed for any time.
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
public final class Spring {

    /**
     * @param responseSeconds period of the undamped oscillation
     * @param dampingFraction below 1 overshoots, 1 is critical damping, above 1 reaches the target more slowly
     */
    public Spring(double responseSeconds, double dampingFraction) {
        if (!(responseSeconds > 0) || !(dampingFraction > 0)) {
            throw new IllegalArgumentException("response " + responseSeconds + " s, damping " + dampingFraction);
        }
        this.response = responseSeconds;
        this.damping = dampingFraction;
        omega = 2 * Math.PI / responseSeconds;
        decay = damping * omega;
        if (Math.abs(damping - 1) < 1E-6) {
            shape = 0;
        } else if (damping < 1) {
            shape = omega * Math.sqrt(1 - damping * damping);
        } else {
            shape = omega * Math.sqrt(damping * damping - 1);
        }
    }

    /**
     * @param x0      displacement from the target at the start
     * @param v0      velocity at the start [units/s]
     * @param seconds since the start
     * @return displacement from the target
     */
    public double computeDisplacement(double x0, double v0, double seconds) {
        if (shape == 0) {
            return Math.exp(-omega * seconds) * (x0 + (v0 + omega * x0) * seconds);
        } else if (damping < 1) {
            double b = (v0 + decay * x0) / shape;
            return Math.exp(-decay * seconds) * (x0 * Math.cos(shape * seconds) + b * Math.sin(shape * seconds));
        } else {
            double r1 = -decay + shape, r2 = -decay - shape;
            double c2 = (v0 - r1 * x0) / (r2 - r1);
            return (x0 - c2) * Math.exp(r1 * seconds) + c2 * Math.exp(r2 * seconds);
        }
    }

    /**
     * @return velocity [units/s] at the time, with the same arguments as {@link #computeDisplacement}
     */
    public double computeVelocity(double x0, double v0, double seconds) {
        if (shape == 0) {
            return Math.exp(-omega * seconds) * (v0 - omega * (v0 + omega * x0) * seconds);
        } else if (damping < 1) {
            double b = (decay * v0 + omega * omega * x0) / shape;
            return Math.exp(-decay * seconds) * (v0 * Math.cos(shape * seconds) - b * Math.sin(shape * seconds));
        } else {
            double r1 = -decay + shape, r2 = -decay - shape;
            double c2 = (v0 - r1 * x0) / (r2 - r1);
            return (x0 - c2) * r1 * Math.exp(r1 * seconds) + c2 * r2 * Math.exp(r2 * seconds);
        }
    }

    /**
     * Seconds until the spring stays within the precision of the target, at most 10. This is measured on the energy,
     * which only ever decreases, so the spring does not count as done while it passes the target or slowly moves toward
     * it.
     *
     * @param precision in the units of the displacement, such as half a pixel
     */
    public double computeSettleTime(double x0, double v0, double precision) {
        double t = 0;
        while (t < MAX_SETTLE_SECONDS && computeAmplitude(computeDisplacement(x0, v0, t), computeVelocity(x0, v0, t)) > precision) {
            t += SETTLE_STEP_SECONDS;
        }
        return t;
    }

    // the displacement at which a spring at rest would hold the same energy
    private double computeAmplitude(double displacement, double velocity) {
        return Math.hypot(displacement, velocity / omega);
    }

    @Override
    public String toString() {
        return "spring(" + response + ", " + damping + ")";
    }

    private final double response;
    private final double damping;
    private final double omega;
    private final double decay;
    // the damped frequency below critical damping, the spread of the two decay rates above it, 0 at critical
    private final double shape;

    private static final double SETTLE_STEP_SECONDS = 0.001;
    private static final double MAX_SETTLE_SECONDS = 10;

}
