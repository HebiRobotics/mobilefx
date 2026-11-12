package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SkinBase;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ProgressIndicator as Material 3's circular progress indicator: a known progress as an arc
 * (style class "indicator") clockwise from the top, the rest of the circle as the track ("track").
 * Indeterminate, the arc turns while it grows and shrinks, as Compose's CircularProgressIndicator with the
 * standard and expressive schemes, or while its head runs ahead and its tail catches up, as Views'
 * CircularProgressIndicator (Material Components 1.13) with the Views scheme. Public for the stylesheet, not API.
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
        // in place of the other theme's skin's parts, which Control leaves when the skin changes
        getChildren().setAll(track, indicator);
        registerChangeListener(control.progressProperty(), obs -> place());
        loop = new ProgressLoop(control, Motion.CIRCULAR_INDETERMINATE, this::place);
        registerChangeListener(scheme, obs -> loop.setCycle(cycle()));
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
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
            if (loop.isRunning() && isCompose()) {
                placeCompose(loop.fraction() * COMPOSE_CYCLE.toMillis());
            } else if (loop.isRunning()) {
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

    // Views' CircularIndeterminateAnimatorDelegate with the Views scheme: a constant turn, the head grows the arc and the tail shrinks it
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

    // Compose's keyframes: a turn of 1080 degrees in the cycle, a further quarter turn in 300 ms every 1500 ms, the arc
    // from 0.1 of the circle to 0.87 and back in two halves. Each keyframe's easing is for the part after it, so the
    // quarter turns and the growth are linear, the shrinking is on EasingStandard.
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
        return scheme.get() != MobileTheme.AndroidMotion.VIEWS;
    }

    Duration cycle() {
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
    private final ProgressLoop loop;
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);

    // 4 dp between the indicator and the track, Compose's CircularProgressIndicatorTokens.TrackActiveSpace
    private static final double GAP = 4;
    private static final double ROTATION_DEGREES = 1520;
    private static final double EXTRA_DEGREES = 250;
    private static final double TAIL_OFFSET_DEGREES = -20;
    private static final double EXTEND_MILLIS = 667;
    private static final double[] EXPAND_DELAYS_MILLIS = {0, 1350, 2700, 4050};
    private static final double[] COLLAPSE_DELAYS_MILLIS = {667, 2017, 3367, 4717};
    // Compose's CircularAnimationProgressDuration, CircularGlobalRotationDegreesTarget,
    // CircularAnimationAdditionalRotationDelay and Duration, CircularIndeterminateMinProgress and MaxProgress
    private static final Duration COMPOSE_CYCLE = Duration.millis(6000);
    private static final double COMPOSE_TURN_DEGREES = 1080;
    private static final double COMPOSE_QUARTER_EVERY_MILLIS = 1500;
    private static final double COMPOSE_QUARTER_MILLIS = 300;
    private static final double COMPOSE_MIN_SWEEP = 0.1;
    private static final double COMPOSE_MAX_SWEEP = 0.87;
    // three quarters open at the bottom, not starting at the top like a progress
    private static final double STILL_TAIL = 225;
    private static final double STILL_HEAD = 495;
    private static final CssMetaData<ProgressIndicator, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof MaterialProgressIndicatorSkin skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SkinBase.getClassCssMetaData());
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
