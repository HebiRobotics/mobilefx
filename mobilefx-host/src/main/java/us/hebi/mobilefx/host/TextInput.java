package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CDoublePointer;
import org.graalvm.nativeimage.c.type.CShortPointer;
import org.graalvm.word.PointerBase;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.ContentType;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileTheme;

import java.util.function.IntConsumer;

/**
 * Connects the software keyboard of the system to the focused node, similar to an input method on the desktop. This
 * replaces the key by key input in the mobile ports of JavaFX.
 * <p>
 * The keyboard edits a copy of the text, the selection, and the composed text in the host. Each new state is applied to
 * the EditableText of the node, including predictions, corrections, and compositions. Other changes in the node are
 * sent to the copy in the host.
 * <p>
 * The EditableText is the one that the app set for the node, or it is created for a JavaFX text control. For any other
 * node with input method requests it only contains what was typed into the node.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class TextInput {

    static void install() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(TextInput::addListeners);
            }
        });
    }

    // Window.getWindows() adds a window each time it shows
    private static void addListeners(Window window) {
        if (window.getProperties().putIfAbsent(TextInput.class, true) == null) {
            window.sceneProperty().addListener((property, old, scene) -> addListeners(scene));
            addListeners(window.getScene());
        }
    }

    static void addListeners(Scene scene) {
        if (scene == null || scene.getProperties().putIfAbsent(TextInput.class, true) != null) {
            return;
        }
        // Runs after the event that moved the focus, since a touch also places the caret. The focus alone connects the
        // editor of the keyboard, but does not show the keyboard. JavaFX also moves the focus to the first control when
        // the focused node leaves the scene, and that should not open the keyboard
        scene.focusOwnerProperty().addListener(observable -> Platform.runLater(() -> {
            Node owner = scene.getFocusOwner();
            boolean ask = owner != null && owner == wanted;
            wanted = null;
            if (owner != null && owner == node) {
                if (ask) {
                    requestKeyboard();
                }
                return;
            }
            EditableText text = getEditableText(owner);
            if (text != null) {
                connect(owner, text, ask);
            } else if (!(scene.getWindow() instanceof PopupWindow)) {
                // a context menu on top of the text keeps the keyboard
                disconnect();
            }
        }));
        // A tap on the node shows the keyboard, also after the user closed it. This includes a tap that moved the focus
        // to the node, e.g. on the label of a form field
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            pressX = event.getSceneX();
            pressY = event.getSceneY();
            pressOwner = scene.getFocusOwner();
            // checked at the press, because the click can go to the root when the iOS handles show up over the text
            // before the release
            pressKeepsKeys = DesktopKeyboard.isEnabled() && (DesktopKeyboard.keepsKeys(event.getTarget())
                    || isTapOn(pressOwner, event.getTarget(), 0, 0));
        });
        scene.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
            Node owner = scene.getFocusOwner();
            double movedX = event.getSceneX() - pressX;
            double movedY = event.getSceneY() - pressY;
            if (owner != null && (isTapOn(owner, event.getTarget(), movedX, movedY)
                    || owner != pressOwner && isTapOn(owner, owner, movedX, movedY))) {
                if (owner == node) {
                    requestKeyboard();
                } else {
                    // the runLater in the focus listener has not connected the node yet
                    wanted = owner;
                }
            } else if (owner != null && owner == node && owner == pressOwner && DesktopKeyboard.isEnabled()
                    && !pressKeepsKeys && Math.hypot(movedX, movedY) <= TAP_SLOP) {
                DesktopKeyboard.dismissOnTapOutside();
            }
            pressOwner = null;
        });
        // Next moves the focus after the action of the Enter key, unless the action already moved it
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            Node from = node;
            // Shift+Enter starts a new line in a text area, even with an action key. Ctrl, Alt, or Meta+Enter does not
            // run an action
            if (event.getCode() == KeyCode.ENTER && from != null && from == scene.getFocusOwner()
                    && !((event.isShiftDown() || event.isControlDown() || event.isAltDown() || event.isMetaDown())
                    && isMultiLine(from))) {
                AutofillForm.commitIfLastField(from);
                if (getEffectiveReturnKey(from) == ReturnKey.NEXT) {
                    Platform.runLater(() -> {
                        if (scene.getFocusOwner() == from) {
                            // Next does nothing on the last field, like on both platforms
                            Node next = findNextTextNode(scene.getRoot(), from, new boolean[1]);
                            if (next != null) {
                                showKeyboard(next);
                            }
                        }
                    });
                } else if (!isMultiLine(from) || getEffectiveReturnKey(from) == ReturnKey.DONE) {
                    // same as in the native hosts. Also for Enter on a hardware keyboard, and in a text area only for
                    // Done. The node keeps the focus
                    setKeyboardRequested(false);
                    if (DesktopKeyboard.isEnabled()) {
                        closeKeyboard();
                    }
                }
            }
        });
        // the desktop keyboard handles Escape first, and the back action in HostApplication skips a consumed press
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE && DesktopKeyboard.isEnabled() && DesktopKeyboard.back()) {
                event.consume();
            }
        });
    }

    // The next node in the scene that takes text. This includes nodes that Tab skips, such as the field in a FormField,
    // which only takes the focus on a tap
    private static Node findNextTextNode(Node at, Node from, boolean[] passed) {
        if (at == from) {
            passed[0] = true;
            return null;
        }
        if (!at.isVisible() || at.isDisabled()) {
            return null;
        }
        if (getEditableText(at) != null) {
            return passed[0] ? at : null;
        }
        if (at instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node next = findNextTextNode(child, from, passed);
                if (next != null) {
                    return next;
                }
            }
        }
        return null;
    }

    // Focuses the node and shows the keyboard, like a tap on the node
    static void showKeyboard(Node owner) {
        Scene scene = owner.getScene();
        owner.requestFocus();
        if (scene != null && scene.getFocusOwner() == owner) {
            if (owner == node) {
                requestKeyboard();
            } else {
                wanted = owner;
            }
        }
    }

    // Hides the keyboard while the node keeps the focus. A tap on the node or showKeyboard shows it again
    static void hideKeyboard(Node owner) {
        if (owner == node) {
            setKeyboardRequested(false);
            closeKeyboard();
        }
    }

    static ReadOnlyObjectProperty<Node> keyboardOwnerProperty() {
        return keyboardOwner.getReadOnlyProperty();
    }

    // Requests the keyboard for the node. If the user closed the keyboard, it is shown again as it was
    private static void requestKeyboard() {
        if (keyboardRequested) {
            reopenKeyboard0();
        } else {
            setKeyboardRequested(true);
            openKeyboard(getEffectiveKeyboardType(node));
        }
    }

    private static void setKeyboardRequested(boolean ask) {
        keyboardRequested = ask;
        keyboardOwner.set(ask ? node : null);
    }

    // Whether the click is on the node or inside it and was released where it was pressed. This excludes a tap next to
    // the node and the end of a scroll
    static boolean isTapOn(Node node, EventTarget target, double movedX, double movedY) {
        if (Math.hypot(movedX, movedY) > TAP_SLOP) {
            return false;
        }
        for (Node hit = target instanceof Node at ? at : null; hit != null; hit = hit.getParent()) {
            if (hit == node) {
                return true;
            }
        }
        return false;
    }

    // Null for a node that takes no text, such as a read-only text control
    static EditableText getEditableText(Node owner) {
        if (owner == null || getEffectiveKeyboardType(owner) == KeyboardType.NONE) {
            return null;
        }
        if (owner.getProperties().get(EditableText.class) instanceof EditableText set) {
            return set;
        }
        EditableText ofControl = ControlText.of(owner);
        if (ofControl != null) {
            return ofControl;
        }
        return owner.getInputMethodRequests() != null
                && !Boolean.FALSE.equals(owner.queryAccessibleAttribute(AccessibleAttribute.EDITABLE)) ? new TypedText(owner) : null;
    }

    // Without a request for the keyboard, a keyboard that is open for the previous node gets hidden
    private static void connect(Node owner, EditableText text, boolean ask) {
        release();
        node = owner;
        editable = text;
        editable.setOnChanged(TextInput::scheduleChangeCheck);
        AutofillForm.sendForm(node);
        if (editable instanceof ControlText control) {
            boolean ios = MobilePlatform.isIos();
            control.setWritingTools(ios && getEffectiveKeyboardType(node) == KeyboardType.TEXT && writingToolsAvailable0() != 0 ? TextInput::writingToolsShow0 : null);
        }
        readFromNode();
        send();
        setKeyboardRequested(ask);
        if (ask) {
            openKeyboard(getEffectiveKeyboardType(node));
        } else {
            closeKeyboard();
        }
    }

    private static void disconnect() {
        if (node != null) {
            release();
            closeKeyboard();
        }
    }

    private static void release() {
        if (node != null) {
            endComposition();
            editable.setOnChanged(null);
            if (editable instanceof ControlText control) {
                control.setWritingTools(null);
            }
            node = null;
            editable = null;
            setKeyboardRequested(false);
        }
    }

    static KeyboardType getEffectiveKeyboardType(Node owner) {
        KeyboardType set = InputTraits.getKeyboardType(owner);
        return set != null ? set : owner.getAccessibleRole() == AccessibleRole.PASSWORD_FIELD ? KeyboardType.PASSWORD : KeyboardType.TEXT;
    }

    // iPadOS attaches the floating number pad to the current bounds of the node, so a node without a size has to wait
    // for the layout
    private static void openKeyboard(KeyboardType type) {
        cancelPendingKeyboard();
        Scene scene = type == KeyboardType.NONE || !MobilePlatform.isIos() ? null : node.getScene();
        Bounds bounds = scene == null ? null : node.getBoundsInLocal();
        if (bounds != null && (bounds.getWidth() <= 0 || bounds.getHeight() <= 0)) {
            Node owner = node;
            afterLayoutScene = scene;
            afterLayout = () -> {
                scene.removePostLayoutPulseListener(afterLayout);
                afterLayout = null;
                afterLayoutScene = null;
                if (node == owner) {
                    sendKeyboardType(type);
                }
            };
            scene.addPostLayoutPulseListener(afterLayout);
            Platform.requestNextPulse();
            return;
        }
        sendKeyboardType(type);
    }

    // Also cancels a keyboard that still waits for the layout of its node
    private static void closeKeyboard() {
        cancelPendingKeyboard();
        sendKeyboardType(KeyboardType.NONE);
    }

    private static void cancelPendingKeyboard() {
        if (afterLayout != null) {
            afterLayoutScene.removePostLayoutPulseListener(afterLayout);
            afterLayout = null;
            afterLayoutScene = null;
        }
    }

    // The desktop keyboard uses the capitalization of the phone that the theme shows
    private static void sendKeyboardType(KeyboardType type) {
        boolean ios = DesktopKeyboard.isEnabled() ? MobileTheme.getPlatform().isIos() : MobilePlatform.isIos();
        setKeyboardType0(toCode(type), toCode(getEffectiveReturnKey(node)), shouldAutocorrect(node, type) ? 1 : 0,
                toCode(getEffectiveCapitalization(node, type, ios)),
                toCode(getEffectiveContentType(node, type)), hasAccessory(node, type) ? 1 : 0, isMultiLine(node) ? 1 : 0);
    }

    // Same values as TEXT_ in mobilefx_host.m and DalvikTextInput
    static int toCode(KeyboardType type) {
        return switch (type) {
            case NONE -> 0;
            case TEXT -> 1;
            case PASSWORD -> 2;
            case NUMBER -> 3;
            case DECIMAL -> 4;
            case SIGNED_DECIMAL -> 5;
            case PHONE -> 6;
            case EMAIL -> 7;
            case URL -> 8;
            case DATE -> 9;
            case ONE_TIME_CODE -> 10;
            case CHARACTERS -> 11;
        };
    }

    // Same values as RETURN_ in mobilefx_host.m and DalvikTextInput
    static int toCode(ReturnKey returnKey) {
        return switch (returnKey) {
            case DEFAULT -> 0;
            case DONE -> 1;
            case GO -> 2;
            case SEARCH -> 3;
            case SEND -> 4;
            case NEXT -> 5;
        };
    }

    // The default in a text area starts a new line
    static ReturnKey getEffectiveReturnKey(Node owner) {
        ReturnKey set = owner == null ? null : InputTraits.getReturnKey(owner);
        return set != null ? set : ReturnKey.DEFAULT;
    }

    static boolean shouldAutocorrect(Node owner, KeyboardType type) {
        Boolean set = owner == null ? null : InputTraits.getAutocorrect(owner);
        return set != null ? set : type == KeyboardType.TEXT;
    }

    // Same values as CAPS_ in mobilefx_host.m and DalvikTextInput
    static int toCode(Capitalization capitalization) {
        return switch (capitalization) {
            case NONE -> 0;
            case WORDS -> 1;
            case SENTENCES -> 2;
            case CHARACTERS -> 3;
        };
    }

    // The default for text depends on the platform: sentences like UITextField on iOS, none like Compose on Android
    static Capitalization getEffectiveCapitalization(Node owner, KeyboardType type, boolean ios) {
        Capitalization set = owner == null ? null : InputTraits.getCapitalization(owner);
        return set != null ? set : switch (type) {
            case TEXT -> ios ? Capitalization.SENTENCES : Capitalization.NONE;
            case CHARACTERS -> Capitalization.CHARACTERS;
            default -> Capitalization.NONE;
        };
    }

    // Same values as CONTENT_ in mobilefx_host.m and DalvikTextInput, 0 for none
    static int toCode(ContentType contentType) {
        return contentType == null ? 0 : switch (contentType) {
            case USERNAME -> 1;
            case PASSWORD -> 2;
            case NEW_PASSWORD -> 3;
            case ONE_TIME_CODE -> 4;
            case EMAIL -> 5;
            case PHONE -> 6;
            case URL -> 7;
            case NAME -> 8;
            case GIVEN_NAME -> 9;
            case FAMILY_NAME -> 10;
            case STREET_ADDRESS -> 11;
            case POSTAL_CODE -> 12;
            case CREDIT_CARD_NUMBER -> 13;
        };
    }

    // Null if there is no content type
    static ContentType getEffectiveContentType(Node owner, KeyboardType type) {
        ContentType set = owner == null ? null : InputTraits.getContentType(owner);
        return set != null ? set : switch (type) {
            case PASSWORD -> ContentType.PASSWORD;
            case PHONE -> ContentType.PHONE;
            case EMAIL -> ContentType.EMAIL;
            case URL -> ContentType.URL;
            case ONE_TIME_CODE -> ContentType.ONE_TIME_CODE;
            default -> null;
        };
    }

    // Whether the node is a text area, where the return key starts a new line instead of being Done on Android
    static boolean isMultiLine(Node owner) {
        return owner != null && owner.getAccessibleRole() == AccessibleRole.TEXT_AREA;
    }

    // The bar with Done on iOS. By default it is shown for the pads without a return key. The iPad uses the full
    // keyboard for a one-time code, so it needs no bar
    static boolean hasAccessory(Node owner, KeyboardType type) {
        if (type == KeyboardType.NONE) {
            return false;
        }
        Boolean set = InputTraits.getKeyboardDoneBar(owner);
        return set != null ? set : switch (type) {
            case NUMBER, DECIMAL, PHONE -> true;
            case ONE_TIME_CODE -> !isIpad();
            default -> false;
        };
    }

    private static boolean isIpad() {
        return MobilePlatform.isIos() && MobilePlatform.getDeviceKind().orElse(null) == MobilePlatform.DeviceKind.TABLET;
    }

    /* From the node to the keyboard */

    private static void readFromNode() {
        String now = editable.getText();
        text = now == null ? "" : now;
        start = Math.max(0, Math.min(editable.getSelectionStart(), text.length()));
        end = Math.max(start, Math.min(editable.getSelectionEnd(), text.length()));
        if (!text.startsWith(composed, composedStart)) {
            composed = "";
        }
    }

    // Checked after the current event, since the event may change more than one property
    private static void scheduleChangeCheck() {
        if (!applying && !checking) {
            checking = true;
            Platform.runLater(() -> {
                checking = false;
                if (node != null && wasChangedByOthers()) {
                    restartFromNode();
                }
            });
        }
    }

    private static boolean wasChangedByOthers() {
        String now = editable.getText();
        return !text.equals(now == null ? "" : now) || start != editable.getSelectionStart() || end != editable.getSelectionEnd();
    }

    // The keyboard starts over with the current state of the node
    private static void restartFromNode() {
        if (node.getScene() == null || getEditableText(node) == null) {
            disconnect();
            return;
        }
        endComposition();
        readFromNode();
        send();
    }

    // Turns the composed text into regular text. The caret would move behind it, so the selection is restored
    private static void endComposition() {
        if (node == null) {
            return;
        }
        editable.setPrediction(0, 0);
        if (composed.isEmpty()) {
            return;
        }
        String now = editable.getText();
        if (now != null && now.startsWith(composed, composedStart)) {
            int selectionStart = editable.getSelectionStart();
            int selectionEnd = editable.getSelectionEnd();
            replace(composedStart, composedStart + composed.length(), composed, "");
            select(selectionStart, selectionEnd);
        }
        composed = "";
    }

    private static void replace(int from, int to, String committed, String composing) {
        applying = true;
        try {
            editable.replace(from, to, committed, composing);
        } finally {
            applying = false;
        }
        composed = composing;
        composedStart = from + committed.length();
    }

    private static void select(int from, int to) {
        applying = true;
        try {
            editable.select(from, to);
        } finally {
            applying = false;
        }
    }

    static void press(Node node, KeyCode key) {
        press(node, key, false);
    }

    private static void press(Node node, KeyCode key, boolean shift) {
        Event.fireEvent(node, new KeyEvent(node, node, KeyEvent.KEY_PRESSED, "", "", key, shift, false, false, false));
        Event.fireEvent(node, new KeyEvent(node, node, KeyEvent.KEY_RELEASED, "", "", key, shift, false, false, false));
    }

    /* From the keyboard to the node */

    // Called with a new state from the editor of the keyboard. The state is ignored if the host did not have the latest
    // state of the node yet, since the host starts over from the latest state anyway
    static void applyEdit(int basedOn, String target, int selectionStart, int selectionEnd, int composingStart, int composingEnd) {
        if (node == null || basedOn != version) {
            return;
        }
        readFromNode();
        boolean ios = MobilePlatform.isIos();
        editable.setPrediction(selectionEnd, !ios ? selectionEnd
                : computePredictedEnd(getEffectiveKeyboardType(node), selectionStart, selectionEnd, composingStart, composingEnd));
        apply(target, composingStart, composingEnd);
        if (needsSelection(editable, target, selectionStart, selectionEnd)) {
            select(selectionStart, selectionEnd);
        }
        readFromNode();
        // happens if the node is currently not editable, or if a formatter changed the text
        if (!text.equals(target) || start != selectionStart || end != selectionEnd) {
            restartFromNode();
        }
    }

    private static void apply(String target, int composingStart, int composingEnd) {
        boolean composes = composingStart < composingEnd;
        if (!composed.isEmpty()) {
            // The usual case in one step: only the composed text changed, and the new composition ends where the old
            // one ended
            int from = composedStart;
            int after = text.length() - from - composed.length();
            int to = target.length() - after;
            if (to >= from && target.regionMatches(0, text, 0, from) && target.regionMatches(to, text, text.length() - after, after)
                    && (!composes || composingStart >= from && composingEnd == to)) {
                int composing = composes ? composingStart : to;
                replace(from, from + composed.length(), target.substring(from, composing), target.substring(composing, to));
                return;
            }
            replace(from, from + composed.length(), composed, "");
        }

        int same = computeCommonPrefixLength(text, target);
        int sameEnd = computeCommonSuffixLength(text, target, same);
        int oldEnd = text.length() - sameEnd;
        int newEnd = target.length() - sameEnd;
        if (same < oldEnd || same < newEnd) {
            int composing = composes && composingStart >= same && composingEnd == newEnd ? composingStart : newEnd;
            replace(same, oldEnd, target.substring(same, composing), target.substring(composing, newEnd));
        }
        // text that already existed becomes composed, e.g. when the caret is placed in a word
        if (composes && composed.isEmpty()) {
            replace(composingStart, composingEnd, "", target.substring(composingStart, composingEnd));
        }
    }

    // The selection refers to the text in the keyboard. If a formatter changed the text, e.g. with the separators of a
    // mask, the caret stays where the formatter put it
    static boolean needsSelection(EditableText editable, String target, int selectionStart, int selectionEnd) {
        String now = editable.getText();
        return target.equals(now == null ? "" : now)
                && (selectionStart != editable.getSelectionStart() || selectionEnd != editable.getSelectionEnd());
    }

    // The end of the inline prediction on iOS, which is the rest of the composed word after the caret. A space accepts
    // it
    static int computePredictedEnd(KeyboardType type, int selectionStart, int selectionEnd, int composingStart, int composingEnd) {
        return type == KeyboardType.TEXT && selectionStart == selectionEnd
                && selectionEnd > composingStart && selectionEnd < composingEnd ? composingEnd : selectionEnd;
    }

    // Does not split a surrogate pair
    static int computeCommonPrefixLength(String a, String b) {
        int length = Math.min(a.length(), b.length());
        int same = 0;
        while (same < length && a.charAt(same) == b.charAt(same)) {
            same++;
        }
        return same > 0 && Character.isHighSurrogate(a.charAt(same - 1)) ? same - 1 : same;
    }

    // The number of characters that both texts have in common at the end, without the ones of the common prefix
    private static int computeCommonSuffixLength(String a, String b, int prefix) {
        int length = Math.min(a.length(), b.length()) - prefix;
        int same = 0;
        while (same < length && a.charAt(a.length() - 1 - same) == b.charAt(b.length() - 1 - same)) {
            same++;
        }
        return same > 0 && Character.isLowSurrogate(a.charAt(a.length() - same)) ? same - 1 : same;
    }

    // Does nothing on the JVM unless the desktop keyboard is on, since there is no other keyboard and arrays can't be
    // pinned
    private static void send() {
        if (!MobilePlatform.isAndroid() && !MobilePlatform.isIos()) {
            if (DesktopKeyboard.isEnabled()) {
                DesktopKeyboard.setKeyboardText(++version, text, start, end);
            }
            return;
        }
        char[] chars = text.toCharArray();
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            setKeyboardText0(++version, pinned.addressOfArrayElement(0), chars.length, start, end);
        }
    }

    @CEntryPoint(name = "mobilefx_host_text_edited")
    static void onEdited(IsolateThread thread, int basedOn, CShortPointer chars, int length,
                       int selectionStart, int selectionEnd, int composingStart, int composingEnd) {
        char[] copy = new char[length];
        for (int i = 0; i < length; i++) {
            copy[i] = (char) chars.read(i);
        }
        String target = new String(copy);
        Platform.runLater(() -> applyEdit(basedOn, target, selectionStart, selectionEnd, composingStart, composingEnd));
    }

    // Keys that do not edit the text of the keyboard, and Shift+Return on an iOS hardware keyboard. The Android host
    // sends such keys to Glass as regular keys
    @CEntryPoint(name = "mobilefx_host_text_key")
    static void onKey(IsolateThread thread, int key) {
        Platform.runLater(() -> {
            switch (key) {
                case BACKSPACE -> pressKey(KeyCode.BACK_SPACE);
                case ENTER -> pressKey(KeyCode.ENTER);
                case SHIFT_ENTER -> pressShiftEnter();
                default -> throw new IllegalArgumentException("key " + key);
            }
        });
    }

    // Starts a new line in a text area with an action key. JavaFX only handles Enter without Shift, so all other nodes
    // get a regular Enter
    private static void pressShiftEnter() {
        if (node != null && isMultiLine(node) && getEffectiveReturnKey(node) != ReturnKey.DEFAULT) {
            press(node, KeyCode.ENTER, true);
        } else {
            pressKey(KeyCode.ENTER);
        }
    }

    // on the FX thread
    static void pressKey(KeyCode key) {
        if (node != null) {
            press(node, key);
        }
    }

    // The back action on Android while the node has a selection, sent by the host before the keyboard handles it. This
    // matches onKeyPreIme in TextView, which ends the selection mode
    @CEntryPoint(name = "mobilefx_host_text_back")
    static void back(IsolateThread thread) {
        Platform.runLater(() -> {
            if (node != null) {
                endSelection(editable);
            }
        });
    }

    // moves the caret to the end of the selection, like TextView at the end of the selection mode
    static void endSelection(EditableText text) {
        int end = text.getSelectionEnd();
        if (text.getSelectionStart() != end) {
            text.select(end, end);
        }
    }

    // [scene px] x, y, width, and height of the drawn text range, or of the node if the range is unknown. Called on the
    // FX thread, so iOS can place its own elements next to the text
    @CEntryPoint(name = "mobilefx_host_text_bounds")
    static void writeTextBounds(IsolateThread thread, int from, int to, CDoublePointer bounds) {
        try {
            if (node == null) {
                return;
            }
            Bounds area = from == to ? computeCaretBounds(editable, text, from) : from < text.length() ? editable.getBounds(from, to) : null;
            if (area == null) {
                area = node.localToScreen(node.getBoundsInLocal());
            }
            write(area, bounds);
        } catch (RuntimeException e) {
            System.getLogger("mobilefx-host").log(System.Logger.Level.ERROR, "could not get the bounds of the text", e);
        }
    }

    // [scene px] x, y, width, and height of the node. Called on the FX thread, so iOS can give its input view the frame
    // of the node
    @CEntryPoint(name = "mobilefx_host_text_node_bounds")
    static void writeNodeBounds(IsolateThread thread, CDoublePointer bounds) {
        try {
            if (node != null) {
                write(node.localToScreen(node.getBoundsInLocal()), bounds);
            }
        } catch (RuntimeException e) {
            System.getLogger("mobilefx-host").log(System.Logger.Level.ERROR, "could not get the bounds of the node", e);
        }
    }

    private static void write(Bounds area, CDoublePointer bounds) {
        if (area != null) {
            bounds.write(0, area.getMinX());
            bounds.write(1, area.getMinY());
            bounds.write(2, area.getWidth());
            bounds.write(3, area.getHeight());
        }
    }

    // A line without width after the character before the caret, or in front of the character after it. Null if there
    // are only line breaks next to the caret, e.g. on an empty line. The bounds of the node are used in that case
    static Bounds computeCaretBounds(EditableText editable, String text, int at) {
        Bounds before = at > 0 && at <= text.length() && text.charAt(at - 1) != '\n' ? editable.getBounds(at - 1, at) : null;
        if (before != null) {
            return new BoundingBox(before.getMaxX(), before.getMinY(), 0, before.getHeight());
        }
        Bounds after = at >= 0 && at < text.length() && text.charAt(at) != '\n' ? editable.getBounds(at, at + 1) : null;
        return after == null ? null : new BoundingBox(after.getMinX(), after.getMinY(), 0, after.getHeight());
    }

    private TextInput() {
    }

    private static final int ENTER = 1;
    private static final int BACKSPACE = 2;
    static final int SHIFT_ENTER = 3;
    private static final double TAP_SLOP = 10; // [scene px] between the press and the release of a tap

    // FX thread only
    private static Node node; // the connected node
    private static Runnable afterLayout; // requests the keyboard once a node without a size has one
    private static Scene afterLayoutScene;
    private static EditableText editable; // the text of the node that the keyboard edits
    private static boolean keyboardRequested; // whether the host was asked for the keyboard of the node
    private static final ReadOnlyObjectWrapper<Node> keyboardOwner = new ReadOnlyObjectWrapper<>(); // the node while asked
    private static Node wanted; // the node that gets the keyboard once the focus change arrives
    private static String text = ""; // the state in the host
    private static int start;
    private static int end;
    private static String composed = ""; // the text at composedStart that the node shows as composed
    private static int composedStart;
    private static int version; // of the state in the host
    private static boolean applying; // whether a change comes from the keyboard
    private static boolean checking;
    private static double pressX; // [scene px] of the last press
    private static double pressY;
    private static Node pressOwner; // the focus owner at the last press
    private static boolean pressKeepsKeys; // the last press was on the owner, the desktop keys, a button, or the edit menu
    static IntConsumer jvmKeyboard; // receives the requested KeyboardType numbers in tests, the JVM has no keyboard

    // ================== NATIVE SECTION ==================

    // Shows the keyboard for the KeyboardType with the state that was sent before, and NONE hides it. autocorrect is 1
    // for corrections, accessory is 1 for the bar with Done on iOS, and multiLine is 1 for a multi-line node
    private static void setKeyboardType0(int keys, int returnKey, int autocorrect, int capitalization, int contentType, int accessory, int multiLine) {
        if (DesktopKeyboard.isEnabled()) {
            DesktopKeyboard.setKeyboardType(keys, returnKey, capitalization, accessory);
            return;
        }
        MobileNatives.requireLinked();
        if (jvmKeyboard != null) {
            jvmKeyboard.accept(keys);
        }
    }

    // Shows the keyboard again as it was
    private static void reopenKeyboard0() {
        if (DesktopKeyboard.isEnabled()) {
            DesktopKeyboard.reopenKeyboard();
            return;
        }
        MobileNatives.requireLinked();
    }

    // chars is UTF-16. On iOS the FX thread is the main thread of the host, which also receives the edits of the
    // keyboard
    private static void setKeyboardText0(int version, PointerBase chars, int length, int selectionStart, int selectionEnd) {
        MobileNatives.requireLinked();
    }

    // 1 if the system has Writing Tools
    private static int writingToolsAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // Shows Writing Tools for the selection of the node
    private static void writingToolsShow0() {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobilefx_host.c and ios/mobilefx_host.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(TextInput.class)
final class TextInputSubstitutions {

    @Substitute
    @CFunction("mobilefx_host_text_input")
    private static native void setKeyboardType0(int keys, int returnKey, int autocorrect, int capitalization, int contentType, int accessory, int multiLine);

    @Substitute
    @CFunction("mobilefx_host_text_show")
    private static native void reopenKeyboard0();

    @Substitute
    @CFunction("mobilefx_host_text_state")
    private static native void setKeyboardText0(int version, PointerBase chars, int length, int selectionStart, int selectionEnd);

    @Substitute
    @CFunction("mobilefx_host_writing_tools_available")
    private static native int writingToolsAvailable0();

    @Substitute
    @CFunction("mobilefx_host_writing_tools_show")
    private static native void writingToolsShow0();

}
