package us.hebi.mobile.ui.controls;

import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;

/**
 * A choice among a few actions that follow from what the user just did. On iOS UIAlertController's action
 * sheet of iOS 27: from a source ({@link #show}) a popover pointing at it without Cancel, which grows out of it
 * and shrinks back, without one ({@link #showCentered}) the alert's card in the middle with the title, the
 * message and the actions as stacked capsules, Cancel the last, which moves as the alert. On Android
 * Material's modal bottom sheet with the actions as rows and no Cancel either way: a tap on the scrim, a drag
 * or back dismisses it. A tapped action closes it, then runs.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ActionSheet extends VBox {

    /**
     * How an action looks
     */
    public enum Style {
        /**
         * Destructive, e.g. Delete
         */
        DESTRUCTIVE
    }

    public ActionSheet() {
        getStyleClass().add("action-sheet");
        group.getStyleClass().add("group");
        header.getStyleClass().add("header");
        titleLabel.textProperty().addListener(obs -> layoutHeader());
        messageLabel.textProperty().addListener(obs -> layoutHeader());
        cancel.getStyleClass().add("cancel");
        cancel.setMaxWidth(Double.MAX_VALUE);
        Gestures.install(cancel).onTap(this::hide);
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

    public ActionSheet action(String text, Runnable action, Style... styles) {
        var row = Gestures.buttonLabel(text);
        row.getStyleClass().add("action");
        row.setWrapText(true);
        row.setMaxWidth(Double.MAX_VALUE);
        Gestures.install(row).onTap(() -> {
            hide();
            action.run();
        });
        for (Style style : styles) {
            switch (style) {
                case DESTRUCTIVE -> row.getStyleClass().add("destructive");
            }
        }
        group.getChildren().add(row);
        return this;
    }

    /**
     * The text of the cancel button on iOS, UIKit's "Cancel" in the default locale's language by default
     */
    public ActionSheet cancelText(String text) {
        cancel.setText(text);
        return this;
    }

    /**
     * Shows it from the node that it is about, e.g. the button that opened it, in a popover pointing at it on iOS
     */
    public void show(Node from) {
        var root = MobileRoot.of(from);
        if (root == null || root.getMotion() == Motion.Style.ANDROID) {
            Shell.showSheet(from, this, null);
            return;
        }
        var popover = new Popover(this);
        popover.grows = true;
        popover.show(from);
    }

    /**
     * Shows it without a source on the {@link MobileRoot} above the node, on iOS as the alert's card in the middle
     */
    public void showCentered(Node from) {
        Shell.showSheet(from, this, null);
    }

    public void hide() {
        var overlay = overlay();
        if (overlay != null) {
            overlay.hide();
        }
    }

    /**
     * False once it closes, also while it leaves
     */
    public boolean isShowing() {
        var overlay = overlay();
        return overlay != null && overlay.isShowing();
    }

    // the sheet or popover that shows it, null for none
    private Overlay overlay() {
        for (Node parent = getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof Overlay overlay) {
                return overlay;
            }
        }
        return null;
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
    private final Label cancel = Gestures.buttonLabel(Strings.get("action.cancel"));

}
