package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.skin.SliderSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.text.NumberFormat;
import java.util.List;

/**
 * Slider skin with an active track ("active-track") up to the handle and an inactive track ("inactive-track") after it.
 * There is a gap on each side of the handle and a stop dot ("stop") at the end of the inactive track.
 * <p>
 * The thumb of SliderSkin is the handle, so pressing, dragging, and keys work as usual. The track of SliderSkin is
 * invisible. It is the touch area together with the rest of the slider, as in Material. A tap on the track changes the
 * value immediately, while SliderSkin would slide the thumb there in 200 ms.
 * <p>
 * A slider that snaps to ticks has a bubble above the handle with the value that it will snap to ("value-indicator",
 * :showing while pressed). The theme shows the bubble with the Views scheme, as Slider in Material Components does. The
 * bubble is hidden with the standard and expressive schemes, because Slider in Compose has none by default.
 * <p>
 * Similar to the slider in Material 3.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Slider.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialSliderSkin extends SliderSkin {

    public MaterialSliderSkin(Slider control) {
        super(control);
        active.getStyleClass().add("active-track");
        inactive.getStyleClass().add("inactive-track");
        stop.getStyleClass().add("stop");
        bubble.getStyleClass().add("value-indicator");
        bubbleLabel.getStyleClass().add(TextRole.LABEL_LARGE.getStyleClass());
        bubble.getChildren().add(bubbleLabel);
        for (Region part : List.of(active, inactive, stop, bubble)) {
            part.setManaged(false);
            part.setMouseTransparent(true);
        }
        track = Skins.findPart(this, "track");
        thumb = Skins.findPart(this, "thumb");
        Skins.snapDragsToTicks(control, thumb);
        addParts();
        Skins.cacheTickAxis(getChildren());
        getChildren().addListener(onChildren);
        track.addEventFilter(MouseEvent.MOUSE_PRESSED, onTrackPress);
        control.addEventFilter(MouseEvent.ANY, onMouse);
        // SliderSkin moves the thumb without a layout pass when the value changes
        thumb.layoutXProperty().addListener(onThumbMoved);
        thumb.layoutYProperty().addListener(onThumbMoved);
        updateBubble();
        registerChangeListener(control.pressedProperty(), obs -> updateBubble());
        registerChangeListener(control.snapToTicksProperty(), obs -> updateBubble());
        registerChangeListener(control.valueProperty(), obs -> updateBubble());
        Drag.mark(control, this);
    }

    @Override
    public void dispose() {
        getChildren().removeListener(onChildren);
        track.removeEventFilter(MouseEvent.MOUSE_PRESSED, onTrackPress);
        getSkinnable().removeEventFilter(MouseEvent.ANY, onMouse);
        thumb.layoutXProperty().removeListener(onThumbMoved);
        thumb.layoutYProperty().removeListener(onThumbMoved);
        getChildren().removeAll(active, inactive, stop, bubble);
        getSkinnable().getProperties().remove(Drag.class, this);
        getSkinnable().getProperties().remove(Scrolling.class);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        Skins.layOutSlider(getSkinnable(), thumb, x, y, height, () -> super.layoutChildren(x, y, width, height));
        placeParts();
    }

    private void placeParts() {
        boolean horizontal = getSkinnable().getOrientation() == Orientation.HORIZONTAL;
        double size = horizontal ? Skins.computeHeight(active) : Skins.computeWidth(active);
        double dot = Skins.computeWidth(stop);
        // positions along the slider start at the minimum, which is the left or the bottom end of the track
        double trackStart = horizontal ? track.getLayoutX() : track.getLayoutY() + track.getHeight();
        double trackLength = horizontal ? track.getWidth() : track.getHeight();
        double handle = horizontal
                ? thumb.getLayoutX() + thumb.getWidth() / 2 - trackStart
                : trackStart - thumb.getLayoutY() - thumb.getHeight() / 2;
        double half = (horizontal ? thumb.getWidth() : thumb.getHeight()) / 2 + GAP;
        double activeEnd = Math.max(0, handle - half);
        double inactiveStart = Math.min(trackLength, handle + half);
        // the middle of the track, across the slider
        double middle = horizontal ? track.getLayoutY() + track.getHeight() / 2 : track.getLayoutX() + track.getWidth() / 2;
        place(active, horizontal, trackStart, 0, activeEnd, middle, size);
        place(inactive, horizontal, trackStart, inactiveStart, trackLength, middle, size);
        double stopAt = trackLength - size / 2;
        place(stop, horizontal, trackStart, stopAt - dot / 2, stopAt + dot / 2, middle, dot);
        stop.setVisible(trackLength - inactiveStart >= size);
        placeBubble(horizontal);
    }

    // places the bubble above the handle, or left of the handle on a vertical slider
    private void placeBubble(boolean horizontal) {
        double width = snapSizeX(Math.max(bubble.minWidth(-1), bubble.prefWidth(-1)));
        double height = snapSizeY(Math.max(bubble.minHeight(-1), bubble.prefHeight(-1)));
        double x = horizontal
                ? thumb.getLayoutX() + (thumb.getWidth() - width) / 2
                : thumb.getLayoutX() - BUBBLE_GAP - width;
        double y = horizontal
                ? thumb.getLayoutY() - BUBBLE_GAP - height
                : thumb.getLayoutY() + (thumb.getHeight() - height) / 2;
        bubble.resizeRelocate(snapPositionX(x), snapPositionY(y), width, height);
    }

    private void updateBubble() {
        var slider = getSkinnable();
        boolean showing = slider.isSnapToTicks() && slider.isPressed();
        bubble.pseudoClassStateChanged(SHOWING, showing);
        if (showing) {
            double value = computeSnappedValue(slider);
            var formatter = slider.getLabelFormatter();
            bubbleLabel.setText(formatter != null ? formatter.toString(value) : NumberFormat.getNumberInstance().format(value));
            placeBubble(slider.getOrientation() == Orientation.HORIZONTAL);
        }
    }

    // Slider does not run snapValueToTicks for a value set by code, so this does the same
    private static double computeSnappedValue(Slider slider) {
        double spacing = slider.getMajorTickUnit() / (Math.max(slider.getMinorTickCount(), 0) + 1);
        double ticks = Math.round((slider.getValue() - slider.getMin()) / spacing);
        return Math.clamp(slider.getMin() + ticks * spacing, slider.getMin(), slider.getMax());
    }

    // Same as SliderBehavior.trackPress, but without the slide. SliderSkin still handles a drag on the track.
    private void pressTrack(MouseEvent event) {
        var slider = getSkinnable();
        boolean horizontal = slider.getOrientation() == Orientation.HORIZONTAL;
        double position = horizontal ? event.getX() / track.getWidth() : 1 - event.getY() / track.getHeight();
        slider.requestFocus();
        slider.adjustValue(slider.getMin() + Math.clamp(position, 0, 1) * (slider.getMax() - slider.getMin()));
        event.consume();
    }

    // A press anywhere in the slider drags the handle. A press on the track first moves the value there.
    private void handleMouse(MouseEvent event) {
        var type = event.getEventType();
        boolean horizontal = getSkinnable().getOrientation() == Orientation.HORIZONTAL;
        double along = horizontal ? event.getSceneX() : event.getSceneY();
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressAlong = along;
            // The page would take a drag along a vertical slider at the touch slop. VerticalSlider in Compose gets the
            // touch first.
            if (!horizontal) {
                Scrolling.claimDrags(getSkinnable(), Orientation.VERTICAL);
            }
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            // after passing the touch slop along the track, the handle keeps the finger until it lifts, wherever it
            // moves
            if (Math.abs(along - pressAlong) > Gestures.TOUCH_SLOP) {
                Scrolling.claimDrags(getSkinnable(), Orientation.VERTICAL);
            }
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            getSkinnable().getProperties().remove(Scrolling.class);
        }
        // The touch area in Material is the whole slider. A press outside of the track and the handle therefore counts
        // as a press on the track, for example on the 44 dp height of the handle, where the track only has 16 dp.
        if (event.getTarget() == getSkinnable()) {
            if (type == MouseEvent.MOUSE_PRESSED) {
                pressTrack(event.copyFor(track, track));
                event.consume();
            } else if (type == MouseEvent.MOUSE_DRAGGED && track.getOnMouseDragged() != null) {
                track.getOnMouseDragged().handle(event.copyFor(track, track));
            }
        }
    }

    // places a part along the slider between "from" and "to", with "middle" as the center across the slider
    private void place(Region part, boolean horizontal, double trackStart, double from, double to, double middle, double size) {
        part.setVisible(to > from);
        if (horizontal) {
            part.resizeRelocate(snapPositionX(trackStart + from), snapPositionY(middle - size / 2),
                    snapSizeX(to - from), snapSizeY(size));
        } else {
            part.resizeRelocate(snapPositionX(middle - size / 2), snapPositionY(trackStart - to),
                    snapSizeX(size), snapSizeY(to - from));
        }
    }

    // SliderSkin replaces its children when the tick marks are added or removed. The parts go above the track of
    // SliderSkin, and the bubble goes above everything.
    private void addParts() {
        if (!getChildren().contains(active)) {
            getChildren().addAll(getChildren().indexOf(track) + 1, List.of(active, inactive, stop));
            getChildren().add(bubble);
        }
    }

    // SliderSkin first clears the children, so there is no track yet. The parts are added once the track is back.
    private void onChildrenChanged() {
        if (getChildren().contains(track)) {
            addParts();
            Skins.cacheTickAxis(getChildren());
        }
    }

    private final Region track;
    private final Region thumb;
    private final Region active = new Region();
    private final Region inactive = new Region();
    private final Region stop = new Region();
    private final StackPane bubble = new StackPane();
    private final Label bubbleLabel = new Label();
    private final EventHandler<MouseEvent> onTrackPress = this::pressTrack;
    private final EventHandler<MouseEvent> onMouse = this::handleMouse;
    private final InvalidationListener onThumbMoved = obs -> placeParts();
    private final ListChangeListener<Node> onChildren = change -> onChildrenChanged();
    private double pressAlong;

    // 6 dp between the handle and each track, ThumbTrackGapSize in Compose (SliderTokens.ActiveHandleLeadingSpace)
    private static final double GAP = 6;
    // between the bubble and the handle, not measured
    private static final double BUBBLE_GAP = 4;
    private static final PseudoClass SHOWING = PseudoClass.getPseudoClass("showing");

}
