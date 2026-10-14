package us.hebi.graalvm.mobile.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Button;

/**
 * A compact suggested action with an icon before the text, e.g. "Add to calendar" under a message. A
 * Button with the style classes "chip" and "assist": Material 3's outlined assist chip on Android, a
 * plain capsule button on iOS. Unlike {@link Chip} it has no selection, a tap runs the action.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class AssistChip extends Button {

    public AssistChip() {
        getStyleClass().addAll("chip", "assist");
        icon.addListener((obs, old, value) -> setGraphic(value == null ? null : value.create()));
    }

    public AssistChip(Icons icon, String text, Runnable action) {
        this();
        setIcon(icon);
        setText(text);
        setOnAction(event -> action.run());
    }

    public final ObjectProperty<Icons> iconProperty() {
        return icon;
    }

    public final Icons getIcon() {
        return icon.get();
    }

    public final void setIcon(Icons value) {
        icon.set(value);
    }

    private final ObjectProperty<Icons> icon = new SimpleObjectProperty<>(this, "icon");

}
