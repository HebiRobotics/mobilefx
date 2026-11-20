package us.hebi.mobilefx.controls;

import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * The items of a {@link FloatingToolbar} at their preferred sizes in one pill ("container") and its FAB after it, 8 dp
 * apart as Compose's ToolbarToFabGap (FloatingToolbar.kt:1160, androidx-main 0fdef378). Collapsing narrows the pill
 * toward the FAB on the scheme's FastSpatial spring (FloatingToolbarDefaults.animationSpec, :696-699), the standard
 * one's with the Views scheme and on iOS, its items clipped inside its padding with the ones at its far end cut off
 * (:1647-1691), so that its shadow and rim stay, and takes the FAB from its min size to its max size with the same
 * progress, as Compose's goes from 56 to 80 dp (:1630). The toolbar keeps its size meanwhile: the pill's full length,
 * the gap and the FAB's min size along it, the FAB's max size across it (:1622, :1658-1662).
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
        items.getChildren().setAll(control.getItems());
        clip.widthProperty().bind(items.widthProperty());
        clip.heightProperty().bind(items.heightProperty());
        progress.set(control.isExpanded() ? 1 : 0);
        updateChildren();
        registerListChangeListener(control.getItems(), change -> items.getChildren().setAll(control.getItems()));
        registerChangeListener(control.orientationProperty(), obs -> items.requestLayout());
        registerChangeListener(control.floatingActionButtonProperty(), obs -> updateChildren());
        registerChangeListener(control.expandedProperty(), obs -> animateExpanded());
    }

    @Override
    public void dispose() {
        progress.stop();
        items.getChildren().clear();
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
        var fab = getSkinnable().getFloatingActionButton();
        if (fab != null) {
            width = isHorizontal() ? width + GAP + snapSizeX(fabMinWidth(fab)) : Math.max(width, snapSizeX(fabMaxWidth(fab)));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = snapSizeY(container.prefHeight(-1));
        var fab = getSkinnable().getFloatingActionButton();
        if (fab != null) {
            height = isHorizontal() ? Math.max(height, snapSizeY(fabMaxHeight(fab))) : height + GAP + snapSizeY(fabMinHeight(fab));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double length = isHorizontal() ? snapSizeX(container.prefWidth(-1)) : snapSizeY(container.prefHeight(-1));
        double thickness = isHorizontal() ? snapSizeY(container.prefHeight(-1)) : snapSizeX(container.prefWidth(-1));
        var fab = getSkinnable().getFloatingActionButton();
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
        if (getSkinnable().getFloatingActionButton() == null || !isAnimated()) {
            progress.set(target);
            return;
        }
        var scheme = getMotionScheme() == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : getMotionScheme();
        progress.animateTo(Motion.Token.FAST_SPATIAL.spring(scheme, isReduced()), target);
    }

    private void updateChildren() {
        var fab = getSkinnable().getFloatingActionButton();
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

    // the items in a row or a column from its start, each centered across it, cut off at the end when it is shorter
    private final Pane items = new Pane() {
        @Override
        protected double computePrefWidth(double height) {
            double width = 0;
            for (Node item : getManagedChildren()) {
                double itemWidth = itemWidth(item);
                width = isHorizontal() ? width + itemWidth : Math.max(width, itemWidth);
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
            for (Node item : getManagedChildren()) {
                if (isHorizontal()) {
                    double itemWidth = itemWidth(item);
                    layoutInArea(item, x, y, itemWidth, height, 0, Insets.EMPTY, false, false, HPos.CENTER, VPos.CENTER);
                    x += itemWidth;
                } else {
                    double itemHeight = itemHeight(item);
                    layoutInArea(item, x, y, width, itemHeight, 0, Insets.EMPTY, false, false, HPos.CENTER, VPos.CENTER);
                    y += itemHeight;
                }
            }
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
    private final Rectangle clip = new Rectangle();
    // 1 expanded, 0 collapsed into the FAB
    private final SpringTransition progress = new SpringTransition(PRECISION, value -> getSkinnable().requestLayout());

    // [px] Compose's ToolbarToFabGap
    private static final double GAP = 8;
    private static final double PRECISION = 0.001;

}
