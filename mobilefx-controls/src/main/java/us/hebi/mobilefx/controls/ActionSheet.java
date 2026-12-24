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
 * Shows a choice among a few actions that follow from what the user just did. A tap on an action closes the sheet and
 * runs the action once the sheet is gone. A tap outside of the sheet or navigating back dismisses it.
 * <p>
 * The look depends on the platform:
 * <ul>
 * <li>iOS: a popover without a Cancel button that points at the node given to {@link #show}. The popover grows out of
 * the node and shrinks back. With {@link #centeredProperty()} the sheet is a card in the middle of the screen with the
 * title, the message, and the actions as stacked capsules, with Cancel last. The card moves like an alert.</li>
 * <li>Android: a modal bottom sheet with the actions as rows and without Cancel. Users can also dismiss the sheet by
 * dragging it down.</li>
 * </ul>
 * <p>
 * Similar to the action sheet of UIAlertController in iOS 27 and to the modal bottom sheet in Material 3.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ActionSheet extends VBox implements Overlay {

    public ActionSheet() {
        getStyleClass().add("action-sheet");
        getProperties().put(SheetContentListener.class, new SheetContentListener() {
            @Override
            public void onShownChanged() {
                overlayState.update();
            }

            @Override
            public void onRemoved() {
                overlayState.fireHidden();
            }

            @Override
            public void onHandedOver() {
                overlayState.runAfterHidden();
            }
        });
        group.getStyleClass().add("group");
        header.getStyleClass().add("header");
        titleLabel.textProperty().addListener(obs -> updateHeader());
        messageLabel.textProperty().addListener(obs -> updateHeader());
        cancel.getStyleClass().add("cancel");
        cancel.setMaxWidth(Double.MAX_VALUE);
        Gestures.install(cancel).onTap(this::hide);
        actions.addListener((InvalidationListener) obs -> updateActions());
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
     * Asks the user to confirm with a single action. On iOS this is an action sheet that points at the node. Material
     * has no action sheet, so on Android it is {@link SceneDialog#confirm}. The dialog uses the text of the action as
     * the title when there is neither a title nor a message.
     * <p>
     * Similar to UIAlertController in UIKit.
     *
     * @param title   null for none
     * @param message null for none
     * @return the sheet or the dialog, for example to run something once it has gone
     */
    public static Overlay confirm(Node from, String title, String message, String action, Runnable run,
                                  ActionStyle... styles) {
        Objects.requireNonNull(from, "from");
        var root = MobileRoot.of(from);
        if (root != null && root.getMotion().isAndroid()) {
            var alertTitle = title == null && message == null ? action : title;
            return SceneDialog.confirm(from, alertTitle, message, action, null, run, styles);
        }
        var sheet = new ActionSheet(title, message).addAction(action, run, styles);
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

    // the title and the message above the actions, if there are any
    private void updateHeader() {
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
     * The actions in the order they are shown. The sheet only shows the text and the styles of an action. A tap closes
     * the sheet and runs the action once the sheet is gone.
     */
    public final ObservableList<Action> getActions() {
        return actions;
    }

    /**
     * Adds an action to {@link #getActions()}
     */
    public ActionSheet addAction(String text, Runnable action, ActionStyle... styles) {
        actions.add(new Action(text, action, styles));
        return this;
    }

    // below the header
    private void updateActions() {
        group.getChildren().retainAll(header);
        for (Action action : actions) {
            var row = Gestures.createButtonLabel(action.getText());
            row.getStyleClass().add("action");
            row.setWrapText(true);
            row.setMaxWidth(Double.MAX_VALUE);
            Gestures.install(row).onTap(() -> overlayState.hideThen(findOverlay(), action.getOnAction()));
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
     * The text of the cancel button on iOS. The default is UIKit's "Cancel" in the language of the default locale.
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
     * Shows the sheet for a node, such as the button that was tapped. On iOS the sheet is a popover that points at the
     * node. With {@link #centeredProperty()} it is a card in the middle of the {@link MobileRoot} that contains the
     * node instead. On Android the sheet always slides up from the bottom.
     */
    public void show(Node from) {
        var root = MobileRoot.of(from);
        if (isCentered() || root == null || root.getMotion().isAndroid()) {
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
     * Whether the sheet is a card in the middle on iOS instead of a popover that points at a node. This has no effect
     * on Android. The default is false.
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
        var overlay = findOverlay();
        if (overlay != null) {
            overlay.hide();
        }
    }

    /**
     * Whether the sheet is open. The value turns false as soon as the sheet starts to close, even if the animation is
     * still running.
     */
    @Override
    public final boolean isShowing() {
        var overlay = findOverlay();
        return overlay != null && overlay.isShowing();
    }

    /**
     * Follows {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    /**
     * Called once the sheet is open, before the entrance animation ends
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
     * Called once the sheet is gone, after the exit animation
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

    // The sheet or popover that shows the actions, null for none. A popover only becomes a parent once its skin has
    // added the content, so shownIn covers the time before.
    private BackClosable findOverlay() {
        for (Node parent = getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof BackClosable overlay) {
                return overlay;
            }
        }
        return shownIn;
    }

    private static Label createLabel(String styleClass) {
        var label = new Label();
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        return label;
    }

    private final ObservableList<Action> actions = FXCollections.observableArrayList();
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private BackClosable shownIn;
    private final BooleanProperty centered = new SimpleBooleanProperty(this, "centered");
    private final VBox group = new VBox();
    private final VBox header = new VBox();
    private final Label titleLabel = createLabel("title");
    private final Label messageLabel = createLabel("message");
    private final Label cancel = Gestures.createButtonLabel(Messages.get("action.cancel"));

}
