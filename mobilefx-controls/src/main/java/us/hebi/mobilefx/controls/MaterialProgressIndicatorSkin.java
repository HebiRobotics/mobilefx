package us.hebi.mobilefx.controls;

import javafx.scene.control.ProgressIndicator;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Shows a known progress as an arc ("indicator") clockwise from the top, and the rest of the circle as the track
 * ("track"). If the progress is indeterminate, the arc turns while it grows and shrinks, as with
 * CircularProgressIndicator in Compose. With the Views scheme the head runs ahead and the tail catches up, as with
 * CircularProgressIndicator in Material Components 1.13.
 * <p>
 * Similar to the circular progress indicator in Material 3.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressIndicator.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialProgressIndicatorSkin extends ProgressSkin<ProgressIndicator> {

    public MaterialProgressIndicatorSkin(ProgressIndicator control) {
        super(control, Motion.CIRCULAR_INDETERMINATE);
        track.getStyleClass().add("track");
        indicator.getStyleClass().add("indicator");
        for (Arc arc : new Arc[]{track, indicator}) {
            arc.setType(ArcType.OPEN);
            arc.setManaged(false);
        }
        // When the skin changes, Control keeps the parts of the old skin. This replaces them.
        getChildren().setAll(track, indicator);
        loop.setCycle(getCycleDuration());
        registerChangeListener(motionSchemeProperty(), obs -> loop.setCycle(getCycleDuration()));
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
    void placeParts() {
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
            if (loop.isRunning() && isCompose()) {
                placeCompose(loop.getFraction() * COMPOSE_CYCLE.toMillis());
            } else if (loop.isRunning()) {
                placeIndeterminate(loop.getFraction() * Motion.CIRCULAR_INDETERMINATE.toMillis());
            } else {
                setArc(indicator, STILL_TAIL, STILL_HEAD);
            }
            return;
        }
        double degrees = Math.clamp(control.getProgress(), 0, 1) * 360;
        // the round caps extend half of the stroke width past each end
        double gap = Math.toDegrees((GAP + indicator.getStrokeWidth()) / Math.max(radius, 1));
        setArc(indicator, 0, degrees);
        if (degrees == 0) {
            setArc(track, 0, 360);
        } else {
            setArc(track, degrees + gap, 360 - gap);
        }
    }

    // CircularIndeterminateAnimatorDelegate in Material Components, for the Views scheme. The arc turns at a constant
    // speed while the head extends it and the tail shortens it.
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

    // The keyframes of Compose. The arc turns by 1080 degrees per cycle, with another quarter turn in 300 ms every
    // 1500 ms. It grows from 0.1 to 0.87 of the circle in the first half of the cycle and shrinks back in the second
    // half. In Compose the easing of a keyframe applies to the part after it, so the quarter turns and the growth are
    // linear, and only the shrinking uses EasingStandard.
    void placeCompose(double millis) {
        double turn = COMPOSE_TURN_DEGREES * millis / COMPOSE_CYCLE.toMillis();
        for (int i = 0; i < 4; i++) {
            turn += 90 * Math.clamp((millis - i * COMPOSE_QUARTER_EVERY_MILLIS) / COMPOSE_QUARTER_MILLIS, 0, 1);
        }
        double half = COMPOSE_CYCLE.toMillis() / 2;
        double sweep = millis < half
                ? COMPOSE_MIN_SWEEP + (COMPOSE_MAX_SWEEP - COMPOSE_MIN_SWEEP) * millis / half
                : Motion.STANDARD.interpolate(COMPOSE_MAX_SWEEP, COMPOSE_MIN_SWEEP, (millis - half) / half);
        setArc(indicator, turn, turn + sweep * 360);
    }

    private boolean isCompose() {
        return getMotionScheme() != MobileTheme.AndroidMotion.VIEWS;
    }

    Duration getCycleDuration() {
        return isCompose() ? COMPOSE_CYCLE : Motion.CIRCULAR_INDETERMINATE;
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

    // 4 dp between the indicator and the track (CircularProgressIndicatorTokens.TrackActiveSpace in Compose)
    private static final double GAP = 4;
    private static final double ROTATION_DEGREES = 1520;
    private static final double EXTRA_DEGREES = 250;
    private static final double TAIL_OFFSET_DEGREES = -20;
    private static final double EXTEND_MILLIS = 667;
    private static final double[] EXPAND_DELAYS_MILLIS = {0, 1350, 2700, 4050};
    private static final double[] COLLAPSE_DELAYS_MILLIS = {667, 2017, 3367, 4717};
    // The values of Compose: CircularAnimationProgressDuration, CircularGlobalRotationDegreesTarget,
    // CircularAnimationAdditionalRotationDelay and Duration, and CircularIndeterminateMinProgress and MaxProgress
    private static final Duration COMPOSE_CYCLE = Duration.millis(6000);
    private static final double COMPOSE_TURN_DEGREES = 1080;
    private static final double COMPOSE_QUARTER_EVERY_MILLIS = 1500;
    private static final double COMPOSE_QUARTER_MILLIS = 300;
    private static final double COMPOSE_MIN_SWEEP = 0.1;
    private static final double COMPOSE_MAX_SWEEP = 0.87;
    // the still frame is a three quarter circle that is open at the bottom, so it does not look like a progress from
    // the top
    private static final double STILL_TAIL = 225;
    private static final double STILL_HEAD = 495;

}
