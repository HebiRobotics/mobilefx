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
 * Lays out the items of a {@link FloatingToolbar} at the preferred sizes in one pill ("container"), with the FAB after
 * the pill.
 * <p>
 * Spacers split the items of a row into groups, and each group has a region ("group") behind it. With
 * -mobile-group-capsules the groups are separate capsules, as in the floating bar of UIToolbar. The toolbar then spans
 * the available width, and the spacers share the remaining space. Without -mobile-group-capsules a spacer is empty
 * space inside the pill, at the preferred width.
 * <p>
 * Collapsing narrows the pill toward the FAB, and the FAB grows from the min size to the max size with the same
 * progress, e.g., from 56 to 80 dp in Compose. The items are clipped inside the padding of the pill, so the shadow and
 * the rim of the pill stay visible. The items at the far end are cut off. The toolbar keeps the same size while it
 * collapses. The length includes the full pill, the gap, and the min size of the FAB. The thickness includes the max
 * size of the FAB.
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

    // the same size when collapsed, as in Compose (FloatingToolbar.kt:1622, :1658-1662, androidx-main 0fdef378)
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

    // as wide as the items, or the available width if the groups are separate capsules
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

        // the FAB grows from the min to the max size as the toolbar collapses, unclamped as in the lerp of Compose
        // (FloatingToolbar.kt:1630, androidx-main 0fdef378)
        double collapse = 1 - progress.getValue();
        double fabWidth = snapSizeX(computeFabMinWidth(fab) + (computeFabMaxWidth(fab) - computeFabMinWidth(fab)) * collapse);
        double fabHeight = snapSizeY(computeFabMinHeight(fab) + (computeFabMaxHeight(fab) - computeFabMinHeight(fab)) * collapse);
        if (fab.isResizable()) {
            fab.resize(fabWidth, fabHeight);
        }

        // the end of the pill next to the FAB stays in place, and the other end moves toward it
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

    // Clips the items to a plain rectangle while the pill moves, and hides the pill when collapsed. As in Compose
    // (FloatingToolbar.kt:1647-1691, androidx-main 0fdef378).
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
        // The FastSpatial spring of FloatingToolbarDefaults.animationSpec (FloatingToolbar.kt:696-699, androidx-main
        // 0fdef378). The Views scheme has no springs, so it uses the one of the standard scheme. So does iOS.
        var scheme = getMotionScheme() == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : getMotionScheme();
        progress.animateTo(target, Motion.Token.FAST_SPATIAL.getSpring(scheme, isReduced()));
    }

    // Sets :control-first and :control-last if the first or last item is not an icon item, because the iOS capsule
    // needs an inset there, as in UIToolbar. With spacers each group behind the items gets the pseudo-classes instead.
    // Spacers are mouse transparent while they are items, so touches between the groups reach the content below.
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

    // restores the mouse transparency that the app set on the spacers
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

    // a spacer as in a JavaFX ToolBar, which is an empty region that grows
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

    // The items in a row or a column from the start of the pane, each centered across the pane. The items are cut off
    // at the end if the pane is shorter. In a row each group sits within the padding of the group region, and the
    // spacers share the width beyond the preferred one.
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

        // sizes the group region from the start to the end of the padding after the last item, and returns that end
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
    // the pill around the items, with the padding, the background, and the shadow
    private final StackPane container = new StackPane(items);
    // the regions behind the groups of items that spacers split, none without spacers
    private final List<Region> groups = new ArrayList<>();
    // the spacers among the items, each with the mouse transparency that the app set
    private final Map<Node, Boolean> spacers = new HashMap<>();
    private boolean grouped;
    // whether the groups of a row are separate capsules with the spacers as gaps
    private final StyleableBooleanProperty groupCapsules = new SimpleStyleableBooleanProperty(GROUP_CAPSULES, this, "groupCapsules", false) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    private final Rectangle clip = new Rectangle();
    // 1 expanded, 0 collapsed into the FAB
    private final SpringTransition progress = new SpringTransition(PRECISION, value -> getSkinnable().requestLayout());

    // [px] ToolbarToFabGap in Compose (FloatingToolbar.kt:1160, androidx-main 0fdef378)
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
