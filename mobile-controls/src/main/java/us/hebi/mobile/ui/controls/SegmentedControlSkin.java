package us.hebi.mobile.ui.controls;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * The segments side by side at equal widths over an indicator ("indicator") under the selected one,
 * with a separator ("separator") between two segments. The indicator springs to a new selection on
 * iOS, UISegmentedControl's softer spring after a tap, or fades in there with reduced motion, and jumps
 * on Android as Material's segmented buttons do. On iOS a finger that drags sideways selects where it
 * lifts, on whichever segment it went down,
 * as UISegmentedControl: from the selected segment it takes the indicator along, from another one the segment
 * under it is :armed and the indicator moves at the lift. The indicator and the end segments
 * have :first and :last at the ends, a separator :beside-selected next to the selection, so a theme can
 * round the ends or hide the separators by CSS alone.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = SegmentedControl.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class SegmentedControlSkin extends MotionSkin<SegmentedControl> {

    public SegmentedControlSkin(SegmentedControl control) {
        super(control);
        indicator.getStyleClass().add("indicator");
        dissolve.setFromValue(0);
        dissolve.setToValue(1);
        dissolve.setInterpolator(Interpolator.LINEAR);
        rebuild();
        registerListChangeListener(control.getSegments(), change -> rebuild());
        registerChangeListener(control.getToggleGroup().selectedToggleProperty(), obs -> {
            int index = control.getSelectedIndex();
            updateStates(index);
            if (index >= 0) {
                // UISegmentedControl under Reduce Motion, unless a finger took the indicator there already
                if (isReduced() && getMotion() == Motion.Style.IOS && position.get() != index) {
                    // the fade's first frame comes with the next pulse
                    indicator.setOpacity(0);
                    dissolve.playFromStart();
                    position.set(index);
                } else {
                    position.animateTo(index, tapped ? Motion.SEGMENT_TAP : Motion.SEGMENT);
                }
                tapped = false;
            }
        });
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        control.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        control.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        control.addEventHandler(MouseEvent.MOUSE_RELEASED, onReleaseHandled);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        getSkinnable().removeEventHandler(MouseEvent.MOUSE_RELEASED, onReleaseHandled);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        dissolve.stop();
        super.dispose();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            width = Math.max(width, segment.minWidth(-1));
        }
        return leftInset + width * getSkinnable().getSegments().size() + rightInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            width = Math.max(width, segment.prefWidth(-1));
        }
        return leftInset + width * getSkinnable().getSegments().size() + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            height = Math.max(height, segment.prefHeight(-1));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        this.x = x;
        this.y = y;
        var segments = getSkinnable().getSegments();
        segmentWidth = segments.isEmpty() ? 0 : width / segments.size();
        segmentHeight = height;
        for (int i = 0; i < segments.size(); i++) {
            double left = snapPositionX(x + i * segmentWidth);
            double right = snapPositionX(x + (i + 1) * segmentWidth);
            segments.get(i).resizeRelocate(left, y, right - left, height);
        }
        for (int i = 0; i < separators.size(); i++) {
            Region separator = separators.get(i);
            double separatorWidth = snapSizeX(separator.prefWidth(-1));
            double separatorHeight = snapSizeY(Math.min(height, separator.prefHeight(-1)));
            separator.resizeRelocate(snapPositionX(x + (i + 1) * segmentWidth - separatorWidth / 2),
                    snapPositionY(y + (height - separatorHeight) / 2), separatorWidth, separatorHeight);
        }
        placeIndicator(position.get());
    }

    // at a fractional segment index while it moves
    private void placeIndicator(double index) {
        indicator.setVisible(getSkinnable().getSelectedIndex() >= 0);
        double left = snapPositionX(x + index * segmentWidth);
        double right = snapPositionX(x + (index + 1) * segmentWidth);
        indicator.resizeRelocate(left, y, right - left, segmentHeight);
    }

    private void pressed(MouseEvent event) {
        tapped = true;
        grab = null;
        if (getMotion() == Motion.Style.IOS && event.getButton() == MouseButton.PRIMARY && !getSkinnable().getSegments().isEmpty()) {
            grab = new Point2D(event.getSceneX(), event.getSceneY());
        }
    }

    private void dragged(MouseEvent event) {
        if (!dragging) {
            if (grab == null) {
                return;
            }
            double dx = Math.abs(event.getSceneX() - grab.getX());
            double dy = Math.abs(event.getSceneY() - grab.getY());
            if (Math.max(dx, dy) <= Gestures.TOUCH_SLOP) {
                return;
            }
            if (dx <= dy) {
                // the page's, which scrolls
                grab = null;
                return;
            }
            // a scroller around it forgets the press, the pressed segment lets go and fires nothing
            var pressed = getSkinnable().getSegments().get(segmentAt(grab.getX(), grab.getY()));
            Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
            pressed.disarm();
            dragging = true;
            // UISegmentedControl's indicator goes along only with a finger that went down on it
            following = pressed.isSelected();
            under = following ? getSkinnable().getSelectedIndex() : -1;
        }
        event.consume();
        int index = segmentAt(event);
        if (index != under) {
            under = index;
            if (following && isReduced() && getMotion() == Motion.Style.IOS) {
                // without the slide, as after a tap under Reduce Motion (a drag not measured)
                position.set(index);
            } else if (following) {
                position.animateTo(index, Motion.SEGMENT_TAP);
            } else {
                armOnly(index);
            }
        }
    }

    // where the finger lifts, which may be the segment it started on
    private void released(MouseEvent event) {
        grab = null;
        if (!dragging) {
            return;
        }
        dragging = false;
        event.consume();
        int index = segmentAt(event);
        if (!following) {
            armOnly(-1);
        }
        if (index == getSkinnable().getSelectedIndex()) {
            position.animateTo(index, Motion.SEGMENT_TAP);
        } else {
            tapped = true;
            getSkinnable().select(index);
        }
        tapped = false;
    }

    private void canceled() {
        tapped = false;
        grab = null;
        if (dragging) {
            dragging = false;
            if (!following) {
                armOnly(-1);
            }
            position.animateTo(Math.max(0, getSkinnable().getSelectedIndex()));
        }
    }

    // The segment under a finger that came from another one looks pressed like the one a press went down on,
    // -1 for none. The release is the skin's, so an armed segment does not fire.
    private void armOnly(int index) {
        var segments = getSkinnable().getSegments();
        for (int i = 0; i < segments.size(); i++) {
            if (i == index) {
                segments.get(i).arm();
            } else {
                segments.get(i).disarm();
            }
        }
    }

    private int segmentAt(MouseEvent event) {
        return segmentAt(event.getSceneX(), event.getSceneY());
    }

    private int segmentAt(double sceneX, double sceneY) {
        int count = getSkinnable().getSegments().size();
        double local = getSkinnable().sceneToLocal(sceneX, sceneY).getX();
        int index = segmentWidth > 0 ? (int) Math.floor((local - x) / segmentWidth) : 0;
        return Math.max(0, Math.min(count - 1, index));
    }

    private void rebuild() {
        var segments = getSkinnable().getSegments();
        separators.clear();
        for (int i = 1; i < segments.size(); i++) {
            var separator = new Region();
            separator.getStyleClass().add("separator");
            separators.add(separator);
        }
        var children = new ArrayList<Node>();
        children.add(indicator);
        children.addAll(separators);
        children.addAll(segments);
        getChildren().setAll(children);
        for (int i = 0; i < segments.size(); i++) {
            segments.get(i).pseudoClassStateChanged(FIRST, i == 0);
            segments.get(i).pseudoClassStateChanged(LAST, i == segments.size() - 1);
        }
        updateStates(getSkinnable().getSelectedIndex());
        position.set(Math.max(0, getSkinnable().getSelectedIndex()));
    }

    private void updateStates(int index) {
        int last = getSkinnable().getSegments().size() - 1;
        indicator.pseudoClassStateChanged(FIRST, index == 0);
        indicator.pseudoClassStateChanged(LAST, index == last);
        for (int i = 0; i < separators.size(); i++) {
            separators.get(i).pseudoClassStateChanged(BESIDE_SELECTED, index >= 0 && (i == index - 1 || i == index));
        }
    }

    private final Region indicator = new Region();
    private final List<Region> separators = new ArrayList<>();
    private final Value position = value(Motion.SEGMENT, Duration.ZERO, Motion.STANDARD, PRECISION, this::placeIndicator);
    // the indicator's fade in at a new segment, in place of the slide under reduced motion on iOS
    private final FadeTransition dissolve = new FadeTransition(Motion.SEGMENT_DISSOLVE, indicator);
    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onDragged = this::dragged;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final EventHandler<MouseEvent> onReleaseHandled = event -> tapped = false;
    private final EventHandler<Event> onCanceled = event -> canceled();
    private boolean tapped;
    // where a press went down on iOS, until it drags or lifts
    private Point2D grab;
    private boolean dragging;
    // whether the drag takes the indicator along, which one from the selected segment does
    private boolean following;
    // the segment under a dragging finger
    private int under;
    private double x;
    private double y;
    private double segmentWidth;
    private double segmentHeight;

    // of the index, about 0.1 px of a 100 px segment
    private static final double PRECISION = 0.001;
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");
    private static final PseudoClass BESIDE_SELECTED = PseudoClass.getPseudoClass("beside-selected");

}
