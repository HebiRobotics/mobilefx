package us.hebi.mobile.ui.controls;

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
 * Slider's own skin as Material 3's slider: an active track (style class "active-track") up to the
 * handle, a gap on each side of it, the inactive track ("inactive-track") after it with a stop dot
 * ("stop") at its end. Slider's track stays as the invisible touch area, together with the rest of
 * the slider as Material's, and its thumb is the handle, so pressing, dragging and keys work as
 * before. Like Material's the value jumps to a tap on the track, where SliderSkin would slide the
 * thumb there in 200 ms. A slider that snaps to its ticks has the value it will snap to in a bubble
 * ("value-indicator", :showing while pressed) over the handle, which the theme shows with the Views scheme as
 * Views' Slider and hides with the standard and expressive ones, as Compose's Slider has none by default.
 * {@link SliderImages} sit beside the track's ends, a borrowed idiom of UISlider's.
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
        bubbleLabel.getStyleClass().add(TextRole.LABEL.getStyleClass());
        bubble.getChildren().add(bubbleLabel);
        for (Region part : List.of(active, inactive, stop, bubble)) {
            part.setManaged(false);
            part.setMouseTransparent(true);
        }
        track = Skins.part(this, "track");
        thumb = Skins.part(this, "thumb");
        images = new SliderImages(control, getChildren());
        addParts();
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
        images.dispose();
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
        if (horizontal()) {
            super.layoutChildren(x + images.before(), y, width - images.before() - images.after(), height);
        } else {
            super.layoutChildren(x, y + images.after(), width, height - images.before() - images.after());
        }
        images.place(track, x, y, width, height);
        placeParts();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return images.width(super.computeMinWidth(height, topInset, rightInset, bottomInset, leftInset), leftInset, rightInset);
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return images.height(super.computeMinHeight(width, topInset, rightInset, bottomInset, leftInset), topInset, bottomInset);
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return images.width(super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset), leftInset, rightInset);
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return images.height(super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset), topInset, bottomInset);
    }

    private void placeParts() {
        boolean horizontal = getSkinnable().getOrientation() == Orientation.HORIZONTAL;
        double size = horizontal ? Skins.height(active) : Skins.width(active);
        double dot = Skins.width(stop);
        // along the slider from its minimum, the left or the bottom end of the track
        double trackStart = horizontal ? track.getLayoutX() : track.getLayoutY() + track.getHeight();
        double trackLength = horizontal ? track.getWidth() : track.getHeight();
        double handle = horizontal
                ? thumb.getLayoutX() + thumb.getWidth() / 2 - trackStart
                : trackStart - thumb.getLayoutY() - thumb.getHeight() / 2;
        double half = (horizontal ? thumb.getWidth() : thumb.getHeight()) / 2 + GAP;
        double activeEnd = Math.max(0, handle - half);
        double inactiveStart = Math.min(trackLength, handle + half);
        // across the slider, the middle of the track
        double middle = horizontal ? track.getLayoutY() + track.getHeight() / 2 : track.getLayoutX() + track.getWidth() / 2;
        place(active, horizontal, trackStart, 0, activeEnd, middle, size);
        place(inactive, horizontal, trackStart, inactiveStart, trackLength, middle, size);
        double stopAt = trackLength - size / 2;
        place(stop, horizontal, trackStart, stopAt - dot / 2, stopAt + dot / 2, middle, dot);
        stop.setVisible(trackLength - inactiveStart >= size);
        placeBubble(horizontal);
    }

    // over the handle, before it on a vertical slider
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
            double value = snappedValue(slider);
            var formatter = slider.getLabelFormatter();
            bubbleLabel.setText(formatter != null ? formatter.toString(value) : NumberFormat.getNumberInstance().format(value));
            placeBubble(slider.getOrientation() == Orientation.HORIZONTAL);
        }
    }

    // Slider's snapValueToTicks, a drag snaps only on the release
    private static double snappedValue(Slider slider) {
        double spacing = slider.getMajorTickUnit() / (Math.max(slider.getMinorTickCount(), 0) + 1);
        double ticks = Math.round((slider.getValue() - slider.getMin()) / spacing);
        return Math.clamp(slider.getMin() + ticks * spacing, slider.getMin(), slider.getMax());
    }

    // SliderBehavior.trackPress without the slide, a drag on the track stays with SliderSkin
    private void pressTrack(MouseEvent event) {
        var slider = getSkinnable();
        boolean horizontal = slider.getOrientation() == Orientation.HORIZONTAL;
        double position = horizontal ? event.getX() / track.getWidth() : 1 - event.getY() / track.getHeight();
        slider.requestFocus();
        slider.adjustValue(slider.getMin() + Math.clamp(position, 0, 1) * (slider.getMax() - slider.getMin()));
        event.consume();
    }

    // a press anywhere in the slider drags the handle, on the track from where the value jumped to
    private void handleMouse(MouseEvent event) {
        var type = event.getEventType();
        boolean horizontal = getSkinnable().getOrientation() == Orientation.HORIZONTAL;
        double along = horizontal ? event.getSceneX() : event.getSceneY();
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressAlong = along;
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            // past the slop along the track the finger is the handle's until the lift, wherever it strays
            if (Math.abs(along - pressAlong) > Gestures.TOUCH_SLOP) {
                Scrolling.ownsDrags(getSkinnable(), Orientation.VERTICAL);
            }
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            getSkinnable().getProperties().remove(Scrolling.class);
        }
        // Material's touch area is the whole slider: a press beside the track and the handle, e.g. on the handle's
        // 44 dp across the 16 dp track, goes on as one on the track
        if (event.getTarget() == getSkinnable()) {
            if (type == MouseEvent.MOUSE_PRESSED) {
                pressTrack(event.copyFor(track, track));
                event.consume();
            } else if (type == MouseEvent.MOUSE_DRAGGED && track.getOnMouseDragged() != null) {
                track.getOnMouseDragged().handle(event.copyFor(track, track));
            }
        }
    }

    // a part from "from" to "to" along the slider, centered across it on "middle"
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

    // SliderSkin replaces its children when the tick marks come or go, the parts go above its track
    // and the bubble above everything
    private void addParts() {
        if (!getChildren().contains(active)) {
            getChildren().addAll(getChildren().indexOf(track) + 1, List.of(active, inactive, stop));
            getChildren().add(bubble);
        }
    }

    // the clear leaves no track to go above, so the parts return with the track
    private void childrenChanged() {
        if (getChildren().contains(track)) {
            addParts();
            images.addTo();
        }
    }

    private boolean horizontal() {
        return getSkinnable().getOrientation() == Orientation.HORIZONTAL;
    }

    private final Region track;
    private final Region thumb;
    private final Region active = new Region();
    private final Region inactive = new Region();
    private final Region stop = new Region();
    private final StackPane bubble = new StackPane();
    private final Label bubbleLabel = new Label();
    private final SliderImages images;
    private final EventHandler<MouseEvent> onTrackPress = this::pressTrack;
    private final EventHandler<MouseEvent> onMouse = this::handleMouse;
    private final InvalidationListener onThumbMoved = obs -> placeParts();
    private final ListChangeListener<Node> onChildren = change -> childrenChanged();
    private double pressAlong;

    // 6 dp between the handle and either track, Compose's ThumbTrackGapSize (SliderTokens.ActiveHandleLeadingSpace)
    private static final double GAP = 6;
    // between the bubble and the handle, not measured
    private static final double BUBBLE_GAP = 4;
    private static final PseudoClass SHOWING = PseudoClass.getPseudoClass("showing");

}
