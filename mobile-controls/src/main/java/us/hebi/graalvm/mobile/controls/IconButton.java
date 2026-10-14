package us.hebi.graalvm.mobile.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.layout.StackPane;

/**
 * A 48x48 touch target around a 24x24 icon, e.g. back, the bulb in a row or the app bar actions. A
 * screen reader says the icon's text unless the app sets the accessible text.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class IconButton extends StackPane {

    public IconButton() {
        getStyleClass().add("icon-button");
        setAccessibleRole(AccessibleRole.BUTTON);
        icon.addListener((obs, old, value) -> {
            if (value == null) {
                getChildren().clear();
            } else {
                getChildren().setAll(value.create());
            }
        });
        Gestures.install(this).onTap(this::fire);
    }

    public IconButton(Icons icon, Runnable action) {
        this();
        setIcon(icon);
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
        if (attribute == AccessibleAttribute.TEXT && getAccessibleText() == null && getIcon() != null) {
            return getIcon().getText();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (!Gestures.fire(this, action)) {
            super.executeAccessibleAction(action, parameters);
        }
    }

    private final ObjectProperty<Icons> icon = new SimpleObjectProperty<>(this, "icon");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new ObjectPropertyBase<>() {
        @Override
        protected void invalidated() {
            setEventHandler(ActionEvent.ACTION, get());
        }

        @Override
        public Object getBean() {
            return IconButton.this;
        }

        @Override
        public String getName() {
            return "onAction";
        }
    };

}
