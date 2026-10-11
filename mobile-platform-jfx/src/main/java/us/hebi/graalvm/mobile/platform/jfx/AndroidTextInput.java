package us.hebi.graalvm.mobile.platform.jfx;

import javafx.collections.ListChangeListener;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.graalvm.nativeimage.c.function.CFunction;

/**
 * Shows Android's software keyboard while a node that takes text has the focus. JavaFX asks iOS
 * for the keyboard itself. Its Android skins that did are not part of its build and need a host
 * activity as their other side. Here that is FxActivity, which also turns what is typed into keys.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class AndroidTextInput {

    static void watch() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(AndroidTextInput::watch);
            }
        });
    }

    // A window is added again whenever it shows
    private static void watch(Window window) {
        if (window.getProperties().putIfAbsent(AndroidTextInput.class, true) == null) {
            window.sceneProperty().addListener((property, old, scene) -> watch(scene));
            watch(window.getScene());
        }
    }

    private static void watch(Scene scene) {
        if (scene == null || scene.getProperties().putIfAbsent(AndroidTextInput.class, true) != null) {
            return;
        }
        scene.focusOwnerProperty().addListener((property, old, owner) -> {
            if (takesText(owner)) {
                showKeyboard(1);
            } else if (!(scene.getWindow() instanceof PopupWindow)) {
                // a context menu over the text keeps the keyboard
                showKeyboard(0);
            }
        });
        // a tap brings back a keyboard that the user closed
        scene.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
            if (takesText(scene.getFocusOwner())) {
                showKeyboard(1);
            }
        });
    }

    // What an input method can write into, unless it is a text control that is read-only
    private static boolean takesText(Node node) {
        return node != null && node.getInputMethodRequests() != null
                && !Boolean.FALSE.equals(node.queryAccessibleAttribute(AccessibleAttribute.EDITABLE));
    }

    // mobile_jfx.c
    @CFunction("mobile_jfx_show_keyboard")
    private static native void showKeyboard(int shown);

    private AndroidTextInput() {
    }

}
