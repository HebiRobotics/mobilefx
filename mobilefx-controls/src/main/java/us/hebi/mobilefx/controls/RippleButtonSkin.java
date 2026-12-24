package us.hebi.mobilefx.controls;

import javafx.beans.value.ChangeListener;
import javafx.scene.control.Button;
import javafx.scene.control.skin.ButtonSkin;
import javafx.scene.effect.Effect;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Button's own skin with Android's touch ripple ({@link Ripple}) between the background and the label. It starts from
 * the touch point while armed by a finger, and from the middle by a key. Without motion the ripple is a plain press
 * layer. Cached while the theme gives the button a shadow (the style class elevated). Public for the stylesheet, not
 * API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Button.class, classes = {RippleButtonSkin.class, ButtonSkin.class}, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class RippleButtonSkin extends ButtonSkin {

    public RippleButtonSkin(Button control) {
        super(control);
        ripple.install(control);
        getChildren().add(0, ripple);
        control.effectProperty().addListener(elevation);
        cacheShadow(control.getEffect());
    }

    @Override
    public void dispose() {
        ripple.uninstall();
        getSkinnable().effectProperty().removeListener(elevation);
        if (cachedShadow) {
            getSkinnable().setCache(false);
        }
        getChildren().remove(ripple);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        ripple.layoutIn(getChildren());
    }

    private final Ripple ripple = new Ripple();

    // The shadow would otherwise render offscreen every frame in an uncached viewport, as the card's does. A button
    // cached by the app or its class stays cached.
    private void cacheShadow(Effect effect) {
        var button = getSkinnable();
        if (effect != null && !button.isCache()) {
            button.setCache(true);
            cachedShadow = true;
        } else if (effect == null && cachedShadow) {
            button.setCache(false);
            cachedShadow = false;
        }
    }

    private final ChangeListener<Effect> elevation = (obs, old, value) -> cacheShadow(value);
    private boolean cachedShadow;

}
