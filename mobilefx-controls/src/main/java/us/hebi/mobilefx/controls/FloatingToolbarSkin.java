package us.hebi.mobilefx.controls;

import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * The items of a {@link FloatingToolbar} at their preferred sizes in one pill ("container") and its FAB after it,
 * 8 dp apart as Compose's ToolbarToFabGap (FloatingToolbar.kt:1160, androidx-main 0fdef378). Collapsing scales and
 * fades the pill into the FAB on the scheme's FastSpatial spring (FloatingToolbarDefaults.animationSpec, :696-699),
 * the standard one's with the Views scheme and on iOS, and takes the FAB from its size to the one the theme gives it
 * :collapsed, as Compose's goes from 56 to 80 dp with the same progress (:1630). Compose clips the pill as it narrows
 * instead of scaling it.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(condition = FloatingToolbar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class FloatingToolbarSkin extends MotionSkin<FloatingToolbar> {

    public FloatingToolbarSkin(FloatingToolbar control) {
        super(control);
        container.getStyleClass().add("container");
        Skins.cacheWhileEffect(container);
        container.getChildren().setAll(control.getItems());
        progress.set(control.isExpanded() ? 1 : 0);
        updateChildren();
        registerListChangeListener(control.getItems(), change -> container.getChildren().setAll(control.getItems()));
        registerChangeListener(control.orientationProperty(), obs -> container.requestLayout());
        registerChangeListener(control.floatingActionButtonProperty(), obs -> updateChildren());
        registerChangeListener(control.expandedProperty(), obs -> animateExpanded());
    }

    @Override
    public void dispose() {
        progress.stop();
        container.getChildren().clear();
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

    // as long when collapsed, as Compose's
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = snapSizeX(container.prefWidth(-1));
        var fab = getSkinnable().getFloatingActionButton();
        if (fab != null) {
            width = isHorizontal() ? width + GAP + fabWidth(fab) : Math.max(width, fabWidth(fab));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = snapSizeY(container.prefHeight(-1));
        var fab = getSkinnable().getFloatingActionButton();
        if (fab != null) {
            height = isHorizontal() ? Math.max(height, fabHeight(fab)) : height + GAP + fabHeight(fab);
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double length = isHorizontal() ? snapSizeX(container.prefWidth(-1)) : snapSizeY(container.prefHeight(-1));
        double thickness = isHorizontal() ? snapSizeY(container.prefHeight(-1)) : snapSizeX(container.prefWidth(-1));
        var fab = getSkinnable().getFloatingActionButton();
        if (fab == null) {
            showContainer(1, 0);
            if (isHorizontal()) {
                container.resizeRelocate(x, snapPositionY(y + (height - thickness) / 2), length, thickness);
            } else {
                container.resizeRelocate(snapPositionX(x + (width - thickness) / 2), y, thickness, length);
            }
            return;
        }
        double fabWidth = fabWidth(fab);
        double fabHeight = fabHeight(fab);
        if (fab.isResizable()) {
            fab.resize(fabWidth, fabHeight);
        }
        if (isHorizontal()) {
            double fabX = x + width - fabWidth;
            fab.relocate(snapPositionX(fabX), snapPositionY(y + (height - fabHeight) / 2));
            container.resizeRelocate(snapPositionX(fabX - GAP - length), snapPositionY(y + (height - thickness) / 2), length, thickness);
        } else {
            double fabY = y + height - fabHeight;
            fab.relocate(snapPositionX(x + (width - fabWidth) / 2), snapPositionY(fabY));
            container.resizeRelocate(snapPositionX(x + (width - thickness) / 2), snapPositionY(fabY - GAP - length), thickness, length);
        }
        showContainer(Math.clamp(progress.getValue(), 0, 1), length);
    }

    // scaled toward the FAB, its end next to the FAB stays
    private void showContainer(double scale, double length) {
        double shift = length * (1 - scale) / 2;
        container.setScaleX(scale);
        container.setScaleY(scale);
        container.setTranslateX(isHorizontal() ? shift : 0);
        container.setTranslateY(isHorizontal() ? 0 : shift);
        container.setOpacity(scale);
        container.setVisible(scale > 0);
    }

    private void animateExpanded() {
        double target = getSkinnable().isExpanded() ? 1 : 0;
        var fab = getSkinnable().getFloatingActionButton();
        fromWidth = fab == null ? 0 : fabWidth(fab);
        fromHeight = fab == null ? 0 : fabHeight(fab);
        fromProgress = progress.getValue();
        toProgress = target;
        if (fab == null || !isAnimated()) {
            progress.set(target);
            return;
        }
        var scheme = getMotionScheme() == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : getMotionScheme();
        progress.animateTo(Motion.Token.FAST_SPATIAL.spring(scheme, isReduced()), target);
    }

    private void updateChildren() {
        var fab = getSkinnable().getFloatingActionButton();
        fromWidth = 0;
        fromHeight = 0;
        if (fab == null) {
            getChildren().setAll(container);
        } else {
            getChildren().setAll(container, fab);
        }
    }

    // from its size at the change to the theme's for the new state, as far as the progress has come
    private double fabWidth(Node fab) {
        double target = fab.isResizable() ? fab.prefWidth(-1) : fab.getLayoutBounds().getWidth();
        return snapSizeX(fromWidth > 0 ? fromWidth + (target - fromWidth) * travelled() : target);
    }

    private double fabHeight(Node fab) {
        double target = fab.isResizable() ? fab.prefHeight(-1) : fab.getLayoutBounds().getHeight();
        return snapSizeY(fromHeight > 0 ? fromHeight + (target - fromHeight) * travelled() : target);
    }

    private double travelled() {
        return toProgress == fromProgress ? 1 : (progress.getValue() - fromProgress) / (toProgress - fromProgress);
    }

    private boolean isHorizontal() {
        return getSkinnable().getOrientation() == Orientation.HORIZONTAL;
    }

    // the items in a row or a column, each centered across it
    private final Pane container = new Pane() {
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
    // 1 expanded, 0 collapsed into the FAB
    private final SpringTransition progress = new SpringTransition(PRECISION, value -> getSkinnable().requestLayout());
    // [px] of the FAB at the last change of expanded, 0 for its size in the current state
    private double fromWidth;
    private double fromHeight;
    private double fromProgress;
    private double toProgress;

    // [px] Compose's ToolbarToFabGap
    private static final double GAP = 8;
    private static final double PRECISION = 0.001;

}
