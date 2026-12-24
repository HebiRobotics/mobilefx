package us.hebi.mobilefx.controls;

import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.ToggleButtonSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The stock skin of ToggleButton with the touch ripple of Android ({@link Ripple}), the same as
 * {@link RippleButtonSkin} for a Button. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ToggleButton.class, classes = {RippleToggleButtonSkin.class, ToggleButtonSkin.class}, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class RippleToggleButtonSkin extends ToggleButtonSkin {

    public RippleToggleButtonSkin(ToggleButton control) {
        super(control);
        ripple.install(control);
        getChildren().add(0, ripple);
    }

    @Override
    public void dispose() {
        ripple.uninstall();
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
