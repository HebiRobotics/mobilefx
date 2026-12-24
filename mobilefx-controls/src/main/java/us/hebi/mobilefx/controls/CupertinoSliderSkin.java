package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.control.skin.SliderSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * Slider skin where only the thumb changes the value, so a tap on the track does nothing. A press on the track within
 * half a touch target of the thumb also grabs the thumb. The thumb then follows the finger from where it was grabbed.
 * If a value is set by code or keys, the thumb moves there on a spring.
 * <p>
 * The track is tinted from the minimum up to the thumb ("active-track"). A slider that snaps to ticks moves from tick
 * to tick while it is dragged.
 * <p>
 * Similar to UISlider in UIKit.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = Slider.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoSliderSkin extends SliderSkin {

    public CupertinoSliderSkin(Slider control) {
        super(control);
        active.getStyleClass().add("active-track");
        active.setManaged(false);
        active.setMouseTransparent(true);
        track = Skins.findPart(this, "track");
        thumb = Skins.findPart(this, "thumb");
        Skins.cacheWhileEffect(thumb);
        Skins.snapDragsToTicks(control, thumb);
        addActiveTrack();
        Skins.cacheTickAxis(getChildren());
        getChildren().addListener(onChildren);
        track.addEventFilter(MouseEvent.ANY, onTrackMouse);
        control.addEventFilter(MouseEvent.ANY, onMouse);
        // SliderSkin moves the thumb without a layout pass when the value changes
        thumb.layoutXProperty().addListener(onThumbMoved);
        thumb.layoutYProperty().addListener(onThumbMoved);
        Drag.mark(control, this);
    }

    @Override
    public void dispose() {
        getChildren().removeListener(onChildren);
        track.removeEventFilter(MouseEvent.ANY, onTrackMouse);
        getSkinnable().removeEventFilter(MouseEvent.ANY, onMouse);
        thumb.layoutXProperty().removeListener(onThumbMoved);
        thumb.layoutYProperty().removeListener(onThumbMoved);
        motion.stop();
        thumb.setTranslateX(0);
        thumb.setTranslateY(0);
        getChildren().remove(active);
        getSkinnable().getProperties().remove(Drag.class, this);
        getSkinnable().getProperties().remove(Scrolling.class);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        inLayout = true;
        try {
            Skins.layOutSlider(getSkinnable(), thumb, x, y, height, () -> super.layoutChildren(x, y, width, height));
        } finally {
            inLayout = false;
        }
        placeActiveTrack();
    }

    // A layout places the thumb at once. A new value moves it on a spring unless a finger holds it.
    private void onThumbMoved() {
        var slider = getSkinnable();
        double target = isHorizontal() ? thumb.getLayoutX() : thumb.getLayoutY();
        if (inLayout || slider.isValueChanging() || !Motion.isAnimated(slider)) {
            motion.setValue(target);
        } else {
            motion.animateTo(target, Motion.SLIDER);
            // until the first pulse the thumb stays where it was
            showThumb(motion.getValue());
        }
    }

    private void showThumb(double position) {
        boolean horizontal = isHorizontal();
        thumb.setTranslateX(horizontal ? position - thumb.getLayoutX() : 0);
        thumb.setTranslateY(horizontal ? 0 : position - thumb.getLayoutY());
        placeActiveTrack();
    }

    // from the minimum end of the track, the left or the bottom, to the middle of the visible thumb
    private void placeActiveTrack() {
        if (isHorizontal()) {
            double size = Skins.computeHeight(active);
            double end = thumb.getLayoutX() + thumb.getTranslateX() + thumb.getWidth() / 2;
            active.resizeRelocate(track.getLayoutX(), snapPositionY(track.getLayoutY() + (track.getHeight() - size) / 2),
                    Math.max(0, end - track.getLayoutX()), size);
        } else {
            double size = Skins.computeWidth(active);
            double start = thumb.getLayoutY() + thumb.getTranslateY() + thumb.getHeight() / 2;
            active.resizeRelocate(snapPositionX(track.getLayoutX() + (track.getWidth() - size) / 2), start,
                    size, Math.max(0, track.getLayoutY() + track.getHeight() - start));
        }
    }

    // SliderSkin replaces its children when the tick marks are added or removed. The active track goes above the track.
    private void addActiveTrack() {
        if (!getChildren().contains(active)) {
            getChildren().add(getChildren().indexOf(track) + 1, active);
        }
    }

    // SliderSkin first clears the children, so there is no track yet. The active track is added once the track is back.
    private void onChildrenChanged() {
        if (getChildren().contains(track)) {
            addActiveTrack();
            Skins.cacheTickAxis(getChildren());
        }
    }

    // The handlers of SliderSkin on the thumb drag it from where it was grabbed. They are called directly, so filters
    // see the press only once.
    private void handleTrack(MouseEvent event) {
        var type = event.getEventType();
        if (type != MouseEvent.MOUSE_PRESSED && type != MouseEvent.MOUSE_DRAGGED && type != MouseEvent.MOUSE_RELEASED) {
            return;
        }
        if (type == MouseEvent.MOUSE_PRESSED) {
            grabbed = isNearThumb(track.localToParent(event.getX(), event.getY()));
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

    // The slider sees presses on the thumb and next to it. The value is changing while either of them holds the thumb.
    private void handleMouse(MouseEvent event) {
        var type = event.getEventType();
        double along = isHorizontal() ? event.getSceneX() : event.getSceneY();
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressAlong = along;
            // The page would take a drag along a vertical slider at the touch slop. A UISlider keeps a touch that began
            // on the thumb.
            if (!isHorizontal() && isNearThumb(new Point2D(event.getX(), event.getY()))) {
                Scrolling.claimDrags(getSkinnable(), Orientation.VERTICAL);
            }
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            // after passing the touch slop along the track, the thumb keeps the finger until it lifts, wherever it
            // moves
            if (getSkinnable().isValueChanging() && Math.abs(along - pressAlong) > Gestures.TOUCH_SLOP) {
                Scrolling.claimDrags(getSkinnable(), Orientation.VERTICAL);
            }
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            getSkinnable().getProperties().remove(Scrolling.class);
        }
    }

    // for a point in the coordinates of the slider
    private boolean isNearThumb(Point2D point) {
        var bounds = thumb.getBoundsInParent();
        double distance = isHorizontal()
                ? point.getX() - bounds.getCenterX()
                : point.getY() - bounds.getCenterY();
        return Math.abs(distance) <= GRAB_DISTANCE;
    }

    private boolean isHorizontal() {
        return getSkinnable().getOrientation() == Orientation.HORIZONTAL;
    }

    private final Region track;
    private final Region thumb;
    private final Region active = new Region();
    // the position of the thumb along the slider, which is layoutX or layoutY plus the translation
    private final SpringTransition motion = new SpringTransition(PRECISION, this::showThumb);
    private final EventHandler<MouseEvent> onTrackMouse = this::handleTrack;
    private final EventHandler<MouseEvent> onMouse = this::handleMouse;
    private final InvalidationListener onThumbMoved = obs -> onThumbMoved();
    private final ListChangeListener<Node> onChildren = change -> onChildrenChanged();
    private boolean inLayout;
    private boolean grabbed;
    private double pressAlong;

    // half of the 44 pt touch target around the middle of the thumb
    private static final double GRAB_DISTANCE = 22;
    private static final double PRECISION = 0.25;

}
