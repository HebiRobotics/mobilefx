package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;

/**
 * The menu form of an app bar action that moves into the overflow menu. As the items of Compose's AppBarRow and
 * UIBarButtonItem's in the ellipsis menu do, it carries the icon and label: an icon button's icon and words, and a
 * toggle as a check item that follows its selection both ways
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class ActionMenuItems {

    /**
     * Null for a node without one, which stays in the bar
     */
    static MenuItem of(Node action) {
        if (action instanceof IconButton button && (button.getIcon() != null || button.getAccessibleText() != null)) {
            var item = button.isToggleable() ? createCheckItem(button.selectedProperty()) : new MenuItem();
            item.textProperty().bind(Bindings.createStringBinding(() -> button.getAccessibleText() != null
                    ? button.getAccessibleText() : button.getIcon() != null ? button.getIcon().getText() : null,
                    button.accessibleTextProperty(), button.iconProperty()));
            item.graphicProperty().bind(Bindings.createObjectBinding(
                    () -> button.getIcon() != null ? button.getIcon().create() : null, button.iconProperty()));
            // the check item already flipped the selection, as the button's own tap does before its action
            item.setOnAction(event -> button.fireEvent(new ActionEvent(button, button)));
            item.disableProperty().bind(button.disableProperty());
            return item;
        }
        if (action instanceof ToggleButton toggle && hasWords(toggle)) {
            var item = createCheckItem(toggle.selectedProperty());
            bindLabel(item, toggle);
            item.setOnAction(event -> toggle.fireEvent(new ActionEvent(toggle, toggle)));
            return item;
        }
        if (action instanceof Button button && hasWords(button)) {
            var item = new MenuItem();
            bindLabel(item, button);
            item.setOnAction(event -> button.fire());
            return item;
        }
        return null;
    }

    // Follows the selection in both directions unless it is bound. A bound selection belongs to the model, so the item
    // only fires the action.
    private static CheckMenuItem createCheckItem(BooleanProperty selected) {
        var item = new CheckMenuItem();
        item.setSelected(selected.get());
        selected.addListener((obs, old, value) -> item.setSelected(value));
        item.selectedProperty().addListener((obs, old, value) -> {
            if (!selected.isBound()) {
                selected.set(value);
            } else if (value != selected.get()) {
                item.setSelected(selected.get());
            }
        });
        return item;
    }

    private static boolean hasWords(Labeled button) {
        return button.getText() != null && !button.getText().isEmpty() || button.getAccessibleText() != null;
    }

    private static void bindLabel(MenuItem item, Labeled button) {
        item.textProperty().bind(Bindings.createStringBinding(() -> button.getText() != null && !button.getText().isEmpty()
                ? button.getText() : button.getAccessibleText(), button.textProperty(), button.accessibleTextProperty()));
        item.disableProperty().bind(button.disableProperty());
    }

}
