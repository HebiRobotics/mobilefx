package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Objects;

/**
 * ActionSheet: a choice among a few actions that follow from what the user just did. On iOS it is UIAlertController's
 * action sheet of iOS 27. On Android it is Material 3's modal bottom sheet. On iOS with a source ({@link #show}) it is
 * a popover pointing at the source without Cancel. The popover grows out of the source and shrinks back. Without a
 * source ({@link #centeredProperty()}) it is the alert's card in the middle with the title, the message, and the
 * actions as stacked capsules, with Cancel last. The card moves as the alert does. On Android it is the sheet with the
 * actions as rows and no Cancel either way. A tap on the scrim, a drag, or back dismisses it. A tapped action closes
 * the sheet and runs once the sheet has gone.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ActionSheet extends VBox implements Overlay {

    public ActionSheet() {
        getStyleClass().add("action-sheet");
        getProperties().put(SheetContent.class, new SheetContent() {
            @Override
            public void shownChanged() {
                overlayState.update();
            }

            @Override
            public void removed() {
                overlayState.fireHidden();
            }

            @Override
            public void handedOver() {
                overlayState.runAfterHidden();
            }
        });
        group.getStyleClass().add("group");
        header.getStyleClass().add("header");
        titleLabel.textProperty().addListener(obs -> layoutHeader());
        messageLabel.textProperty().addListener(obs -> layoutHeader());
        cancel.getStyleClass().add("cancel");
        cancel.setMaxWidth(Double.MAX_VALUE);
        Gestures.target(cancel).onTap(this::hide);
        actions.addListener((InvalidationListener) obs -> layoutActions());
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
     * Shows one action that confirms what the user just did. On iOS that is an action sheet from the node, as
     * UIAlertController's. On Android it is {@link SceneDialog#confirm}, as Material has no action sheet. Android's
     * alert uses the action's text as its title when there is neither a title nor a message.
     *
     * @param title   null for none
     * @param message null for none
     * @return the sheet or the dialog, for example to run something once it has gone
     */
    public static Overlay confirm(Node from, String title, String message, String action, Runnable run,
                                  ActionStyle... styles) {
        Objects.requireNonNull(from, "from");
        var root = MobileRoot.of(from);
        if (root != null && root.getMotion() == Motion.Scheme.ANDROID) {
            var alertTitle = title == null && message == null ? action : title;
            return SceneDialog.confirm(from, alertTitle, message, action, null, run, styles);
        }
        var sheet = new ActionSheet(title, message).action(action, run, styles);
        sheet.show(from);
        return sheet;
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

    /**
     * The actions in their order. The sheet shows their text and styles. A tapped one closes the sheet and runs once
     * the sheet has gone.
     */
    public final ObservableList<Action> getActions() {
        return actions;
    }

    /**
     * Adds an action to {@link #getActions()}
     */
    public ActionSheet action(String text, Runnable action, ActionStyle... styles) {
        actions.add(new Action(text, action, styles));
        return this;
    }

    // below the header
    private void layoutActions() {
        group.getChildren().retainAll(header);
        for (Action action : actions) {
            var row = Gestures.buttonLabel(action.getText());
            row.getStyleClass().add("action");
            row.setWrapText(true);
            row.setMaxWidth(Double.MAX_VALUE);
            Gestures.target(row).onTap(() -> overlayState.hideThen(overlay(), action.getOnAction()));
            for (ActionStyle style : action.getStyles()) {
                switch (style) {
                    case DESTRUCTIVE -> row.getStyleClass().add("destructive");
                    case DISABLED -> row.setDisable(true);
                }
            }
            group.getChildren().add(row);
        }
    }

    /**
     * The text of the cancel button on iOS, UIKit's "Cancel" in the default locale's language by default
     */
    public final StringProperty cancelTextProperty() {
        return cancel.textProperty();
    }

    public final String getCancelText() {
        return cancel.getText();
    }

    public final void setCancelText(String value) {
        cancel.setText(value);
    }

    /**
     * Shows the sheet from the node it is about, such as the button that opened it. On iOS it is a popover pointing at
     * that node. A centered one shows on the {@link MobileRoot} above the node, on iOS as the alert's card in the
     * middle.
     */
    public void show(Node from) {
        var root = MobileRoot.of(from);
        if (isCentered() || root == null || root.getMotion() == Motion.Scheme.ANDROID) {
            var sheet = Shell.showSheet(from, this, null);
            if (sheet != null) {
                shownIn = sheet;
            }
            overlayState.update();
            return;
        }
        var popover = new Popover(this);
        popover.grows = true;
        shownIn = popover;
        popover.show(from);
    }

    /**
     * Without a source. On iOS {@link #show} then puts it in the alert's card in the middle instead of a popover.
     * False by default.
     */
    public final BooleanProperty centeredProperty() {
        return centered;
    }

    public final boolean isCentered() {
        return centered.get();
    }

    public final void setCentered(boolean value) {
        centered.set(value);
    }

    @Override
    public void hide() {
        var overlay = overlay();
        if (overlay != null) {
            overlay.hide();
        }
    }

    /**
     * False once it closes, also while it leaves
     */
    @Override
    public final boolean isShowing() {
        var overlay = overlay();
        return overlay != null && overlay.isShowing();
    }

    /**
     * Follows {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    /**
     * Called once it is on its layer, before its entrance motion ends
     */
    public final ObjectProperty<Runnable> onShownProperty() {
        return overlayState.onShown;
    }

    public final Runnable getOnShown() {
        return overlayState.onShown.get();
    }

    public final void setOnShown(Runnable handler) {
        overlayState.onShown.set(handler);
    }

    /**
     * Called once it has gone, after its exit motion
     */
    public final ObjectProperty<Runnable> onHiddenProperty() {
        return overlayState.onHidden;
    }

    public final Runnable getOnHidden() {
        return overlayState.onHidden.get();
    }

    public final void setOnHidden(Runnable handler) {
        overlayState.onHidden.set(handler);
    }

    // the sheet or popover that shows it, also before the popover's skin took it, null for none
    private LayerEntry overlay() {
        for (Node parent = getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof LayerEntry overlay) {
                return overlay;
            }
        }
        return shownIn;
    }

    private static Label label(String styleClass) {
        var label = new Label();
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        return label;
    }

    private final ObservableList<Action> actions = FXCollections.observableArrayList();
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private LayerEntry shownIn;
    private final BooleanProperty centered = new SimpleBooleanProperty(this, "centered");
    private final VBox group = new VBox();
    private final VBox header = new VBox();
    private final Label titleLabel = label("title");
    private final Label messageLabel = label("message");
    private final Label cancel = Gestures.buttonLabel(Strings.get("action.cancel"));

}
