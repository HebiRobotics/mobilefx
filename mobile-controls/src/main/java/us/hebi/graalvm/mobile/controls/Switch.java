package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ToggleButton;

/**
 * On/off state of a setting, a ToggleButton that the themes draw as a switch ({@link SwitchSkin}).
 * Any ToggleButton with the style class "switch" looks the same.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Switch extends ToggleButton {

    public Switch() {
        getStyleClass().add("switch");
    }

}
