package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * A ToggleButton as a switch: a track (style class "track") with a thumb ("thumb") that slides across when the
 * selection changes. On iOS it slides with UISwitch's spring, which a quick second tap reverses midway. On Android it
 * slides with MaterialSwitch's 250 ms. The text is not shown, as the row around it says what the switch does. The
 * themes select this skin for the style class "switch". A screen reader calls the toggle button a switch. With
 * reduced motion the iOS knob slides without its stretch, as UISwitch's does. Without motion it jumps. Public for the
 * stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = ToggleButton.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class SwitchSkin extends MotionSkin<ToggleButton> {

    public SwitchSkin(ToggleButton control) {
        super(control);
        track.getStyleClass().add("track");
        thumb.getStyleClass().add("thumb");
        thumb.setCache(true);
        StackPane.setAlignment(thumb, Pos.CENTER_LEFT);
        track.getChildren().add(thumb);
        getChildren().add(track);
        position.set(control.isSelected() ? 1 : 0);
        registerChangeListener(control.selectedProperty(), obs -> position.animateTo(control.isSelected() ? 1 : 0));
        registerChangeListener(control.armedProperty(), obs -> onDisarmed());
        control.addEventHandler(MouseEvent.ANY, onMouse);
        control.addEventHandler(KeyEvent.ANY, onKey);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
        Drag.mark(control, this);
        // the iOS knob stretches while held, which a layout of only the track does not follow
        thumb.widthProperty().addListener(onThumbResized);
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventHandler(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventHandler(KeyEvent.ANY, onKey);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        thumb.widthProperty().removeListener(onThumbResized);
        getSkinnable().getProperties().remove(Drag.class, this);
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

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + Skins.computeWidth(track) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Skins.computeHeight(track) + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // The control's min height is the touch target. The track sits in its middle.
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double trackWidth = snapSizeX(Skins.computeWidth(track));
        double trackHeight = snapSizeY(Skins.computeHeight(track));
        track.resizeRelocate(x, snapPositionY(y + (height - trackHeight) / 2), trackWidth, trackHeight);
        placeThumb(position.get());
    }

    // across the track's content width, whatever size the theme gives track and thumb
    private void placeThumb(double fraction) {
        thumb.setTranslateX(getTravel() * fraction);
    }

    private double getTravel() {
        return Math.max(0, track.getWidth() - track.snappedLeftInset() - track.snappedRightInset() - Skins.computeWidth(thumb));
    }

    @Override
    protected Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.ROLE_DESCRIPTION && getSkinnable().getAccessibleRoleDescription() == null) {
            return "switch";
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    // pressed and released over the control like a button, or dragged across
    private void handle(MouseEvent event) {
        var control = getSkinnable();
        if (event.getButton() != MouseButton.PRIMARY || control.isDisabled()) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            control.arm();
            pressX = event.getX();
            pressY = event.getY();
            pressPosition = position.get();
            dragging = false;
            moved = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && control.isArmed()) {
            double dx = event.getX() - pressX;
            moved |= Math.hypot(dx, event.getY() - pressY) > Gestures.TOUCH_SLOP;
            // a vertical scroll that starts on the switch leaves the knob alone
            if (!dragging && Math.abs(dx) > Gestures.TOUCH_SLOP && Math.abs(dx) > Math.abs(event.getY() - pressY)) {
                dragging = true;
                cancelOthers(event);
            }
            if (dragging && getTravel() > 0) {
                position.set(Math.clamp(pressPosition + dx / getTravel(), 0, 1));
            }
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && control.isArmed()) {
            boolean dragged = dragging;
            dragging = false;
            control.disarm();
            if (dragged) {
                if ((position.get() >= 0.5) != control.isSelected()) {
                    toggle();
                } else {
                    position.animateTo(control.isSelected() ? 1 : 0);
                }
            } else if (!moved && control.getLayoutBounds().contains(event.getX(), event.getY())) {
                toggle();
            }
        }
    }

    // The knob has the touch. A scroller around the switch releases it and does not take it later.
    private void cancelOthers(MouseEvent event) {
        Gestures.fireCanceled(this, event.getTarget());
    }

    // another gesture took over the touch
    private void cancel(Event event) {
        if (!Gestures.isCanceling(this)) {
            getSkinnable().disarm();
        }
    }

    // If the button is disarmed in the middle of a drag, the thumb goes back without a toggle. A scroller disarms the
    // buttons under the finger before it cancels them.
    private void onDisarmed() {
        if (!getSkinnable().isArmed() && dragging) {
            dragging = false;
            position.animateTo(getSkinnable().isSelected() ? 1 : 0);
        }
    }

    private void handle(KeyEvent event) {
        if (event.getEventType() == KeyEvent.KEY_RELEASED && event.getCode() == KeyCode.SPACE) {
            toggle();
        }
    }

    // the user's toggle, which UISwitch marks with a haptic tick
    private void toggle() {
        var control = getSkinnable();
        boolean before = control.isSelected();
        control.fire();
        if (control.isSelected() != before && getMotion().isIos()) {
            MobileTheme.playHaptic(control.isSelected() ? MobileTheme.Haptic.TOGGLE_ON : MobileTheme.Haptic.TOGGLE_OFF);
        }
    }

    private final StackPane track = new StackPane();
    private final Region thumb = new Region();
    private final AnimatedValue position = createAnimatedValue(Motion.SWITCH, Motion.SWITCH_SLIDE, Motion.ACCELERATE_DECELERATE,
            Motion.Token.FAST_SPATIAL, PRECISION, this::placeThumb);
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;
    private final EventHandler<Event> onCanceled = this::cancel;
    private final InvalidationListener onThumbResized = obs -> placeThumb(position.get());
    private double pressX;
    private double pressY;
    private double pressPosition;
    private boolean dragging;
    // past the slop in any direction, so no longer a tap
    private boolean moved;

    // of the position from 0 to 1, about 0.05 px of the thumb's 20 px
    private static final double PRECISION = 0.0025;

}
