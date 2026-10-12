package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ProgressBar;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Arrays;

/**
 * ProgressBar as Material 3's linear progress indicator: the bar (style class "bar") up to the
 * progress, a gap, the track ("track") with a stop dot ("stop") at its end. Indeterminate, two bars
 * run across with the timing of Material Components 1.13.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ProgressBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialProgressBarSkin extends SkinBase<ProgressBar> {

    public MaterialProgressBarSkin(ProgressBar control) {
        super(control);
        for (int i = 0; i < tracks.length; i++) {
            tracks[i] = part("track");
        }
        for (int i = 0; i < bars.length; i++) {
            bars[i] = part("bar");
        }
        stop = part("stop");
        registerChangeListener(control.progressProperty(), obs -> place());
        loop = new ProgressLoop(control, Motion.LINEAR_INDETERMINATE, this::place);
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
        return topInset + height(tracks[0]) + bottomInset;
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
        double thickness = snapSizeY(height(tracks[0]));
        double y = snapPositionY(control.snappedTopInset()
                + (control.getHeight() - control.snappedTopInset() - control.snappedBottomInset() - thickness) / 2);
        Arrays.fill(ends, 0);
        boolean indeterminate = control.isIndeterminate();
        if (indeterminate && loop.isRunning()) {
            double millis = loop.fraction() * Motion.LINEAR_INDETERMINATE.toMillis();
            for (int i = 0; i < ends.length; i++) {
                ends[i] = width * ease(millis, DELAYS_MILLIS[i], DURATIONS_MILLIS[i]);
            }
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
        double dot = width(stop);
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

    private static double ease(double millis, double delay, double duration) {
        double fraction = Math.clamp((millis - delay) / duration, 0, 1);
        return Motion.FAST_OUT_SLOW_IN.interpolate(0.0, 1.0, fraction);
    }

    // the themes size the parts with min and max, which a pref size alone ignores
    private static double width(Region part) {
        return Math.max(part.minWidth(-1), Math.min(part.prefWidth(-1), part.maxWidth(-1)));
    }

    private static double height(Region part) {
        return Math.max(part.minHeight(-1), Math.min(part.prefHeight(-1), part.maxHeight(-1)));
    }

    // the track between, before and after two bars
    private final Region[] tracks = new Region[3];
    private final Region[] bars = new Region[2];
    private final Region stop;
    // from and to of each bar along the track, from its left end
    private final double[] ends = new double[4];
    private final ProgressLoop loop;

    // ProgressBarSkin's, the bar usually fills its row
    private static final double PREF_WIDTH = 100;
    // Material 3's 4 dp between a bar and the track
    private static final double GAP = 4;
    // LinearIndeterminateDisjointAnimatorDelegate, the tail and the head of the bar that comes second, then of
    // the first. Its path interpolators are approximated by FastOutSlowIn.
    private static final double[] DELAYS_MILLIS = {1267, 1000, 333, 0};
    private static final double[] DURATIONS_MILLIS = {533, 567, 850, 750};

}
