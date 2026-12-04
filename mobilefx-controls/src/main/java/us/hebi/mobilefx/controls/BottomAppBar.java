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
 * BottomAppBar as Material 3's flexible bottom app bar. On iOS it is UIToolbar. It holds up to four actions of a page
 * at the bottom, in place of the tab bar ({@link Page#setBottomBar}). The actions spread over the bar. On Android the
 * page's FAB sits over the content above the bar, as Compose's Scaffold places it. On iOS the FAB's action is the last
 * one. The row ("items") carries the bar's height. On Android the bar's own padding is the shell's safe area.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("actions")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class BottomAppBar extends StackPane {

    /**
     * Material 3's scroll behaviors of the bottom app bar. PINNED stays. EXIT_ALWAYS hides with the finger as the page
     * scrolls down, and shows again with it on any scroll up. At rest it shows or hides whole, whichever is nearer, as
     * Compose's exitAlwaysScrollBehavior (AppBar.kt, androidx-main 80e15268 of 2026-09-25), after following a fling
     * until the page's end stopped it. iOS keeps UIToolbar pinned.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ScrollBehavior {PINNED, EXIT_ALWAYS}

    public BottomAppBar() {
        getStyleClass().add("bottom-app-bar");
        items.getStyleClass().add("items");
        // only what the theme draws of it. The page takes the touches beside and below UIToolbar's discs
        setPickOnBounds(false);
        items.setPickOnBounds(false);
        getChildren().add(items);
        actions.addListener((ListChangeListener<Node>) change -> rebuild());
        scrollBehavior.addListener(obs -> {
            exit.clamp();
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

    // the FAB, shown on iOS as the toolbar's last item. It moves along with Material's bar as the bar exits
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
            fab.setTranslateY(toolbar || !isVisible() ? 0 : -exit.getHeightOffset());
        }
    }

    /**
     * Only for a page whose content is a ScrollPane with the theme's skin, also in a PullToRefresh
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
     * @param toolbar true for UIToolbar with the FAB's action as its last item, false for Material's bar, whose FAB
     *                stays over the content
     */
    void arrange(boolean toolbar) {
        if (this.toolbar != toolbar) {
            this.toolbar = toolbar;
            rebuild();
            exit.clamp();
        }
    }

    // Material's EXIT_ALWAYS bar, which floats over the end of the page, so the page runs on under it into the room
    // it leaves
    boolean exits() {
        return !toolbar && getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS;
    }

    // The page's ScrollPane followed by EXIT_ALWAYS, set once by the shell. Null once the bar left the page
    void exitWith(ScrollPane scroll) {
        if (exit.getScroll() != null) {
            if (scroll != null) {
                return;
            }
            Scrolling.removeBarSettle(exit.getScroll(), this);
        }
        exit.follow(scroll);
        settleWith();
    }

    private void settleWith() {
        if (exit.getScroll() == null) {
            return;
        }
        if (getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS) {
            Scrolling.install(exit.getScroll()).onBarSettle(this, this::settle);
        } else {
            Scrolling.removeBarSettle(exit.getScroll(), this);
        }
    }

    void settle(double velocity) {
        exit.settle(velocity);
    }

    // the bar moves down off the screen with its FAB, and the page shows in the room it left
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

    // and the shell's layout, which puts a snackbar above the bar at its current place
    private void moved() {
        applyHeightOffset();
        requestLayout();
    }

    // within the bar's new height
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
                children.add(space());
            }
            children.add(action);
        }
        if (fab != null && toolbar) {
            children.add(space());
            children.add(fab.toolbarButton());
        }
        items.getChildren().setAll(children);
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
    private boolean toolbar;
    private final ObjectProperty<ScrollBehavior> scrollBehavior = new SimpleObjectProperty<>(this, "scrollBehavior", ScrollBehavior.PINNED);
    private final ExitAlways exit = new ExitAlways(this, this::exits, this::moved);
    private final Rectangle barClip = new Rectangle();
    // package-private for the tests, see settle
    final Animation barFling = exit.fling;
    final SpringTransition barSnap = exit.snap;

}
