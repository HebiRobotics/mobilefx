package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.scene.control.ToggleButton;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Switch as UISwitch and Material 3's switch: the on/off state of a setting, a ToggleButton that the themes draw
 * as a switch ({@link SwitchSkin}).
 * Any ToggleButton with the style class "switch" looks the same.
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
     * Fires the action alone while selectedProperty is bound, as Compose's Switch(checked, onCheckedChange)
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
