package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableProperty;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The items of a {@link FloatingToolbar} at their preferred sizes in one pill ("container") and its FAB after it, 8 dp
 * apart as Compose's ToolbarToFabGap (FloatingToolbar.kt:1160, androidx-main 0fdef378). Spacers among the items of a
 * row split them into groups, each with a "group" region behind it. With -mobile-group-capsules, as UIToolbar's
 * floating bar, the groups are the capsules, the toolbar spans the width it is given and the spacers share what is
 * left; without it a spacer is space in the one pill at its preferred width. Collapsing narrows the pill toward the FAB
 * on the scheme's FastSpatial spring (FloatingToolbarDefaults.animationSpec, :696-699), the standard one's with the
 * Views scheme and on iOS, its items clipped inside its padding with the ones at its far end cut off (:1647-1691), so
 * that its shadow and rim stay, and takes the FAB from its min size to its max size with the same progress, as
 * Compose's goes from 56 to 80 dp (:1630). The toolbar keeps its size meanwhile: the pill's full length, the gap and
 * the FAB's min size along it, the FAB's max size across it (:1622, :1658-1662).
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
        progress.set(control.isExpanded() ? 1 : 0);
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

    // as large when collapsed, as Compose's
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = snapSizeX(container.prefWidth(-1));
        var fab = getSkinnable().getFab();
        if (fab != null) {
            width = isHorizontal() ? width + GAP + snapSizeX(fabMinWidth(fab)) : Math.max(width, snapSizeX(fabMaxWidth(fab)));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = snapSizeY(container.prefHeight(-1));
        var fab = getSkinnable().getFab();
        if (fab != null) {
            height = isHorizontal() ? Math.max(height, snapSizeY(fabMaxHeight(fab))) : height + GAP + snapSizeY(fabMinHeight(fab));
        }
        return topInset + height + bottomInset;
    }

    // as large as its items, as wide as it is given where its groups are capsules
    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return fills() ? Double.MAX_VALUE : computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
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
        if (fills()) {
            length = Math.max(length, snapSizeX(width - (fab == null ? 0 : GAP + fabMinWidth(fab))));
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

        // the FAB from its min to its max size as the toolbar collapses, unclamped as Compose's lerp
        double collapse = 1 - progress.getValue();
        double fabWidth = snapSizeX(fabMinWidth(fab) + (fabMaxWidth(fab) - fabMinWidth(fab)) * collapse);
        double fabHeight = snapSizeY(fabMinHeight(fab) + (fabMaxHeight(fab) - fabMinHeight(fab)) * collapse);
        if (fab.isResizable()) {
            fab.resize(fabWidth, fabHeight);
        }

        // the pill's end next to the FAB stays, its other end moves toward it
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
            progress.set(target);
            return;
        }
        var scheme = getMotionScheme() == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : getMotionScheme();
        progress.animateTo(Motion.Token.FAST_SPATIAL.spring(scheme, isReduced()), target);
    }

    // :control-first and :control-last while an end item is not an icon item, which the iOS capsule insets as UIToolbar's,
    // on each group with spacers, behind the items. Touches between the groups reach the content below, past the
    // spacers, which are mouse transparent while they are items.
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
                        groups.add(group(list.subList(start, i)));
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

    // the app's mouse transparency back on the spacers
    private void restoreSpacers() {
        spacers.forEach(Node::setMouseTransparent);
        spacers.clear();
    }

    private static Region group(List<Node> run) {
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

    private boolean fills() {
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

    // the theme's FAB sizes expanded (min) and collapsed (max, the pref size where it is unbounded), as Compose's
    // FabSizeRange (:1153)
    private static double fabMinWidth(Node fab) {
        return fab.isResizable() ? fab.minWidth(-1) : fab.getLayoutBounds().getWidth();
    }

    private static double fabMaxWidth(Node fab) {
        return fab.isResizable() ? Math.max(fab.minWidth(-1), bounded(fab.maxWidth(-1), fab.prefWidth(-1))) : fab.getLayoutBounds().getWidth();
    }

    private static double fabMinHeight(Node fab) {
        return fab.isResizable() ? fab.minHeight(-1) : fab.getLayoutBounds().getHeight();
    }

    private static double fabMaxHeight(Node fab) {
        return fab.isResizable() ? Math.max(fab.minHeight(-1), bounded(fab.maxHeight(-1), fab.prefHeight(-1))) : fab.getLayoutBounds().getHeight();
    }

    private static double bounded(double max, double pref) {
        return max < Double.MAX_VALUE ? max : pref;
    }

    private boolean isHorizontal() {
        return getSkinnable().getOrientation() == Orientation.HORIZONTAL;
    }

    // the items in a row or a column from its start, each centered across it, cut off at the end when it is shorter, in a
    // row each group within its region's padding and the spacers sharing the width beyond the preferred one
    private final Pane items = new Pane() {
        @Override
        protected double computePrefWidth(double height) {
            double width = 0;
            for (Node item : getManagedChildren()) {
                double itemWidth = itemWidth(item);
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
                double itemHeight = itemHeight(item);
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
                    double itemHeight = itemHeight(item);
                    layoutInArea(item, x, y, width, itemHeight, 0, Insets.EMPTY, false, false, HPos.CENTER, VPos.CENTER);
                    y += itemHeight;
                } else if (spacers.containsKey(item)) {
                    if (group != null) {
                        x = endGroup(group, groupStart, x, y, height);
                        group = null;
                    }
                    double spacerWidth = snapSizeX(itemWidth(item) + extra);
                    item.resizeRelocate(x, y, spacerWidth, height);
                    x += spacerWidth;
                } else {
                    if (group == null && next < groups.size()) {
                        group = groups.get(next++);
                        groupStart = x;
                        x += group.snappedLeftInset();
                    }
                    double itemWidth = itemWidth(item);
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

        // the preferred size within the item's min and max, as JavaFX's panes lay out
        private double itemWidth(Node item) {
            return snapSizeX(Math.max(item.minWidth(-1), Math.min(item.prefWidth(-1), item.maxWidth(-1))));
        }

        private double itemHeight(Node item) {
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
    private static final CssMetaData<FloatingToolbar, Boolean> GROUP_CAPSULES = new CssMetaData<>("-mobile-group-capsules",
            StyleConverter.getBooleanConverter(), false) {
        @Override
        public boolean isSettable(FloatingToolbar control) {
            return control.getSkin() instanceof FloatingToolbarSkin skin && !skin.groupCapsules.isBound();
        }

        @Override
        public StyleableProperty<Boolean> getStyleableProperty(FloatingToolbar control) {
            return control.getSkin() instanceof FloatingToolbarSkin skin ? skin.groupCapsules : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(MotionSkin.getClassCssMetaData());
        list.add(GROUP_CAPSULES);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
