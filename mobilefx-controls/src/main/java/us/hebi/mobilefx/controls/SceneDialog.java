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
 * SceneDialog as UIAlertController's alert. On Android it is Material 3's basic dialog. It is a DialogPane over a scrim
 * inside the scene, instead of the window opened by Dialog and Alert. So it moves like the platform's alert and stays
 * inside the app's bounds on the phones.
 * <p>
 * A button closes it with its ButtonType. Back or Escape through {@link MobileRoot#back} closes it with the cancel
 * button's type, or null without one. On Android a tap on the scrim does the same. Back and the scrim only close a
 * cancelable dialog. It takes the focus, on iOS with its first text field. The focus goes back to the node that had
 * it before the show, or to the root without one. On Android a dialog without a text field leaves the focus and the
 * keyboard with the text field that has it.
 * <p>
 * UIAlertController's preferredAction is the pane's default button. Call {@link Button#setDefaultButton} on
 * {@code lookupButton(type)}, and set it false on the one its ButtonData made default. The fields in a box with the
 * style class alert-fields have the pseudo-classes first and last as it shows. iOS joins them into one block, as
 * UIAlertController does.
 * <p>
 * The node ("scene-dialog") fills the root's dialog layer, and the scrim ("scrim") lies under the pane. An app's own
 * Dialog or Alert shows in a SceneDialog through {@link #show(Node, Dialog, Consumer)} and closes by its own rules. The
 * SceneDialog finds its root from the node given to show. So a service made before the first scene keeps no target and
 * passes a node of the scene when it shows a dialog.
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
     * A message with buttons, not shown yet, as Alert's constructor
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
        // only while it shows, as an app may show one pane in a new dialog each time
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
     * Shows a message with buttons, like an Alert without a graphic, for a message whose buttons need no answer. OK
     * when none are given.
     *
     * @param title null for none
     */
    public static SceneDialog alert(Node from, String title, String message, ButtonType... buttons) {
        return alert(from, title, message, null, buttons);
    }

    /**
     * Shows a message with buttons as {@link #alert(Node, String, String, ButtonType...)} does, for one whose answer
     * matters
     *
     * @param title    null for none
     * @param onResult receives what {@link #show(Node, Consumer)} gives once it closed
     */
    public static SceneDialog alert(Node from, String title, String message, Consumer<ButtonType> onResult, ButtonType... buttons) {
        var dialog = new SceneDialog(title, message, buttons.length == 0 ? new ButtonType[]{ButtonType.OK} : buttons);
        dialog.show(from, onResult);
        return dialog;
    }

    /**
     * Shows a spinning indicator beside the text, with no buttons, like Android's deprecated ProgressDialog and
     * Compose's AlertDialog with a CircularProgressIndicator. UIKit has no such dialog. Back and the scrim leave it
     * open, and the app closes it with {@link #hide()} when done.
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
     * Shows a text field under the message with OK and Cancel, like UIAlertController with a text field. A
     * cancel does not call onText.
     *
     * @param title null for none
     * @param text  null for none, the message above the field
     */
    public static SceneDialog prompt(Node from, String title, String text, Consumer<String> onText) {
        return prompt(from, title, text, null, onText);
    }

    /**
     * Shows a prompt as {@link #prompt(Node, String, String, Consumer)} does, with the field's initial text, as
     * TextInputDialog's default value
     *
     * @param value null for an empty field
     */
    public static SceneDialog prompt(Node from, String title, String text, String value, Consumer<String> onText) {
        var field = new TextField();
        field.setText(value);
        return showWithField(from, title, text, field, ButtonType.OK, ButtonType.CANCEL, onText);
    }

    /**
     * Shows a prompt with a PasswordField, like UIAlertController with a secure text field
     *
     * @param title null for none
     * @param text  null for none, the message above the field
     */
    public static SceneDialog promptPassword(Node from, String title, String text, Consumer<String> onText) {
        return showWithField(from, title, text, new PasswordField(), ButtonType.OK, ButtonType.CANCEL, onText);
    }

    /**
     * Shows a secure prompt as {@link #promptPassword(Node, String, String, Consumer)} does, with the field's prompt
     * text and the app's button labels, as UIAlertController's placeholder and UIAlertAction's titles
     *
     * @param placeholder null for none
     * @param cancel      null for the stock Cancel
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
     * Shows a message with OK and Cancel. A cancel does not call onOk.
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
     * Shows a message with an action and a cancel button with the app's labels, as UIAlertAction's. On iOS a
     * destructive action has the error color, and the cancel button becomes the preferred action instead, so Enter
     * picks the safe one. Material's keeps its text button. A cancel does not call onAction.
     *
     * @param title  null for none
     * @param cancel null for the stock Cancel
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
     * Shows a button per choice and Cancel. A cancel does not call onChoice.
     *
     * @param title    null for none
     * @param onChoice receives the index of the chosen one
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

    // A radio button per choice and Cancel, as Material's single-choice dialog of a ListPreference, for ListItem.choice
    // on Android. A tap on a choice closes the dialog and calls onChoice, a cancel does not. Selected -1 checks none.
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
     * Shows an app's Dialog or Alert in the scene instead of a window, with its pane, buttons, result converter, and
     * filters. It gives the pane back afterwards. dialog.isShowing() stays false, and there is no showAndWait(). The
     * Dialog's showing and shown handlers run. The pane's window is the app's stage there, so a handler that sets the
     * icon or the position of the dialog's window would change the app's.
     *
     * @param from     a node below the {@link MobileRoot} that shows it, such as the shell
     * @param onResult receives the Dialog's result once it closed, null when another dialog replaced it or it was
     *                 shown from a page that has left
     */
    public static <R> SceneDialog show(Node from, Dialog<R> dialog, Consumer<R> onResult) {
        var pane = dialog.getDialogPane();
        // JavaFX leaves a root that moves into a parent as its scene's root. The Dialog's close would then take the
        // pane out of the host's scene.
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
     * False keeps the dialog open on back and on Android's scrim tap, as Android's setCancelable(false). Then only a
     * button or the app's {@link #hide()} closes it.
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
     * Shows it as {@link #show(Node, Consumer)} does without a result, for a dialog whose buttons act themselves
     */
    public void show(Node from) {
        show(from, null);
    }

    /**
     * Shows the dialog on the dialog layer of the {@link MobileRoot} above the node. It replaces a dialog already on
     * that layer. A node without a scene or root, such as one of a page that has left its shell, shows nothing and
     * reports null. A node in a scene without a root above it throws.
     *
     * @param from     a node below the root, such as the shell
     * @param onResult receives the ButtonType that closed it, null when it was canceled without a
     *                 cancel button or another dialog replaced it before it was closing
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
                // Its caller learns that it went without a choice, or the choice made on its way out.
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
            // a traversable button takes the focus at its press
            for (Node each : pane.lookupAll(".button")) {
                if (each.isFocusTraversable()) {
                    each.setFocusTraversable(false);
                    untraversable.add(each);
                }
            }
            return;
        }
        // UIAlertController's first text field, so that the keyboard rises with the alert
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
     * Closes it as Cancel does, with the cancel button's type, or with null if it has none. This also works when it is
     * not cancelable, while back and the scrim leave such a dialog open. A Dialog closes by its own rule,
     * which keeps one that has several buttons and no cancel button.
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

    // a new root content: as hide, and a Dialog kept by its own rule closes with a null result
    void closeForContent() {
        hide();
        if (isShowing()) {
            close(null);
        }
    }

    // back and the scrim: as hide, unless it is not cancelable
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
     * False once it closes, also while it leaves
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

    // the header, otherwise Compose's pane title of an AlertDialog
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

    // The scrim over everything, and the pane in the middle of the room the keyboard leaves, at a width that fits and
    // the height for that width. A pane taller than that room gives up its margins and then its top, so that its
    // buttons end above the keyboard.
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
        // a DialogPane that gets less than its preferred height takes it back in its own layout (JavaFX 27)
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
                // a Dialog's pane closes it through its own handler, after the app's filters on the button
                if (dialog == null) {
                    button.setOnAction(event -> close(type));
                }
                // Escape comes through the root's back on its release, so a press must not close the dialog before
                button.setCancelButton(false);
            }
        }
    }

    // As the close button of the Dialog's window, by JavaFX's rule: the cancel button's type, or it stays without
    // one. A result left from an earlier show would close it again as it is. Clearing it closes by the same rule.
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
        // not when the Dialog shows in the next one already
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
        // a dialog kept by the app would hold on to the page's node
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
    // the Dialog whose pane it shows, which then decides about closing, null otherwise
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
    // the scene's focus owner when it was shown, until it closes, also for the tests
    final FocusReturn focusReturn = new FocusReturn();
    // the buttons that leave the focus with the page's field while it shows
    private final List<Node> untraversable = new ArrayList<>();
    // on the way in or out, also for the tests
    Animation current;
    private boolean closing;
    private boolean replacing;
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private ButtonType closingWith;

    // the pane's scale as it comes in, measured on UIAlertController and on MaterialAlertDialog (Material 1.13)
    private static final double IOS_FROM = 1.2;
    static final double MATERIAL_FROM = 0.86;
    // of the spring's way from 0 to 1
    private static final double PRECISION = 0.002;
    // between a prompt's message and its field
    private static final double SPACING = 8;
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");
    private static final PseudoClass NO_BUTTONS = PseudoClass.getPseudoClass("no-buttons");
    private static final PseudoClass NO_MESSAGE = PseudoClass.getPseudoClass("no-message");
    private static final CssMetaData<SceneDialog, Motion.Style> MOTION = Motion.createStyleMetaData(dialog -> dialog.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION);

}
