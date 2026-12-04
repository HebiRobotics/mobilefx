package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.scene.control.ToggleButton;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Switch as UISwitch and Material 3's switch: the on/off state of a setting. It is a ToggleButton drawn as a switch by
 * the themes ({@link SwitchSkin}). Any ToggleButton with the style class "switch" looks the same.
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
     * While selectedProperty is bound, fires only the action, as Compose's Switch(checked, onCheckedChange)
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
