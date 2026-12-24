package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.scene.control.ToggleButton;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * A switch that turns a setting on or off. It is a ToggleButton that the themes draw as a switch ({@link SwitchSkin}),
 * so any other ToggleButton with the style class "switch" looks the same.
 * <p>
 * Similar to UISwitch in UIKit and Switch in Compose.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Switch extends ToggleButton {

    public Switch() {
        getStyleClass().add("switch");
    }

    /**
     * Toggles the switch and fires the action. If {@code selectedProperty} is bound, it only fires the action, similar
     * to Switch(checked, onCheckedChange) in Compose.
     */
    @Override
    public void fire() {
        if (!selectedProperty().isBound()) {
            super.fire();
        } else if (!isDisabled()) {
            fireEvent(new ActionEvent());
        }
    }

}
