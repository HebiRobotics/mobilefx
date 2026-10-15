package us.hebi.mobile.ui.controls;

import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Labeled text field with its problem underneath, e.g. a malformed address
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class FormField extends VBox {

    public FormField() {
        getStyleClass().add("form-field");
        name.getStyleClass().addAll("name", TextRole.SMALL.styleClass());
        name.textProperty().addListener((obs, old, text) -> field.setPromptText(text));
        // a screen reader says the name as the field's label, not once more before it
        name.setLabelFor(field);
        field.getStyleClass().add(TextRole.BODY.styleClass());
        // focus only on a tap, a focused field at start would open the keyboard
        field.setFocusTraversable(false);
        problem.getStyleClass().addAll("problem", TextRole.SMALL.styleClass());
        problem.setWrapText(true);
        problem.visibleProperty().bind(problem.textProperty().isNotEmpty());
        problem.managedProperty().bind(problem.visibleProperty());
        getChildren().addAll(name, field, problem);
    }

    public FormField(String name, String value) {
        this();
        setText(value);
        setName(name);
    }

    public TextField getField() {
        return field;
    }

    /**
     * The label above the field, also its prompt
     */
    public final StringProperty nameProperty() {
        return name.textProperty();
    }

    public final String getName() {
        return name.getText();
    }

    public final void setName(String value) {
        name.setText(value);
    }

    /**
     * The field's text as typed, {@link #getText} trims it
     */
    public final StringProperty textProperty() {
        return field.textProperty();
    }

    /**
     * The input without surrounding whitespace
     */
    public String getText() {
        return field.getText() == null ? "" : field.getText().trim();
    }

    public final void setText(String value) {
        field.setText(value);
    }

    /**
     * @param message what is wrong with the input, null if nothing
     */
    public void setProblem(String message) {
        problem.setText(message == null ? "" : message);
        field.pseudoClassStateChanged(INVALID, message != null);
    }

    private final Label name = new Label();
    private final TextField field = new TextField();
    private final Label problem = new Label();

    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

}
