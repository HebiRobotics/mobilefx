package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.shape.Circle;

/**
 * Icon set of an app, which the controls accept in addition to the built-in one
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public enum AppIcons implements Icon {

    ROBOT("Robot");

    AppIcons(String text) {
        this.text = text;
    }

    @Override
    public String getText() {
        return text;
    }

    @Override
    public Node create() {
        var dot = new Circle(12);
        dot.getStyleClass().add("app-icon");
        return dot;
    }

    private final String text;

}
