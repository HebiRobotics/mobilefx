package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Arrays;

/**
 * Shows a ProgressBar as a bar ("bar") up to the progress, a gap, and a track ("track") with a stop dot ("stop") at the
 * end. If the progress is indeterminate, two bars run across. The timing is the one of LinearProgressIndicator in
 * Compose with the standard and expressive schemes, and the one of LinearProgressIndicator in Material Components 1.13
 * with the Views scheme.
 * <p>
 * Similar to the linear progress indicator in Material 3.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialProgressBarSkin extends ProgressSkin<ProgressBar> {

    public MaterialProgressBarSkin(ProgressBar control) {
        super(control, Motion.LINEAR_INDETERMINATE);
        // When the skin changes, Control keeps the parts of the old skin. This replaces them.
        getChildren().clear();
        for (int i = 0; i < tracks.length; i++) {
            tracks[i] = addPart("track");
        }
        for (int i = 0; i < bars.length; i++) {
            bars[i] = addPart("bar");
        }
        stop = addPart("stop");
        loop.setCycle(getCycleDuration());
        registerChangeListener(motionSchemeProperty(), obs -> loop.setCycle(getCycleDuration()));
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + PREF_WIDTH + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Skins.computeHeight(tracks[0]) + bottomInset;
    }

    @Override
    void placeParts() {
        var control = getSkinnable();
        double x = control.snappedLeftInset();
        double width = control.getWidth() - x - control.snappedRightInset();
        double thickness = snapSizeY(Skins.computeHeight(tracks[0]));
        double y = snapPositionY(control.snappedTopInset()
                + (control.getHeight() - control.snappedTopInset() - control.snappedBottomInset() - thickness) / 2);
        Arrays.fill(ends, 0);
        boolean indeterminate = control.isIndeterminate();
        if (indeterminate && loop.isRunning()) {
            updateEnds(loop.getFraction() * getCycleDuration().toMillis(), width);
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
        double dot = Skins.computeWidth(stop);
        place(stop, x + width - (thickness + dot) / 2, y + (thickness - dot) / 2, dot, dot);
        stop.setVisible(!indeterminate && rest >= thickness);
    }

    // places a part from x along the track, or hides it if it is empty
    private void place(Region part, double x, double y, double width, double height) {
        part.setVisible(width > 0);
        part.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(Math.max(0, width)), snapSizeY(height));
    }

    private Region addPart(String styleClass) {
        var part = new Region();
        part.getStyleClass().add(styleClass);
        part.setManaged(false);
        getChildren().add(part);
        return part;
    }

    // computes the ends of the bars at a time in the cycle
    void updateEnds(double millis, double width) {
        boolean compose = isCompose();
        for (int i = 0; i < ends.length; i++) {
            ends[i] = width * (compose
                    ? ease(millis, COMPOSE_DELAYS_MILLIS[i], COMPOSE_DURATIONS_MILLIS[i], Motion.EXIT)
                    : ease(millis, DELAYS_MILLIS[i], DURATIONS_MILLIS[i], Motion.FAST_OUT_SLOW_IN));
        }
    }

    boolean isCompose() {
        return getMotionScheme() != MobileTheme.AndroidMotion.VIEWS;
    }

    Duration getCycleDuration() {
        return isCompose() ? COMPOSE_CYCLE : Motion.LINEAR_INDETERMINATE;
    }

    private static double ease(double millis, double delay, double duration, Interpolator curve) {
        double fraction = Math.clamp((millis - delay) / duration, 0, 1);
        return curve.interpolate(0.0, 1.0, fraction);
    }

    // the track before, between, and after the two bars
    private final Region[] tracks = new Region[3];
    private final Region[] bars = new Region[2];
    private final Region stop;
    // the start and the end of each bar, from the left end of the track
    final double[] ends = new double[4];

    // the width of ProgressBarSkin, since the bar usually fills the row
    private static final double PREF_WIDTH = 100;
    // 4 dp between a bar and the track (LinearProgressIndicatorTokens.TrackActiveSpace in Compose)
    private static final double GAP = 4;
    // LinearIndeterminateDisjointAnimatorDelegate in Material Components, for the Views scheme. The order is the tail
    // and the head of the second bar, then the tail and the head of the first bar. FastOutSlowIn approximates the path
    // interpolators.
    private static final double[] DELAYS_MILLIS = {1267, 1000, 333, 0};
    private static final double[] DURATIONS_MILLIS = {533, 567, 850, 750};
    // LinearAnimationDuration in Compose and the timing of the two lines, each with EasingEmphasizedAccelerate. The
    // order is the tail and the head of the second line, then the tail and the head of the first line.
    private static final Duration COMPOSE_CYCLE = Duration.millis(1750);
    private static final double[] COMPOSE_DELAYS_MILLIS = {900, 650, 250, 0};
    private static final double[] COMPOSE_DURATIONS_MILLIS = {850, 850, 1000, 1000};

}
