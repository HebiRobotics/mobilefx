package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * ProgressBar as Material 3's linear progress indicator: the bar (style class "bar") up to the
 * progress, a gap, the track ("track") with a stop dot ("stop") at its end. Indeterminate, two bars
 * run across with the timing of Compose's LinearProgressIndicator with the standard and expressive schemes,
 * of Views' LinearProgressIndicator (Material Components 1.13) with the Views scheme.
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialProgressBarSkin extends SkinBase<ProgressBar> {

    public MaterialProgressBarSkin(ProgressBar control) {
        super(control);
        // in place of the other theme's skin's parts, which Control leaves when the skin changes
        getChildren().clear();
        for (int i = 0; i < tracks.length; i++) {
            tracks[i] = part("track");
        }
        for (int i = 0; i < bars.length; i++) {
            bars[i] = part("bar");
        }
        stop = part("stop");
        registerChangeListener(control.progressProperty(), obs -> place());
        loop = new ProgressLoop(control, Motion.LINEAR_INDETERMINATE, this::place);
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
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + PREF_WIDTH + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Skins.height(tracks[0]) + bottomInset;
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
        double thickness = snapSizeY(Skins.height(tracks[0]));
        double y = snapPositionY(control.snappedTopInset()
                + (control.getHeight() - control.snappedTopInset() - control.snappedBottomInset() - thickness) / 2);
        Arrays.fill(ends, 0);
        boolean indeterminate = control.isIndeterminate();
        if (indeterminate && loop.isRunning()) {
            runningAt(loop.fraction() * cycle().toMillis(), width);
        } else if (indeterminate) {
            ends[0] = width / 3;
            ends[1] = 2 * width / 3;
        } else {
            ends[1] = Math.clamp(control.getProgress(), 0, 1) * width;
        }
        double trackFrom = 0;
        int track = 0;
        for (int i = 0; i < bars.length; i++) {
            double from = ends[2 * i];
            double to = ends[2 * i + 1];
            place(bars[i], x + from, y, to - from, thickness);
            if (to > from) {
                place(tracks[track++], x + trackFrom, y, from - GAP - trackFrom, thickness);
                trackFrom = to + GAP;
            }
        }
        double rest = width - trackFrom;
        place(tracks[track++], x + trackFrom, y, rest, thickness);
        while (track < tracks.length) {
            tracks[track++].setVisible(false);
        }
        double dot = Skins.width(stop);
        place(stop, x + width - (thickness + dot) / 2, y + (thickness - dot) / 2, dot, dot);
        stop.setVisible(!indeterminate && rest >= thickness);
    }

    // a part from x along the track, hidden when empty
    private void place(Region part, double x, double y, double width, double height) {
        part.setVisible(width > 0);
        part.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(Math.max(0, width)), snapSizeY(height));
    }

    private Region part(String styleClass) {
        var part = new Region();
        part.getStyleClass().add(styleClass);
        part.setManaged(false);
        getChildren().add(part);
        return part;
    }

    // the bars' ends this far into the cycle
    void runningAt(double millis, double width) {
        boolean compose = isCompose();
        for (int i = 0; i < ends.length; i++) {
            ends[i] = width * (compose
                    ? ease(millis, COMPOSE_DELAYS_MILLIS[i], COMPOSE_DURATIONS_MILLIS[i], Motion.EXIT)
                    : ease(millis, DELAYS_MILLIS[i], DURATIONS_MILLIS[i], Motion.FAST_OUT_SLOW_IN));
        }
    }

    boolean isCompose() {
        return scheme.get() != MobileTheme.AndroidMotion.VIEWS;
    }

    Duration cycle() {
        return isCompose() ? COMPOSE_CYCLE : Motion.LINEAR_INDETERMINATE;
    }

    private static double ease(double millis, double delay, double duration, Interpolator curve) {
        double fraction = Math.clamp((millis - delay) / duration, 0, 1);
        return curve.interpolate(0.0, 1.0, fraction);
    }

    // the track between, before and after two bars
    private final Region[] tracks = new Region[3];
    private final Region[] bars = new Region[2];
    private final Region stop;
    // from and to of each bar along the track, from its left end
    final double[] ends = new double[4];
    private final ProgressLoop loop;
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);

    // ProgressBarSkin's, the bar usually fills its row
    private static final double PREF_WIDTH = 100;
    // 4 dp between a bar and the track, Compose's LinearProgressIndicatorTokens.TrackActiveSpace
    private static final double GAP = 4;
    // Views' LinearIndeterminateDisjointAnimatorDelegate with the Views scheme, the tail and the head of the bar that comes
    // second, then of the first. Its path interpolators are approximated by FastOutSlowIn.
    private static final double[] DELAYS_MILLIS = {1267, 1000, 333, 0};
    private static final double[] DURATIONS_MILLIS = {533, 567, 850, 750};
    // Compose's LinearAnimationDuration and its lines' heads and tails in the same order: the second line's tail and
    // head, then the first's, each on EasingEmphasizedAccelerate
    private static final Duration COMPOSE_CYCLE = Duration.millis(1750);
    private static final double[] COMPOSE_DELAYS_MILLIS = {900, 650, 250, 0};
    private static final double[] COMPOSE_DURATIONS_MILLIS = {850, 850, 1000, 1000};
    private static final CssMetaData<ProgressBar, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof MaterialProgressBarSkin skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SkinBase.getClassCssMetaData());
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
