package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps a touch one primary press, drag, and release for the node it went down on. iOS's glass takes a finger held
 * still for 0.5 s for a right click (handleLongPressGesture in GlassViewDelegate.m). It sends MOUSE_ENTERED without a
 * button, which ends the scene's press-drag-release. Then it sends a right press with a context menu request, and no
 * MOUSE_RELEASED at the lift. That also leaves the scene without a press-drag-release for the next touch.
 * <p>
 * Here the right press and its menu are dropped. The touch's release makes the missing mouse release and click.
 * From the long press until glass's next release, the drags and releases sent by the scene to the node under the
 * finger go to the pressed node.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class LongPressRepair {

    /**
     * Once per window, before its other filters
     */
    static void install(Window window) {
        var touch = new LongPressRepair(window);
        window.addEventFilter(MouseEvent.MOUSE_PRESSED, touch::onMousePressed);
        window.addEventFilter(MouseEvent.MOUSE_DRAGGED, touch::onMouseDragged);
        window.addEventFilter(MouseEvent.MOUSE_RELEASED, touch::onMouseReleased);
        window.addEventFilter(MouseEvent.MOUSE_CLICKED, touch::onMouseClicked);
        window.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, touch::onContextMenuRequested);
        window.addEventFilter(TouchEvent.TOUCH_RELEASED, touch.onLifted);
    }

    private LongPressRepair(Window window) {
        this.window = window;
    }

    private void onMousePressed(MouseEvent event) {
        if (!event.isSynthesized()) {
            return;
        }
        if (event.getButton() == MouseButton.PRIMARY) {
            canceled = false;
            target = event.getTarget();
            parents.clear();
            for (var node = target instanceof Node at ? at.getParent() : null; node != null; node = node.getParent()) {
                parents.add(node);
            }
            start = new Point2D(event.getSceneX(), event.getSceneY());
            rightPressed = false;
        } else if (target != null) {
            // iOS's long press, while the finger is still down
            rightPressed = true;
            rerouting = true;
            // The touch's release goes to the pressed node also once it left the window, past the window's filter.
            if (held == null && target instanceof Node node) {
                held = node;
                held.addEventFilter(TouchEvent.TOUCH_RELEASED, onLifted);
            }
            event.consume();
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (rerouting && event.isSynthesized()) {
            reroute(event);
        }
    }

    private void onMouseReleased(MouseEvent event) {
        if (!event.isSynthesized() || event.getButton() != MouseButton.PRIMARY || lifting) {
            return;
        }
        canceled = cancelIfTakenAway();
        if (rerouting) {
            reroute(event);
            // glass's own release, with which the scene starts a press-drag-release again
            rerouting = false;
        }
        target = null;
        rightPressed = false;
        forgetPress();
    }

    // a touch taken away by the system is not a tap
    private void onMouseClicked(MouseEvent event) {
        if (canceled && event.isSynthesized()) {
            canceled = false;
            event.consume();
        }
    }

    private void onContextMenuRequested(ContextMenuEvent event) {
        if (rightPressed) {
            event.consume();
        }
    }

    // Glass sends the mouse release after the touch release, and no mouse release after a long press.
    private void onTouchReleased(TouchEvent event) {
        if (!rightPressed || event.getTouchCount() > 1) {
            return;
        }
        boolean taken = cancelIfTakenAway();
        var point = event.getTouchPoint();
        var pressed = findTargetInWindow(target);
        target = null;
        rightPressed = false;
        forgetPress();
        boolean still = start.distance(point.getSceneX(), point.getSceneY()) <= Gestures.TOUCH_SLOP;
        var release = new MouseEvent(MouseEvent.MOUSE_RELEASED, point.getSceneX(), point.getSceneY(),
                point.getScreenX(), point.getScreenY(), MouseButton.PRIMARY, 1,
                event.isShiftDown(), event.isControlDown(), event.isAltDown(), event.isMetaDown(),
                false, false, false, true, false, still, point.getPickResult());
        lifting = true;
        try {
            Event.fireEvent(pressed, release);
        } finally {
            lifting = false;
        }
        if (!taken) {
            Event.fireEvent(findClickTarget(pressed, point.getPickResult().getIntersectedNode()), release.copyFor(null, null, MouseEvent.MOUSE_CLICKED));
        }
    }

    // to the pressed node or its nearest parent in the window, where the scene's press-drag-release sends them
    private void reroute(MouseEvent event) {
        var pressed = findTargetInWindow(target);
        if (pressed == null || event.getTarget() == pressed || pressed instanceof Node node && !isIn(node)) {
            return;
        }
        event.consume();
        Event.fireEvent(pressed, event);
    }

    // The pressed node, or the nearest parent that is still in the window after the node left it, such as for a list
    // row that scrolled out under the finger. The press-drag-release gesture of the scene continues the same way.
    private EventTarget findTargetInWindow(EventTarget pressed) {
        if (!(pressed instanceof Node node) || isIn(node)) {
            return pressed;
        }
        for (var parent : parents) {
            if (isIn(parent)) {
                return parent;
            }
        }
        return pressed;
    }

    // Glass reports a touch taken away by the system as a lift. The release of such a touch cancels the press first, so
    // a stock button does not fire and a drag does not drop
    private boolean cancelIfTakenAway() {
        TouchSamples touch = MobileTheme.getSystemTouchSamples();
        if (target != null && touch != null && touch.canceled) {
            Gestures.cancelPress(this, findTargetInWindow(target), null);
            return true;
        }
        return false;
    }

    private void forgetPress() {
        parents.clear();
        if (held != null) {
            held.removeEventFilter(TouchEvent.TOUCH_RELEASED, onLifted);
            held = null;
        }
    }

    private boolean isIn(Node node) {
        return node.getScene() != null && node.getScene().getWindow() == window;
    }

    // the scene's click goes to the nearest node shared by the pressed node and the one under the lift
    private EventTarget findClickTarget(EventTarget pressed, Node lifted) {
        for (Node node = pressed instanceof Node at ? at : null; node != null; node = node.getParent()) {
            for (Node under = lifted; under != null; under = under.getParent()) {
                if (under == node) {
                    return node;
                }
            }
        }
        return window.getScene();
    }

    private final Window window;
    // of the pressed node, from its parent up
    private final List<Node> parents = new ArrayList<>();
    private final EventHandler<TouchEvent> onLifted = this::onTouchReleased;
    // the target of the press, until the touch is released
    private EventTarget target;
    // the pressed node from a long press to the lift
    private Node held;
    // [scene px]
    private Point2D start;
    private boolean rightPressed;
    // from a long press until glass's next release the scene has no press-drag-release
    private boolean rerouting;
    // the release made here is not glass's
    private boolean lifting;
    // from the release of a touch taken away by the system to its click
    private boolean canceled;

}
