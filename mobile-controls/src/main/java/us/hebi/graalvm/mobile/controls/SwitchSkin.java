package us.hebi.graalvm.mobile.controls;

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
 * A ToggleButton as a switch: a track (style class "track") with a thumb ("thumb") that slides
 * across when the selection changes, on iOS with UISwitch's spring, which a quick second tap turns
 * around mid-way, on Android with MaterialSwitch's 250 ms. The text is not shown, the row around it
 * says what the switch does. The themes select it for the style class "switch". A screen reader calls
 * the toggle button a switch.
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
        StackPane.setAlignment(thumb, Pos.CENTER_LEFT);
        track.getChildren().add(thumb);
        getChildren().add(track);
        position.set(control.isSelected() ? 1 : 0);
        registerChangeListener(control.selectedProperty(), obs -> position.animateTo(control.isSelected() ? 1 : 0));
        control.addEventHandler(MouseEvent.ANY, onMouse);
        control.addEventHandler(KeyEvent.ANY, onKey);
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventHandler(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventHandler(KeyEvent.ANY, onKey);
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
        return leftInset + width(track) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + height(track) + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // the control's min height is the touch target, the track sits in its middle
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double trackWidth = snapSizeX(width(track));
        double trackHeight = snapSizeY(height(track));
        track.resizeRelocate(x, snapPositionY(y + (height - trackHeight) / 2), trackWidth, trackHeight);
        placeThumb(position.get());
    }

    // across the track's content width, whatever size the theme gives track and thumb
    private void placeThumb(double fraction) {
        double travel = track.getWidth() - track.snappedLeftInset() - track.snappedRightInset() - width(thumb);
        thumb.setTranslateX(Math.max(0, travel) * fraction);
    }

    // the themes size the parts with min and max, which a pref size alone ignores
    private static double width(Region part) {
        return Math.max(part.minWidth(-1), Math.min(part.prefWidth(-1), part.maxWidth(-1)));
    }

    private static double height(Region part) {
        return Math.max(part.minHeight(-1), Math.min(part.prefHeight(-1), part.maxHeight(-1)));
    }

    @Override
    protected Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.ROLE_DESCRIPTION && getSkinnable().getAccessibleRoleDescription() == null) {
            return "switch";
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    // pressed and released over the control, like a button
    private void handle(MouseEvent event) {
        var control = getSkinnable();
        if (event.getButton() != MouseButton.PRIMARY || control.isDisabled()) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            control.arm();
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && control.isArmed()) {
            control.disarm();
            if (control.getLayoutBounds().contains(event.getX(), event.getY())) {
                control.fire();
            }
        }
    }

    private void handle(KeyEvent event) {
        if (event.getEventType() == KeyEvent.KEY_RELEASED && event.getCode() == KeyCode.SPACE) {
            getSkinnable().fire();
        }
    }

    private final StackPane track = new StackPane();
    private final Region thumb = new Region();
    private final Value position = value(Motion.SWITCH, Motion.SWITCH_SLIDE, Motion.ACCELERATE_DECELERATE, PRECISION, this::placeThumb);
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;

    // of the position from 0 to 1, about 0.05 px of the thumb's 20 px
    private static final double PRECISION = 0.0025;

}
