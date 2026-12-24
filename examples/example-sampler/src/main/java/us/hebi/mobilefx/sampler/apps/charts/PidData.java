package us.hebi.mobilefx.sampler.apps.charts;

/**
 * The traces of the PID mode of the Live Charts: the setpoint and the state of the simulated position loop over the
 * last 5 s at 200 Hz
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
final class PidData {

    Simulation getSimulation() {
        return simulation;
    }

    Trace getTarget() {
        return target;
    }

    Trace getState() {
        return state;
    }

    // fills the traces with a finished run of the current settings, and restores the setpoint that auto flip changes
    void loadPreview() {
        double setpoint = simulation.getTarget();
        reset();
        for (int i = 0; i < WINDOW_SAMPLES; i++) {
            simulation.step(DT);
            target.add(simulation.getTime(), simulation.getTarget());
            state.add(simulation.getTime(), simulation.getState());
        }
        target.publish();
        state.publish();
        simulation.setTarget(setpoint);
    }

    void reset() {
        simulation.reset();
        target.clear();
        state.clear();
    }

    // runs the simulation up to the elapsed time and publishes the new points. Called once per frame.
    void advanceTo(double elapsed) {
        while (simulation.getTime() + DT <= elapsed) {
            simulation.step(DT);
            target.add(simulation.getTime(), simulation.getTarget());
            state.add(simulation.getTime(), simulation.getState());
        }
        target.publish();
        state.publish();
    }

    private static final int HZ = 200;
    private static final double DT = 1.0 / HZ;
    private static final int WINDOW_SAMPLES = 5 * HZ;

    private final Simulation simulation = new Simulation();
    // charts.css sets the colors by style class
    private final Trace target = new Trace("Setpoint", WINDOW_SAMPLES).addStyleClasses("setpoint");
    private final Trace state = new Trace("State", WINDOW_SAMPLES).addStyleClasses("state");

}
