package us.hebi.mobile.ui.controls;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.DefaultProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.mobile.ui.controls.motion.SpringTransition;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;

/**
 * Up to four actions of a page at the bottom, in place of the tab bar ({@link Page#setBottomBar}).
 * Material 3's bottom app bar on Android, the actions at the start and the page's FAB inset at the
 * end; a UIToolbar on iOS, the actions spread over the bar and the FAB's action as the last one. The
 * row ("items") carries the bar's height, the bar's own padding is the shell's safe area on Android.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("actions")
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class BottomAppBar extends StackPane {

    /**
     * Material 3's scroll behaviours of the bottom app bar: PINNED stays, EXIT_ALWAYS hides with the finger as the page
     * scrolls down and shows again with it on any scroll up, and at rest shows or hides whole, whichever is nearer, as
     * Compose's exitAlwaysScrollBehavior (AppBar.kt, androidx-main 80e15268 of 2026-09-25), after going on with a fling
     * that the page's end stopped. iOS keeps UIToolbar pinned.
     */
    @Reachable(condition = MobileFXML.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ScrollBehavior {PINNED, EXIT_ALWAYS}

    public BottomAppBar() {
        getStyleClass().add("bottom-app-bar");
        items.getStyleClass().add("items");
        // only what the theme draws of it, the page takes the touches beside and below UIToolbar's discs
        setPickOnBounds(false);
        items.setPickOnBounds(false);
        getChildren().add(items);
        actions.addListener((ListChangeListener<Node>) change -> rebuild());
        scrollBehavior.addListener(obs -> {
            setHeightOffset(heightOffset);
            settleWith();
        });
    }

    public BottomAppBar(Node... actions) {
        this();
        this.actions.setAll(actions);
    }

    public final ObservableList<Node> getActions() {
        return actions;
    }

    // the FAB and its iOS twin at the end, the shell shows one of them
    void setFab(FloatingActionButton fab) {
        this.fab = fab;
        rebuild();
    }

    /**
     * Only for a page whose content is a ScrollPane with the theme's skin, also in a PullToRefresh's area
     */
    public final ObjectProperty<ScrollBehavior> scrollBehaviorProperty() {
        return scrollBehavior;
    }

    public final ScrollBehavior getScrollBehavior() {
        return scrollBehavior.get();
    }

    public final void setScrollBehavior(ScrollBehavior behavior) {
        scrollBehavior.set(behavior);
    }

    /**
     * @param spread true for UIToolbar's flexible spaces between the items, false for Material's
     *               actions at the start and the FAB at the end
     */
    void arrange(boolean spread) {
        if (this.spread != spread) {
            this.spread = spread;
            rebuild();
            setHeightOffset(heightOffset);
        }
    }

    // Material's EXIT_ALWAYS bar, which floats over the end of the page so the page runs on under it into the room it
    // leaves
    boolean exits() {
        return !spread && getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS;
    }

    // The page's ScrollPane that EXIT_ALWAYS follows, once, from the shell
    void exitWith(ScrollPane scroll) {
        if (exitScroll != null) {
            return;
        }
        exitScroll = scroll;
        scrollOffset = Scrolling.getOffset(scroll);
        scroll.vvalueProperty().addListener(obs -> {
            // the content takes the bar along again
            barFling.stop();
            barSnap.stop();
            double down = Scrolling.getOffset(scroll) - scrollOffset;
            scrollOffset += down;
            setHeightOffset(heightOffset - down);
        });
        // a new range moves the pixels without a scroll
        scroll.viewportBoundsProperty().addListener(obs -> scrollOffset = Scrolling.getOffset(scroll));
        settleWith();
    }

    private void settleWith() {
        if (exitScroll != null && getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS) {
            Scrolling.install(exitScroll).onBarSettle(this::settle);
        }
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
        } else if (!Motion.isOn(this)) {
            setHeightOffset(heightOffset + way);
            snapBar();
        } else {
            barFling.start(way);
        }
    }

    // the bar to its nearer end on BottomAppBarDefaults.snapAnimationSpec, the scheme's fast spatial spring, which the
    // Views scheme takes from the standard one
    private void snapBar() {
        if (!isPartWay()) {
            return;
        }
        double to = -heightOffset / getHeight() < SNAP_FRACTION ? 0 : -getHeight();
        if (!Motion.isOn(this)) {
            setHeightOffset(to);
            return;
        }
        var scheme = exitScroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getScheme() : MobileTheme.AndroidMotion.STANDARD;
        var spring = Motion.Token.FAST_SPATIAL.spring(scheme == MobileTheme.AndroidMotion.VIEWS
                ? MobileTheme.AndroidMotion.STANDARD : scheme, this);
        barSnap.set(heightOffset);
        barSnap.animateTo(spring, to, 0);
    }

    // Material's EXIT_ALWAYS bar between 1 % and all of it hidden, which Compose's settleAppBarBottom settles
    private boolean isPartWay() {
        return exits() && -heightOffset >= SETTLE_FRACTION * getHeight() && heightOffset > -getHeight();
    }

    // [px] between minus the bar's whole height, the safe area's padding with it, and 0, as Compose's
    // BottomAppBarState.heightOffset, whose limit is the bar's measured height
    private void setHeightOffset(double offset) {
        boolean follows = exits() && exitScroll != null && exitScroll.getSkin() instanceof ScrollingScrollPaneSkin;
        double clamped = follows ? Math.min(0, Math.max(offset, -getHeight())) : 0;
        if (clamped != heightOffset) {
            heightOffset = clamped;
            applyHeightOffset();
        }
    }

    // the bar goes down off the screen, its FAB along, and the page shows on in the room it left
    private void applyHeightOffset() {
        for (Node child : getChildren()) {
            child.setTranslateY(-heightOffset);
        }
        if (heightOffset == 0) {
            setClip(null);
        } else {
            barClip.setY(-heightOffset);
            barClip.setWidth(getWidth());
            barClip.setHeight(getHeight() + heightOffset);
            setClip(barClip);
        }
    }

    double getHeightOffset() {
        return heightOffset;
    }

    // within the bar's new height
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        setHeightOffset(heightOffset);
        if (heightOffset != 0) {
            applyHeightOffset();
        }
    }

    private void rebuild() {
        var children = new ArrayList<Node>();
        for (Node action : actions) {
            if (spread && !children.isEmpty()) {
                children.add(space());
            }
            children.add(action);
        }
        if (fab != null) {
            children.add(space());
            children.add(fab);
            children.add(fab.toolbarButton());
        }
        items.getChildren().setAll(children);
    }

    // The bar alone along a way on Android's fling spline, until the way is over or the bar stops at an end, then it
    // snaps, as TopAppBar's
    final class BarFling extends Transition {

        BarFling() {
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

    private static Region space() {
        var space = new Region();
        space.setPickOnBounds(false);
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    private final HBox items = new HBox();
    private final ObservableList<Node> actions = FXCollections.observableArrayList();
    private FloatingActionButton fab;
    private boolean spread;
    private final ObjectProperty<ScrollBehavior> scrollBehavior = new SimpleObjectProperty<>(this, "scrollBehavior", ScrollBehavior.PINNED);
    private ScrollPane exitScroll;
    // [px] of exitScroll, as of the last change
    private double scrollOffset;
    private double heightOffset;
    private final Rectangle barClip = new Rectangle();
    // package-private for the tests, see settle
    final BarFling barFling = new BarFling();
    final SpringTransition barSnap = new SpringTransition(SNAP_PRECISION, this::setHeightOffset);

    // of the bar hidden from which it hides at rest, Compose's collapsedFraction
    private static final double SNAP_FRACTION = 0.5;
    // of the bar hidden below which it counts as shown, Compose's collapsedFraction
    private static final double SETTLE_FRACTION = 0.01;
    // [px]
    private static final double SNAP_PRECISION = 0.5;

}
