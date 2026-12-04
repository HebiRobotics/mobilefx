package us.hebi.mobilefx.controls;

import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;

/**
 * Follows one finger on a control by its touch point id, so two thumbs can work two controls at once. JavaFX
 * synthesizes mouse events only for the primary touch, which is why {@link Gestures} is not enough here. Mouse events
 * remain the fallback for the desktop, the harness robot, and the device console. The mouse copy of a touch goes to
 * the same node, where the touch either already owns the drag or takes it over. Each touch point stays grabbed by the
 * node it pressed, so moves and the release arrive here even off the node.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Drag {

    public interface Listener {

        /**
         * @param local position in the node's coordinates
         */
        void pressed(Point2D local);

        void dragged(Point2D local);

        void released();

    }

    /**
     * Follows the finger on the node from the press and gives the node the style class tappable, as
     * {@link Gestures#target} does
     */
    public static Drag install(Node node, Listener listener) {
        node.getStyleClass().add(Gestures.TAPPABLE);
        mark(node);
        return new Drag(node, listener);
    }

    /**
     * Tells {@link #isWithin} that the node follows a finger with handlers of its own, such as a slider's skin
     */
    static void mark(Node node) {
        mark(node, Boolean.TRUE);
    }

    /**
     * As {@link #mark(Node)}, by an owner such as a skin. The owner removes the mark with
     * {@code getProperties().remove(Drag.class, owner)}, which leaves the mark of the next skin in place
     */
    static void mark(Node node, Object owner) {
        node.getProperties().put(Drag.class, owner);
    }

    /**
     * Whether the node or one of its parents follows a finger itself, such as a slider that the edge swipe back
     * leaves alone
     */
    static boolean isWithin(Node node) {
        for (var parent = node; parent != null; parent = parent.getParent()) {
            if (parent.getProperties().containsKey(Drag.class)) {
                return true;
            }
        }
        return false;
    }

    public boolean isActive() {
        return pointer != NONE;
    }

    /**
     * Ends the current drag without a release, such as when the page goes away under a finger
     */
    public void cancel() {
        if (isActive()) {
            pointer = NONE;
            node.pseudoClassStateChanged(Gestures.ACTIVE, false);
            listener.released();
        }
    }

    private Drag(Node node, Listener listener) {
        this.node = node;
        this.listener = listener;
        node.addEventHandler(TouchEvent.TOUCH_PRESSED, this::touchPressed);
        node.addEventHandler(TouchEvent.TOUCH_MOVED, this::touchMoved);
        node.addEventHandler(TouchEvent.TOUCH_RELEASED, this::touchReleased);
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, this::mousePressed);
        node.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::mouseDragged);
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, this::mouseReleased);
    }

    private void touchPressed(TouchEvent event) {
        event.consume();
        // a second finger on the same control is ignored, and a touch takes over from a synthesized mouse press
        if (pointer == NONE || pointer == MOUSE) {
            press(event.getTouchPoint().getId(), local(event.getTouchPoint()));
        }
    }

    private void touchMoved(TouchEvent event) {
        event.consume();
        if (event.getTouchPoint().getId() == pointer) {
            listener.dragged(local(event.getTouchPoint()));
        }
    }

    private void touchReleased(TouchEvent event) {
        event.consume();
        if (event.getTouchPoint().getId() == pointer) {
            release();
        }
    }

    private void mousePressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        event.consume();
        if (pointer == NONE) {
            press(MOUSE, new Point2D(event.getX(), event.getY()));
        }
    }

    private void mouseDragged(MouseEvent event) {
        if (pointer == MOUSE) {
            event.consume();
            listener.dragged(new Point2D(event.getX(), event.getY()));
        }
    }

    private void mouseReleased(MouseEvent event) {
        if (pointer == MOUSE && event.getButton() == MouseButton.PRIMARY) {
            event.consume();
            release();
        }
    }

    private void press(int id, Point2D local) {
        pointer = id;
        node.pseudoClassStateChanged(Gestures.ACTIVE, true);
        listener.pressed(local);
    }

    private void release() {
        pointer = NONE;
        node.pseudoClassStateChanged(Gestures.ACTIVE, false);
        listener.released();
    }

    private Point2D local(TouchPoint point) {
        return node.sceneToLocal(point.getSceneX(), point.getSceneY());
    }

    private final Node node;
    private final Listener listener;
    private int pointer = NONE;

    private static final int NONE = Integer.MIN_VALUE;
    private static final int MOUSE = -1;

}
