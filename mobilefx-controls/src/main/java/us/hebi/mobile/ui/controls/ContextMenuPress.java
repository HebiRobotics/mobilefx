package us.hebi.mobile.ui.controls;

import javafx.animation.PauseTransition;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Control;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

/**
 * The touch trigger for the ContextMenu of a control below a {@link MobileRoot}: a finger that rests on the
 * control for a long press opens the menu in the scene at the finger, as a UIContextMenuInteraction and
 * Android's long click do. Android's glass sends no request for a held touch, and the one of iOS's comes with a
 * right press that {@link TouchHold} drops. The control then lets go of the press as for a scroll, so the lift
 * fires nothing. A mouse asks with its right button as before.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class ContextMenuPress {

    /**
     * Once per root
     */
    static ContextMenuPress follow(MobileRoot root) {
        var press = new ContextMenuPress(root);
        root.addEventFilter(MouseEvent.MOUSE_PRESSED, press::pressed);
        root.addEventFilter(MouseEvent.MOUSE_DRAGGED, press::dragged);
        root.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> press.released());
        // another gesture took the finger, e.g. a scroll
        root.addEventFilter(Gestures.CANCELED, event -> press.cancel());
        return press;
    }

    private ContextMenuPress(MobileRoot root) {
        this.root = root;
        longPress.setOnFinished(event -> show());
    }

    /**
     * Whether the touch that is down has opened its menu, e.g. so that the glass's own request for it opens no second one
     */
    boolean isShown() {
        return shown;
    }

    private void pressed(MouseEvent event) {
        released();
        if (!event.isSynthesized() || event.getButton() != MouseButton.PRIMARY || !(event.getTarget() instanceof Node node)) {
            return;
        }
        owner = root.contextMenuOwner(node);
        if (owner != null) {
            target = node;
            start = new Point2D(event.getSceneX(), event.getSceneY());
            longPress.playFromStart();
        }
    }

    private void dragged(MouseEvent event) {
        // a finger that moves is scrolling, not pressing
        if (owner != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            cancel();
        }
    }

    private void released() {
        cancel();
        shown = false;
    }

    private void cancel() {
        longPress.stop();
        owner = null;
        target = null;
    }

    private void show() {
        var control = owner;
        var pressed = target;
        cancel();
        if (control == null || control.getScene() == null || control.getContextMenu() == null) {
            return;
        }
        // a stock button stays armed until the release, as in Scrolling.cancelPress
        for (Node node = pressed; node != null && node != root; node = node.getParent()) {
            if (node instanceof ButtonBase button) {
                button.disarm();
            }
        }
        Event.fireEvent(pressed, new Event(Gestures.CANCELED));
        shown = true;
        MobileTheme.haptic(MobileTheme.Haptic.LONG_PRESS);
        SceneMenu.show(control.getContextMenu(), control, start.getX(), start.getY());
    }

    private final MobileRoot root;
    private final PauseTransition longPress = new PauseTransition(Gestures.LONG_PRESS);
    // the control whose menu the finger asks for while it rests, and the node it went down on
    private Control owner;
    private Node target;
    // [scene px]
    private Point2D start;
    private boolean shown;

}
