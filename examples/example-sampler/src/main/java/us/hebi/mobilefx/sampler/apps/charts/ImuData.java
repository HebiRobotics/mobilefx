package us.hebi.mobilefx.sampler.apps.charts;

/**
 * The traces of the Live Charts' IMU mode: the gyroscope's x, y, and z over the last 1000 samples, 5 s at 200 Hz. The
 * sensors' thread hands the samples to the next frame.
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
     * On the sensors' thread: a sample for the next frame, none while that frame's are full
     *
     * @param nanos [ns] on MobilePlatform.clockNanos(), [rad/s] x, y, z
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

    // the frame's samples into the traces, their time from the first since Start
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

    // the rate asked of the OS, which gives the nearest it has. Android 12 and later give at most this.
    static final int HZ = 200;
    private static final int WINDOW_SAMPLES = 5 * HZ;
    // the gyroscope's samples of a frame, well above 200 Hz at 30 frames a second
    private static final int BUFFER = 64;

    // by style class, charts.css colors them
    private final Trace x = new Trace("X", WINDOW_SAMPLES).addStyleClasses("x");
    private final Trace y = new Trace("Y", WINDOW_SAMPLES).addStyleClasses("y");
    private final Trace z = new Trace("Z", WINDOW_SAMPLES).addStyleClasses("z");
    private final long[] nanos = new long[BUFFER];
    private final double[] samples = new double[3 * BUFFER];
    private int count;
    private long start = -1;

}
