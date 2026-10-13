package us.hebi.graalvm.mobile.controls;

import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.stage.Window;

/**
 * Keeps a touch one primary press, drag and release for the node it went down on. iOS's glass takes a finger
 * held still for 0.5 s for a right click (handleLongPressGesture in GlassViewDelegate.m): it sends MOUSE_ENTERED
 * without a button, which ends the scene's press-drag-release, then a right press with a context menu request,
 * and no MOUSE_RELEASED at the lift, which leaves the scene without a press-drag-release for the next touch
 * too. Here the right press and its menu are dropped, the touch's release makes the missing mouse release and
 * click, and from the long press until glass's next release the drags and releases that the scene sends to the
 * node under the finger go to the pressed one.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class TouchHold {

    /**
     * Once per window, before its other filters
     */
    static void follow(Window window) {
        var touch = new TouchHold(window);
        window.addEventFilter(MouseEvent.MOUSE_PRESSED, touch::pressed);
        window.addEventFilter(MouseEvent.MOUSE_DRAGGED, touch::dragged);
        window.addEventFilter(MouseEvent.MOUSE_RELEASED, touch::released);
        window.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, touch::menuRequested);
        window.addEventFilter(TouchEvent.TOUCH_RELEASED, touch::lifted);
    }

    private TouchHold(Window window) {
        this.window = window;
    }

    private void pressed(MouseEvent event) {
        if (!event.isSynthesized()) {
            return;
        }
        if (event.getButton() == MouseButton.PRIMARY) {
            target = event.getTarget();
            start = new Point2D(event.getSceneX(), event.getSceneY());
            rightPressed = false;
        } else if (target != null) {
            // iOS's long press, the finger is still down
            rightPressed = true;
            rerouting = true;
            event.consume();
        }
    }

    private void dragged(MouseEvent event) {
        if (rerouting && event.isSynthesized()) {
            reroute(event);
        }
    }

    private void released(MouseEvent event) {
        if (!event.isSynthesized() || event.getButton() != MouseButton.PRIMARY || lifting) {
            return;
        }
        if (rerouting) {
            reroute(event);
            // glass's own release, with which the scene starts a press-drag-release again
            rerouting = false;
        }
        target = null;
        rightPressed = false;
    }

    private void menuRequested(ContextMenuEvent event) {
        if (rightPressed) {
            event.consume();
        }
    }

    // glass sends the mouse's release after the touch's, and none after a long press
    private void lifted(TouchEvent event) {
        if (!rightPressed || event.getTouchCount() > 1) {
            return;
        }
        var point = event.getTouchPoint();
        var pressed = target;
        target = null;
        rightPressed = false;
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
        Event.fireEvent(clicked(pressed, point.getPickResult().getIntersectedNode()), release.copyFor(null, null, MouseEvent.MOUSE_CLICKED));
    }

    // to the pressed node while it is in the window, where the scene's press-drag-release sends them
    private void reroute(MouseEvent event) {
        if (target == null || event.getTarget() == target
                || target instanceof Node node && (node.getScene() == null || node.getScene().getWindow() != window)) {
            return;
        }
        event.consume();
        Event.fireEvent(target, event);
    }

    // the scene's click goes to what the pressed node and the one under the lift have in common
    private EventTarget clicked(EventTarget pressed, Node lifted) {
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
    // of the touch's press, until its release
    private EventTarget target;
    // [scene px]
    private Point2D start;
    private boolean rightPressed;
    // from a long press until glass's next release the scene has no press-drag-release
    private boolean rerouting;
    // the release made here is not glass's
    private boolean lifting;

}
