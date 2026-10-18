package us.hebi.mobile.ui.controls;

import javafx.scene.control.Button;
import javafx.scene.control.skin.ButtonSkin;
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
@Reachable(condition = Button.class, classes = {RippleButtonSkin.class, ButtonSkin.class}, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class RippleButtonSkin extends ButtonSkin {

    public RippleButtonSkin(Button control) {
        super(control);
        ripple.follow(control);
        getChildren().add(0, ripple);
    }

    @Override
    public void dispose() {
        ripple.unfollow();
        getChildren().remove(ripple);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        ripple.layoutIn(getChildren());
    }

    private final Ripple ripple = new Ripple();

}
