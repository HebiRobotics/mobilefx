package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/**
 * Text button with an optional leading icon. Variants are style classes: primary, danger, or
 * none for the neutral one.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class TextButton extends HBox {

    public TextButton(String text, Runnable action) {
        this(null, text, action);
    }

    public TextButton(Icons icon, String text, Runnable action) {
        getStyleClass().add("text-button");
        if (icon != null) {
            getChildren().add(icon.create());
        }
        label.setText(text);
        getChildren().add(label);
        Gestures.install(this).onTap(action);
    }

    public TextButton withStyle(String styleClass) {
        getStyleClass().add(styleClass);
        return this;
    }

    public Label getLabel() {
        return label;
    }

    private final Label label = new Label();

}
