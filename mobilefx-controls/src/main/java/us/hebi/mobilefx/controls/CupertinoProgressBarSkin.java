package us.hebi.mobilefx.controls;

import javafx.scene.control.ProgressBar;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ProgressBar as UIProgressView: the bar (style class "bar") over the track ("track") up to the progress, both as
 * thick as the theme makes the track. UIKit has no indeterminate one, so a third of the track slides across it, eased
 * at either end. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoProgressBarSkin extends ProgressSkin<ProgressBar> {

    public CupertinoProgressBarSkin(ProgressBar control) {
        super(control, Motion.PROGRESS_SLIDE);
        track.getStyleClass().add("track");
        bar.getStyleClass().add("bar");
        track.setManaged(false);
        bar.setManaged(false);
        // replaces the parts of the other theme's skin, which Control leaves when the skin changes
        getChildren().setAll(track, bar);
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + PREF_WIDTH + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Skins.computeHeight(track) + bottomInset;
    }

    @Override
    void placeParts() {
        var control = getSkinnable();
        double x = control.snappedLeftInset();
        double width = control.getWidth() - x - control.snappedRightInset();
        double thickness = snapSizeY(Skins.computeHeight(track));
        double y = snapPositionY(control.snappedTopInset()
                + (control.getHeight() - control.snappedTopInset() - control.snappedBottomInset() - thickness) / 2);
        track.resizeRelocate(snapPositionX(x), y, snapSizeX(width), thickness);
        double from = 0;
        double to = Math.clamp(control.getProgress(), 0, 1) * width;
        if (control.isIndeterminate()) {
            double segment = width / 3;
            double fraction = loop.isRunning() ? loop.getFraction() : 0.5;
            from = -segment + (width + segment) * Motion.ACCELERATE_DECELERATE.interpolate(0.0, 1.0, fraction);
            to = from + segment;
        }
        from = Math.max(0, from);
        to = Math.min(width, to);
        bar.setVisible(to > from);
        bar.resizeRelocate(snapPositionX(x + from), y, snapSizeX(to - from), thickness);
    }

    private final Region track = new Region();
    private final Region bar = new Region();

    // ProgressBarSkin's, since the bar usually fills its row
    private static final double PREF_WIDTH = 100;

}
