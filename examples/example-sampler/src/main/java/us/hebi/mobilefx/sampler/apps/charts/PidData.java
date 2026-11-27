package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.dataset.DataSet;
import javafx.scene.canvas.Canvas;

/**
 * The traces of the Live Charts' PID mode: the setpoint and state of the simulated position loop over the last 5 s at
 * 200 Hz, or the gyroscope's x, y and z, which the sensors' thread hands to the next frame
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

    Trace getImuX() {
        return imuX;
    }

    Trace getImuY() {
        return imuY;
    }

    Trace getImuZ() {
        return imuZ;
    }

    // a finished run of the settings, the setpoint left where it is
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

    // the steps up to the elapsed time, published once per frame
    void sample(double elapsed) {
        while (simulation.getTime() + DT <= elapsed) {
            simulation.step(DT);
            target.add(simulation.getTime(), simulation.getTarget());
            state.add(simulation.getTime(), simulation.getState());
        }
        target.publish();
        state.publish();
    }

    void resetImu() {
        imuX.clear();
        imuY.clear();
        imuZ.clear();
        synchronized (imu) {
            imuCount = 0;
            imuStart = -1;
        }
    }

    /**
     * On the sensors' thread: a sample for the next frame, none while that frame's are full
     *
     * @param nanos [ns] on MobilePlatform.clockNanos(), [rad/s] x, y, z
     */
    void onImuSample(long nanos, double x, double y, double z) {
        synchronized (imu) {
            if (imuCount < IMU_BUFFER) {
                imuNanos[imuCount] = nanos;
                imu[3 * imuCount] = x;
                imu[3 * imuCount + 1] = y;
                imu[3 * imuCount + 2] = z;
                imuCount++;
            }
        }
    }

    // the frame's samples into the traces, their time from the first since Start
    void drainImu() {
        synchronized (imu) {
            for (int i = 0; i < imuCount; i++) {
                if (imuStart < 0) {
                    imuStart = imuNanos[i];
                }
                double time = (imuNanos[i] - imuStart) / 1e9;
                imuX.add(time, imu[3 * i]);
                imuY.add(time, imu[3 * i + 1]);
                imuZ.add(time, imu[3 * i + 2]);
            }
            imuCount = 0;
        }
        imuX.publish();
        imuY.publish();
        imuZ.publish();
    }

    // a dot in the series' color in the legend, which chart-fx.css sizes, where chart-fx draws a line
    static final class DotLegendRenderer extends BasicDataSetRenderer {

        DotLegendRenderer(DataSet... dataSets) {
            super(dataSets);
        }

        @Override
        public boolean drawLegendSymbol(DataSetNode style, Canvas canvas) {
            var gc = canvas.getGraphicsContext2D();
            gc.setFill(style.getLineColor());
            gc.fillOval(0, 0, canvas.getWidth(), canvas.getHeight());
            return true;
        }

    }

    static final int HZ = 200;
    private static final double DT = 1.0 / HZ;
    private static final int WINDOW_SAMPLES = 5 * HZ;
    // the gyroscope's samples of a frame, well above 200 Hz at 30 frames a second
    private static final int IMU_BUFFER = 64;

    private final Simulation simulation = new Simulation();
    // by style class, charts.css colors them
    private final Trace target = new Trace("Setpoint", WINDOW_SAMPLES).addStyleClasses("setpoint");
    private final Trace state = new Trace("State", WINDOW_SAMPLES).addStyleClasses("state");
    private final Trace imuX = new Trace("X", WINDOW_SAMPLES).addStyleClasses("x");
    private final Trace imuY = new Trace("Y", WINDOW_SAMPLES).addStyleClasses("y");
    private final Trace imuZ = new Trace("Z", WINDOW_SAMPLES).addStyleClasses("z");
    private final long[] imuNanos = new long[IMU_BUFFER];
    private final double[] imu = new double[3 * IMU_BUFFER];
    private int imuCount;
    private long imuStart = -1;

}
