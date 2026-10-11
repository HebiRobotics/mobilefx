package us.hebi.graalvm.mobile.controls;

import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Labeled text field with its problem underneath, e.g. a malformed address
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class FormField extends VBox {

    public FormField(String name, String value) {
        getStyleClass().add("form-field");
        var label = new Label(name);
        label.getStyleClass().add("name");
        field.setText(value);
        field.setPromptText(name);
        // focus only on a tap, a focused field at start would open the keyboard
        field.setFocusTraversable(false);
        problem.getStyleClass().add("problem");
        problem.setWrapText(true);
        problem.visibleProperty().bind(problem.textProperty().isNotEmpty());
        problem.managedProperty().bind(problem.visibleProperty());
        getChildren().addAll(label, field, problem);
    }

    public TextField getField() {
        return field;
    }

    /**
     * The input without surrounding whitespace
     */
    public String getText() {
        return field.getText() == null ? "" : field.getText().trim();
    }

    /**
     * @param message what is wrong with the input, null if nothing
     */
    public void setProblem(String message) {
        problem.setText(message == null ? "" : message);
        field.pseudoClassStateChanged(INVALID, message != null);
    }

    private final TextField field = new TextField();
    private final Label problem = new Label();

    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

}
