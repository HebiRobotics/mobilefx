package us.hebi.mobilefx.controls;

/**
 * The samples of a finger as recorded by the system: when and where it went down, when and where it moved, and when it
 * lifted. The controls use them to compute the speed of the finger at the release.
 * <p>
 * The mouse events of JavaFX are not enough for this. They have no timestamps, only whole pixels on Android, and only
 * one position if the system recorded several. An app on a phone passes the samples of the system to
 * {@link SystemServices#setSystemTouchSamples}.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class TouchSamples {

    /**
     * Creates the samples of a touch without copying the arrays. The times use the clock that the system has for
     * touches. This is a different clock than System.nanoTime, so only the differences are meaningful.
     *
     * @param liftNanos when the finger lifted, 0 while it is down
     * @param nanos     when each sample was taken, oldest first, at least the last tenth of a second
     * @param x         [scene px] of each sample
     * @param y         [scene px] of each sample
     */
    public TouchSamples(long liftNanos, long[] nanos, double[] x, double[] y) {
        this(liftNanos, false, nanos, x, y);
    }

    /**
     * Creates the samples of a touch that may have been taken away by the system. If the system takes away a finger
     * that is at rest, a stock ListView still selects the pressed row.
     *
     * @param canceled whether the system took the finger away, such as for a home swipe or a call. JavaFX reports
     *                 this as a release. The release then fires {@link Gestures#CANCELED} at the pressed node first.
     */
    public TouchSamples(long liftNanos, boolean canceled, long[] nanos, double[] x, double[] y) {
        if (x.length != nanos.length || y.length != nanos.length) {
            throw new IllegalArgumentException(nanos.length + " times, " + x.length + " x, " + y.length + " y");
        }
        this.liftNanos = liftNanos;
        this.canceled = canceled;
        this.nanos = nanos;
        this.x = x;
        this.y = y;
    }

    final long liftNanos;
    final boolean canceled;
    final long[] nanos;
    final double[] x;
    final double[] y;

}
