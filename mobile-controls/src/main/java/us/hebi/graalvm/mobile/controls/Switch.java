package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ToggleButton;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * On/off state of a setting, a ToggleButton that the themes draw as a switch ({@link SwitchSkin}).
 * Any ToggleButton with the style class "switch" looks the same.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Switch extends ToggleButton {

    public Switch() {
        getStyleClass().add("switch");
    }

}
