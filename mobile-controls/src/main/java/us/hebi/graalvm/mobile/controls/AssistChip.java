package us.hebi.graalvm.mobile.controls;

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

    public AssistChip(Icons icon, String text, Runnable action) {
        super(text, icon.create());
        getStyleClass().addAll("chip", "assist");
        setOnAction(event -> action.run());
    }

}
