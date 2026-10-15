package us.hebi.mobile.ui.controls;

import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;

/**
 * A choice among a few actions that follow from what the user just did, shown as a sheet by {@link #show}.
 * On iOS UIAlertController's action sheet of iOS 27: the alert's card in the middle with the title, the
 * message and the actions as stacked capsules, Cancel the last. On Android Material's modal bottom sheet
 * with the actions as rows and no Cancel: a tap on the scrim, a drag or back dismisses it. A tapped action
 * closes the sheet, then runs.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ActionSheet extends VBox {

    public ActionSheet() {
        getStyleClass().add("action-sheet");
        group.getStyleClass().add("group");
        header.getStyleClass().add("header");
        titleLabel.textProperty().addListener(obs -> layoutHeader());
        messageLabel.textProperty().addListener(obs -> layoutHeader());
        cancel.getStyleClass().add("cancel");
        cancel.setMaxWidth(Double.MAX_VALUE);
        Gestures.install(cancel).onTap(this::close);
        var body = new VBox(group, cancel);
        body.getStyleClass().add("body");
        getChildren().add(body);
    }

    /**
     * @param title   null for none
     * @param message null for none, a line under the title that says what the actions act on
     */
    public ActionSheet(String title, String message) {
        this();
        setTitle(title);
        setMessage(message);
    }

    /**
     * Null for none
     */
    public final StringProperty titleProperty() {
        return titleLabel.textProperty();
    }

    public final String getTitle() {
        return titleLabel.getText();
    }

    public final void setTitle(String value) {
        titleLabel.setText(value);
    }

    /**
     * A line under the title that says what the actions act on, null for none
     */
    public final StringProperty messageProperty() {
        return messageLabel.textProperty();
    }

    public final String getMessage() {
        return messageLabel.getText();
    }

    public final void setMessage(String value) {
        messageLabel.setText(value);
    }

    // above the actions while it has a title or a message
    private void layoutHeader() {
        var labels = new ArrayList<Node>();
        if (getTitle() != null) {
            labels.add(titleLabel);
        }
        if (getMessage() != null) {
            labels.add(messageLabel);
        }
        header.getChildren().setAll(labels);
        if (labels.isEmpty()) {
            group.getChildren().remove(header);
        } else if (!group.getChildren().contains(header)) {
            group.getChildren().add(0, header);
        }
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

    private static Label label(String styleClass) {
        var label = new Label();
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        return label;
    }

    private final VBox group = new VBox();
    private final VBox header = new VBox();
    private final Label titleLabel = label("title");
    private final Label messageLabel = label("message");
    private final Label cancel = Gestures.buttonLabel("Cancel");
    private Label lastAction;

}
