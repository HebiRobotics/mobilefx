package us.hebi.mobilefx.controls;

import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.Region;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Shows an indeterminate ProgressIndicator as eight spokes ("spoke"). The brightest spoke moves around once per second.
 * A known progress is an arc ("indicator") that fills a ring ("track") clockwise from the top.
 * <p>
 * Similar to UIActivityIndicatorView in UIKit. UIKit has no determinate indicator, so the ring looks like the download
 * button of the App Store.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressIndicator.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoProgressIndicatorSkin extends ProgressSkin<ProgressIndicator> {

    public CupertinoProgressIndicatorSkin(ProgressIndicator control) {
        super(control, Motion.ACTIVITY_TURN);
        track.getStyleClass().add("track");
        indicator.getStyleClass().add("indicator");
        for (Arc arc : new Arc[]{track, indicator}) {
            arc.setType(ArcType.OPEN);
            arc.setManaged(false);
        }
        // When the skin changes, Control keeps the parts of the old skin. This replaces them.
        getChildren().setAll(track, indicator);
        for (int i = 0; i < spokes.length; i++) {
            spokes[i] = new Region();
            spokes[i].getStyleClass().add("spoke");
            spokes[i].setManaged(false);
            getChildren().add(spokes[i]);
        }
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefWidth(height);
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefHeight(width);
    }

    // the themes set the pref size
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + bottomInset;
    }

    /**
     * The index of the brightest spoke, starting with 0 at the top and going clockwise
     */
    int getHead() {
        return loop.isRunning() && shown == spokes.length ? (int) (loop.getFraction() * spokes.length) % spokes.length : 0;
    }

    /**
     * Shows only the first spokes from the top, which then stand still. UIRefreshControl also shows the spokes one by
     * one while pulling.
     *
     * @param fraction of the spokes, 1 for all of them
     */
    void setSpokesShown(double fraction) {
        int count = (int) (Math.clamp(fraction, 0, 1) * spokes.length);
        if (count != shown) {
            shown = count;
            placeParts();
        }
    }

    @Override
    void placeParts() {
        var control = getSkinnable();
        double x = control.snappedLeftInset();
        double y = control.snappedTopInset();
        double width = control.getWidth() - x - control.snappedRightInset();
        double height = control.getHeight() - y - control.snappedBottomInset();
        double centerX = x + width / 2;
        double centerY = y + height / 2;
        double radius = Math.min(width, height) / 2;
        boolean indeterminate = control.isIndeterminate();
        track.setVisible(!indeterminate);
        indicator.setVisible(!indeterminate);
        for (int i = 0; i < spokes.length; i++) {
            spokes[i].setVisible(indeterminate && i < shown);
        }
        if (indeterminate) {
            placeSpokes(centerX, centerY, radius, getHead());
        } else {
            double ring = radius - indicator.getStrokeWidth() / 2;
            double progress = Math.clamp(control.getProgress(), 0, 1);
            setArc(track, centerX, centerY, ring, 360);
            setArc(indicator, centerX, centerY, ring, progress * 360);
            indicator.setVisible(progress > 0);
        }
    }

    // each spoke points from the edge toward the middle. The head is opaque, and the spokes behind it fade out.
    private void placeSpokes(double centerX, double centerY, double radius, int head) {
        for (int i = 0; i < spokes.length; i++) {
            var spoke = spokes[i];
            double spokeWidth = Skins.computeWidth(spoke);
            double spokeLength = Skins.computeHeight(spoke);
            double angle = 360.0 * i / spokes.length;
            double distance = radius - spokeLength / 2;
            double middleX = centerX + distance * Math.sin(Math.toRadians(angle));
            double middleY = centerY - distance * Math.cos(Math.toRadians(angle));
            spoke.resizeRelocate(middleX - spokeWidth / 2, middleY - spokeLength / 2, spokeWidth, spokeLength);
            spoke.setRotate(angle);
            int behind = Math.floorMod(head - i, spokes.length);
            spoke.setOpacity(1 - (1 - MIN_OPACITY) * behind / (spokes.length - 1));
        }
    }

    // clockwise from the top
    private static void setArc(Arc arc, double centerX, double centerY, double radius, double degrees) {
        arc.setCenterX(centerX);
        arc.setCenterY(centerY);
        arc.setRadiusX(radius);
        arc.setRadiusY(radius);
        arc.setStartAngle(90);
        arc.setLength(-degrees);
    }

    private final Arc track = new Arc();
    private final Arc indicator = new Arc();
    private final Region[] spokes = new Region[8];
    private int shown = spokes.length;

    // the opacity of the spoke that the head reaches next, which is the last one behind the head. Not measured.
    private static final double MIN_OPACITY = 0.3;

}
