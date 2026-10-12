package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SkinBase;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ProgressIndicator as Material 3's circular progress indicator: a known progress as an arc
 * (style class "indicator") clockwise from the top, the rest of the circle as the track ("track").
 * Indeterminate, the arc turns while its head runs ahead and its tail catches up, with the timing
 * of Material Components 1.13.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressIndicator.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialProgressIndicatorSkin extends SkinBase<ProgressIndicator> {

    public MaterialProgressIndicatorSkin(ProgressIndicator control) {
        super(control);
        track.getStyleClass().add("track");
        indicator.getStyleClass().add("indicator");
        for (Arc arc : new Arc[]{track, indicator}) {
            arc.setType(ArcType.OPEN);
            arc.setManaged(false);
        }
        getChildren().addAll(track, indicator);
        registerChangeListener(control.progressProperty(), obs -> place());
        loop = new ProgressLoop(control, Motion.CIRCULAR_INDETERMINATE, this::place);
    }

    @Override
    public void dispose() {
        loop.dispose();
        super.dispose();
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
        double y = control.snappedTopInset();
        double width = control.getWidth() - x - control.snappedRightInset();
        double height = control.getHeight() - y - control.snappedBottomInset();
        double centerX = x + width / 2;
        double centerY = y + height / 2;
        double radius = Math.min(width, height) / 2 - indicator.getStrokeWidth() / 2;
        for (Arc arc : new Arc[]{track, indicator}) {
            arc.setCenterX(centerX);
            arc.setCenterY(centerY);
            arc.setRadiusX(radius);
            arc.setRadiusY(radius);
        }
        if (control.isIndeterminate()) {
            track.setVisible(false);
            if (loop.isRunning()) {
                placeIndeterminate(loop.fraction() * Motion.CIRCULAR_INDETERMINATE.toMillis());
            } else {
                setArc(indicator, STILL_TAIL, STILL_HEAD);
            }
            return;
        }
        double degrees = Math.clamp(control.getProgress(), 0, 1) * 360;
        // the round caps reach half the stroke past either end
        double gap = Math.toDegrees((GAP + indicator.getStrokeWidth()) / Math.max(radius, 1));
        setArc(indicator, 0, degrees);
        if (degrees == 0) {
            setArc(track, 0, 360);
        } else {
            setArc(track, degrees + gap, 360 - gap);
        }
    }

    // CircularIndeterminateAnimatorDelegate: a constant turn, the head grows the arc and the tail shrinks it
    private void placeIndeterminate(double millis) {
        double turn = ROTATION_DEGREES * millis / Motion.CIRCULAR_INDETERMINATE.toMillis();
        double head = turn;
        double tail = turn + TAIL_OFFSET_DEGREES;
        for (int i = 0; i < EXPAND_DELAYS_MILLIS.length; i++) {
            head += EXTRA_DEGREES * ease(millis, EXPAND_DELAYS_MILLIS[i]);
            tail += EXTRA_DEGREES * ease(millis, COLLAPSE_DELAYS_MILLIS[i]);
        }
        setArc(indicator, tail, head);
    }

    private static double ease(double millis, double delay) {
        double fraction = Math.clamp((millis - delay) / EXTEND_MILLIS, 0, 1);
        return Motion.FAST_OUT_SLOW_IN.interpolate(0.0, 1.0, fraction);
    }

    // clockwise from the top, hidden when empty
    private static void setArc(Arc arc, double fromDegrees, double toDegrees) {
        arc.setVisible(toDegrees > fromDegrees);
        arc.setStartAngle(90 - fromDegrees);
        arc.setLength(fromDegrees - toDegrees);
    }

    private final Arc track = new Arc();
    private final Arc indicator = new Arc();
    private final ProgressLoop loop;

    // Material 3's 4 dp between the indicator and the track
    private static final double GAP = 4;
    private static final double ROTATION_DEGREES = 1520;
    private static final double EXTRA_DEGREES = 250;
    private static final double TAIL_OFFSET_DEGREES = -20;
    private static final double EXTEND_MILLIS = 667;
    private static final double[] EXPAND_DELAYS_MILLIS = {0, 1350, 2700, 4050};
    private static final double[] COLLAPSE_DELAYS_MILLIS = {667, 2017, 3367, 4717};
    // three quarters open at the bottom, not starting at the top like a progress
    private static final double STILL_TAIL = 225;
    private static final double STILL_HEAD = 495;

}
