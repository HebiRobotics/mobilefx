package us.hebi.mobile.ui.controls;

import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Sheet that slides over the bottom of the screen, shown by {@link Shell#showSheet}. Holds grouped
 * actions (the selection's action sheet), a message with buttons (a confirmation) or a list that
 * scrolls below a fixed top (Add robot).
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class BottomSheet extends VBox {

    public BottomSheet() {
        getStyleClass().add("bottom-sheet");
        var grab = new Region() {
            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                var sheet = action == AccessibleAction.FIRE ? ModalSheet.of(this) : null;
                if (sheet != null) {
                    sheet.close();
                } else {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        grab.getStyleClass().add("grab");
        // a screen reader cannot drag the sheet down, so the handle closes it
        grab.setAccessibleRole(AccessibleRole.BUTTON);
        grab.setAccessibleText("Close sheet");
        titleLabel.getStyleClass().addAll("title", TextRole.TITLE.styleClass());
        titleLabel.setWrapText(true);
        getChildren().addAll(new StackPane(grab), titleLabel);
    }

    public BottomSheet(String title) {
        this();
        setTitle(title);
    }

    public final StringProperty titleProperty() {
        return titleLabel.textProperty();
    }

    public final String getTitle() {
        return titleLabel.getText();
    }

    public final void setTitle(String value) {
        titleLabel.setText(value);
    }

    public BottomSheet section(String name) {
        var label = new Label(name);
        label.getStyleClass().addAll("section", TextRole.SECTION.styleClass());
        getChildren().add(label);
        return this;
    }

    public BottomSheet action(Icon icon, String text, String hint, Runnable action) {
        var row = new HBox(icon.create()) {
            @Override
            public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                if (attribute == AccessibleAttribute.SELECTED) {
                    return getPseudoClassStates().contains(SELECTED);
                }
                return super.queryAccessibleAttribute(attribute, parameters);
            }

            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!Gestures.fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        row.getStyleClass().add("action");
        row.setAccessibleRole(AccessibleRole.BUTTON);
        row.setAccessibleText(text);
        row.setAccessibleHelp(hint);
        var label = new Label(text);
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        row.getChildren().add(label);
        if (hint != null) {
            var hintLabel = new Label(hint);
            hintLabel.getStyleClass().addAll("hint", TextRole.SECONDARY.styleClass());
            row.getChildren().add(hintLabel);
        }
        Gestures.install(row).onTap(action);
        getChildren().add(row);
        lastAction = row;
        return this;
    }

    /**
     * One of several values to pick from, the current one checked
     */
    public BottomSheet choice(String text, boolean selected, Runnable action) {
        action(Icons.CHECK, text, null, action);
        lastAction.getStyleClass().add("choice");
        lastAction.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        lastAction.pseudoClassStateChanged(SELECTED, selected);
        return this;
    }

    /**
     * Marks the last action as destructive
     */
    public BottomSheet danger() {
        lastAction.getStyleClass().add("danger");
        return this;
    }

    /**
     * Greys out the last action, which then ignores taps. Its hint says why.
     */
    public BottomSheet disabled() {
        lastAction.setDisable(true);
        return this;
    }

    public BottomSheet message(String text) {
        var label = new Label(text);
        label.getStyleClass().add("message");
        label.setWrapText(true);
        getChildren().add(label);
        return this;
    }

    public BottomSheet buttons(Node... buttons) {
        var row = new HBox(buttons);
        row.getStyleClass().add("buttons");
        for (Node button : buttons) {
            HBox.setHgrow(button, Priority.ALWAYS);
            if (button instanceof Region region) {
                region.setMaxWidth(Double.MAX_VALUE);
            }
        }
        getChildren().add(row);
        return this;
    }

    /**
     * A list below what came before, which stays put while the list scrolls. The list fills the rest
     * of the sheet, and a drag down at its top drags the sheet.
     */
    public BottomSheet scrollArea(ScrollPane scroll) {
        scroll.getStyleClass().add("sheet-list");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().add(scroll);
        scrollArea = scroll;
        return this;
    }

    ScrollPane getScrollArea() {
        return scrollArea;
    }

    private final Label titleLabel = new Label();
    private Node lastAction;
    private ScrollPane scrollArea;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
