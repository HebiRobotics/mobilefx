package us.hebi.mobilefx.controls;

import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;

/**
 * Follows one finger on a control by the ID of the touch point, so two thumbs can use two controls at the same time.
 * {@link Gestures} is not enough for this, because JavaFX synthesizes mouse events only for the primary touch.
 * <p>
 * Mouse events are the fallback for the desktop and for tests. The mouse copy of a touch
 * goes to the same node, where the touch either already owns the drag or takes it over. Each touch point stays grabbed
 * by the node that it pressed, so the moves and the release also arrive when the finger is outside of the node.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Drag {

    public interface DragListener {

        /**
         * @param local position in the coordinates of the node
         */
        void onPressed(Point2D local);

        void onDragged(Point2D local);

        void onReleased();

    }

    /**
     * Calls the listener from the press of a finger on the node until the finger lifts. The node gets the style class
     * tappable, the same as with {@link Gestures#install}.
     */
    public static Drag install(Node node, DragListener listener) {
        node.getStyleClass().add(Gestures.TAPPABLE);
        markDraggable(node);
        return new Drag(node, listener);
    }

    /**
     * Tells {@link #isInDraggable} that the node follows a finger with other handlers, such as the ones of a slider skin
     */
    static void markDraggable(Node node) {
        mark(node, Boolean.TRUE);
    }

    /**
     * Same as {@link #markDraggable(Node)} with an owner, such as a skin. The owner removes the mark with
     * {@code getProperties().remove(Drag.class, owner)}, which leaves the mark of the next skin in place.
     */
    static void mark(Node node, Object owner) {
        node.getProperties().put(Drag.class, owner);
    }

    /**
     * Whether the node or one of its parents follows a finger, such as a slider. The edge swipe back ignores drags that
     * start there.
     */
    static boolean isInDraggable(Node node) {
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
     * Ends the current drag before the finger lifts, such as when the page goes away. The listener still gets
     * {@link DragListener#onReleased()}.
     */
    public void cancel() {
        if (isActive()) {
            pointer = NONE;
            node.pseudoClassStateChanged(Gestures.ACTIVE, false);
            listener.onReleased();
        }
    }

    private Drag(Node node, DragListener listener) {
        this.node = node;
        this.listener = listener;
        node.addEventHandler(TouchEvent.TOUCH_PRESSED, this::onTouchPressed);
        node.addEventHandler(TouchEvent.TOUCH_MOVED, this::onTouchMoved);
        node.addEventHandler(TouchEvent.TOUCH_RELEASED, this::onTouchReleased);
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        node.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);
    }

    private void onTouchPressed(TouchEvent event) {
        event.consume();
        // a second finger on the same control is ignored, and a touch takes over from a synthesized mouse press
        if (pointer == NONE || pointer == MOUSE) {
            press(event.getTouchPoint().getId(), toLocal(event.getTouchPoint()));
        }
    }

    private void onTouchMoved(TouchEvent event) {
        event.consume();
        if (event.getTouchPoint().getId() == pointer) {
            listener.onDragged(toLocal(event.getTouchPoint()));
        }
    }

    private void onTouchReleased(TouchEvent event) {
        event.consume();
        if (event.getTouchPoint().getId() == pointer) {
            release();
        }
    }

    private void onMousePressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        event.consume();
        if (pointer == NONE) {
            press(MOUSE, new Point2D(event.getX(), event.getY()));
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (pointer == MOUSE) {
            event.consume();
            listener.onDragged(new Point2D(event.getX(), event.getY()));
        }
    }

    private void onMouseReleased(MouseEvent event) {
        if (pointer == MOUSE && event.getButton() == MouseButton.PRIMARY) {
            event.consume();
            release();
        }
    }

    private void press(int id, Point2D local) {
        pointer = id;
        node.pseudoClassStateChanged(Gestures.ACTIVE, true);
        listener.onPressed(local);
    }

    private void release() {
        pointer = NONE;
        node.pseudoClassStateChanged(Gestures.ACTIVE, false);
        listener.onReleased();
    }

    private Point2D toLocal(TouchPoint point) {
        return node.sceneToLocal(point.getSceneX(), point.getSceneY());
    }

    private final Node node;
    private final DragListener listener;
    private int pointer = NONE;

    private static final int NONE = Integer.MIN_VALUE;
    private static final int MOUSE = -1;

}
