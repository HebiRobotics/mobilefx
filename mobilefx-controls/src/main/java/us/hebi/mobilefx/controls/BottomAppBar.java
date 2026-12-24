package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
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
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;

/**
 * Shows up to four actions of a page at the bottom of the screen. It replaces the tab bar while the page is showing,
 * see {@link Page#setBottomAppBar}. The actions spread over the width of the bar.
 * <p>
 * On Android the FAB of the page is over the content above the bar, as in a Scaffold in Compose. On iOS the action of
 * the FAB is the last item of the bar.
 * <p>
 * The row with the style class "items" sets the height of the bar. On Android the padding of the bar itself is the safe
 * area of the shell.
 * <p>
 * Similar to the flexible bottom app bar in Material 3 and to UIToolbar in UIKit.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("actions")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class BottomAppBar extends StackPane {

    /**
     * How the bar reacts to scrolling, as in Material 3. On iOS the bar always stays in place, like UIToolbar.
     * <ul>
     * <li>PINNED: the bar stays in place</li>
     * <li>EXIT_ALWAYS: the bar moves down off the screen with the finger as the page scrolls down, and comes back with
     * the finger on any scroll up. At rest the bar is either completely shown or completely hidden, whichever is
     * closer. If the end of the page stops a fling, the bar continues with the remaining speed first.</li>
     * </ul>
     * <p>
     * Similar to exitAlwaysScrollBehavior in Compose.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ScrollBehavior {PINNED, EXIT_ALWAYS}

    public BottomAppBar() {
        getStyleClass().add("bottom-app-bar");
        items.getStyleClass().add("items");
        // only picked where the theme draws it, so the page gets the touches beside and below the discs of UIToolbar
        setPickOnBounds(false);
        items.setPickOnBounds(false);
        getChildren().add(items);
        actions.addListener((ListChangeListener<Node>) change -> rebuild());
        scrollBehavior.addListener(obs -> {
            exit.clamp();
            if (getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS) {
                addBarSettleIfNeeded();
            } else {
                removeBarSettle();
            }
        });
    }

    public BottomAppBar(Node... actions) {
        this();
        this.actions.setAll(actions);
    }

    public final ObservableList<Node> getActions() {
        return actions;
    }

    // The FAB, which iOS shows as the last item of the toolbar. On Material the FAB moves along as the bar exits.
    void setFab(FloatingActionButton fab) {
        if (this.fab != null) {
            this.fab.setTranslateY(0);
        }
        this.fab = fab;
        rebuild();
        moveFab();
    }

    // Material's FAB moves along with the bar while the bar shows, but a FAB kept without the chrome stays. Called
    // again by the chrome once it has shown or hidden the bar.
    void moveFab() {
        if (fab != null) {
            fab.setTranslateY(!material || !isVisible() ? 0 : -exit.getHeightOffset());
        }
    }

    /**
     * How the bar reacts when the page scrolls. The default is {@link ScrollBehavior#PINNED}.
     * <p>
     * {@link ScrollBehavior#EXIT_ALWAYS} only works for the bar of a page that scrolls with a ScrollPane, also inside a
     * PullToRefresh. The ScrollPane needs the skin of the theme.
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
     * @param material true for the bar of Material, where the FAB stays over the content. False for UIToolbar, where
     *                 the action of the FAB is the last item.
     */
    void setMaterial(boolean material) {
        if (this.material != material) {
            this.material = material;
            rebuild();
            exit.clamp();
        }
    }

    // Material's EXIT_ALWAYS bar floats over the end of the page, so the page is visible where the bar has moved away
    boolean isExitAlways() {
        return material && getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS;
    }

    // The ScrollPane of the page that EXIT_ALWAYS follows, set once by the shell. Null once the bar left the page.
    void setExitScroll(ScrollPane scroll) {
        if (exit.getExitScroll() != null) {
            if (scroll != null) {
                return;
            }
            removeBarSettle();
        }
        exit.setExitScroll(scroll);
        addBarSettleIfNeeded();
    }

    private void addBarSettleIfNeeded() {
        if (exit.getExitScroll() != null && getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS) {
            FingerScroller.install(exit.getExitScroll()).addBarSnapHandler(this, this::settle);
        }
    }

    private void removeBarSettle() {
        if (exit.getExitScroll() != null) {
            FingerScroller.removeBarSnapHandler(exit.getExitScroll(), this);
        }
    }

    void settle(double velocity) {
        exit.settle(velocity);
    }

    // moves the bar and the FAB down off the screen, and clips the bar so that the page shows below it
    private void applyHeightOffset() {
        double heightOffset = exit.getHeightOffset();
        for (Node child : getChildren()) {
            child.setTranslateY(-heightOffset);
        }
        moveFab();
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
        return exit.getHeightOffset();
    }

    // also requests a layout of the shell, which places a snackbar above the current position of the bar
    private void onHeightOffsetChanged() {
        applyHeightOffset();
        requestLayout();
    }

    // also limits the offset to the new height of the bar
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        exit.clamp();
        if (exit.getHeightOffset() != 0) {
            applyHeightOffset();
        }
    }

    private void rebuild() {
        var children = new ArrayList<Node>();
        for (Node action : actions) {
            if (!children.isEmpty()) {
                children.add(createSpacer());
            }
            children.add(action);
        }
        if (fab != null && !material) {
            children.add(createSpacer());
            children.add(fab.getToolbarButton());
        }
        items.getChildren().setAll(children);
    }

    private static Region createSpacer() {
        var space = new Region();
        space.setPickOnBounds(false);
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    private final HBox items = new HBox();
    private final ObservableList<Node> actions = FXCollections.observableArrayList();
    private FloatingActionButton fab;
    private boolean material = true;
    private final ObjectProperty<ScrollBehavior> scrollBehavior = new SimpleObjectProperty<>(this, "scrollBehavior", ScrollBehavior.PINNED);
    private final ExitAlwaysBehavior exit = new ExitAlwaysBehavior(this, this::isExitAlways, this::onHeightOffsetChanged);
    private final Rectangle barClip = new Rectangle();
    // package-private for the tests, see ExitAlwaysBehavior.settle
    final Animation barFling = exit.fling;
    final SpringTransition barSnap = exit.snap;

}
