package us.hebi.graalvm.mobile.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Text button with an optional leading icon. Variants are style classes: primary, danger, or
 * none for the neutral one.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class TextButton extends HBox {

    public TextButton() {
        getStyleClass().add("text-button");
        getChildren().add(label);
        icon.addListener((obs, old, value) -> {
            getChildren().setAll(label);
            if (value != null) {
                getChildren().add(0, value.create());
            }
            pseudoClassStateChanged(LEADING_ICON, value != null);
        });
        setAccessibleRole(AccessibleRole.BUTTON);
        Gestures.install(this).onTap(this::fire);
    }

    public TextButton(String text, Runnable action) {
        this(null, text, action);
    }

    public TextButton(Icon icon, String text, Runnable action) {
        this();
        setIcon(icon);
        setText(text);
        setOnAction(event -> action.run());
    }

    public TextButton withStyle(String styleClass) {
        getStyleClass().add(styleClass);
        return this;
    }

    public Label getLabel() {
        return label;
    }

    public final StringProperty textProperty() {
        return label.textProperty();
    }

    public final String getText() {
        return label.getText();
    }

    public final void setText(String value) {
        label.setText(value);
    }

    /**
     * Before the text, null for none
     */
    public final ObjectProperty<Icon> iconProperty() {
        return icon;
    }

    public final Icon getIcon() {
        return icon.get();
    }

    public final void setIcon(Icon value) {
        icon.set(value);
    }

    /**
     * Called by a tap
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    private void fire() {
        fireEvent(new ActionEvent(this, this));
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
    private final ObjectProperty<Icon> icon = new SimpleObjectProperty<>(this, "icon");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new ObjectPropertyBase<>() {
        @Override
        protected void invalidated() {
            setEventHandler(ActionEvent.ACTION, get());
        }

        @Override
        public Object getBean() {
            return TextButton.this;
        }

        @Override
        public String getName() {
            return "onAction";
        }
    };

    private static final PseudoClass LEADING_ICON = PseudoClass.getPseudoClass("leading-icon");

}
