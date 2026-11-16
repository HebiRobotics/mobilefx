package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Transition;
import javafx.collections.FXCollections;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * TabPane's own skin with an indicator ("indicator") that slides to the selected tab over a track
 * ("track") behind the tabs: under the label for -mobile-tab-indicator label as Material 3's primary
 * tabs, under the whole tab for underline as its secondary tabs (the style class "secondary"), over the
 * whole tab for tab as UISegmentedControl. A press plays the ripple ("ripple"). On Android
 * a tab is selected when the finger lifts on it as TabLayout's, and a sideways swipe on the content goes
 * on to the next or previous tab as with ViewPager2, the indicator follows the finger and the content
 * changes once it lifts. iOS has no such swipe between segments. For -mobile-tab-mode fixed the tabs on
 * top share the header's width as Material 3's fixed tabs, for scrollable each is as wide as its label
 * on Android at least -mobile-tab-scrollable-min-width with its padding in a row that scrolls with
 * -mobile-tab-scrollable-padding at its ends and brings the selected tab to the middle, as Compose's ScrollableTabRow.
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = TabPane.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class IndicatorTabPaneSkin extends TabPaneSkin {

    /**
     * The value of -mobile-tab-indicator, what the indicator spans
     */
    public enum Span {
        LABEL,
        TAB,
        // under the whole tab, Material 3's secondary tabs
        UNDERLINE
    }

    /**
     * The value of -mobile-tab-mode, whether the tabs share the header's width
     */
    public enum Mode {
        FIXED,
        SCROLLABLE
    }

    public IndicatorTabPaneSkin(TabPane control) {
        super(control);
        headerArea = (StackPane) part(getChildren(), "tab-header-area");
        headers = (Region) part(headerArea.getChildren(), "headers-region");
        tabsMenu = (Region) part(headerArea.getChildren(), "control-buttons-tab");
        track.getStyleClass().add("track");
        indicator.getStyleClass().add("indicator");
        Skins.cacheWhileEffect(indicator);
        for (Region part : List.of(track, indicator)) {
            part.setManaged(false);
            part.setMouseTransparent(true);
        }
        // above the header's background, below the tabs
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
        target = selectedIndex();
        position = Math.max(0, target);
        follow(control.getScene());
        registerChangeListener(control.sceneProperty(), obs -> follow(control.getScene()));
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
        follow(null);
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

    // A screen reader reads tabs on top before their content, as TabLayout's above a ViewPager, TabPaneSkin has
    // the content first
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
        // on top only: the header of another side is turned, where the room below would lie at the pane's start
        boolean top = getSkinnable().getSide() == Side.TOP && count > 0;
        boolean fixed = mode.get() == Mode.FIXED && top;
        // Compose's scrollable tabs scroll as one row with the padding at both ends
        boolean rowScrolls = mode.get() == Mode.SCROLLABLE && top && motion.get() == Motion.Scheme.ANDROID;
        if (fixed) {
            shareWidth((w - headerArea.snappedLeftInset() - headerArea.snappedRightInset()) / count);
        } else if (rowScrolls) {
            widenTo(scrollableMinWidth.get());
        } else {
            restoreWidths();
        }
        super.layoutChildren(x, y, w, h);
        if (fixed) {
            // TabPaneSkin's header takes tabs that leave it less than its 10 px spacer as too many, shows its menu of
            // tabs and scrolls to the selected one. It gets that room, and the menu's while it shows, past the pane's
            // edge, where its clip ends.
            headerArea.resize(w + HEADER_SPACER + 1 + tabsMenu.prefWidth(-1), headerArea.getHeight());
        }
        // the padding at the row's ends, the tabs from after the first
        double edge = rowScrolls ? snapSizeX(edgePadding.get()) : 0;
        headers.setTranslateX(edge);
        rowWidth = rowScrolls ? snapSizeX(headerArea.snappedLeftInset() + 2 * edge + headers.prefWidth(-1) + headerArea.snappedRightInset()) : 0;
        if (rowScrolls) {
            // all of the row, which never leaves TabPaneSkin's header too little room, moved under its clip
            headerArea.resize(Math.max(w, rowWidth) + HEADER_SPACER + 1 + tabsMenu.prefWidth(-1), headerArea.getHeight());
        }
        scrollRowTo(rowScrolls ? rowScroll : 0);
    }

    // Compose's minimum width of a scrollable tab with its padding
    private void widenTo(double tabMinWidth) {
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

    // [px] of the header area left of the pane, which stays under the pane's clip
    private void scrollRowTo(double offset) {
        double width = getSkinnable().getWidth();
        rowScroll = Math.max(0, Math.min(rowWidth - width, offset));
        headerArea.setTranslateX(-rowScroll);
        if (headerArea.getClip() instanceof Rectangle clip) {
            clip.setX(rowScroll);
        }
    }

    // The selected tab to the middle as far as the row goes, as Compose's ScrollableTabRow, on its DefaultSpatial or
    // with the Views scheme as the indicator
    private void scrollToSelected(int index, boolean animate) {
        var tabs = headers.getChildrenUnmodifiable();
        if (rowWidth <= 0 || index < 0 || index >= tabs.size()) {
            return;
        }
        Bounds tab = headers.localToParent(tabs.get(index).getBoundsInParent());
        double target = Math.max(0, Math.min(rowWidth - getSkinnable().getWidth(), tab.getCenterX() - getSkinnable().getWidth() / 2));
        Spring material = Motion.Token.DEFAULT_SPATIAL.spring(scheme.get(), getSkinnable());
        if (!animate || !Motion.isOn(getSkinnable())) {
            scroll.set(target);
        } else if (material == null) {
            scroll.set(rowScroll);
            scroll.animateTo(target, Motion.TAB_INDICATOR, Motion.EMPHASIZED);
        } else {
            if (scroll.getStatus() != Animation.Status.RUNNING) {
                scroll.set(rowScroll);
            }
            scroll.animateTo(material, target);
        }
    }

    // a finger on the row scrolls it sideways, without Compose's fling, a page's scroll stays with Scrolling
    private void scrolled(ScrollEvent event) {
        if (rowWidth > 0 && event.getDeltaX() != 0) {
            scroll.stop();
            scrollRowTo(rowScroll - event.getDeltaX());
            event.consume();
        }
    }

    // Material 3's fixed tabs, Compose's PrimaryTabRow: tabMinWidth and tabMaxWidth are a tab's without its padding
    private void shareWidth(double tabWidth) {
        TabPane pane = getSkinnable();
        if (!shared) {
            shared = true;
            paneMinWidth = pane.getTabMinWidth();
            paneMaxWidth = pane.getTabMaxWidth();
        }
        var tab = (Region) headers.getChildrenUnmodifiable().getFirst();
        // down to a pixel, the tabs never add up to more than the header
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

    // the header area lays its tabs out on its own, without a layout of the tab pane, so the parts follow after every layout
    private void follow(Scene scene) {
        if (this.scene != null) {
            this.scene.removePostLayoutPulseListener(onLayout);
        }
        this.scene = scene;
        if (scene != null) {
            scene.addPostLayoutPulseListener(onLayout);
        }
    }

    private void laidOut() {
        int selected = selectedIndex();
        if (selected != target) {
            target = selected;
            if (selected >= 0) {
                slideTo(selected);
            }
        }
        if (rowWidth <= 0) {
            rowTarget = -1;
        } else if (selected != rowTarget) {
            // at once where the row shows first
            scrollToSelected(selected, rowTarget >= 0);
            rowTarget = selected;
        }
        var tabs = headers.getChildrenUnmodifiable();
        Bounds row = headers.getBoundsInParent();
        Bounds selectedSpan = selected >= 0 && selected < tabs.size() ? spanOf(tabs.get(selected)) : null;
        if (!row.equals(placedRow) || !Objects.equals(selectedSpan, placedSpan)) {
            placedRow = row;
            placedSpan = selectedSpan;
            place();
        }
    }

    private void slideTo(int index) {
        easing.stop();
        boolean android = motion.get() == Motion.Scheme.ANDROID;
        // Material's spring, null with the Views scheme
        Spring material = android ? Motion.Token.DEFAULT_SPATIAL.spring(scheme.get(), getSkinnable()) : null;
        if (!Motion.isOn(getSkinnable())) {
            spring.set(index);
        } else if (android && material == null) {
            spring.stop();
            from = position;
            to = index;
            easing.playFromStart();
        } else {
            // a running spring keeps its velocity, a new one starts where the curve left the indicator
            if (spring.getStatus() != Animation.Status.RUNNING) {
                spring.set(position);
            }
            spring.animateTo(android ? material : tapped ? Motion.SEGMENT_TAP : Motion.SEGMENT, index);
        }
        tapped = false;
    }

    private void moveTo(double value) {
        position = value;
        place();
    }

    // at a fractional tab index while it moves
    private void place() {
        var tabs = headers.getChildrenUnmodifiable();
        Bounds row = headers.getBoundsInParent();
        track.resizeRelocate(snapPositionX(row.getMinX()), snapPositionY(row.getMinY()),
                snapSizeX(row.getWidth()), snapSizeY(row.getHeight()));
        indicator.setVisible(!tabs.isEmpty() && selectedIndex() >= 0);
        if (!indicator.isVisible()) {
            return;
        }
        double clamped = Math.max(0, Math.min(tabs.size() - 1, position));
        int index = (int) clamped;
        double fraction = clamped - index;
        Bounds a = spanOf(tabs.get(index));
        Bounds b = spanOf(tabs.get(Math.min(index + 1, tabs.size() - 1)));
        double minX = a.getMinX() + (b.getMinX() - a.getMinX()) * fraction;
        double maxX = a.getMaxX() + (b.getMaxX() - a.getMaxX()) * fraction;
        double minY = a.getMinY() + (b.getMinY() - a.getMinY()) * fraction;
        double maxY = a.getMaxY() + (b.getMaxY() - a.getMaxY()) * fraction;
        if (span.get() == Span.LABEL) {
            double width = Math.max(maxX - minX, indicator.minWidth(-1));
            double center = (minX + maxX) / 2;
            minX = center - width / 2;
            maxX = center + width / 2;
            minY = maxY - indicator.prefHeight(-1);
        } else if (span.get() == Span.UNDERLINE) {
            minY = maxY - indicator.prefHeight(-1);
        }
        double left = snapPositionX(minX);
        double top = snapPositionY(minY);
        indicator.resizeRelocate(left, top, snapPositionX(maxX) - left, snapPositionY(maxY) - top);
    }

    // in the header area, the label's content for LABEL, its whole height either way
    private Bounds spanOf(Node tab) {
        Bounds bounds = headers.localToParent(tab.getBoundsInParent());
        if (span.get() == Span.LABEL && labels.computeIfAbsent(tab, IndicatorTabPaneSkin::labelIn) instanceof Region label) {
            var content = new BoundingBox(label.snappedLeftInset(), 0,
                    label.getWidth() - label.snappedLeftInset() - label.snappedRightInset(), 0);
            Bounds text = toHeaderArea(label, content);
            return new BoundingBox(text.getMinX(), bounds.getMinY(), text.getWidth(), bounds.getHeight());
        }
        return bounds;
    }

    // the segmented control's role, fixed on iOS like UISegmentedControl's
    private void styleLabels() {
        for (Node tab : headers.getChildrenUnmodifiable()) {
            if (labelIn(tab) instanceof Region label && !label.getStyleClass().contains(TextRole.SEGMENT.getStyleClass())) {
                label.getStyleClass().add(TextRole.SEGMENT.getStyleClass());
            }
        }
    }

    private static Region labelIn(Node node) {
        if (node instanceof Region region && region.getStyleClass().contains("tab-label")) {
            return region;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (labelIn(child) instanceof Region label) {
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

    private int selectedIndex() {
        var selection = getSkinnable().getSelectionModel();
        return selection == null ? -1 : selection.getSelectedIndex();
    }

    // the TabPaneSkin's header of the tab under the press, null between them
    private Node tabAt(Node node) {
        while (node != null && node.getParent() != headers) {
            node = node.getParent();
        }
        return node;
    }

    private void pressed(MouseEvent event) {
        Node tab = event.getTarget() instanceof Node node ? tabAt(node) : null;
        if (tab == null) {
            return;
        }
        tapped = true;
        // TabLayout selects a tab when the finger lifts on it, the stock header at the press. Its close button and a
        // drag that reorders the tabs need the press.
        pressedTab = null;
        if (motion.get() == Motion.Scheme.ANDROID && event.getButton() == MouseButton.PRIMARY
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
        ripple.press(point.getX(), point.getY(), Motion.isOn(getSkinnable()));
    }

    private void released(MouseEvent event) {
        tapped = false;
        ripple.release(Motion.isOn(getSkinnable()));
        Node tab = pressedTab;
        pressedTab = null;
        // not where a scroll of the page took the finger, nor on a tab that the strip's own scroll moved
        if (tab != null && tab.getProperties().get(Tab.class) instanceof Tab lifted && !lifted.isDisable()
                && tab.getLayoutBounds().contains(tab.sceneToLocal(event.getSceneX(), event.getSceneY()))
                && pressedAt.distance(tab.localToScene(0, 0)) <= Gestures.TOUCH_SLOP) {
            tapped = true;
            getSkinnable().getSelectionModel().select(lifted);
        }
    }

    // TabPaneBehavior focuses the pane at a press, which took the focus and the keyboard from a field, where UIKit's
    // segments and Compose's tabs leave both under a touch. The press ends at the header area, after the tab's header
    // selected it.
    private void keepTextFocus(MouseEvent event) {
        var scene = getSkinnable().getScene();
        if (event.isSynthesized() && scene != null && scene.getFocusOwner() instanceof TextInputControl) {
            event.consume();
        }
    }

    // the same on each tab's content, where a press on a control that takes the focus has taken it by then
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

    private void swipe(MouseEvent event) {
        var type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            swipePressed(event);
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            swipeDragged(event);
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            swipeReleased(event);
        }
    }

    private void swipePressed(MouseEvent event) {
        pressX = Double.NaN;
        swiping = false;
        Node node = event.getTarget() instanceof Node target ? target : null;
        if (event.getButton() != MouseButton.PRIMARY || motion.get() != Motion.Scheme.ANDROID || selectedIndex() < 0
                || getSkinnable().getTabs().size() < 2 || isInHeaderArea(node) || Drag.isWithin(node)
                || Scrolling.isClaimed(node, getSkinnable(), true)) {
            return;
        }
        pressX = event.getSceneX();
        pressY = event.getSceneY();
        finger.press(nanoTime.getAsLong(), pressX, event.isSynthesized());
    }

    private void swipeDragged(MouseEvent event) {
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
                // the content's, which scrolls
                pressX = Double.NaN;
                return;
            }
            swiping = true;
            pressX = sceneX;
            spring.stop();
            easing.stop();
            swipeFrom = selectedIndex();
        } else {
            event.consume();
        }
        finger.add(nanoTime.getAsLong(), sceneX);
        double next = swipeFrom - (sceneX - pressX) / Math.max(1, getSkinnable().getWidth());
        // a neighbor at most, as a pager
        double neighbors = Math.max(swipeFrom - 1, Math.min(swipeFrom + 1, next));
        moveTo(Math.max(0, Math.min(getSkinnable().getTabs().size() - 1, neighbors)));
    }

    // PagerSnapHelper's: a fling goes on that way, otherwise to the nearer tab
    private void swipeReleased(MouseEvent event) {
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
        // [px/s] of the finger, positive to the right
        double release = finger.lift(nanoTime.getAsLong(), Motion.Scheme.ANDROID);
        double width = Math.max(1, getSkinnable().getWidth());
        int index = (int) Motion.pageTarget(Motion.Scheme.ANDROID, position, -release / width, width, MIN_FLING);
        tapped = false;
        if (index != selectedIndex()) {
            getSkinnable().getSelectionModel().select(index);
        } else {
            slideTo(index);
        }
    }

    private void swipeCanceled() {
        pressedTab = null;
        if (Gestures.isCanceling(this)) {
            return;
        }
        pressX = Double.NaN;
        if (swiping) {
            swiping = false;
            slideTo(selectedIndex());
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

    private static Node part(List<Node> nodes, String styleClass) {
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
    private final Runnable onLayout = this::laidOut;
    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final EventHandler<MouseEvent> onSwipe = this::swipe;
    private final EventHandler<MouseEvent> onTextPress = this::keepTextFocus;
    private final EventHandler<Event> onCanceled = event -> swipeCanceled();
    private final SpringTransition spring = new SpringTransition(PRECISION, this::moveTo);
    final SpringTransition scroll = new SpringTransition(SCROLL_PRECISION, this::scrollRowTo);
    private final EventHandler<ScrollEvent> onScroll = this::scrolled;

    private final Transition easing = new Transition() {
        {
            setCycleDuration(Motion.TAB_INDICATOR);
            setInterpolator(Motion.EMPHASIZED);
        }

        @Override
        protected void interpolate(double fraction) {
            moveTo(from + (to - from) * fraction);
        }
    };

    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    private final StyleableObjectProperty<Span> span = new SimpleStyleableObjectProperty<>(SPAN, this, "span", DEFAULT_SPAN);
    private final StyleableObjectProperty<Mode> mode = new SimpleStyleableObjectProperty<>(MODE, this, "mode", DEFAULT_MODE);
    // [px] of the scrollable row on Android at both ends, and a tab's least width there with its padding
    private final StyleableDoubleProperty edgePadding = new SimpleStyleableDoubleProperty(EDGE_PADDING, this, "scrollablePadding", 0.0);
    private final StyleableDoubleProperty scrollableMinWidth = new SimpleStyleableDoubleProperty(SCROLLABLE_MIN_WIDTH, this, "scrollableMinWidth", 0.0);
    // the pane's own tabMinWidth and tabMaxWidth while the fixed mode has set them
    private boolean shared;
    private double paneMinWidth;
    private double paneMaxWidth;
    // [px] the scrolling row with the padding at its ends and how far it is scrolled, 0 for TabPaneSkin's own header
    private double rowWidth;
    private double rowScroll;
    // the tab that the row was scrolled to, -1 before it showed
    private int rowTarget = -1;
    private Scene scene;
    // what the parts were placed for after the last layout
    private Bounds placedRow;
    private Bounds placedSpan;
    private int target;
    private double position;
    private double from;
    private double to;
    private boolean tapped;
    // the header that a finger went down on for -mobile-motion android, and where [scene px]
    private Node pressedTab;
    private Point2D pressedAt;
    private double pressX = Double.NaN;
    private double pressY;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    private boolean swiping;
    private int swipeFrom;
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;

    // of the index, about 0.1 px of a 100 px tab
    private static final double PRECISION = 0.001;
    // [px] of the row's scroll
    private static final double SCROLL_PRECISION = 0.1;
    // [px/s] RecyclerView's minimum fling velocity, 50 dp/s
    private static final double MIN_FLING = 50;
    private static final Span DEFAULT_SPAN = Motion.ANDROID ? Span.LABEL : Span.TAB;
    private static final Mode DEFAULT_MODE = Motion.ANDROID ? Mode.FIXED : Mode.SCROLLABLE;
    // [px] TabPaneSkin's SPACER
    private static final double HEADER_SPACER = 10;

    private static final CssMetaData<TabPane, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.motion : null);
    private static final CssMetaData<TabPane, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.scheme : null);
    private static final CssMetaData<TabPane, Span> SPAN = new CssMetaData<>("-mobile-tab-indicator",
            StyleConverter.getEnumConverter(Span.class), DEFAULT_SPAN) {
        @Override
        public boolean isSettable(TabPane control) {
            return control.getSkin() instanceof IndicatorTabPaneSkin skin && !skin.span.isBound();
        }

        @Override
        public StyleableProperty<Span> getStyleableProperty(TabPane control) {
            return control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.span : Skins.detached(this);
        }
    };
    private static final CssMetaData<TabPane, Mode> MODE = new CssMetaData<>("-mobile-tab-mode",
            StyleConverter.getEnumConverter(Mode.class), DEFAULT_MODE) {
        @Override
        public boolean isSettable(TabPane control) {
            return control.getSkin() instanceof IndicatorTabPaneSkin skin && !skin.mode.isBound();
        }

        @Override
        public StyleableProperty<Mode> getStyleableProperty(TabPane control) {
            return control.getSkin() instanceof IndicatorTabPaneSkin skin ? skin.mode : Skins.detached(this);
        }
    };
    private static final CssMetaData<TabPane, Number> EDGE_PADDING = sizeMetaData("-mobile-tab-scrollable-padding", skin -> skin.edgePadding);
    private static final CssMetaData<TabPane, Number> SCROLLABLE_MIN_WIDTH = sizeMetaData("-mobile-tab-scrollable-min-width",
            skin -> skin.scrollableMinWidth);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(TabPaneSkin.getClassCssMetaData());
        list.add(MOTION);
        list.add(SCHEME);
        list.add(SPAN);
        list.add(MODE);
        list.add(EDGE_PADDING);
        list.add(SCROLLABLE_MIN_WIDTH);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

    private static CssMetaData<TabPane, Number> sizeMetaData(String name, Function<IndicatorTabPaneSkin, StyleableDoubleProperty> property) {
        return new CssMetaData<>(name, StyleConverter.getSizeConverter(), 0.0) {
            @Override
            public boolean isSettable(TabPane control) {
                return control.getSkin() instanceof IndicatorTabPaneSkin skin && !property.apply(skin).isBound();
            }

            @Override
            public StyleableProperty<Number> getStyleableProperty(TabPane control) {
                return control.getSkin() instanceof IndicatorTabPaneSkin skin ? property.apply(skin) : Skins.detached(this);
            }
        };
    }

}
