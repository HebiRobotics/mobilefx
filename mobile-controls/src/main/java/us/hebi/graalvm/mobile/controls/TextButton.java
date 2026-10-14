package us.hebi.graalvm.mobile.controls;

import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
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
            pseudoClassStateChanged(LEADING_ICON, true);
        }
        label.setText(text);
        getChildren().add(label);
        setAccessibleRole(AccessibleRole.BUTTON);
        Gestures.install(this).onTap(action);
    }

    public TextButton withStyle(String styleClass) {
        getStyleClass().add(styleClass);
        return this;
    }

    public Label getLabel() {
        return label;
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT && getAccessibleText() == null) {
            return label.getText();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (!Gestures.fire(this, action)) {
            super.executeAccessibleAction(action, parameters);
        }
    }

    private final Label label = new Label();

    private static final PseudoClass LEADING_ICON = PseudoClass.getPseudoClass("leading-icon");

}
