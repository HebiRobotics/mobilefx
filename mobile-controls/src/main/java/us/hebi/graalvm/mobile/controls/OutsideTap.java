package us.hebi.graalvm.mobile.controls;

import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.control.PopupControl;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * A tap beside an open menu or picker only closes it, as UIMenu, Android's PopupMenu and MaterialDatePicker
 * take it: the menu of a MenuButton or SplitMenuButton and a DatePicker's calendar in both themes, in the iOS
 * theme also the lists of a ChoiceBox and a ComboBox, which pass the tap on in the Android theme as the exposed
 * dropdown menu does. The stock ContextMenu and ComboBox popup turn consumeAutoHidingEvents off. With it on,
 * JavaFX consumes the press that hides the popup and still sends that touch's drags, release and click to the
 * node under the finger, which are taken here. A popup's window is larger than its menu, list or calendar by
 * the room for the shadow, where a press went nowhere: a touch there closes the popup like one beside the window,
 * when it lifts.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class OutsideTap {

    /**
     * Once per window, a popup or the window under one
     */
    static void follow(Window window) {
        var tap = new OutsideTap(window);
        window.getProperties().put(OutsideTap.class, tap);
        window.addEventFilter(MouseEvent.MOUSE_PRESSED, tap::pressed);
        window.addEventFilter(MouseEvent.MOUSE_DRAGGED, tap::take);
        window.addEventFilter(MouseEvent.MOUSE_RELEASED, tap::released);
        window.addEventFilter(MouseEvent.MOUSE_CLICKED, tap::clicked);
        window.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, tap::menuRequested);
        window.addEventFilter(ScrollEvent.ANY, tap::scrolled);
        if (window instanceof PopupWindow popup) {
            popup.addEventHandler(WindowEvent.WINDOW_SHOWN, event -> shown(popup));
            popup.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> hidden(popup));
        }
    }

    // with the theme it shows in, which may have changed since it last showed
    private static void shown(PopupWindow popup) {
        Node control = control(popup);
        if (control != null) {
            boolean passesOn = MobileTheme.getPlatform() == MobileOs.ANDROID && (control instanceof ChoiceBox || control instanceof ComboBox);
            popup.setConsumeAutoHidingEvents(!passesOn);
        }
    }

    // JavaFX hides it before it consumes the press, which the window under it then never sees
    private static void hidden(PopupWindow popup) {
        Node control = control(popup);
        if (control != null && popup.getConsumeAutoHidingEvents() && of(popup.getOwnerWindow()) instanceof OutsideTap tap && !tap.down) {
            tap.taken = true;
            tap.box = control instanceof ComboBoxBase ? control : null;
        }
    }

    // the stock control whose menu, list or calendar the popup is, null for any other
    private static Node control(PopupWindow popup) {
        if (popup instanceof ContextMenu menu) {
            return menu.getOwnerNode() instanceof MenuButton || menu.getOwnerNode() instanceof ChoiceBox ? menu.getOwnerNode() : null;
        }
        return popup instanceof PopupControl styled && styled.getSkin() != null
                && styled.getSkin().getSkinnable() instanceof Node node && (node instanceof ComboBox || node instanceof DatePicker) ? node : null;
    }

    private static OutsideTap of(Window window) {
        return window != null && window.getProperties().get(OutsideTap.class) instanceof OutsideTap tap ? tap : null;
    }

    private OutsideTap(Window window) {
        this.window = window;
    }

    private void pressed(MouseEvent event) {
        if (taken && event.isSynthesized() && event.getButton() != MouseButton.PRIMARY) {
            // iOS's long press, the finger that closes the popup is still down
            event.consume();
            return;
        }
        taken = false;
        down = true;
        closing = window instanceof PopupControl popup && (popup instanceof ContextMenu || control(popup) != null) && isBeside(popup, event);
        if (closing) {
            // Not before the lift: a window hidden under its finger never sees that touch end, and its scene, which the
            // next show uses again, keeps it in Scene.touchMap ("Too many touch points reported" at every later touch)
            down = false;
            taken = true;
            box = null;
            event.consume();
        }
    }

    // as its own Escape would, a list or calendar not through its onAutoHide (JDK-8118434)
    private static void closeBeside(PopupControl popup) {
        if (control(popup) instanceof ComboBoxBase<?> box) {
            box.hide();
        } else {
            popup.hide();
        }
    }

    private void released(MouseEvent event) {
        down = false;
        take(event);
        if (closing) {
            closing = false;
            closeBeside((PopupControl) window);
        }
    }

    private void clicked(MouseEvent event) {
        take(event);
        taken = false;
    }

    private void menuRequested(ContextMenuEvent event) {
        if (taken) {
            event.consume();
        }
    }

    // a touch screen's own, a mouse's wheel has no press
    private void scrolled(ScrollEvent event) {
        if (taken && event.isDirect()) {
            event.consume();
        }
    }

    private void take(MouseEvent event) {
        if (!taken) {
            return;
        }
        // A list or calendar has no owner node, so the press on its own box hid it too. The stock behavior
        // expects that touch's release (JDK-8118434), a press of its own would open it again.
        if (isInside(event.getTarget(), box)) {
            taken = false;
            return;
        }
        event.consume();
    }

    // by the bounds of the menu, list or calendar itself, a Region is picked on those of its shadow
    private static boolean isBeside(PopupControl popup, MouseEvent event) {
        Node content = popup.getSkin() == null ? null : popup.getSkin().getNode();
        return content != null && !content.getLayoutBounds().contains(content.sceneToLocal(event.getSceneX(), event.getSceneY()));
    }

    private static boolean isInside(EventTarget target, Node parent) {
        for (Node node = target instanceof Node at ? at : null; node != null && parent != null; node = node.getParent()) {
            if (node == parent) {
                return true;
            }
        }
        return false;
    }

    private final Window window;
    // a press that the window saw is down, one that closes a popup is not
    private boolean down;
    // the touch whose press closes a popup, until its click or the next press
    private boolean taken;
    // a press in the room for this popup's shadow is down
    private boolean closing;
    // the ComboBox or DatePicker of that popup
    private Node box;

}
