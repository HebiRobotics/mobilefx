package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Transition;
import javafx.collections.FXCollections;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.Side;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.skin.TabPaneSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * TabPane skin with an indicator ("indicator") that slides to the selected tab over a track ("track") behind the tabs.
 * A press shows a ripple ("ripple").
 * <p>
 * -mobile-tab-indicator sets what the indicator covers:
 * <ul>
 * <li>label: below the label, like the primary tabs in Material 3</li>
 * <li>underline: below the whole tab, like the secondary tabs in Material 3 (style class "secondary")</li>
 * <li>tab: the whole tab, like UISegmentedControl</li>
 * </ul>
 * -mobile-tab-mode sets the width of tabs at the top:
 * <ul>
 * <li>fixed: the tabs share the width of the header, like the fixed tabs in Material 3</li>
 * <li>scrollable: each tab is as wide as the label. On Android the tabs are in a row that scrolls, with
 * -mobile-tab-scrollable-padding at both ends, and each tab including the padding is at least as wide as
 * -mobile-tab-scrollable-min-width. The selected tab scrolls to the middle, like ScrollableTabRow in Compose.</li>
 * </ul>
 * On Android a tab is selected when the finger lifts, like in TabLayout. Swiping sideways on the content moves to the
 * next or previous tab, like in ViewPager2. The indicator follows the finger, and the content changes once the finger
 * lifts. iOS has no such swipe between segments.
 * <p>
 * This class is only public for the stylesheet and is not an API for apps.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = TabPane.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class IndicatorTabPaneSkin extends TabPaneSkin {

    /**
     * The values of -mobile-tab-indicator, which sets what the indicator covers
     */
    public enum IndicatorSpan {
        LABEL,
        TAB,
        // below the whole tab, like the secondary tabs in Material 3
        UNDERLINE
    }

    /**
     * The values of -mobile-tab-mode, which sets whether the tabs share the width of the header
     */
    public enum TabMode {
        FIXED,
        SCROLLABLE
    }

    public IndicatorTabPaneSkin(TabPane control) {
        super(control);
        headerArea = (StackPane) findPart(getChildren(), "tab-header-area");
        headers = (Region) findPart(headerArea.getChildren(), "headers-region");
        tabsMenu = (Region) findPart(headerArea.getChildren(), "control-buttons-tab");
        track.getStyleClass().add("track");
        indicator.getStyleClass().add("indicator");
        Skins.cacheWhileEffect(indicator);
        for (Region part : List.of(track, indicator)) {
            part.setManaged(false);
            part.setMouseTransparent(true);
        }
        // above the background of the header and below the tabs
        headerArea.getChildren().addAll(1, List.of(track, ripple, indicator));
        headers.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        headers.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        headerArea.addEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
        registerListChangeListener(getChildren(), change -> keepTextFocusInContent());
        keepTextFocusInContent();
        registerListChangeListener(headers.getChildrenUnmodifiable(), change -> {
            labels.clear();
            styleLabels();
        });
        styleLabels();
        control.addEventFilter(MouseEvent.ANY, onSwipe);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
        target = getSelectedIndex();
        position = Math.max(0, target);
        setScene(control.getScene());
        registerChangeListener(control.sceneProperty(), obs -> setScene(control.getScene()));
        registerChangeListener(mode, obs -> control.requestLayout());
        registerChangeListener(edgePadding, obs -> control.requestLayout());
        registerChangeListener(scrollableMinWidth, obs -> control.requestLayout());
        headerArea.addEventFilter(ScrollEvent.SCROLL, onScroll);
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
        restoreWidths();
        setScene(null);
        spring.stop();
        easing.stop();
        scroll.stop();
        rowWidth = 0;
        scrollRowTo(0);
        headers.setTranslateX(0);
        headerArea.removeEventFilter(ScrollEvent.SCROLL, onScroll);
        headers.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        headers.removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        headerArea.removeEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
        for (var child : getChildren()) {
            child.removeEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
        }
        getSkinnable().removeEventFilter(MouseEvent.ANY, onSwipe);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        headerArea.getChildren().removeAll(track, ripple, indicator);
        super.dispose();
    }

    // Screen readers read tabs at the top before their content, as with TabLayout above a ViewPager. TabPaneSkin has
    // the content first.
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        Side side = getSkinnable().getSide();
        if (attribute == AccessibleAttribute.CHILDREN && (side == Side.TOP || side == Side.LEFT)) {
            var children = FXCollections.observableArrayList(getChildren());
            children.remove(headerArea);
            children.addFirst(headerArea);
            return children;
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        int count = headers.getChildrenUnmodifiable().size();
        // Only for tabs at the top. The header is rotated on other sides, so the extra room below would be at the start
        // of the pane.
        boolean top = getSkinnable().getSide() == Side.TOP && count > 0;
        boolean fixed = mode.get() == TabMode.FIXED && top;
        // scrollable tabs in Compose scroll as one row with the padding at both ends
        boolean rowScrolls = mode.get() == TabMode.SCROLLABLE && top && motion.get().isAndroid();
        if (fixed) {
            shareWidth((w - headerArea.snappedLeftInset() - headerArea.snappedRightInset()) / count);
        } else if (rowScrolls) {
            setMinimumTabWidth(scrollableMinWidth.get());
        } else {
            restoreWidths();
        }
        super.layoutChildren(x, y, w, h);
        if (fixed) {
            // If the tabs leave less than the 10 px spacer in the header, TabPaneSkin assumes that there are too many.
            // The header then shows a menu of tabs and scrolls to the selected tab. To avoid this, the header gets
            // wider by the spacer and by the menu while it shows. This part is past the edge of the pane and clipped.
            headerArea.resize(w + HEADER_SPACER + 1 + tabsMenu.prefWidth(-1), headerArea.getHeight());
        }
        // the padding at the start of the row, which also moves all tabs
        double edge = rowScrolls ? snapSizeX(edgePadding.get()) : 0;
        headers.setTranslateX(edge);
        rowWidth = rowScrolls ? snapSizeX(headerArea.snappedLeftInset() + 2 * edge + headers.prefWidth(-1) + headerArea.snappedRightInset()) : 0;
        if (rowScrolls) {
            // the header is as wide as the whole row, so TabPaneSkin never runs out of room, and it moves below the
            // clip of the pane
            headerArea.resize(Math.max(w, rowWidth) + HEADER_SPACER + 1 + tabsMenu.prefWidth(-1), headerArea.getHeight());
        }
        scrollRowTo(rowScrolls ? rowScroll : 0);
    }

    // sets the minimum width of a scrollable tab in Compose, which includes the padding
    private void setMinimumTabWidth(double tabMinWidth) {
        TabPane pane = getSkinnable();
        if (!shared) {
            shared = true;
            paneMinWidth = pane.getTabMinWidth();
            paneMaxWidth = pane.getTabMaxWidth();
        }
        var tab = (Region) headers.getChildrenUnmodifiable().getFirst();
        pane.setTabMinWidth(Math.max(paneMinWidth, snapSizeX(tabMinWidth - tab.snappedLeftInset() - tab.snappedRightInset())));
        pane.setTabMaxWidth(paneMaxWidth);
    }

    // [px] how far the header area starts left of the pane. The clip of the header area stays in place.
    private void scrollRowTo(double offset) {
        double width = getSkinnable().getWidth();
        rowScroll = Math.max(0, Math.min(rowWidth - width, offset));
        headerArea.setTranslateX(-rowScroll);
        if (headerArea.getClip() instanceof Rectangle clip) {
            clip.setX(rowScroll);
        }
    }

    // Scrolls the selected tab to the middle as far as the row allows, as in ScrollableTabRow in Compose. It uses
    // DefaultSpatial, or the curve of the indicator with the Views scheme.
    private void scrollToSelected(int index, boolean animate) {
        var tabs = headers.getChildrenUnmodifiable();
        if (rowWidth <= 0 || index < 0 || index >= tabs.size()) {
            return;
        }
        Bounds tab = headers.localToParent(tabs.get(index).getBoundsInParent());
        double target = Math.max(0, Math.min(rowWidth - getSkinnable().getWidth(), tab.getCenterX() - getSkinnable().getWidth() / 2));
        Spring material = Motion.Token.DEFAULT_SPATIAL.getSpring(scheme.get(), getSkinnable());
        if (!animate || !Motion.isAnimated(getSkinnable())) {
            scroll.setValue(target);
        } else if (material == null) {
            scroll.setValue(rowScroll);
            scroll.animateTo(target, Motion.TAB_INDICATOR, Motion.EMPHASIZED);
        } else {
            if (scroll.getStatus() != Animation.Status.RUNNING) {
                scroll.setValue(rowScroll);
            }
            scroll.animateTo(target, material);
        }
    }

    // Scrolls the row sideways, without the fling of Compose. Vertical events are left to the scroller of the page.
    private void onScroll(ScrollEvent event) {
        if (rowWidth > 0 && event.getDeltaX() != 0) {
            scroll.stop();
            scrollRowTo(rowScroll - event.getDeltaX());
            event.consume();
        }
    }

    // As the fixed tabs in Material 3 (PrimaryTabRow in Compose). The tabMinWidth and tabMaxWidth of a TabPane do not
    // include the padding.
    private void shareWidth(double tabWidth) {
        TabPane pane = getSkinnable();
        if (!shared) {
            shared = true;
            paneMinWidth = pane.getTabMinWidth();
            paneMaxWidth = pane.getTabMaxWidth();
        }
        var tab = (Region) headers.getChildrenUnmodifiable().getFirst();
        // rounded down to a pixel, so the tabs never add up to more than the header
        double width = Math.max(0, -snapSizeX(tab.snappedLeftInset() + tab.snappedRightInset() - tabWidth));
        pane.setTabMinWidth(width);
        pane.setTabMaxWidth(width);
    }

    private void restoreWidths() {
        if (shared) {
            shared = false;
            getSkinnable().setTabMinWidth(paneMinWidth);
            getSkinnable().setTabMaxWidth(paneMaxWidth);
        }
    }

    // the header area lays out the tabs without a layout of the tab pane, so the track and the indicator are updated
    // after every layout pass of the scene
    private void setScene(Scene scene) {
        if (this.scene != null) {
            this.scene.removePostLayoutPulseListener(onLayout);
        }
        this.scene = scene;
        if (scene != null) {
            scene.addPostLayoutPulseListener(onLayout);
        }
    }

    private void updateAfterLayout() {
        int selected = getSelectedIndex();
        if (selected != target) {
            target = selected;
            if (selected >= 0) {
                slideTo(selected);
            }
        }
        if (rowWidth <= 0) {
            rowTarget = -1;
        } else if (selected != rowTarget) {
            // without an animation when the row shows for the first time
            scrollToSelected(selected, rowTarget >= 0);
            rowTarget = selected;
        }
        var tabs = headers.getChildrenUnmodifiable();
        Bounds row = headers.getBoundsInParent();
        Bounds selectedSpan = selected >= 0 && selected < tabs.size() ? computeSpan(tabs.get(selected)) : null;
        if (!row.equals(placedRow) || !Objects.equals(selectedSpan, placedSpan)) {
            placedRow = row;
            placedSpan = selectedSpan;
            placeIndicator();
        }
    }

    private void slideTo(int index) {
        easing.stop();
        boolean android = motion.get().isAndroid();
        // Material's spring, null with the Views scheme
        Spring material = android ? Motion.Token.DEFAULT_SPATIAL.getSpring(scheme.get(), getSkinnable()) : null;
        if (!Motion.isAnimated(getSkinnable())) {
            spring.setValue(index);
        } else if (android && material == null) {
            spring.stop();
            from = position;
            to = index;
            easing.playFromStart();
        } else {
            // A running spring keeps the velocity. A new one starts where the curve left the indicator.
            if (spring.getStatus() != Animation.Status.RUNNING) {
                spring.setValue(position);
            }
            spring.animateTo(index, android ? material : tapped ? Motion.SEGMENT_TAP : Motion.SEGMENT);
        }
        tapped = false;
    }

    private void moveTo(double value) {
        position = value;
        placeIndicator();
    }

    // at a fractional tab index while it moves
    private void placeIndicator() {
        var tabs = headers.getChildrenUnmodifiable();
        Bounds row = headers.getBoundsInParent();
        track.resizeRelocate(snapPositionX(row.getMinX()), snapPositionY(row.getMinY()),
                snapSizeX(row.getWidth()), snapSizeY(row.getHeight()));
        indicator.setVisible(!tabs.isEmpty() && getSelectedIndex() >= 0);
        if (!indicator.isVisible()) {
            return;
        }
        double clamped = Math.max(0, Math.min(tabs.size() - 1, position));
        int index = (int) clamped;
        double fraction = clamped - index;
        Bounds a = computeSpan(tabs.get(index));
        Bounds b = computeSpan(tabs.get(Math.min(index + 1, tabs.size() - 1)));
        double minX = a.getMinX() + (b.getMinX() - a.getMinX()) * fraction;
        double maxX = a.getMaxX() + (b.getMaxX() - a.getMaxX()) * fraction;
        double minY = a.getMinY() + (b.getMinY() - a.getMinY()) * fraction;
        double maxY = a.getMaxY() + (b.getMaxY() - a.getMaxY()) * fraction;
        if (span.get() == IndicatorSpan.LABEL) {
            double width = Math.max(maxX - minX, indicator.minWidth(-1));
            double center = (minX + maxX) / 2;
            minX = center - width / 2;
            maxX = center + width / 2;
            minY = maxY - indicator.prefHeight(-1);
        } else if (span.get() == IndicatorSpan.UNDERLINE) {
            minY = maxY - indicator.prefHeight(-1);
        }
        double left = snapPositionX(minX);
        double top = snapPositionY(minY);
        indicator.resizeRelocate(left, top, snapPositionX(maxX) - left, snapPositionY(maxY) - top);
    }

    // The bounds in the header area, always with the full height of the tab. For LABEL it is only as wide as the
    // content of the label.
    private Bounds computeSpan(Node tab) {
        Bounds bounds = headers.localToParent(tab.getBoundsInParent());
        if (span.get() == IndicatorSpan.LABEL && labels.computeIfAbsent(tab, IndicatorTabPaneSkin::findLabel) instanceof Region label) {
            var content = new BoundingBox(label.snappedLeftInset(), 0,
                    label.getWidth() - label.snappedLeftInset() - label.snappedRightInset(), 0);
            Bounds text = toHeaderArea(label, content);
            return new BoundingBox(text.getMinX(), bounds.getMinY(), text.getWidth(), bounds.getHeight());
        }
        return bounds;
    }

    // uses the text role of the segmented control, which has a fixed size on iOS like in UISegmentedControl
    private void styleLabels() {
        for (Node tab : headers.getChildrenUnmodifiable()) {
            if (findLabel(tab) instanceof Region label && !label.getStyleClass().contains(TextRole.SEGMENT.getStyleClass())) {
                label.getStyleClass().add(TextRole.SEGMENT.getStyleClass());
            }
        }
    }

    private static Region findLabel(Node node) {
        if (node instanceof Region region && region.getStyleClass().contains("tab-label")) {
            return region;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (findLabel(child) instanceof Region label) {
                    return label;
                }
            }
        }
        return null;
    }

    private Bounds toHeaderArea(Node node, Bounds bounds) {
        while (node != null && node != headerArea) {
            bounds = node.localToParent(bounds);
            node = node.getParent();
        }
        return bounds;
    }

    private int getSelectedIndex() {
        var selection = getSkinnable().getSelectionModel();
        return selection == null ? -1 : selection.getSelectedIndex();
    }

    // the tab header of TabPaneSkin under the press, or null between the tabs
    private Node findTabHeader(Node node) {
        while (node != null && node.getParent() != headers) {
            node = node.getParent();
        }
        return node;
    }

    private void onMousePressed(MouseEvent event) {
        Node tab = event.getTarget() instanceof Node node ? findTabHeader(node) : null;
        if (tab == null) {
            return;
        }
        tapped = true;
        // TabLayout selects a tab when the finger lifts, but TabPaneSkin selects it at the press. The press still has
        // to go to the close button and to a drag that reorders the tabs.
        pressedTab = null;
        if (motion.get().isAndroid() && event.getButton() == MouseButton.PRIMARY
                && getSkinnable().getTabDragPolicy() != TabPane.TabDragPolicy.REORDER && !isOnCloseButton(event.getTarget(), tab)) {
            pressedTab = tab;
            pressedAt = tab.localToScene(0, 0);
            event.consume();
        }
        if (!ripple.isVisible()) {
            return;
        }
        Bounds bounds = headers.localToParent(tab.getBoundsInParent());
        ripple.cover(bounds.getWidth(), bounds.getHeight(), null);
        ripple.relocate(bounds.getMinX(), bounds.getMinY());
        var point = tab.sceneToLocal(event.getSceneX(), event.getSceneY());
        ripple.press(point.getX(), point.getY(), Motion.isAnimated(getSkinnable()));
    }

    private void onMouseReleased(MouseEvent event) {
        tapped = false;
        ripple.release(Motion.isAnimated(getSkinnable()));
        Node tab = pressedTab;
        pressedTab = null;
        // not if a scroller of the page took over the touch, or if the row scrolled and moved the tab
        if (tab != null && tab.getProperties().get(Tab.class) instanceof Tab lifted && !lifted.isDisable()
                && tab.getLayoutBounds().contains(tab.sceneToLocal(event.getSceneX(), event.getSceneY()))
                && pressedAt.distance(tab.localToScene(0, 0)) <= Gestures.TOUCH_SLOP) {
            tapped = true;
            getSkinnable().getSelectionModel().select(lifted);
        }
    }

    // TabPaneBehavior focuses the pane at a press, which would take the focus and the keyboard away from a text field.
    // Segments in UIKit and tabs in Compose keep both on a touch. The press is consumed at the header area, after the
    // tab header has selected the tab.
    private void keepTextFocus(MouseEvent event) {
        var scene = getSkinnable().getScene();
        if (event.isSynthesized() && scene != null && scene.getFocusOwner() instanceof TextInputControl) {
            event.consume();
        }
    }

    // The same for the content of each tab. A control that takes the focus on a press already has it at this point.
    private void keepTextFocusInContent() {
        for (var child : getChildren()) {
            if (child.getStyleClass().contains("tab-content-area")) {
                child.removeEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
                child.addEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
            }
        }
    }

    private static boolean isOnCloseButton(EventTarget target, Node tab) {
        for (var node = target instanceof Node n ? n : null; node != null && node != tab; node = node.getParent()) {
            if (node.getStyleClass().contains("tab-close-button")) {
                return true;
            }
        }
        return false;
    }

    /* Android's swipe between tabs on the content, never over a control that follows a finger itself */

    private void onSwipeEvent(MouseEvent event) {
        var type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            onSwipePressed(event);
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            onSwipeDragged(event);
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            onSwipeReleased(event);
        }
    }

    private void onSwipePressed(MouseEvent event) {
        pressX = Double.NaN;
        swiping = false;
        Node node = event.getTarget() instanceof Node target ? target : null;
        if (event.getButton() != MouseButton.PRIMARY || !motion.get().isAndroid() || getSelectedIndex() < 0
                || getSkinnable().getTabs().size() < 2 || isInHeaderArea(node) || Drag.isInDraggable(node)) {
            return;
        }
        pressX = event.getSceneX();
        pressY = event.getSceneY();
        finger.press(nanoTime.getAsLong(), pressX, event.isSynthesized());
    }

    private void onSwipeDragged(MouseEvent event) {
        if (Double.isNaN(pressX)) {
            return;
        }
        double sceneX = event.getSceneX();
        if (!swiping) {
            var claim = Gestures.claimHorizontal(event, this, getSkinnable(), pressX, pressY, false, 0);
            if (claim == Gestures.Claim.WAIT) {
                return;
            }
            if (claim == Gestures.Claim.YIELD) {
                // the drag belongs to the content, which scrolls
                pressX = Double.NaN;
                return;
            }
            swiping = true;
            pressX = sceneX;
            spring.stop();
            easing.stop();
            swipeFrom = getSelectedIndex();
        } else {
            event.consume();
        }
        finger.addSample(nanoTime.getAsLong(), sceneX);
        double next = swipeFrom - (sceneX - pressX) / Math.max(1, getSkinnable().getWidth());
        // only up to the next tab, as in a pager
        double neighbors = Math.max(swipeFrom - 1, Math.min(swipeFrom + 1, next));
        moveTo(Math.max(0, Math.min(getSkinnable().getTabs().size() - 1, neighbors)));
    }

    // as PagerSnapHelper: a fling moves on in the same direction, and a slower release goes to the nearest tab
    private void onSwipeReleased(MouseEvent event) {
        if (Double.isNaN(pressX)) {
            return;
        }
        pressX = Double.NaN;
        if (!swiping) {
            return;
        }
        swiping = false;
        event.consume();
        Gestures.disarm(event.getTarget(), getSkinnable());
        // [px/s] velocity of the finger, positive to the right
        double release = finger.getReleaseVelocity(nanoTime.getAsLong(), Motion.Style.ANDROID);
        double width = Math.max(1, getSkinnable().getWidth());
        int index = (int) Motion.computePageTarget(Motion.Style.ANDROID, position, -release / width, width, MIN_FLING);
        tapped = false;
        if (index != getSelectedIndex()) {
            getSkinnable().getSelectionModel().select(index);
        } else {
            slideTo(index);
        }
    }

    private void onSwipeCanceled() {
        pressedTab = null;
        if (Gestures.isCanceling(this)) {
            return;
        }
        pressX = Double.NaN;
        if (swiping) {
            swiping = false;
            slideTo(getSelectedIndex());
        }
    }

    private boolean isInHeaderArea(Node node) {
        for (; node != null && node != getSkinnable(); node = node.getParent()) {
            if (node == headerArea) {
                return true;
            }
        }
        return false;
    }

    private static Node findPart(List<Node> nodes, String styleClass) {
        return nodes.stream()
                .filter(node -> node.getStyleClass().contains(styleClass))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("TabPaneSkin has no " + styleClass));
    }

    private final StackPane headerArea;
    private final Region headers;
    private final Region tabsMenu;
    private final Region track = new Region();
    private final Region indicator = new Region();
    private final Ripple ripple = new Ripple();
    // the label of each tab header, found once
    private final Map<Node, Region> labels = new HashMap<>();
    private final Runnable onLayout = this::updateAfterLayout;
    private final EventHandler<MouseEvent> onPressed = this::onMousePressed;
    private final EventHandler<MouseEvent> onReleased = this::onMouseReleased;
    private final EventHandler<MouseEvent> onSwipe = this::onSwipeEvent;
    private final EventHandler<MouseEvent> onTextPress = this::keepTextFocus;
    private final EventHandler<Event> onCanceled = event -> onSwipeCanceled();
    private final SpringTransition spring = new SpringTransition(PRECISION, this::moveTo);
    final SpringTransition scroll = new SpringTransition(SCROLL_PRECISION, this::scrollRowTo);
    private final EventHandler<ScrollEvent> onScroll = this::onScroll;

    private final Transition easing = Motion.createTransition(Motion.TAB_INDICATOR, Motion.EMPHASIZED,
            fraction -> moveTo(this.from + (this.to - this.from) * fraction));

    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
    private final StyleableObjectProperty<IndicatorSpan> span = new SimpleStyleableObjectProperty<>(SPAN, this, "span", DEFAULT_SPAN);
    private final StyleableObjectProperty<TabMode> mode = new SimpleStyleableObjectProperty<>(MODE, this, "mode", DEFAULT_MODE);
    // [px] padding at both ends of the scrollable row on Android, and the min width of a tab in the row including the
    // padding
    private final StyleableDoubleProperty edgePadding = new SimpleStyleableDoubleProperty(EDGE_PADDING, this, "scrollablePadding", 0.0);
    private final StyleableDoubleProperty scrollableMinWidth = new SimpleStyleableDoubleProperty(SCROLLABLE_MIN_WIDTH, this, "scrollableMinWidth", 0.0);
    // the tabMinWidth and tabMaxWidth of the pane before this skin replaced them
    private boolean shared;
    private double paneMinWidth;
    private double paneMaxWidth;
    // [px] the width of the scrolling row including the padding and how far it is scrolled. The width is 0 while the
    // row does not scroll.
    private double rowWidth;
    private double rowScroll;
    // the tab that the row was last scrolled to, or -1 before the row showed
    private int rowTarget = -1;
    private Scene scene;
    // the bounds that the track and the indicator were last placed for
    private Bounds placedRow;
    private Bounds placedSpan;
    private int target;
    private double position;
    private double from;
    private double to;
    private boolean tapped;
    // the tab header where a finger went down with -mobile-motion android, and the position of that header [scene px]
    private Node pressedTab;
    private Point2D pressedAt;
    private double pressX = Double.NaN;
    private double pressY;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    private boolean swiping;
    private int swipeFrom;
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;

    // of the index, about 0.1 px of a 100 px tab
    private static final double PRECISION = 0.001;
    // [px] for the scroll position of the row
    private static final double SCROLL_PRECISION = 0.1;
    // [px/s] minimum fling velocity of RecyclerView, 50 dp/s
    private static final double MIN_FLING = 50;
    private static final IndicatorSpan DEFAULT_SPAN = Motion.ANDROID ? IndicatorSpan.LABEL : IndicatorSpan.TAB;
    private static final TabMode DEFAULT_MODE = Motion.ANDROID ? TabMode.FIXED : TabMode.SCROLLABLE;
    // [px] SPACER in TabPaneSkin
    private static final double HEADER_SPACER = 10;

    private static final CssMetaData<TabPane, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.motion : null);
    private static final CssMetaData<TabPane, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.scheme : null);
    private static final CssMetaData<TabPane, IndicatorSpan> SPAN = Css.createEnum("-mobile-tab-indicator", IndicatorSpan.class, DEFAULT_SPAN, false,
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.span : null);
    private static final CssMetaData<TabPane, TabMode> MODE = Css.createEnum("-mobile-tab-mode", TabMode.class, DEFAULT_MODE, false,
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.mode : null);
    private static final CssMetaData<TabPane, Number> EDGE_PADDING = Css.createSize("-mobile-tab-scrollable-padding", 0.0,
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.edgePadding : null);
    private static final CssMetaData<TabPane, Number> SCROLLABLE_MIN_WIDTH = Css.createSize("-mobile-tab-scrollable-min-width", 0.0,
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.scrollableMinWidth : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(TabPaneSkin.getClassCssMetaData(),
            MOTION, SCHEME, SPAN, MODE, EDGE_PADDING, SCROLLABLE_MIN_WIDTH);

}
