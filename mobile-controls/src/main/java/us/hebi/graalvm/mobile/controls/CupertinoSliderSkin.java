package us.hebi.graalvm.mobile.controls;

import javafx.beans.InvalidationListener;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.control.skin.SliderSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Slider's own skin as a UISlider: only the thumb moves the value, a tap on the track does nothing. A
 * press on the track within half a touch target of the thumb grabs the thumb, which then follows the
 * finger from where it was grabbed. A value set by code or keys springs the thumb there.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = Slider.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoSliderSkin extends SliderSkin {

    public CupertinoSliderSkin(Slider control) {
        super(control);
        track = part("track");
        thumb = part("thumb");
        track.addEventFilter(MouseEvent.ANY, onTrackMouse);
        // SliderSkin moves the thumb without a layout pass when the value changes
        thumb.layoutXProperty().addListener(onThumbMoved);
        thumb.layoutYProperty().addListener(onThumbMoved);
        Drag.mark(control);
    }

    @Override
    public void dispose() {
        track.removeEventFilter(MouseEvent.ANY, onTrackMouse);
        thumb.layoutXProperty().removeListener(onThumbMoved);
        thumb.layoutYProperty().removeListener(onThumbMoved);
        motion.stop();
        thumb.setTranslateX(0);
        thumb.setTranslateY(0);
        getSkinnable().getProperties().remove(Drag.class);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        inLayout = true;
        try {
            super.layoutChildren(x, y, width, height);
        } finally {
            inLayout = false;
        }
    }

    // a layout places the thumb at once, a value springs it unless a finger holds it
    private void thumbMoved() {
        var slider = getSkinnable();
        double target = horizontal() ? thumb.getLayoutX() : thumb.getLayoutY();
        if (inLayout || slider.isValueChanging() || !Motion.isOn(slider)) {
            motion.set(target);
        } else {
            motion.animateTo(Motion.SLIDER, target);
            // until the first pulse the thumb stays where it was
            showThumb(motion.getValue());
        }
    }

    private void showThumb(double position) {
        boolean horizontal = horizontal();
        thumb.setTranslateX(horizontal ? position - thumb.getLayoutX() : 0);
        thumb.setTranslateY(horizontal ? 0 : position - thumb.getLayoutY());
    }

    // SliderSkin's handlers on the thumb drag it from where it was grabbed, called directly so filters see the press once
    private void handleTrack(MouseEvent event) {
        var type = event.getEventType();
        if (type != MouseEvent.MOUSE_PRESSED && type != MouseEvent.MOUSE_DRAGGED && type != MouseEvent.MOUSE_RELEASED) {
            return;
        }
        if (type == MouseEvent.MOUSE_PRESSED) {
            grabbed = isNearThumb(event);
        }
        EventHandler<? super MouseEvent> handler = type == MouseEvent.MOUSE_PRESSED ? thumb.getOnMousePressed()
                : type == MouseEvent.MOUSE_DRAGGED ? thumb.getOnMouseDragged() : thumb.getOnMouseReleased();
        if (grabbed && handler != null) {
            handler.handle(event.copyFor(thumb, thumb));
        }
        if (type == MouseEvent.MOUSE_RELEASED) {
            grabbed = false;
        }
        event.consume();
    }

    private boolean isNearThumb(MouseEvent event) {
        var point = track.localToParent(event.getX(), event.getY());
        var bounds = thumb.getBoundsInParent();
        double distance = horizontal()
                ? point.getX() - bounds.getCenterX()
                : point.getY() - bounds.getCenterY();
        return Math.abs(distance) <= GRAB_DISTANCE;
    }

    private boolean horizontal() {
        return getSkinnable().getOrientation() == Orientation.HORIZONTAL;
    }

    private Region part(String styleClass) {
        for (Node child : getChildren()) {
            if (child instanceof Region region && region.getStyleClass().contains(styleClass)) {
                return region;
            }
        }
        throw new IllegalStateException("SliderSkin has no ." + styleClass);
    }

    private final Region track;
    private final Region thumb;
    // the thumb's position along the slider, layoutX or layoutY plus the translate
    private final SpringTransition motion = new SpringTransition(PRECISION, this::showThumb);
    private final EventHandler<MouseEvent> onTrackMouse = this::handleTrack;
    private final InvalidationListener onThumbMoved = obs -> thumbMoved();
    private boolean inLayout;
    private boolean grabbed;

    // half of the 44 pt touch target around the thumb's middle
    private static final double GRAB_DISTANCE = 22;
    private static final double PRECISION = 0.25;

}
