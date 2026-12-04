package us.hebi.mobilefx.controls;

/**
 * A finger as the system sampled it: when and where it went down and moved, and when it lifted. JavaFX's mouse events
 * have no time, have whole pixels on Android, and have one place where the system took several. An app on the phones
 * passes the platform's samples to {@link MobileTheme.Host#setSystemTouch}. The controls take the speed a finger lifts
 * with from them.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class TouchSamples {

    /**
     * Keeps the arrays. The times are on the system's clock for touches, which is not System.nanoTime's, so only their
     * differences count.
     *
     * @param liftNanos when the finger lifted, 0 while it is down
     * @param nanos     when each sample was taken, oldest first, at least the last tenth of a second
     * @param x         [scene px] of each sample
     * @param y         [scene px] of each sample
     */
    public TouchSamples(long liftNanos, long[] nanos, double[] x, double[] y) {
        if (x.length != nanos.length || y.length != nanos.length) {
            throw new IllegalArgumentException(nanos.length + " times, " + x.length + " x, " + y.length + " y");
        }
        this.liftNanos = liftNanos;
        this.nanos = nanos;
        this.x = x;
        this.y = y;
    }

    final long liftNanos;
    final long[] nanos;
    final double[] x;
    final double[] y;

}
