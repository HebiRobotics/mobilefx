package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * A choice among a few actions for what the user just did, shown as a sheet by {@link #show}. On iOS
 * UIAlertController's action sheet of iOS 27: the alert's card in the middle with the title, the message
 * and the actions as stacked capsules, Cancel the last. On Android Material's modal bottom sheet with the
 * actions as rows, which the scrim, a drag or back dismiss instead of Cancel. A tapped action closes the
 * sheet, then runs.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ActionSheet extends VBox {

    /**
     * @param title   null for none
     * @param message null for none, a line under the title that says what the actions act on
     */
    public ActionSheet(String title, String message) {
        getStyleClass().add("action-sheet");
        group.getStyleClass().add("group");
        if (title != null || message != null) {
            var header = new VBox();
            header.getStyleClass().add("header");
            if (title != null) {
                header.getChildren().add(label(title, "title"));
            }
            if (message != null) {
                header.getChildren().add(label(message, "message"));
            }
            group.getChildren().add(header);
        }
        cancel.getStyleClass().add("cancel");
        cancel.setMaxWidth(Double.MAX_VALUE);
        Gestures.install(cancel).onTap(this::close);
        var body = new VBox(group, cancel);
        body.getStyleClass().add("body");
        getChildren().add(body);
    }

    public ActionSheet action(String text, Runnable action) {
        var row = Gestures.buttonLabel(text);
        row.getStyleClass().add("action");
        row.setWrapText(true);
        row.setMaxWidth(Double.MAX_VALUE);
        Gestures.install(row).onTap(() -> {
            close();
            action.run();
        });
        group.getChildren().add(row);
        lastAction = row;
        return this;
    }

    /**
     * Marks the last action as destructive, e.g. Delete
     */
    public ActionSheet destructive() {
        if (lastAction == null) {
            throw new IllegalStateException("no action to mark yet");
        }
        lastAction.getStyleClass().add("destructive");
        return this;
    }

    /**
     * The text of the cancel button on iOS, "Cancel" by default
     */
    public ActionSheet cancelText(String text) {
        cancel.setText(text);
        return this;
    }

    /**
     * Shows it as a sheet on the {@link MobileRoot} above the node, as {@link Shell#showSheet} does
     *
     * @param from a node below the root, e.g. the shell
     */
    public void show(Node from) {
        Shell.showSheet(from, this, null);
    }

    private void close() {
        var sheet = ModalSheet.of(this);
        if (sheet != null) {
            sheet.close();
        }
    }

    private static Label label(String text, String styleClass) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        return label;
    }

    private final VBox group = new VBox();
    private final Label cancel = Gestures.buttonLabel("Cancel");
    private Label lastAction;

}
