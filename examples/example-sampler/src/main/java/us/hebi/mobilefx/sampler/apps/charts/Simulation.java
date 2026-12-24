package us.hebi.mobilefx.sampler.apps.charts;

/**
 * Simulates a PID position loop on a mass-spring-damper, like example 05 of hebi-charts. While auto flip is on, the
 * sign of the target flips every 2 s.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class Simulation {

    /** Advances the simulation by dt seconds with semi-implicit Euler */
    void step(double dt) {
        time += dt;
        sinceFlip += dt;
        if (autoFlip && sinceFlip > FLIP_SECONDS) {
            sinceFlip = 0;
            target = -target;
        }

        double error = target - state;
        integral += error * dt;
        double derivative = (error - lastError) / dt;
        lastError = error;
        if (iClamp) {
            integral = Math.clamp(integral, -1, 1);
        }

        double effort = kp * error + ki * integral + kd * derivative;
        double acceleration = (effort - damping * velocity - stiffness * state) / mass;
        velocity += acceleration * dt;
        state += velocity * dt;
    }

    /** Returns to rest at time 0 and keeps the settings */
    void reset() {
        time = 0;
        sinceFlip = 0;
        state = 0;
        velocity = 0;
        integral = 0;
        lastError = 0;
    }

    double getTime() {
        return time;
    }

    double getState() {
        return state;
    }

    double getTarget() {
        return target;
    }

    void setTarget(double value) {
        target = value;
    }

    void setAutoFlip(boolean value) {
        autoFlip = value;
        sinceFlip = 0;
    }

    void setKp(double value) {
        kp = value;
    }

    void setKi(double value) {
        ki = value;
    }

    void setKd(double value) {
        kd = value;
    }

    void setIClamp(boolean value) {
        iClamp = value;
    }

    void setMass(double value) {
        mass = value;
    }

    void setDamping(double value) {
        damping = value;
    }

    void setStiffness(double value) {
        stiffness = value;
    }

    static final double FLIP_SECONDS = 2;

    private double target = 1;
    private boolean autoFlip = true;
    private double kp = 5;
    private double ki;
    private double kd;
    private boolean iClamp = true;
    private double mass = 0.5;
    private double damping = 1;
    private double stiffness;

    private double time;
    private double sinceFlip;
    private double state;
    private double velocity;
    private double integral;
    private double lastError;

}
