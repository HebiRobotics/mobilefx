package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/**
 * Material 3's exitAlways scroll behavior of a bar at the bottom, as Compose's exitAlwaysScrollBehavior (AppBar.kt,
 * androidx-main 80e15268 of 2026-09-25). The bar hides with the finger as the page scrolls down, and shows again with
 * the finger on any scroll up. At rest it shows or hides whole, whichever is nearer, after following a fling until the
 * page's end stopped it. For {@link BottomAppBar}, the shell's navigation bar, and {@link FloatingToolbar}.
 * end stopped it. For {@link BottomAppBar}, the shell's navigation bar, and {@link FloatingToolbar}.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
final class ExitAlwaysBehavior {

    /**
     * @param bar   whose height it hides
     * @param exits whether the bar follows the scroll right now
     * @param moved after a change of the offset
     */
    ExitAlwaysBehavior(Region bar, BooleanSupplier exits, Runnable moved) {
        this(bar, bar::getHeight, Motion.Token.FAST_SPATIAL, exits, moved);
    }

    /**
     * @param distance [px] that it hides, which is the bar's height for a bar at the bottom
     * @param snapping the spring to the nearer end, which is the fast spatial one for a bar at the bottom
     */
    ExitAlwaysBehavior(Region bar, DoubleSupplier distance, Motion.Token snapping, BooleanSupplier exits, Runnable moved) {
        this.bar = bar;
        this.distance = distance;
        this.snapping = snapping;
        this.exits = exits;
        this.moved = moved;
    }

    // The page's ScrollPane that the bar follows, null for none. Another one starts with the bar shown.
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

    // Compose's settleAppBarBottom once the page is done. The bar alone keeps moving with the speed left from a fling
    // where the page's end stopped it, on Android's fling spline, and snaps from where that ends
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

    // the bar to its nearer end on BottomAppBarDefaults.snapAnimationSpec, the scheme's fast spatial spring, or on the
    // given one. The Views scheme takes it from the standard scheme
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

    // [px] between minus the distance and 0, as Compose's BottomAppBarState.heightOffset, whose limit is the bar's
    // measured height. The distance is the bar's whole height with the safe area's padding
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

    // of the bar hidden from which it hides at rest, Compose's collapsedFraction
    private static final double SNAP_FRACTION = 0.5;
    // of the bar hidden below which it counts as shown, Compose's collapsedFraction
    private static final double SETTLE_FRACTION = 0.01;
    // [px]
    private static final double SNAP_PRECISION = 0.5;

}
