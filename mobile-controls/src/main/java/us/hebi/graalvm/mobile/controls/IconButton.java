package us.hebi.graalvm.mobile.controls;

import javafx.scene.layout.StackPane;

/**
 * A 48x48 touch target around a 24x24 icon, e.g. back, the bulb in a row or the app bar actions
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class IconButton extends StackPane {

    public IconButton(Icons icon, Runnable action) {
        super(icon.create());
        getStyleClass().add("icon-button");
        Gestures.install(this).onTap(action);
    }

}
