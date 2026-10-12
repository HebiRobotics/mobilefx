package us.hebi.graalvm.mobile.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.layout.StackPane;

/**
 * A 48x48 touch target around a 24x24 icon, e.g. back, the bulb in a row or the app bar actions. A
 * screen reader says the icon's text unless the app sets the accessible text.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class IconButton extends StackPane {

    public IconButton(Icons icon, Runnable action) {
        super(icon.create());
        getStyleClass().add("icon-button");
        setAccessibleRole(AccessibleRole.BUTTON);
        setAccessibleText(icon.getText());
        Gestures.install(this).onTap(action);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (!Gestures.fire(this, action)) {
            super.executeAccessibleAction(action, parameters);
        }
    }

}
