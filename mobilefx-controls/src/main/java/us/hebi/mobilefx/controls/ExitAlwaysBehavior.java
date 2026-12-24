package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/**
 * Hides a bar at the bottom as the page scrolls down. The bar moves with the finger and comes back with the finger on
 * any scroll up. At rest the bar is either completely shown or completely hidden, whichever is closer. If the end of
 * the page stops a fling, the bar continues with the remaining speed first.
 * <p>
 * Used by {@link BottomAppBar}, the navigation bar of the shell, and {@link FloatingToolbar}. Similar to
 * exitAlwaysScrollBehavior in Compose.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
final class ExitAlwaysBehavior {

    /**
     * @param bar   the bar to hide
     * @param exits whether the bar follows the scroll right now
     * @param moved runs after a change of the offset
     */
    ExitAlwaysBehavior(Region bar, BooleanSupplier exits, Runnable moved) {
        this(bar, bar::getHeight, Motion.Token.FAST_SPATIAL, exits, moved);
    }

    /**
     * @param distance [px] how far the bar moves until it is hidden, which is the height of the bar if it is at the
     *                 bottom
     * @param snapping the spring to the nearer end, which is the fast spatial one for a bar at the bottom
     */
    ExitAlwaysBehavior(Region bar, DoubleSupplier distance, Motion.Token snapping, BooleanSupplier exits, Runnable moved) {
        this.bar = bar;
        this.distance = distance;
        this.snapping = snapping;
        this.exits = exits;
        this.moved = moved;
    }

    // Sets the ScrollPane of the page that the bar follows, or null for none. A change shows the bar again.
    void setExitScroll(ScrollPane scroll) {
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
            scrollOffset = Scrolling.getVerticalOffset(scroll);
            scroll.vvalueProperty().addListener(scrolled);
            // a new range moves the pixels without a scroll
            scroll.viewportBoundsProperty().addListener(rangeChanged);
        }
        setHeightOffset(0);
    }

    ScrollPane getExitScroll() {
        return scroll;
    }

    // Compose's settleAppBarBottom (AppBar.kt, androidx-main 80e15268 of 2026-09-25), called once the page is at rest.
    // If the end of the page stopped a fling, only the bar continues with the remaining speed, on Android's fling
    // spline. The bar then snaps from the position where the fling ends.
    void settle(double velocity) {
        if (!isPartWay()) {
            return;
        }
        double way = -Motion.SCROLL_SPLINE.computeDistance(velocity);
        if (Math.abs(velocity) <= 1 || way == 0) {
            snapBar();
        } else if (!Motion.isAnimated(bar)) {
            setHeightOffset(heightOffset + way);
            snapBar();
        } else {
            fling.start(way);
        }
    }

    // Moves the bar to the nearer end with the given spring. For a bar at the bottom this is
    // BottomAppBarDefaults.snapAnimationSpec, the fast spatial spring of the scheme. The Views scheme uses the springs
    // of the standard scheme.
    private void snapBar() {
        if (!isPartWay()) {
            return;
        }
        double to = -heightOffset / distance.getAsDouble() < SNAP_FRACTION ? 0 : -distance.getAsDouble();
        if (!Motion.isAnimated(bar)) {
            setHeightOffset(to);
            return;
        }
        var scheme = scroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getScheme() : MobileTheme.AndroidMotion.STANDARD;
        var spring = snapping.getSpring(scheme == MobileTheme.AndroidMotion.VIEWS
                ? MobileTheme.AndroidMotion.STANDARD : scheme, bar);
        snap.setValue(heightOffset);
        snap.animateTo(to, spring, 0);
    }

    // between 1 % and all of the bar hidden, where Compose's settleAppBarBottom snaps the bar
    private boolean isPartWay() {
        return exits.getAsBoolean() && -heightOffset >= SETTLE_FRACTION * distance.getAsDouble() && heightOffset > -distance.getAsDouble();
    }

    // [px] between minus the distance and 0, like BottomAppBarState.heightOffset in Compose, where the limit is the
    // measured height of the bar. The distance is the whole height of the bar, including the padding for the safe area.
    private void setHeightOffset(double offset) {
        boolean follows = exits.getAsBoolean() && scroll != null && scroll.getSkin() instanceof ScrollingScrollPaneSkin;
        double clamped = follows ? Math.min(0, Math.max(offset, -distance.getAsDouble())) : 0;
        if (clamped != heightOffset) {
            heightOffset = clamped;
            moved.run();
        }
    }

    // keeps the offset within the limits after the height or the behavior of the bar has changed
    void clamp() {
        setHeightOffset(heightOffset);
    }

    double getHeightOffset() {
        return heightOffset;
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
    final BarFling fling = new BarFling(this::getHeightOffset, this::setHeightOffset, this::snapBar);
    final SpringTransition snap = new SpringTransition(SNAP_PRECISION, this::setHeightOffset);
    private final InvalidationListener scrolled = obs -> {
        // the content takes the bar along again
        fling.stop();
        snap.stop();
        double down = Scrolling.getVerticalOffset(scroll) - scrollOffset;
        scrollOffset += down;
        setHeightOffset(heightOffset - down);
    };
    private final InvalidationListener rangeChanged = obs -> scrollOffset = Scrolling.getVerticalOffset(scroll);

    // the hidden fraction of the bar from which it hides at rest, collapsedFraction in Compose
    private static final double SNAP_FRACTION = 0.5;
    // the hidden fraction below which the bar counts as shown, collapsedFraction in Compose
    private static final double SETTLE_FRACTION = 0.01;
    // [px]
    private static final double SNAP_PRECISION = 0.5;

}
