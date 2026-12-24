package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Skin;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * FloatingToolbar as Compose's HorizontalFloatingToolbar / VerticalFloatingToolbar. On iOS it is UIToolbar's floating
 * bar of iOS 26 (UIKit's _UIFloatingBarContainerView, one glass capsule per item group). It holds a few actions of a
 * page, usually IconButtons, in one pill over the content. The pill is a row, or a column by
 * {@link #orientationProperty()}, with an optional FAB after it, to the right or below. IconButtons and icon-only
 * MenuButtons take the toolbar's item size and colors, other items keep their own. A ToolBar with its own skin and the
 * style class "floating-toolbar". It has no overflow menu, and the pill is as long as its items. A spacer splits the
 * items of a row into groups and makes the toolbar :grouped. A spacer is an empty Region, not a Control, with
 * {@code HBox.setHgrow(spacer, Priority.ALWAYS)} as in a ToolBar. On iOS each group is its own capsule, and the toolbar
 * spans the width it is given, with the capsules 28 pt inside its ends as in UIToolbar. On Android the spacer is space
 * in the one pill at its preferred width. Collapsed by {@link #expandedProperty()}, the pill shrinks into the FAB and
 * leaves only the FAB. On Android the FAB meanwhile grows to the medium size, as in Compose. {@link Styles#VIBRANT}
 * takes Material 3's vibrant colors, while iOS keeps its capsule. Touches beside the pill and the FAB reach the content
 * below. A spacer's hgrow is read when it is added. A {@link Page#floatingToolbarProperty() page's} floating toolbar
 * can leave the screen as the page scrolls, by {@link #scrollBehaviorProperty()}.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
@Reachable(condition = MobileFxml.class, classes = Orientation.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
public class FloatingToolbar extends ToolBar {

    /**
     * Material 3's scroll behaviors of the floating toolbar. PINNED stays. EXIT_ALWAYS moves down off the screen with
     * the finger as the page scrolls down, and comes back with the finger on any scroll up. At rest it shows or hides
     * whole, whichever is nearer, as Compose's exitAlwaysScrollBehavior (FloatingToolbar.kt:722-735, androidx-main
     * 0fdef378), after following a fling until the page's end stopped it. iOS keeps its toolbar pinned.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ScrollBehavior {PINNED, EXIT_ALWAYS}

    public FloatingToolbar() {
        getStyleClass().add("floating-toolbar");
        setPickOnBounds(false);
        scrollBehavior.addListener(obs -> {
            exit.clamp();
            if (isExitAlways()) {
                addBarSettleIfNeeded();
            } else {
                removeBarSettle();
            }
        });
    }

    public FloatingToolbar(Node... items) {
        this();
        getItems().addAll(items);
    }

    /**
     * The FAB after the items, null for none. The toolbar is :has-fab while it has one.
     */
    public final ObjectProperty<FloatingActionButton> fabProperty() {
        return fab;
    }

    public final FloatingActionButton getFab() {
        return fab.get();
    }

    public final void setFab(FloatingActionButton value) {
        fab.set(value);
    }

    /**
     * True by default. False shrinks the items into the FAB, as Compose's expanded, and makes the toolbar :collapsed.
     * Without a FAB the items stay as they are.
     */
    public final BooleanProperty expandedProperty() {
        return expanded;
    }

    public final boolean isExpanded() {
        return expanded.get();
    }

    public final void setExpanded(boolean value) {
        expanded.set(value);
    }

    /**
     * Only for a page's floating toolbar whose content is a ScrollPane with the theme's skin, also in a PullToRefresh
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

    @Override
    protected Skin<?> createDefaultSkin() {
        return new FloatingToolbarSkin(this);
    }

    // Material's, from the shell's chrome
    void setMaterial(boolean material) {
        if (this.material != material) {
            this.material = material;
            exit.clamp();
            if (isExitAlways()) {
                addBarSettleIfNeeded();
            } else {
                removeBarSettle();
            }
        }
    }

    // The page's ScrollPane followed by EXIT_ALWAYS, set by the shell. Null for none, which brings the toolbar back
    void setExitScroll(ScrollPane scroll) {
        if (exit.getExitScroll() != null && exit.getExitScroll() != scroll) {
            removeBarSettle();
        }
        exit.setExitScroll(scroll);
        addBarSettleIfNeeded();
    }

    private void addBarSettleIfNeeded() {
        if (exit.getExitScroll() != null && isExitAlways()) {
            FingerScroller.install(exit.getExitScroll()).addBarSnapHandler(this, exit::settle);
        }
    }

    private void removeBarSettle() {
        if (exit.getExitScroll() != null) {
            FingerScroller.removeBarSnapHandler(exit.getExitScroll(), this);
        }
    }

    private boolean isExitAlways() {
        return material && getScrollBehavior() == ScrollBehavior.EXIT_ALWAYS;
    }

    // as offsetLimit in Compose, from the top of the toolbar to the bottom of the parent, including the offset from the
    // bottom
    private double computeExitDistance() {
        return getParent() instanceof Region parent ? parent.getHeight() - getLayoutY() : getHeight();
    }

    double getHeightOffset() {
        return exit.getHeightOffset();
    }

    // Moves the toolbar down off the screen without clipping, as in Compose. The layout also moves a snackbar above the
    // toolbar.
    private void onHeightOffsetChanged() {
        setTranslateY(-exit.getHeightOffset());
        requestLayout();
    }

    // within its new place
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        exit.clamp();
    }

    private final ObjectProperty<FloatingActionButton> fab = new SimpleObjectProperty<>(this, "fab") {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(HAS_FAB, get() != null);
        }
    };
    private final BooleanProperty expanded = new SimpleBooleanProperty(this, "expanded", true) {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(COLLAPSED, !get());
        }
    };

    private final ObjectProperty<ScrollBehavior> scrollBehavior = new SimpleObjectProperty<>(this, "scrollBehavior", ScrollBehavior.PINNED);
    private boolean material;
    // exitAlwaysScrollBehavior in Compose (FloatingToolbar.kt:722-735, androidx-main 0fdef378)
    private final ExitAlwaysBehavior exit = new ExitAlwaysBehavior(this, this::computeExitDistance, Motion.Token.DEFAULT_EFFECTS, this::isExitAlways, this::onHeightOffsetChanged);
    // package-private for the tests
    final SpringTransition exitSnap = exit.snap;

    private static final PseudoClass HAS_FAB = PseudoClass.getPseudoClass("has-fab");
    private static final PseudoClass COLLAPSED = PseudoClass.getPseudoClass("collapsed");

}
