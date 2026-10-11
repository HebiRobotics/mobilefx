package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Centered icon, title and one line of explanation for a screen with nothing to show yet
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class EmptyState extends VBox {

    public EmptyState(Icons icon, String title, String text) {
        getStyleClass().add("empty-state");
        var titleLabel = new Label(title);
        titleLabel.getStyleClass().add("title");
        var textLabel = new Label(text);
        textLabel.getStyleClass().add("text");
        textLabel.setWrapText(true);
        getChildren().addAll(icon.create(), titleLabel, textLabel);
    }

}
