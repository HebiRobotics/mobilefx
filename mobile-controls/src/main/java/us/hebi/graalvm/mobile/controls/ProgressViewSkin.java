package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ProgressBar;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ProgressBar as UIProgressView: the bar (style class "bar") over the track ("track") up to the
 * progress, both as thick as the theme makes the track. UIKit has no indeterminate one, so a third
 * of the track slides across it, eased at either end.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ProgressViewSkin extends SkinBase<ProgressBar> {

    public ProgressViewSkin(ProgressBar control) {
        super(control);
        track.getStyleClass().add("track");
        bar.getStyleClass().add("bar");
        track.setManaged(false);
        bar.setManaged(false);
        getChildren().addAll(track, bar);
        registerChangeListener(control.progressProperty(), obs -> place());
        loop = new ProgressLoop(control, Motion.PROGRESS_SLIDE, this::place);
    }

    @Override
    public void dispose() {
        loop.dispose();
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + PREF_WIDTH + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + height(track) + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefWidth(height);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefHeight(width);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        place();
    }

    boolean isAnimating() {
        return loop.isRunning();
    }

    private void place() {
        var control = getSkinnable();
        double x = control.snappedLeftInset();
        double width = control.getWidth() - x - control.snappedRightInset();
        double thickness = snapSizeY(height(track));
        double y = snapPositionY(control.snappedTopInset()
                + (control.getHeight() - control.snappedTopInset() - control.snappedBottomInset() - thickness) / 2);
        track.resizeRelocate(snapPositionX(x), y, snapSizeX(width), thickness);
        double from = 0;
        double to = Math.clamp(control.getProgress(), 0, 1) * width;
        if (control.isIndeterminate()) {
            double segment = width / 3;
            double fraction = loop.isRunning() ? loop.fraction() : 0.5;
            from = -segment + (width + segment) * Motion.ACCELERATE_DECELERATE.interpolate(0.0, 1.0, fraction);
            to = from + segment;
        }
        from = Math.max(0, from);
        to = Math.min(width, to);
        bar.setVisible(to > from);
        bar.resizeRelocate(snapPositionX(x + from), y, snapSizeX(to - from), thickness);
    }

    // the themes size the parts with min and max, which a pref size alone ignores
    private static double height(Region part) {
        return Math.max(part.minHeight(-1), Math.min(part.prefHeight(-1), part.maxHeight(-1)));
    }

    private final Region track = new Region();
    private final Region bar = new Region();
    private final ProgressLoop loop;

    // ProgressBarSkin's, the bar usually fills its row
    private static final double PREF_WIDTH = 100;

}
