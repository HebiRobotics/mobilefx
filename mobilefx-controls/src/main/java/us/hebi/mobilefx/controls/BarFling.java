package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.util.Duration;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/**
 * Moves the bar alone along a way on Android's fling spline, until the way is over or the bar stops at an end. Then
 * the bar snaps. For {@link TopAppBar} and {@link ExitAlwaysBehavior}.
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
final class BarFling extends Transition {

    /**
     * @param heightOffset    [px] the bar's offset
     * @param setHeightOffset clamps the offset to the bar's range
     * @param snapBar         the bar to its nearer end
     */
    BarFling(DoubleSupplier heightOffset, DoubleConsumer setHeightOffset, Runnable snapBar) {
        this.heightOffset = heightOffset;
        this.setHeightOffset = setHeightOffset;
        this.snapBar = snapBar;
        setInterpolator(Interpolator.LINEAR);
    }

    /**
     * @param distance [px] distance that the offset of the bar moves, negative hides the bar
     */
    void start(double distance) {
        this.distance = distance;
        done = 0;
        setCycleDuration(Duration.seconds(Motion.SCROLL_SPLINE.computeDuration(distance)));
        playFromStart();
    }

    @Override
    protected void interpolate(double fraction) {
        double at = Motion.SCROLL_SPLINE.computePosition(distance, fraction * getCycleDuration().toSeconds());
        double before = heightOffset.getAsDouble();
        setHeightOffset.accept(before + at - done);
        // as in Compose, which cancels once the bar moves half a pixel less than the step
        boolean stopped = Math.abs(at - done - (heightOffset.getAsDouble() - before)) > 0.5;
        done = at;
        if (stopped || fraction >= 1) {
            stop();
            snapBar.run();
        }
    }

    private final DoubleSupplier heightOffset;
    private final DoubleConsumer setHeightOffset;
    private final Runnable snapBar;
    private double distance;
    private double done;

}
