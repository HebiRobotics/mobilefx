package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogEvent;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shows a DialogPane over a scrim inside the scene. JavaFX's Dialog and Alert open a separate window instead. Inside
 * the scene the dialog can move like the alert of the platform, and stays within the bounds of the app on the phones.
 * <p>
 * A button closes the dialog with its ButtonType. Back or Escape (see {@link MobileRoot#back}) closes the dialog with
 * the type of the cancel button, or with null if there is no cancel button. On Android a tap on the scrim does the
 * same. A dialog that is not {@link #cancelableProperty() cancelable} ignores back and the scrim.
 * <p>
 * An open dialog takes the focus. On iOS the first text field gets it. Once the dialog is closed, the focus returns to
 * the node that had it before, or to the root if there was none. On Android a dialog without a text field leaves the
 * focus and the keyboard with the text field that has them.
 * <p>
 * The default button of the pane is the preferred action, like preferredAction of UIAlertController. To change it, call
 * {@link Button#setDefaultButton} on {@code lookupButton(type)}, and set it to false on the button that is the default
 * because of the ButtonData.
 * <p>
 * Text fields in a box with the style class alert-fields are joined into one block on iOS, as in UIAlertController. The
 * first and the last field get the pseudo-classes first and last when the dialog is shown.
 * <p>
 * An existing Dialog or Alert can be shown with {@link #show(Node, Dialog, Consumer)} and closes by the rules of
 * JavaFX.
 * <p>
 * The dialog finds the root through the node given to show. A service that is created before the first scene can
 * therefore show a dialog later with any node of the scene.
 * <p>
 * The node ("scene-dialog") fills the dialog layer of the root, and the scrim ("scrim") lies under the pane.
 * <p>
 * Similar to the alert of UIAlertController in UIKit and to the basic dialog in Material 3.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("dialogPane")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SceneDialog extends StackPane implements Overlay {

    public SceneDialog() {
        this(null, null);
    }

    public SceneDialog(DialogPane pane) {
        this(pane, null);
    }

    /**
     * Creates a dialog with a message and buttons, like the constructor of Alert. It does not show the dialog.
     *
     * @param title   null for none
     * @param message null for none
     */
    public SceneDialog(String title, String message, ButtonType... buttons) {
        this(createPane(title, message, buttons), null);
    }

    private static DialogPane createPane(String title, String message, ButtonType... buttons) {
        var pane = new DialogPane();
        pane.setHeaderText(title);
        pane.setContentText(message);
        pane.getButtonTypes().addAll(buttons);
        return pane;
    }

    private SceneDialog(DialogPane pane, Dialog<?> dialog) {
        this.dialog = dialog;
        getStyleClass().add("scene-dialog");
        parentProperty().addListener((obs, old, parent) -> {
            overlayState.update();
            if (parent == null && !replacing) {
                overlayState.fireHidden();
            }
        });
        scrim = Scrims.create(() -> {
            if (motion.get().isAndroid()) {
                back();
            }
        });
        getChildren().add(scrim);
        dialogPane.addListener((obs, old, value) -> {
            if (old != null) {
                old.getButtonTypes().removeListener(buttonsChanged);
                old.expandableContentProperty().removeListener(expandableChanged);
                old.contentTextProperty().removeListener(messageChanged);
                old.contentProperty().removeListener(messageChanged);
                getChildren().remove(old);
            }
            this.pane = value;
            if (value != null) {
                getChildren().add(value);
                if (getParent() != null) {
                    value.getButtonTypes().addListener(buttonsChanged);
                    value.expandableContentProperty().addListener(expandableChanged);
                    value.contentTextProperty().addListener(messageChanged);
                    value.contentProperty().addListener(messageChanged);
                }
                addButtonActions();
                updateNoMessageState();
            }
        });
        // Listens only while the dialog shows, because an app may show the same pane in a new dialog each time
        parentProperty().addListener((obs, old, parent) -> {
            if (pane != null) {
                pane.getButtonTypes().removeListener(buttonsChanged);
                pane.expandableContentProperty().removeListener(expandableChanged);
                pane.contentTextProperty().removeListener(messageChanged);
                pane.contentProperty().removeListener(messageChanged);
                if (parent != null) {
                    pane.getButtonTypes().addListener(buttonsChanged);
                    pane.expandableContentProperty().addListener(expandableChanged);
                    pane.contentTextProperty().addListener(messageChanged);
                    pane.contentProperty().addListener(messageChanged);
                    addButtonActions();
                    updateNoMessageState();
                }
            }
        });
        setDialogPane(pane);
    }

    /**
     * Shows a message with buttons, like an Alert without a graphic. This is for messages where the answer does not
     * matter. Without any button types there is an OK button.
     *
     * @param title null for none
     */
    public static SceneDialog alert(Node from, String title, String message, ButtonType... buttons) {
        return alert(from, title, message, null, buttons);
    }

    /**
     * Shows a message with buttons like {@link #alert(Node, String, String, ButtonType...)}, and reports the answer
     *
     * @param title    null for none
     * @param onResult receives the result of {@link #show(Node, Consumer)} once the dialog is closed
     */
    public static SceneDialog alert(Node from, String title, String message, Consumer<ButtonType> onResult, ButtonType... buttons) {
        var dialog = new SceneDialog(title, message, buttons.length == 0 ? new ButtonType[]{ButtonType.OK} : buttons);
        dialog.show(from, onResult);
        return dialog;
    }

    /**
     * Shows a spinning indicator next to the text, without buttons. Back and a tap on the scrim do not close the
     * dialog, so the app has to call {@link #hide()} when done.
     * <p>
     * Similar to the deprecated ProgressDialog in Android and to an AlertDialog with a CircularProgressIndicator in
     * Compose. UIKit has no such dialog.
     */
    public static SceneDialog showProgress(Node from, String text) {
        var message = new Label(text);
        message.setWrapText(true);
        var row = new HBox(2 * SPACING, new ProgressIndicator(), message);
        row.setAlignment(Pos.CENTER_LEFT);
        var pane = new DialogPane();
        pane.setContent(row);
        var dialog = new SceneDialog(pane);
        dialog.setCancelable(false);
        dialog.show(from);
        return dialog;
    }

    /**
     * Shows a text field under the message, with OK and Cancel. Canceling does not call onText. Similar to
     * UIAlertController with a text field.
     *
     * @param title null for none
     * @param text  null for none, the message above the field
     */
    public static SceneDialog prompt(Node from, String title, String text, Consumer<String> onText) {
        return prompt(from, title, text, null, onText);
    }

    /**
     * Shows a prompt like {@link #prompt(Node, String, String, Consumer)} with an initial text in the field. Similar to
     * the default value of TextInputDialog.
     *
     * @param value null for an empty field
     */
    public static SceneDialog prompt(Node from, String title, String text, String value, Consumer<String> onText) {
        var field = new TextField();
        field.setText(value);
        return showWithField(from, title, text, field, ButtonType.OK, ButtonType.CANCEL, onText);
    }

    /**
     * Shows a prompt with a PasswordField. Similar to UIAlertController with a secure text field.
     *
     * @param title null for none
     * @param text  null for none, the message above the field
     */
    public static SceneDialog promptPassword(Node from, String title, String text, Consumer<String> onText) {
        return showWithField(from, title, text, new PasswordField(), ButtonType.OK, ButtonType.CANCEL, onText);
    }

    /**
     * Shows a prompt like {@link #promptPassword(Node, String, String, Consumer)} with a prompt text in the field and
     * custom button labels. Similar to the placeholder and the UIAlertAction titles of UIAlertController.
     *
     * @param placeholder null for none
     * @param cancel      null for the default Cancel
     */
    public static SceneDialog promptPassword(Node from, String title, String text, String placeholder, String action,
                                           String cancel, Consumer<String> onText) {
        var field = new PasswordField();
        field.setPromptText(placeholder);
        var actionType = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        var cancelType = cancel == null ? ButtonType.CANCEL : new ButtonType(cancel, ButtonBar.ButtonData.CANCEL_CLOSE);
        return showWithField(from, title, text, field, actionType, cancelType, onText);
    }

    private static SceneDialog showWithField(Node from, String title, String text, TextField field, ButtonType action,
                                         ButtonType cancel, Consumer<String> onText) {
        var fields = new VBox(field);
        fields.getStyleClass().add("alert-fields");
        var pane = new DialogPane();
        pane.setHeaderText(title);
        if (text == null) {
            pane.setContent(fields);
        } else {
            var message = new Label(text);
            message.setWrapText(true);
            pane.setContent(new VBox(SPACING, message, fields));
        }
        pane.getButtonTypes().addAll(action, cancel);
        var dialog = new SceneDialog(pane);
        dialog.show(from, result -> {
            if (result == action) {
                onText.accept(field.getText());
            }
        });
        return dialog;
    }

    /**
     * Shows a message with OK and Cancel. Canceling does not call onOk.
     *
     * @param title null for none
     */
    public static SceneDialog confirm(Node from, String title, String text, Runnable onOk) {
        var dialog = new SceneDialog(title, text, ButtonType.OK, ButtonType.CANCEL);
        dialog.show(from, result -> {
            if (result == ButtonType.OK) {
                onOk.run();
            }
        });
        return dialog;
    }

    /**
     * Shows a message with an action and a cancel button that have custom labels. Canceling does not call onAction.
     * <p>
     * A destructive action makes the cancel button the default button, so Enter picks the safe one. On iOS the label of
     * the action also gets the error color, while Material keeps the regular text button.
     * <p>
     * Similar to UIAlertAction in UIKit.
     *
     * @param title  null for none
     * @param cancel null for the default Cancel
     */
    public static SceneDialog confirm(Node from, String title, String text, String action, String cancel,
                                      Runnable onAction, ActionStyle... styles) {
        var actionType = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        var cancelType = cancel == null ? ButtonType.CANCEL : new ButtonType(cancel, ButtonBar.ButtonData.CANCEL_CLOSE);
        var dialog = new SceneDialog(title, text, actionType, cancelType);
        var button = (Button) dialog.getDialogPane().lookupButton(actionType);
        for (ActionStyle style : styles) {
            switch (style) {
                case DESTRUCTIVE -> {
                    button.getStyleClass().add("destructive");
                    button.setDefaultButton(false);
                    var cancelButton = (Button) dialog.getDialogPane().lookupButton(cancelType);
                    cancelButton.getStyleClass().add("cancel");
                    cancelButton.setDefaultButton(true);
                }
                case DISABLED -> button.setDisable(true);
            }
        }
        dialog.show(from, result -> {
            if (result == actionType) {
                onAction.run();
            }
        });
        return dialog;
    }

    /**
     * Shows a button for each choice and a Cancel button. Canceling does not call onChoice.
     *
     * @param title    null for none
     * @param onChoice receives the index of the selected choice
     */
    public static SceneDialog choose(Node from, String title, List<String> choices, Consumer<Integer> onChoice) {
        var buttons = new ArrayList<ButtonType>();
        for (String choice : choices) {
            buttons.add(new ButtonType(choice, ButtonBar.ButtonData.OTHER));
        }
        buttons.add(ButtonType.CANCEL);
        var dialog = new SceneDialog(title, null, buttons.toArray(ButtonType[]::new));
        dialog.show(from, result -> {
            int index = buttons.indexOf(result);
            if (index >= 0 && index < choices.size()) {
                onChoice.accept(index);
            }
        });
        return dialog;
    }

    // Shows a radio button for each choice and a Cancel button, as in the single-choice dialog of a ListPreference in
    // Material. ListItem.choice uses this on Android. A tap on a choice closes the dialog and calls onChoice. Canceling
    // does not call onChoice. With selected set to -1, none is checked.
    static SceneDialog choose(Node from, String title, List<String> choices, int selected, Consumer<Integer> onChoice) {
        var dialog = new SceneDialog(title, null, ButtonType.CANCEL);
        var group = new ToggleGroup();
        var rows = new VBox();
        rows.getStyleClass().add("choices");
        for (int i = 0; i < choices.size(); i++) {
            var radio = new RadioButton(choices.get(i));
            radio.setMnemonicParsing(false);
            radio.setToggleGroup(group);
            radio.setSelected(i == selected);
            radio.setOnAction(event -> dialog.close(ButtonType.OK));
            rows.getChildren().add(radio);
        }
        dialog.getDialogPane().setContent(rows);
        dialog.show(from, result -> {
            if (result == ButtonType.OK) {
                onChoice.accept(group.getToggles().indexOf(group.getSelectedToggle()));
            }
        });
        return dialog;
    }

    /**
     * Shows an existing Dialog or Alert inside the scene instead of in a window. The pane, the buttons, the result
     * converter, and the filters keep working. The Dialog gets the pane back once it is closed. There are two
     * differences:
     * <ul>
     * <li>dialog.isShowing() stays false, and there is no showAndWait()</li>
     * <li>The showing and shown handlers run, but the window of the pane is the stage of the app. A handler that sets
     * the icon or the position of the window would change the stage of the app.</li>
     * </ul>
     *
     * @param from     a node below the {@link MobileRoot} that shows it, such as the shell
     * @param onResult receives the result of the Dialog once it is closed, or null if another dialog replaced this one
     *                 or the node was removed before the dialog could be shown
     */
    public static <R> SceneDialog show(Node from, Dialog<R> dialog, Consumer<R> onResult) {
        var pane = dialog.getDialogPane();
        // JavaFX keeps a node as the root of its scene even after the node moves into a different parent. Closing the
        // Dialog would then remove the pane from the new scene.
        if (pane.getScene() != null && pane.getScene().getRoot() == pane) {
            pane.getScene().setRoot(new Region());
        }
        var shown = new SceneDialog(pane, dialog);
        dialog.addEventHandler(DialogEvent.DIALOG_HIDDEN, shown.dialogHidden);
        if (MobileRoot.findLayer(MobileRoot.Layer.DIALOG, from) != null) {
            Event.fireEvent(dialog, new DialogEvent(dialog, DialogEvent.DIALOG_SHOWING));
        }
        shown.show(from, ignored -> {
            shown.returnPane();
            if (onResult != null) {
                onResult.accept(shown.hidden ? dialog.getResult() : null);
            }
        });
        if (shown.getParent() != null) {
            Event.fireEvent(dialog, new DialogEvent(dialog, DialogEvent.DIALOG_SHOWN));
        }
        return shown;
    }

    public final ObjectProperty<DialogPane> dialogPaneProperty() {
        return dialogPane;
    }

    public final DialogPane getDialogPane() {
        return dialogPane.get();
    }

    public final void setDialogPane(DialogPane value) {
        dialogPane.set(value);
    }

    /**
     * Whether back and a tap on the scrim (Android) close the dialog. If false, only a button or {@link #hide()} closes
     * it. The default is true. Similar to setCancelable in Android.
     */
    public final BooleanProperty cancelableProperty() {
        return cancelable;
    }

    public final boolean isCancelable() {
        return cancelable.get();
    }

    public final void setCancelable(boolean value) {
        cancelable.set(value);
    }

    /**
     * Shows the dialog like {@link #show(Node, Consumer)} without a result, for dialogs where the buttons do the work
     * themselves
     */
    public void show(Node from) {
        show(from, null);
    }

    /**
     * Shows the dialog on the {@link MobileRoot} that contains the node. A dialog that is already open gets replaced.
     * <p>
     * Nothing is shown if the node has been removed in the meantime, e.g., because the page was closed. In this case
     * onResult receives null. A node in a scene without a MobileRoot throws an IllegalStateException.
     *
     * @param from     a node below the root, such as the shell
     * @param onResult receives the ButtonType that closed the dialog. The value is null if the dialog was canceled and
     *                 has no cancel button, or if another dialog replaced it while it was still open.
     */
    public void show(Node from, Consumer<ButtonType> onResult) {
        var host = MobileRoot.findLayer(MobileRoot.Layer.DIALOG, from);
        if (host == null) {
            if (onResult != null) {
                onResult.accept(null);
            }
            return;
        }
        var overlays = host.getNodes();
        // a dialog that is shown again gets removed here and added back below
        replacing = true;
        for (var node : host.copyChildren()) {
            if (node instanceof SceneDialog previous) {
                // The caller learns that the dialog was replaced without a choice, or gets the choice if the dialog was
                // closing already.
                var result = previous.closing ? previous.closingWith : null;
                previous.stopMotion();
                previous.closing = false;
                overlays.remove(previous);
                previous.returnFocus(host);
                if (previous.onResult != null && previous != this) {
                    previous.onResult.accept(result);
                }
            }
        }
        closing = false;
        replacing = false;
        overlayState.update();
        this.onResult = onResult;
        focusReturn.capture(host, null);
        MobileRoot.inheritStyle(this, from);
        host.show(this);
        updateFieldPositionStates();
        // The next lines read styled values such as the motion style, so the CSS has to be applied now. The stock
        // ButtonBarSkin gives the focus to the default button when this pass creates the skin. A hidden button can't
        // take the focus, so a focused text field keeps it.
        pane.setVisible(!(focusReturn.getFocusBefore() instanceof TextInputControl));
        applyCss();
        pane.setVisible(true);
        stopMotion();
        if (Motion.isAnimated(this)) {
            if (motion.get().isAndroid()) {
                var scale = new ScaleTransition(Motion.DIALOG_IN, pane);
                scale.setFromX(MATERIAL_FROM);
                scale.setFromY(MATERIAL_FROM);
                scale.setToX(1);
                scale.setToY(1);
                scale.setInterpolator(Motion.ENTER);
                playMotion(new ParallelTransition(Motion.createFade(scrim, 0, 1, Motion.DIALOG_SCRIM_IN), Motion.createFade(pane, 0, 1, Motion.DIALOG_FADE_IN), scale));
            } else {
                // with Reduce Motion UIAlertController only fades in
                current = playSpring(0, 1, Motion.isReduced(this) ? 1 : IOS_FROM);
            }
        }
        if (keepsKeyboardOpen()) {
            focusReturn.getFocusBefore().getProperties().remove(MobileRoot.class);
            focusReturn.clear();
            // a traversable button would take the focus when pressed
            for (Node each : pane.lookupAll(".button")) {
                if (each.isFocusTraversable()) {
                    each.setFocusTraversable(false);
                    untraversable.add(each);
                }
            }
            return;
        }
        // as in UIAlertController, the first text field gets the focus, so the keyboard rises with the alert
        var field = motion.get().isIos() ? pane.lookup(".text-input") : null;
        // The dialog also takes the focus without a default button. Otherwise a text field under the scrim would keep
        // the keyboard open.
        var button = findDefaultButton();
        if (field != null) {
            MobileTheme.showKeyboard(field);
        } else {
            (button != null ? button : pane).requestFocus();
        }
    }

    private void updateFieldPositionStates() {
        for (Node fields : pane.lookupAll(".alert-fields")) {
            var children = ((Parent) fields).getChildrenUnmodifiable();
            for (int i = 0; i < children.size(); i++) {
                children.get(i).pseudoClassStateChanged(FIRST, i == 0);
                children.get(i).pseudoClassStateChanged(LAST, i == children.size() - 1);
            }
        }
    }

    /**
     * Closes the dialog with the type of the cancel button, or with null if there is no cancel button. This also works
     * if the dialog is not {@link #cancelableProperty() cancelable}.
     * <p>
     * A Dialog that was shown with {@link #show(Node, Dialog, Consumer)} closes by the rules of JavaFX, so it stays
     * open if it has several buttons but no cancel button.
     */
    @Override
    public void hide() {
        if (dialog != null) {
            if (getParent() != null && !closing) {
                closeDialog();
            }
            return;
        }
        close(findCancelType(pane));
    }

    // Called when the root gets new content. A Dialog that hide leaves open is closed with a null result.
    void closeForContent() {
        hide();
        if (isShowing()) {
            close(null);
        }
    }

    // back and a tap on the scrim, which only close a cancelable dialog
    void back() {
        if (isCancelable()) {
            hide();
        }
    }

    // As in Dialog.close, the first CANCEL_CLOSE, otherwise the last one that counts as a cancel button. Null without
    // one.
    static ButtonType findCancelType(DialogPane pane) {
        ButtonType cancel = null;
        for (ButtonType type : pane.getButtonTypes()) {
            if (type.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) {
                return type;
            }
            if (type.getButtonData().isCancelButton()) {
                cancel = type;
            }
        }
        return cancel;
    }

    public void close(ButtonType result) {
        if (!(getParent() instanceof MobileRoot.LayerRegion host) || closing) {
            return;
        }
        closing = true;
        overlayState.update();
        closingWith = result;
        stopMotion();
        Runnable done = () -> {
            closing = false;
            host.getNodes().remove(this);
            returnFocus(host);
            if (onResult != null) {
                onResult.accept(result);
            }
        };
        if (!Motion.isAnimated(this)) {
            done.run();
            return;
        }
        if (motion.get().isAndroid()) {
            playMotion(new ParallelTransition(Motion.createFade(scrim, 1, 0, Motion.DIALOG_OUT), Motion.createFade(pane, 1, 0, Motion.DIALOG_OUT)));
        } else {
            current = playSpring(1, 0, 1);
        }
        current.setOnFinished(event -> done.run());
    }

    /**
     * Whether the dialog is open. The value turns false as soon as the dialog starts to close, even if the animation is
     * still running.
     */
    @Override
    public final boolean isShowing() {
        return getParent() instanceof MobileRoot.LayerRegion && !closing;
    }

    /**
     * Follows {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    /**
     * Called once the dialog is open, before the entrance animation ends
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
     * Called once the dialog is gone, after the exit animation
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

    // the header, otherwise the default pane title of AlertDialog in Compose
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        String header = pane == null ? null : pane.getHeaderText();
        Object answer = MobileRoot.queryPaneAttribute(attribute, header == null || header.isBlank() ? "Dialog" : header);
        return answer != null ? answer : super.queryAccessibleAttribute(attribute, parameters);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // The scrim covers everything. The pane is centered in the space above the keyboard, at a width that fits and the
    // height for that width. A pane that is taller than this space first gives up the margins and then moves up past
    // the top, so the buttons stay above the keyboard.
    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        if (pane == null) {
            return;
        }
        double x = snappedLeftInset();
        double y = snappedTopInset();
        double width = getWidth() - x - snappedRightInset();
        var root = MobileRoot.of(this);
        double keyboard = root == null ? 0 : root.getKeyboardOverlap();
        double height = Math.max(0, getHeight() - y - snappedBottomInset() - keyboard);
        double paneWidth = snapSizeX(Math.min(width, Math.max(pane.minWidth(-1), Math.min(pane.prefWidth(-1), pane.maxWidth(-1)))));
        pane.resize(paneWidth, snapSizeY(Math.min(height, pane.prefHeight(paneWidth))));
        // the layout of a DialogPane goes back to the preferred height if it was given less (JavaFX 27)
        pane.layout();
        double paneHeight = pane.getHeight();
        pane.relocate(snapPositionX(x + (width - paneWidth) / 2),
                snapPositionY(y + Math.min((height - paneHeight) / 2, height + snappedBottomInset() - paneHeight)));
    }

    // DialogPane measures its content label even when there is no message
    private void updateNoMessageState() {
        String message = pane.getContentText();
        pseudoClassStateChanged(NO_MESSAGE, pane.getContent() == null && (message == null || message.isEmpty()));
    }

    private void addButtonActions() {
        // the pane puts its Show Details link into the button bar as well
        pseudoClassStateChanged(NO_BUTTONS, pane.getButtonTypes().isEmpty() && pane.getExpandableContent() == null);
        for (ButtonType type : pane.getButtonTypes()) {
            if (pane.lookupButton(type) instanceof Button button) {
                // The pane of a Dialog closes it through a separate handler, which runs after the filters of the app on
                // the button
                if (dialog == null) {
                    button.setOnAction(event -> close(type));
                }
                // Escape closes the dialog through MobileRoot.back when the key is released, so the press must not
                // close it before
                button.setCancelButton(false);
            }
        }
    }

    // Closes the Dialog like the close button of a window. JavaFX then uses the type of the cancel button, or keeps the
    // Dialog open if there is none. A result from an earlier show would be used again, so in this case the result is
    // cleared, which closes the Dialog by the same rule.
    private void closeDialog() {
        if (dialog.getResult() != null) {
            dialog.setResult(null);
        } else {
            dialog.close();
        }
    }

    // Gives the pane back to the Dialog in the original state. It must not have a parent, so that the Dialog can show
    // it in a window.
    private void returnPane() {
        dialog.removeEventHandler(DialogEvent.DIALOG_HIDDEN, dialogHidden);
        pane.getButtonTypes().removeListener(buttonsChanged);
        // not if the Dialog already shows in a new SceneDialog
        if (pane.getParent() != this) {
            return;
        }
        stopMotion();
        getChildren().remove(pane);
        for (ButtonType type : pane.getButtonTypes()) {
            if (pane.lookupButton(type) instanceof Button button) {
                button.setCancelButton(type.getButtonData().isCancelButton());
            }
        }
    }

    // A MaterialAlertDialog without a text field keeps the keyboard open for the focused field, and typing continues
    // after the dialog is closed (seen on Android 13). So the focus stays where it is. The alert of UIKit hides the
    // keyboard until it is closed.
    private boolean keepsKeyboardOpen() {
        return motion.get().isAndroid() && focusReturn.getFocusBefore() instanceof TextInputControl
                && pane.lookupAll(".text-input").isEmpty();
    }

    private void returnFocus(MobileRoot.LayerRegion host) {
        untraversable.forEach(button -> button.setFocusTraversable(true));
        untraversable.clear();
        focusReturn.restore(host, motion.get());
        // a dialog that the app keeps would hold on to the node of the page
        focusReturn.clear();
    }

    private Button findDefaultButton() {
        Button byData = null;
        for (ButtonType type : pane.getButtonTypes()) {
            if (pane.lookupButton(type) instanceof Button button) {
                if (button.isDefaultButton()) {
                    return button;
                }
                if (byData == null && type.getButtonData().isDefaultButton()) {
                    byData = button;
                }
            }
        }
        return byData;
    }

    // UIAlertController uses a single spring for the dim and the alpha, and on the way in also for the scale
    private SpringTransition playSpring(double from, double to, double scaleFrom) {
        var spring = new SpringTransition(PRECISION, shown -> {
            double scale = scaleFrom + (1 - scaleFrom) * shown;
            scrim.setOpacity(shown);
            pane.setOpacity(shown);
            pane.setScaleX(scale);
            pane.setScaleY(scale);
        });
        spring.setValue(from);
        spring.animateTo(to, Motion.ALERT);
        return spring;
    }

    private void playMotion(Animation animation) {
        current = animation;
        animation.play();
    }

    private void stopMotion() {
        if (current != null) {
            current.stop();
            current = null;
        }
        scrim.setOpacity(1);
        pane.setOpacity(1);
        pane.setScaleX(1);
        pane.setScaleY(1);
    }

    private final ObjectProperty<DialogPane> dialogPane = new SimpleObjectProperty<>(this, "dialogPane");
    private DialogPane pane;
    // the Dialog that owns the pane and decides about closing, null for a plain DialogPane
    private final Dialog<?> dialog;
    private final EventHandler<DialogEvent> dialogHidden = event -> {
        hidden = true;
        close(null);
    };
    private boolean hidden;
    private final ListChangeListener<ButtonType> buttonsChanged = change -> addButtonActions();
    private final InvalidationListener expandableChanged = obs -> addButtonActions();
    private final InvalidationListener messageChanged = obs -> updateNoMessageState();
    private final Region scrim;
    private final BooleanProperty cancelable = new SimpleBooleanProperty(this, "cancelable", true);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private Consumer<ButtonType> onResult;
    // the focus owner of the scene before the dialog was shown, until it closes, also for the tests
    final FocusReturn focusReturn = new FocusReturn();
    // the buttons that leave the focus on the field of the page while the dialog is showing
    private final List<Node> untraversable = new ArrayList<>();
    // the running animation in or out, also used by tests
    Animation current;
    private boolean closing;
    private boolean replacing;
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private ButtonType closingWith;

    // the scale of the pane at the start of the entrance animation, measured on UIAlertController and on
    // MaterialAlertDialog (Material 1.13)
    private static final double IOS_FROM = 1.2;
    static final double MATERIAL_FROM = 0.86;
    // for the value of the spring, which goes from 0 to 1
    private static final double PRECISION = 0.002;
    // between the message and the field of a prompt
    private static final double SPACING = 8;
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");
    private static final PseudoClass NO_BUTTONS = PseudoClass.getPseudoClass("no-buttons");
    private static final PseudoClass NO_MESSAGE = PseudoClass.getPseudoClass("no-message");
    private static final CssMetaData<SceneDialog, Motion.Style> MOTION = Motion.createStyleMetaData(dialog -> dialog.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION);

}
