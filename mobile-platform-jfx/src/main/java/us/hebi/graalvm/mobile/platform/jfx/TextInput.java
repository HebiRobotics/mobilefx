package us.hebi.graalvm.mobile.platform.jfx;

import com.sun.javafx.scene.input.ExtendedInputMethodRequests;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodHighlight;
import javafx.scene.input.InputMethodTextRun;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.graalvm.nativeimage.CurrentIsolate;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CDoublePointer;
import org.graalvm.nativeimage.c.type.CShortPointer;
import org.graalvm.word.PointerBase;

import java.util.List;

/**
 * Connects the system's software keyboard to the node that has the focus, the way a desktop
 * input method is, in place of the key by key input of JavaFX's own mobile ports: the keyboard's editor in the host holds a copy of the node's text, selection
 * and composed text, edits it with its predictions, corrections and compositions, and every
 * state it reaches is applied to the node as input method events. What changes in the node by
 * other means goes to the host's copy. A node takes part in full if its input method requests
 * are the extended ones of JavaFX's text controls and it tells its selection, any other node
 * with input method requests gets what is typed without the keyboard knowing the text around it.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class TextInput {

    static void watch() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(TextInput::watch);
            }
        });
    }

    // A window is added again whenever it shows
    private static void watch(Window window) {
        if (window.getProperties().putIfAbsent(TextInput.class, true) == null) {
            window.sceneProperty().addListener((property, old, scene) -> watch(scene));
            watch(window.getScene());
        }
    }

    private static void watch(Scene scene) {
        if (scene == null || scene.getProperties().putIfAbsent(TextInput.class, true) != null) {
            return;
        }
        // After the event that moved the focus, which is a touch that also puts the caret somewhere
        scene.focusOwnerProperty().addListener(observable -> Platform.runLater(() -> {
            Node owner = scene.getFocusOwner();
            if (takesText(owner)) {
                if (owner != node) {
                    connect(owner);
                }
            } else if (!(scene.getWindow() instanceof PopupWindow)) {
                // a context menu over the text keeps the keyboard
                disconnect();
            }
        }));
        // a tap brings back a keyboard that the user closed
        scene.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
            if (node != null && node == scene.getFocusOwner()) {
                if (!extended && !text.isEmpty()) {
                    // the caret may be anywhere now
                    text = "";
                    send();
                }
                textShow();
            }
        });
        // nothing tells that a node's text or selection changed, but both draw it again
        scene.addPostLayoutPulseListener(() -> {
            if (node != null && node.getScene() == scene && !checking && changedByOthers()) {
                checking = true;
                Platform.runLater(TextInput::takeFromNode);
            }
        });
    }

    // What an input method can write into, unless it is a text control that is read-only
    private static boolean takesText(Node node) {
        return node != null && node.getInputMethodRequests() != null
                && !Boolean.FALSE.equals(node.queryAccessibleAttribute(AccessibleAttribute.EDITABLE));
    }

    private static void connect(Node owner) {
        endComposition();
        node = owner;
        extended = owner.getInputMethodRequests() instanceof ExtendedInputMethodRequests
                && owner.queryAccessibleAttribute(AccessibleAttribute.SELECTION_START) instanceof Integer;
        text = "";
        read();
        send();
        textInput(kind());
    }

    private static void disconnect() {
        if (node != null) {
            endComposition();
            node = null;
            textInput(NONE);
        }
    }

    private static int kind() {
        return node.getAccessibleRole() == AccessibleRole.PASSWORD_FIELD ? PASSWORD : TEXT;
    }

    /* The node's side */

    // The node's text with the composed text in it, which its requests leave out
    private static void read() {
        if (!extended) {
            start = end = text.length();
            return;
        }
        ExtendedInputMethodRequests requests = (ExtendedInputMethodRequests) node.getInputMethodRequests();
        String committed = requests.getCommittedText(0, requests.getCommittedTextLength());
        if (composed.isEmpty() || composedStart > committed.length()) {
            composed = "";
            text = committed;
        } else {
            text = committed.substring(0, composedStart) + composed + committed.substring(composedStart);
        }
        start = (Integer) node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_START);
        end = (Integer) node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_END);
    }

    private static boolean changedByOthers() {
        if (!extended) {
            return false;
        }
        ExtendedInputMethodRequests requests = (ExtendedInputMethodRequests) node.getInputMethodRequests();
        return requests == null
                || requests.getCommittedTextLength() + composed.length() != text.length()
                || !Integer.valueOf(start).equals(node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_START))
                || !Integer.valueOf(end).equals(node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_END));
    }

    // The keyboard starts over from what the node has now
    private static void takeFromNode() {
        checking = false;
        if (node == null) {
            return;
        }
        if (!takesText(node) || node.getScene() == null) {
            disconnect();
            return;
        }
        endComposition();
        read();
        send();
    }

    // Composed text becomes text as it is, which puts the caret behind it
    private static void endComposition() {
        if (node != null && !composed.isEmpty()) {
            Object selectionStart = node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_START);
            Object selectionEnd = node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_END);
            fire(composed, "");
            if (selectionStart instanceof Integer && selectionEnd instanceof Integer) {
                select((Integer) selectionStart, (Integer) selectionEnd);
            }
        }
    }

    // The skin of a text control replaces the composed text it has, or else the selection, with the
    // committed text followed by the composed text
    private static void fire(String committed, String composing) {
        List<InputMethodTextRun> runs = composing.isEmpty() ? List.of()
                : List.of(new InputMethodTextRun(composing, InputMethodHighlight.UNSELECTED_RAW));
        Event.fireEvent(node, new InputMethodEvent(node, node, InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, runs, committed, -1));
        composed = composing;
    }

    private static void select(int from, int to) {
        node.executeAccessibleAction(AccessibleAction.SET_TEXT_SELECTION, from, to);
    }

    private static void press(KeyCode key) {
        Event.fireEvent(node, new KeyEvent(node, node, KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
        Event.fireEvent(node, new KeyEvent(node, node, KeyEvent.KEY_RELEASED, "", "", key, false, false, false, false));
    }

    /* The keyboard's side */

    // A state the keyboard's editor reached. One that was made before the host had the node's latest
    // state is left out, the host starts over from that state anyway.
    private static void edited(int basedOn, String target, int selectionStart, int selectionEnd, int composingStart, int composingEnd) {
        if (node == null || basedOn != version) {
            return;
        }
        if (!extended) {
            int same = samePrefix(text, target);
            for (int i = text.codePointCount(same, text.length()); i > 0; i--) {
                press(KeyCode.BACK_SPACE);
            }
            if (same < target.length()) {
                fire(target.substring(same), "");
            }
            text = target;
            return;
        }
        read();
        apply(target, composingStart, composingEnd);
        if (!Integer.valueOf(selectionStart).equals(node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_START))
                || !Integer.valueOf(selectionEnd).equals(node.queryAccessibleAttribute(AccessibleAttribute.SELECTION_END))) {
            select(selectionStart, selectionEnd);
        }
        read();
        // a node that is not editable right now, or a formatter that wants it differently
        if (!text.equals(target) || start != selectionStart || end != selectionEnd) {
            takeFromNode();
        }
    }

    private static void apply(String target, int composingStart, int composingEnd) {
        boolean composes = composingStart < composingEnd;
        if (!composed.isEmpty()) {
            // The usual case, in one event: only the composed text changed, and what is composed now ends where it did
            int from = composedStart;
            int after = text.length() - from - composed.length();
            int to = target.length() - after;
            if (to >= from && target.regionMatches(0, text, 0, from) && target.regionMatches(to, text, text.length() - after, after)
                    && (!composes || composingStart >= from && composingEnd == to)) {
                int composing = composes ? composingStart : to;
                fire(target.substring(from, composing), target.substring(composing, to));
                composedStart = composing;
                return;
            }
            fire(composed, "");
        }

        int same = samePrefix(text, target);
        int sameEnd = sameSuffix(text, target, same);
        int oldEnd = text.length() - sameEnd;
        int newEnd = target.length() - sameEnd;
        if (same < oldEnd || same < newEnd) {
            select(same, oldEnd);
            int composing = composes && composingStart >= same && composingEnd == newEnd ? composingStart : newEnd;
            fire(target.substring(same, composing), target.substring(composing, newEnd));
            composedStart = composing;
        }
        // text that was there already becomes composed, as when the caret is put into a word
        if (composes && composed.isEmpty()) {
            select(composingStart, composingEnd);
            fire("", target.substring(composingStart, composingEnd));
            composedStart = composingStart;
        }
    }

    // Not into the middle of a surrogate pair
    private static int samePrefix(String a, String b) {
        int length = Math.min(a.length(), b.length());
        int same = 0;
        while (same < length && a.charAt(same) == b.charAt(same)) {
            same++;
        }
        return same > 0 && Character.isHighSurrogate(a.charAt(same - 1)) ? same - 1 : same;
    }

    private static int sameSuffix(String a, String b, int prefix) {
        int length = Math.min(a.length(), b.length()) - prefix;
        int same = 0;
        while (same < length && a.charAt(a.length() - 1 - same) == b.charAt(b.length() - 1 - same)) {
            same++;
        }
        return same > 0 && Character.isLowSurrogate(a.charAt(a.length() - same)) ? same - 1 : same;
    }

    private static void send() {
        char[] chars = text.toCharArray();
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            textState(CurrentIsolate.getCurrentThread(), ++version, pinned.addressOfArrayElement(0), chars.length, start, end);
        }
    }

    @CEntryPoint(name = "mobile_jfx_text_edited")
    static void edited(IsolateThread thread, int basedOn, CShortPointer chars, int length,
                       int selectionStart, int selectionEnd, int composingStart, int composingEnd) {
        char[] copy = new char[length];
        for (int i = 0; i < length; i++) {
            copy[i] = (char) chars.read(i);
        }
        String target = new String(copy);
        Platform.runLater(() -> edited(basedOn, target, selectionStart, selectionEnd, composingStart, composingEnd));
    }

    // What the keyboard does not edit the text with. Android's host sends these to glass as the keys they are
    @CEntryPoint(name = "mobile_jfx_text_key")
    static void key(IsolateThread thread, int key) {
        Platform.runLater(() -> {
            if (node != null) {
                press(key == ENTER ? KeyCode.ENTER : KeyCode.BACK_SPACE);
            }
        });
    }

    // [scene px] x, y, width and height of where the node draws that part of its text, or of the node. On the FX
    // thread, for iOS to put what it shows next to the text
    @CEntryPoint(name = "mobile_jfx_text_bounds")
    static void bounds(IsolateThread thread, int from, int to, CDoublePointer bounds) {
        try {
            if (node == null) {
                return;
            }
            Bounds area = null;
            if (extended && from < text.length()
                    && node.queryAccessibleAttribute(AccessibleAttribute.BOUNDS_FOR_RANGE, from, Math.max(from, to - 1)) instanceof Bounds[] parts
                    && parts.length > 0) {
                area = parts[0];
            }
            if (area == null) {
                area = node.localToScreen(node.getBoundsInLocal());
            }
            if (area != null) {
                bounds.write(0, area.getMinX());
                bounds.write(1, area.getMinY());
                bounds.write(2, area.getWidth());
                bounds.write(3, area.getHeight());
            }
        } catch (RuntimeException e) {
            e.printStackTrace();
        }
    }

    // mobile_jfx.c and mobile_jfx.m: starts the keyboard of that kind on the state sent before, NONE hides it
    @CFunction("mobile_jfx_text_input")
    private static native void textInput(int kind);

    // mobile_jfx.c and mobile_jfx.m: shows the keyboard again as it was
    @CFunction("mobile_jfx_text_show")
    private static native void textShow();

    // mobile_jfx.c and mobile_jfx.m: UTF-16. On iOS the FX thread is the host's main thread, which the
    // keyboard's edits arrive on
    @CFunction("mobile_jfx_text_state")
    private static native void textState(IsolateThread fxThread, int version, PointerBase chars, int length,
                                         int selectionStart, int selectionEnd);

    private TextInput() {
    }

    private static final int NONE = 0;
    private static final int TEXT = 1;
    private static final int PASSWORD = 2;
    private static final int ENTER = 1;

    // FX thread only
    private static Node node; // the one the keyboard writes into
    private static boolean extended;
    private static String text = ""; // as the host has it
    private static int start;
    private static int end;
    private static String composed = ""; // what the node shows as composed text, at composedStart
    private static int composedStart;
    private static int version; // of the state the host has
    private static boolean checking;

}
