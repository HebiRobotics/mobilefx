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
 * Holds a few actions of a page in a pill that floats over the content. The items are usually IconButtons, in a row or
 * in a column (see {@link #orientationProperty()}). An optional floating action button (FAB) sits after the pill, to
 * the right or below.
 * <p>
 * IconButtons and icon-only MenuButtons use the item size and the colors of the toolbar, and other items keep the look
 * they have. The pill is as long as the items, and there is no overflow menu. Touches next to the pill and the FAB
 * reach the content below. {@link Styles#VIBRANT} selects the vibrant colors of Material 3 and has no effect on iOS.
 * <p>
 * Spacers split the items of a row into groups, and the toolbar gets the pseudo-class :grouped. A spacer is an empty
 * Region (not a Control) with {@code HBox.setHgrow(spacer, Priority.ALWAYS)}, as in a ToolBar. The hgrow has to be set
 * before the spacer is added. The groups depend on the platform:
 * <ul>
 * <li>iOS: each group is a separate capsule. The toolbar spans the available width, and the capsules start 28 pt inside
 * the ends, as in UIToolbar.</li>
 * <li>Android: the spacer is empty space inside the pill, at the preferred width</li>
 * </ul>
 * <p>
 * With {@link #expandedProperty()} set to false, the pill shrinks until only the FAB is left. On Android the FAB grows
 * to the medium size at the same time, as in Compose. The {@link Page#floatingToolbarProperty() toolbar of a page} can
 * also leave the screen as the page scrolls, see {@link #scrollBehaviorProperty()}.
 * <p>
 * This is a ToolBar with a different skin and the style class "floating-toolbar". Similar to HorizontalFloatingToolbar
 * and VerticalFloatingToolbar in Compose, and to the floating bar of UIToolbar in iOS 26 (_UIFloatingBarContainerView,
 * with one glass capsule per item group).
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
@Reachable(condition = MobileFxml.class, classes = Orientation.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
public class FloatingToolbar extends ToolBar {

    /**
     * How the toolbar of a page reacts to scrolling, as in Material 3. On iOS the toolbar always stays in place.
     * <ul>
     * <li>PINNED: the toolbar stays in place</li>
     * <li>EXIT_ALWAYS: the toolbar moves down off the screen with the finger as the page scrolls down, and comes back
     * with the finger on any scroll up. At rest the toolbar is either completely shown or completely hidden, whichever
     * is closer. If the end of the page stops a fling, the toolbar continues with the remaining speed first.</li>
     * </ul>
     * <p>
     * Similar to exitAlwaysScrollBehavior in Compose.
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
     * The floating action button (FAB) after the items, null for none. A toolbar with a FAB has the pseudo-class
     * :has-fab.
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
     * False shrinks the items into the FAB and sets the pseudo-class :collapsed. Without a FAB the items stay as they
     * are. The default is true. Similar to expanded in Compose.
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
     * How the toolbar reacts when the page scrolls. The default is {@link ScrollBehavior#PINNED}.
     * {@link ScrollBehavior#EXIT_ALWAYS} only works for the toolbar of a page that scrolls with a ScrollPane, also
     * inside a PullToRefresh. The ScrollPane needs the skin of the theme.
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

    // true for the look of Material, set by the chrome of the shell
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

    // The ScrollPane of the page that EXIT_ALWAYS follows, set by the shell. Null for none, which brings the toolbar
    // back.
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

    // the size or the place may have changed, so the offset has to stay within the new distance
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
