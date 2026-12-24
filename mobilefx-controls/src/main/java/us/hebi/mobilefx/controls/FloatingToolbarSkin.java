package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The items of a {@link FloatingToolbar} at their preferred sizes in one pill ("container") and its FAB after it, 8 dp
 * apart as Compose's ToolbarToFabGap (FloatingToolbar.kt:1160, androidx-main 0fdef378). Spacers among the items of a
 * row split them into groups, each with a "group" region behind it. With -mobile-group-capsules, as in UIToolbar's
 * floating bar, the groups are the capsules. The toolbar then spans the width it is given and the spacers share what
 * is left. Without -mobile-group-capsules a spacer is space in the one pill at its preferred width. Collapsing narrows
 * the pill toward the FAB on the scheme's FastSpatial spring (FloatingToolbarDefaults.animationSpec, :696-699), or the
 * standard scheme's with the Views scheme and on iOS. The pill's items are clipped inside its padding, and the ones at
 * its far end are cut off (:1647-1691), so the pill's shadow and rim stay. With the same progress the FAB grows from
 * its min size to its max size, as Compose's goes from 56 to 80 dp (:1630). The toolbar keeps its size meanwhile: the
 * pill's full length, the gap, and the FAB's min size along it, and the FAB's max size across it (:1622, :1658-1662).
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(condition = FloatingToolbar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class FloatingToolbarSkin extends MotionSkin<FloatingToolbar> {

    public FloatingToolbarSkin(FloatingToolbar control) {
        super(control);
        container.getStyleClass().add("container");
        items.getStyleClass().add("items");
        Skins.cacheWhileEffect(container);
        updateItems();
        clip.widthProperty().bind(items.widthProperty());
        clip.heightProperty().bind(items.heightProperty());
        progress.setValue(control.isExpanded() ? 1 : 0);
        updateChildren();
        registerListChangeListener(control.getItems(), change -> updateItems());
        registerChangeListener(control.orientationProperty(), obs -> items.requestLayout());
        registerChangeListener(control.fabProperty(), obs -> updateChildren());
        registerChangeListener(control.expandedProperty(), obs -> animateExpanded());
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        progress.stop();
        items.getChildren().clear();
        restoreSpacers();
        getSkinnable().pseudoClassStateChanged(GROUPED, false);
        super.dispose();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // as large when collapsed, as in Compose
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = snapSizeX(container.prefWidth(-1));
        var fab = getSkinnable().getFab();
        if (fab != null) {
            width = isHorizontal() ? width + GAP + snapSizeX(computeFabMinWidth(fab)) : Math.max(width, snapSizeX(computeFabMaxWidth(fab)));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = snapSizeY(container.prefHeight(-1));
        var fab = getSkinnable().getFab();
        if (fab != null) {
            height = isHorizontal() ? Math.max(height, snapSizeY(computeFabMaxHeight(fab))) : height + GAP + snapSizeY(computeFabMinHeight(fab));
        }
        return topInset + height + bottomInset;
    }

    // as large as its items, or as wide as it is given where its groups are capsules
    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return isFullWidth() ? Double.MAX_VALUE : computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double length = isHorizontal() ? snapSizeX(container.prefWidth(-1)) : snapSizeY(container.prefHeight(-1));
        double thickness = isHorizontal() ? snapSizeY(container.prefHeight(-1)) : snapSizeX(container.prefWidth(-1));
        var fab = getSkinnable().getFab();
        if (isFullWidth()) {
            length = Math.max(length, snapSizeX(width - (fab == null ? 0 : GAP + computeFabMinWidth(fab))));
        }
        if (fab == null) {
            items.setClip(null);
            container.setVisible(true);
            if (isHorizontal()) {
                container.resizeRelocate(x, snapPositionY(y + (height - thickness) / 2), length, thickness);
            } else {
                container.resizeRelocate(snapPositionX(x + (width - thickness) / 2), y, thickness, length);
            }
            return;
        }

        // the FAB from its min to its max size as the toolbar collapses, unclamped as in Compose's lerp
        double collapse = 1 - progress.getValue();
        double fabWidth = snapSizeX(computeFabMinWidth(fab) + (computeFabMaxWidth(fab) - computeFabMinWidth(fab)) * collapse);
        double fabHeight = snapSizeY(computeFabMinHeight(fab) + (computeFabMaxHeight(fab) - computeFabMinHeight(fab)) * collapse);
        if (fab.isResizable()) {
            fab.resize(fabWidth, fabHeight);
        }

        // the pill's end next to the FAB stays, and its other end moves toward it
        double shown = Math.clamp(progress.getValue(), 0, 1);
        if (isHorizontal()) {
            double pillWidth = snapSizeX(length * shown);
            fab.relocate(snapPositionX(x + width - fabWidth), snapPositionY(y + (height - fabHeight) / 2));
            container.resizeRelocate(snapPositionX(x + length - pillWidth), snapPositionY(y + (height - thickness) / 2), pillWidth, thickness);
            clipItems(shown);
        } else {
            double pillHeight = snapSizeY(length * shown);
            fab.relocate(snapPositionX(x + (width - fabWidth) / 2), snapPositionY(y + height - fabHeight));
            container.resizeRelocate(snapPositionX(x + (width - thickness) / 2), snapPositionY(y + length - pillHeight), thickness, pillHeight);
            clipItems(shown);
        }
    }

    // the items to a plain rectangle while the pill moves, gone when collapsed
    private void clipItems(double shown) {
        container.setVisible(shown > 0);
        items.setClip(shown > 0 && shown < 1 ? clip : null);
    }

    private void animateExpanded() {
        double target = getSkinnable().isExpanded() ? 1 : 0;
        if (getSkinnable().getFab() == null || !isAnimated()) {
            progress.setValue(target);
            return;
        }
        var scheme = getMotionScheme() == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : getMotionScheme();
        progress.animateTo(target, Motion.Token.FAST_SPATIAL.getSpring(scheme, isReduced()));
    }

    // :control-first and :control-last while an end item is not an icon item, which the iOS capsule insets as
    // UIToolbar's does. Set on each group with spacers, behind the items. Touches between the groups pass the spacers
    // and reach the content below, since the spacers are mouse transparent while they are items.
    private void updateItems() {
        var list = getSkinnable().getItems();
        boolean grouped = list.stream().anyMatch(FloatingToolbarSkin::isSpacer);
        restoreSpacers();
        for (Node item : list) {
            if (isSpacer(item)) {
                spacers.put(item, item.isMouseTransparent());
                item.setMouseTransparent(true);
            }
        }
        groups.clear();
        if (grouped) {
            int start = 0;
            for (int i = 0; i <= list.size(); i++) {
                if (i == list.size() || isSpacer(list.get(i))) {
                    if (i > start) {
                        groups.add(createGroup(list.subList(start, i)));
                    }
                    start = i + 1;
                }
            }
        }
        var children = new ArrayList<Node>(groups);
        children.addAll(list);
        items.getChildren().setAll(children);
        items.pseudoClassStateChanged(CONTROL_FIRST, !grouped && !list.isEmpty() && !isIconItem(list.getFirst()));
        items.pseudoClassStateChanged(CONTROL_LAST, !grouped && !list.isEmpty() && !isIconItem(list.getLast()));
        container.setPickOnBounds(!grouped);
        items.setPickOnBounds(!grouped);
        this.grouped = grouped;
        getSkinnable().pseudoClassStateChanged(GROUPED, grouped);
    }

    // restores the app's mouse transparency on the spacers
    private void restoreSpacers() {
        spacers.forEach(Node::setMouseTransparent);
        spacers.clear();
    }

    private static Region createGroup(List<Node> run) {
        var group = new Region();
        group.getStyleClass().add("group");
        group.setManaged(false);
        group.pseudoClassStateChanged(CONTROL_FIRST, !isIconItem(run.getFirst()));
        group.pseudoClassStateChanged(CONTROL_LAST, !isIconItem(run.getLast()));
        return group;
    }

    // as a JavaFX ToolBar's spacer, an empty region that grows in its HBox
    private static boolean isSpacer(Node item) {
        return item instanceof Region region && !(item instanceof Control) && region.getChildrenUnmodifiable().isEmpty()
                && HBox.getHgrow(item) == Priority.ALWAYS;
    }

    private boolean isFullWidth() {
        return grouped && groupCapsules.get() && isHorizontal();
    }

    private static boolean isIconItem(Node item) {
        var styles = item.getStyleClass();
        return styles.contains("icon-button") || styles.contains("menu-button") && styles.contains(Styles.BUTTON_ICON);
    }

    private void updateChildren() {
        var fab = getSkinnable().getFab();
        if (fab == null) {
            getChildren().setAll(container);
        } else {
            getChildren().setAll(container, fab);
        }
    }

    // The FAB has the min size next to the expanded toolbar and the max size when collapsed, both from the theme.
    // Without a max size it is the pref size. As FabSizeRange in Compose (FloatingToolbar.kt:1153, androidx-main
    // 0fdef378).
    private static double computeFabMinWidth(Node fab) {
        return fab.isResizable() ? fab.minWidth(-1) : fab.getLayoutBounds().getWidth();
    }

    private static double computeFabMaxWidth(Node fab) {
        return fab.isResizable() ? Math.max(fab.minWidth(-1), computeBoundedMax(fab.maxWidth(-1), fab.prefWidth(-1))) : fab.getLayoutBounds().getWidth();
    }

    private static double computeFabMinHeight(Node fab) {
        return fab.isResizable() ? fab.minHeight(-1) : fab.getLayoutBounds().getHeight();
    }

    private static double computeFabMaxHeight(Node fab) {
        return fab.isResizable() ? Math.max(fab.minHeight(-1), computeBoundedMax(fab.maxHeight(-1), fab.prefHeight(-1))) : fab.getLayoutBounds().getHeight();
    }

    private static double computeBoundedMax(double max, double pref) {
        return max < Double.MAX_VALUE ? max : pref;
    }

    private boolean isHorizontal() {
        return getSkinnable().getOrientation() == Orientation.HORIZONTAL;
    }

    // the items in a row or a column from the pane's start, each centered across the pane, and cut off at the end when
    // the pane is shorter. In a row each group sits within its region's padding, and the spacers share the width beyond
    // the preferred one
    private final Pane items = new Pane() {
        @Override
        protected double computePrefWidth(double height) {
            double width = 0;
            for (Node item : getManagedChildren()) {
                double itemWidth = computeItemWidth(item);
                width = isHorizontal() ? width + itemWidth : Math.max(width, itemWidth);
            }
            if (isHorizontal()) {
                for (Region group : groups) {
                    width += group.snappedLeftInset() + group.snappedRightInset();
                }
            }
            return snappedLeftInset() + width + snappedRightInset();
        }

        @Override
        protected double computePrefHeight(double width) {
            double height = 0;
            for (Node item : getManagedChildren()) {
                double itemHeight = computeItemHeight(item);
                height = isHorizontal() ? Math.max(height, itemHeight) : height + itemHeight;
            }
            return snappedTopInset() + height + snappedBottomInset();
        }

        @Override
        protected void layoutChildren() {
            double x = snappedLeftInset();
            double y = snappedTopInset();
            double width = getWidth() - x - snappedRightInset();
            double height = getHeight() - y - snappedBottomInset();
            var managed = getManagedChildren();
            long spacerCount = managed.stream().filter(spacers::containsKey).count();
            double extra = isHorizontal() && spacerCount > 0 ? Math.max(0, getWidth() - prefWidth(-1)) / spacerCount : 0;
            int next = 0;
            Region group = null;
            double groupStart = 0;
            for (Node item : managed) {
                if (!isHorizontal()) {
                    double itemHeight = computeItemHeight(item);
                    layoutInArea(item, x, y, width, itemHeight, 0, Insets.EMPTY, false, false, HPos.CENTER, VPos.CENTER);
                    y += itemHeight;
                } else if (spacers.containsKey(item)) {
                    if (group != null) {
                        x = endGroup(group, groupStart, x, y, height);
                        group = null;
                    }
                    double spacerWidth = snapSizeX(computeItemWidth(item) + extra);
                    item.resizeRelocate(x, y, spacerWidth, height);
                    x += spacerWidth;
                } else {
                    if (group == null && next < groups.size()) {
                        group = groups.get(next++);
                        groupStart = x;
                        x += group.snappedLeftInset();
                    }
                    double itemWidth = computeItemWidth(item);
                    layoutInArea(item, x, y, itemWidth, height, 0, Insets.EMPTY, false, false, HPos.CENTER, VPos.CENTER);
                    x += itemWidth;
                }
            }
            if (group != null) {
                endGroup(group, groupStart, x, y, height);
            }
        }

        // the group's region from its start to past its padding after its last item
        private double endGroup(Region group, double start, double x, double y, double height) {
            double end = x + group.snappedRightInset();
            group.resizeRelocate(start, y, end - start, height);
            return end;
        }

        // the preferred size within the min and max of the item, as in the layout panes of JavaFX
        private double computeItemWidth(Node item) {
            return snapSizeX(Math.max(item.minWidth(-1), Math.min(item.prefWidth(-1), item.maxWidth(-1))));
        }

        private double computeItemHeight(Node item) {
            return snapSizeY(Math.max(item.minHeight(-1), Math.min(item.prefHeight(-1), item.maxHeight(-1))));
        }
    };
    // the pill around the items, with its padding, background and shadow
    private final StackPane container = new StackPane(items);
    // the regions behind the groups of items that spacers split, none without spacers
    private final List<Region> groups = new ArrayList<>();
    // the spacers among the items, each with the app's mouse transparency
    private final Map<Node, Boolean> spacers = new HashMap<>();
    private boolean grouped;
    // the groups of a row as capsules of their own, the spacers as gaps
    private final StyleableBooleanProperty groupCapsules = new SimpleStyleableBooleanProperty(GROUP_CAPSULES, this, "groupCapsules", false) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    private final Rectangle clip = new Rectangle();
    // 1 expanded, 0 collapsed into the FAB
    private final SpringTransition progress = new SpringTransition(PRECISION, value -> getSkinnable().requestLayout());

    // [px] Compose's ToolbarToFabGap
    private static final double GAP = 8;
    private static final double PRECISION = 0.001;
    private static final PseudoClass CONTROL_FIRST = PseudoClass.getPseudoClass("control-first");
    private static final PseudoClass CONTROL_LAST = PseudoClass.getPseudoClass("control-last");
    private static final PseudoClass GROUPED = PseudoClass.getPseudoClass("grouped");
    private static final CssMetaData<FloatingToolbar, Boolean> GROUP_CAPSULES = Css.createBoolean("-mobile-group-capsules", false,
            control -> control.getSkin() instanceof FloatingToolbarSkin skin ? skin.groupCapsules : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(MotionSkin.getClassCssMetaData(),
            GROUP_CAPSULES);

}
