package us.hebi.graalvm.mobile.controls;

import javafx.event.EventHandler;
import javafx.scene.control.Button;
import javafx.scene.control.skin.ButtonSkin;
import javafx.scene.input.MouseEvent;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Button's own skin with Android's touch ripple ({@link Ripple}) between the background and the
 * label, from the touch point while armed by a finger, from the middle by a key. Without motion
 * the ripple is a plain press layer.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Button.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class RippleButtonSkin extends ButtonSkin {

    public RippleButtonSkin(Button control) {
        super(control);
        getChildren().add(0, ripple);
        // a filter, so the point is there before the behavior arms the button
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        registerChangeListener(control.armedProperty(), obs -> {
            boolean animated = Motion.isOn(control);
            if (control.isArmed()) {
                double x = Double.isNaN(pressX) ? control.getWidth() / 2 : pressX;
                double y = Double.isNaN(pressY) ? control.getHeight() / 2 : pressY;
                ripple.press(x, y, animated);
            } else {
                ripple.release(animated);
            }
            pressX = Double.NaN;
            pressY = Double.NaN;
        });
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        getChildren().remove(ripple);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        // LabeledSkinBase replaces all children when the graphic or the content display changes
        if (getChildren().isEmpty() || getChildren().get(0) != ripple) {
            getChildren().remove(ripple);
            getChildren().add(0, ripple);
        }
        var control = getSkinnable();
        ripple.cover(control.getWidth(), control.getHeight(), control.getBackground());
    }

    private final Ripple ripple = new Ripple();
    private double pressX = Double.NaN;
    private double pressY = Double.NaN;
    private final EventHandler<MouseEvent> onPress = event -> {
        pressX = event.getX();
        pressY = event.getY();
    };

}
