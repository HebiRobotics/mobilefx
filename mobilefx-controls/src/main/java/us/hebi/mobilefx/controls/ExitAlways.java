package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.InvalidationListener;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/**
 * Material 3's exitAlways scroll behavior of a bar at the bottom, as Compose's exitAlwaysScrollBehavior (AppBar.kt,
 * androidx-main 80e15268 of 2026-09-25): the bar hides with the finger as the page scrolls down and shows again with
 * it on any scroll up, and at rest shows or hides whole, whichever is nearer, after going on with a fling that the
 * page's end stopped. For {@link BottomAppBar}, the shell's navigation bar and {@link FloatingToolbar}.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
final class ExitAlways {

    /**
     * @param bar   whose height it hides
     * @param exits whether the bar follows the scroll right now
     * @param moved after a change of the offset
     */
    ExitAlways(Region bar, BooleanSupplier exits, Runnable moved) {
        this(bar, bar::getHeight, Motion.Token.FAST_SPATIAL, exits, moved);
    }

    /**
     * @param distance [px] that it hides, the bar's height for a bar at the bottom
     * @param snapping the spring to the nearer end, the fast spatial one for a bar at the bottom
     */
    ExitAlways(Region bar, DoubleSupplier distance, Motion.Token snapping, BooleanSupplier exits, Runnable moved) {
        this.bar = bar;
        this.distance = distance;
        this.snapping = snapping;
        this.exits = exits;
        this.moved = moved;
    }

    // The page's ScrollPane that the bar follows, null for none. Another one starts with the bar shown.
    void follow(ScrollPane scroll) {
        if (scroll == this.scroll) {
            return;
        }
        if (this.scroll != null) {
            this.scroll.vvalueProperty().removeListener(scrolled);
            this.scroll.viewportBoundsProperty().removeListener(rangeChanged);
        }
        fling.stop();
        snap.stop();
        this.scroll = scroll;
        if (scroll != null) {
            scrollOffset = Scrolling.getOffset(scroll);
            scroll.vvalueProperty().addListener(scrolled);
            // a new range moves the pixels without a scroll
            scroll.viewportBoundsProperty().addListener(rangeChanged);
        }
        setHeightOffset(0);
    }

    ScrollPane getScroll() {
        return scroll;
    }

    // Compose's settleAppBarBottom once the page is done: the bar alone goes on with the speed that a fling had left
    // where the page's end stopped it, on Android's fling spline, and snaps from where that ends
    void settle(double velocity) {
        if (!isPartWay()) {
            return;
        }
        double way = -Motion.SCROLL_SPLINE.distance(velocity);
        if (Math.abs(velocity) <= 1 || way == 0) {
            snapBar();
        } else if (!Motion.isOn(bar)) {
            setHeightOffset(heightOffset + way);
            snapBar();
        } else {
            fling.start(way);
        }
    }

    // the bar to its nearer end on BottomAppBarDefaults.snapAnimationSpec, the scheme's fast spatial spring, or the
    // given one, which the Views scheme takes from the standard one
    private void snapBar() {
        if (!isPartWay()) {
            return;
        }
        double to = -heightOffset / distance.getAsDouble() < SNAP_FRACTION ? 0 : -distance.getAsDouble();
        if (!Motion.isOn(bar)) {
            setHeightOffset(to);
            return;
        }
        var scheme = scroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getScheme() : MobileTheme.AndroidMotion.STANDARD;
        var spring = snapping.spring(scheme == MobileTheme.AndroidMotion.VIEWS
                ? MobileTheme.AndroidMotion.STANDARD : scheme, bar);
        snap.set(heightOffset);
        snap.animateTo(spring, to, 0);
    }

    // between 1 % and all of the bar hidden, which Compose's settleAppBarBottom settles
    private boolean isPartWay() {
        return exits.getAsBoolean() && -heightOffset >= SETTLE_FRACTION * distance.getAsDouble() && heightOffset > -distance.getAsDouble();
    }

    // [px] between minus the distance, the bar's whole height with the safe area's padding, and 0, as Compose's
    // BottomAppBarState.heightOffset, whose limit is the bar's measured height
    private void setHeightOffset(double offset) {
        boolean follows = exits.getAsBoolean() && scroll != null && scroll.getSkin() instanceof ScrollingScrollPaneSkin;
        double clamped = follows ? Math.min(0, Math.max(offset, -distance.getAsDouble())) : 0;
        if (clamped != heightOffset) {
            heightOffset = clamped;
            moved.run();
        }
    }

    // within the bar's new height or behavior
    void clamp() {
        setHeightOffset(heightOffset);
    }

    double getHeightOffset() {
        return heightOffset;
    }

    // The bar alone along a way on Android's fling spline, until the way is over or the bar stops at an end, then it
    // snaps, as TopAppBar's
    final class Fling extends Transition {

        Fling() {
            setInterpolator(Interpolator.LINEAR);
        }

        /**
         * @param way [px] for the bar's offset, negative hides
         */
        void start(double way) {
            this.way = way;
            done = 0;
            setCycleDuration(Duration.seconds(Motion.SCROLL_SPLINE.seconds(way)));
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            double at = Motion.SCROLL_SPLINE.position(way, fraction * getCycleDuration().toSeconds());
            double before = heightOffset;
            setHeightOffset(heightOffset + at - done);
            // as Compose's, which cancels once the bar takes half a pixel less than the step
            boolean stopped = Math.abs(at - done - (heightOffset - before)) > 0.5;
            done = at;
            if (stopped || fraction >= 1) {
                stop();
                snapBar();
            }
        }

        private double way;
        private double done;

    }

    private final Region bar;
    private final DoubleSupplier distance;
    private final Motion.Token snapping;
    private final BooleanSupplier exits;
    private final Runnable moved;
    private ScrollPane scroll;
    // [px] of the scroll, as of the last change
    private double scrollOffset;
    private double heightOffset;
    final Fling fling = new Fling();
    final SpringTransition snap = new SpringTransition(SNAP_PRECISION, this::setHeightOffset);
    private final InvalidationListener scrolled = obs -> {
        // the content takes the bar along again
        fling.stop();
        snap.stop();
        double down = Scrolling.getOffset(scroll) - scrollOffset;
        scrollOffset += down;
        setHeightOffset(heightOffset - down);
    };
    private final InvalidationListener rangeChanged = obs -> scrollOffset = Scrolling.getOffset(scroll);

    // of the bar hidden from which it hides at rest, Compose's collapsedFraction
    private static final double SNAP_FRACTION = 0.5;
    // of the bar hidden below which it counts as shown, Compose's collapsedFraction
    private static final double SETTLE_FRACTION = 0.01;
    // [px]
    private static final double SNAP_PRECISION = 0.5;

}
