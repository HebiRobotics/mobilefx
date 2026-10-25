package us.hebi.mobile.ui.controls;

import javafx.beans.InvalidationListener;
import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.control.skin.SliderSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

/**
 * Slider's own skin as a UISlider: only the thumb moves the value, a tap on the track does nothing. A
 * press on the track within half a touch target of the thumb grabs the thumb, which then follows the
 * finger from where it was grabbed. A value set by code or keys springs the thumb there. The track is
 * tinted from its minimum up to the thumb (style class "active-track"), {@link SliderImages} sit beside its ends.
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
        track = Skins.part(this, "track");
        thumb = Skins.part(this, "thumb");
        images = new SliderImages(control, getChildren());
        addActiveTrack();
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
        images.dispose();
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
            if (horizontal()) {
                super.layoutChildren(x + images.before(), y, width - images.before() - images.after(), height);
            } else {
                super.layoutChildren(x, y + images.after(), width, height - images.before() - images.after());
            }
        } finally {
            inLayout = false;
        }
        images.place(track, x, y, width, height);
        placeActiveTrack();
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
        placeActiveTrack();
    }

    // from the track's minimum end, the left or the bottom, to the middle of the thumb where it shows
    private void placeActiveTrack() {
        if (horizontal()) {
            double size = Skins.height(active);
            double end = thumb.getLayoutX() + thumb.getTranslateX() + thumb.getWidth() / 2;
            active.resizeRelocate(track.getLayoutX(), snapPositionY(track.getLayoutY() + (track.getHeight() - size) / 2),
                    Math.max(0, end - track.getLayoutX()), size);
        } else {
            double size = Skins.width(active);
            double start = thumb.getLayoutY() + thumb.getTranslateY() + thumb.getHeight() / 2;
            active.resizeRelocate(snapPositionX(track.getLayoutX() + (track.getWidth() - size) / 2), start,
                    size, Math.max(0, track.getLayoutY() + track.getHeight() - start));
        }
    }

    // SliderSkin replaces its children when the tick marks come or go, the part goes above its track
    private void addActiveTrack() {
        if (!getChildren().contains(active)) {
            getChildren().add(getChildren().indexOf(track) + 1, active);
        }
    }

    // the clear leaves no track to go above, so the part returns with the track
    private void childrenChanged() {
        if (getChildren().contains(track)) {
            addActiveTrack();
            images.addTo();
        }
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

    // the slider sees a press on the thumb and one beside it, the value is changing while either holds the thumb
    private void handleMouse(MouseEvent event) {
        var type = event.getEventType();
        double along = horizontal() ? event.getSceneX() : event.getSceneY();
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressAlong = along;
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            // past the slop along the track the finger is the thumb's until the lift, wherever it strays
            if (getSkinnable().isValueChanging() && Math.abs(along - pressAlong) > Gestures.TOUCH_SLOP) {
                Scrolling.ownsDrags(getSkinnable(), Orientation.VERTICAL);
            }
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            getSkinnable().getProperties().remove(Scrolling.class);
        }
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

    private final Region track;
    private final Region thumb;
    private final Region active = new Region();
    private final SliderImages images;
    // the thumb's position along the slider, layoutX or layoutY plus the translate
    private final SpringTransition motion = new SpringTransition(PRECISION, this::showThumb);
    private final EventHandler<MouseEvent> onTrackMouse = this::handleTrack;
    private final EventHandler<MouseEvent> onMouse = this::handleMouse;
    private final InvalidationListener onThumbMoved = obs -> thumbMoved();
    private final ListChangeListener<Node> onChildren = change -> childrenChanged();
    private boolean inLayout;
    private boolean grabbed;
    private double pressAlong;

    // half of the 44 pt touch target around the thumb's middle
    private static final double GRAB_DISTANCE = 22;
    private static final double PRECISION = 0.25;

}
