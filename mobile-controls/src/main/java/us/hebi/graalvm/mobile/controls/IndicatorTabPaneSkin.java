package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.Transition;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TabPane;
import javafx.scene.control.skin.TabPaneSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * TabPane's own skin with an indicator ("indicator") that slides to the selected tab over a track
 * ("track") behind the tabs: under the label for -mobile-tab-indicator label as Material 3's primary
 * tabs, over the whole tab for tab as UISegmentedControl. A press plays the ripple ("ripple").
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
        TAB
    }

    public IndicatorTabPaneSkin(TabPane control) {
        super(control);
        headerArea = (StackPane) part(getChildren(), "tab-header-area");
        headers = (Region) part(headerArea.getChildren(), "headers-region");
        track.getStyleClass().add("track");
        indicator.getStyleClass().add("indicator");
        for (Region part : List.of(track, indicator)) {
            part.setManaged(false);
            part.setMouseTransparent(true);
        }
        // above the header's background, below the tabs
        headerArea.getChildren().addAll(1, List.of(track, ripple, indicator));
        headers.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        headers.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        registerListChangeListener(headers.getChildrenUnmodifiable(), change -> labels.clear());
        target = selectedIndex();
        position = Math.max(0, target);
        follow(control.getScene());
        registerChangeListener(control.sceneProperty(), obs -> follow(control.getScene()));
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
        follow(null);
        spring.stop();
        easing.stop();
        headers.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        headers.removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        headerArea.getChildren().removeAll(track, ripple, indicator);
        super.dispose();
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
        if (!Motion.isOn(getSkinnable())) {
            spring.set(index);
        } else if (motion.get() == Motion.Style.ANDROID) {
            spring.stop();
            from = position;
            to = index;
            easing.playFromStart();
        } else {
            // a running spring keeps its velocity, a new one starts where the curve left the indicator
            if (spring.getStatus() != Animation.Status.RUNNING) {
                spring.set(position);
            }
            spring.animateTo(tapped ? Motion.SEGMENT_TAP : Motion.SEGMENT, index);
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
    }

    private static Node part(List<Node> nodes, String styleClass) {
        return nodes.stream()
                .filter(node -> node.getStyleClass().contains(styleClass))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("TabPaneSkin has no " + styleClass));
    }

    private final StackPane headerArea;
    private final Region headers;
    private final Region track = new Region();
    private final Region indicator = new Region();
    private final Ripple ripple = new Ripple();
    private Scene scene;
    // the label of each tab header, found once
    private final Map<Node, Region> labels = new HashMap<>();
    // what the parts were placed for after the last layout
    private Bounds placedRow;
    private Bounds placedSpan;
    private int target;
    private double position;
    private double from;
    private double to;
    private boolean tapped;
    private final Runnable onLayout = this::laidOut;
    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final SpringTransition spring = new SpringTransition(PRECISION, this::moveTo);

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

    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<Span> span = new SimpleStyleableObjectProperty<>(SPAN, this, "span", DEFAULT_SPAN);

    // of the index, about 0.1 px of a 100 px tab
    private static final double PRECISION = 0.001;
    private static final Span DEFAULT_SPAN = Motion.ANDROID ? Span.LABEL : Span.TAB;

    private static final CssMetaData<TabPane, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((IndicatorTabPaneSkin) control.getSkin()).motion);
    private static final CssMetaData<TabPane, Span> SPAN = new CssMetaData<>("-mobile-tab-indicator",
            StyleConverter.getEnumConverter(Span.class), DEFAULT_SPAN) {
        @Override
        public boolean isSettable(TabPane control) {
            return !((IndicatorTabPaneSkin) control.getSkin()).span.isBound();
        }

        @Override
        public StyleableProperty<Span> getStyleableProperty(TabPane control) {
            return ((IndicatorTabPaneSkin) control.getSkin()).span;
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(TabPaneSkin.getClassCssMetaData());
        list.add(MOTION);
        list.add(SPAN);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
