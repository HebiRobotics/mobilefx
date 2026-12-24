package us.hebi.mobilefx.sampler.apps.charts;

/**
 * The traces of the IMU mode of the Live Charts: x, y, and z of the gyroscope over the last 1000 samples, which is 5 s
 * at 200 Hz. The sensor thread adds samples, and the next frame shows them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
final class ImuData {

    Trace getX() {
        return x;
    }

    Trace getY() {
        return y;
    }

    Trace getZ() {
        return z;
    }

    void reset() {
        x.clear();
        y.clear();
        z.clear();
        synchronized (samples) {
            count = 0;
            start = -1;
        }
    }

    /**
     * Stores a sample for the next frame. This is called on the sensor thread. Samples are dropped if the buffer is
     * full.
     *
     * @param nanos [ns] the timestamp on MobilePlatform.clockNanos(). x, y, and z are in [rad/s].
     */
    void onSample(long nanos, double x, double y, double z) {
        synchronized (samples) {
            if (count < BUFFER) {
                this.nanos[count] = nanos;
                samples[3 * count] = x;
                samples[3 * count + 1] = y;
                samples[3 * count + 2] = z;
                count++;
            }
        }
    }

    // moves the samples of the frame into the traces. Times are relative to the first sample since Start.
    void drain() {
        synchronized (samples) {
            for (int i = 0; i < count; i++) {
                if (start < 0) {
                    start = nanos[i];
                }
                double time = (nanos[i] - start) / 1e9;
                x.add(time, samples[3 * i]);
                y.add(time, samples[3 * i + 1]);
                z.add(time, samples[3 * i + 2]);
            }
            count = 0;
        }
        x.publish();
        y.publish();
        z.publish();
    }

    // the rate that is requested from the OS, which uses the nearest one it has. Android 12 and later give at most
    // this.
    static final int HZ = 200;
    private static final int WINDOW_SAMPLES = 5 * HZ;
    // the buffer for the samples of one frame, well above what 200 Hz gives at 30 frames a second
    private static final int BUFFER = 64;

    // charts.css sets the colors by style class
    private final Trace x = new Trace("X", WINDOW_SAMPLES).addStyleClasses("x");
    private final Trace y = new Trace("Y", WINDOW_SAMPLES).addStyleClasses("y");
    private final Trace z = new Trace("Z", WINDOW_SAMPLES).addStyleClasses("z");
    private final long[] nanos = new long[BUFFER];
    private final double[] samples = new double[3 * BUFFER];
    private int count;
    private long start = -1;

}
