package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Point2D;
import javafx.scene.control.ContextMenu;
import javafx.scene.input.MouseEvent;

/**
 * A finger that moves in a stock menu, also MenuButton's and ChoiceBox's, picks nothing when it
 * lifts. The stock menu fires the item it was pressed on at any release, so the drag that scrolls a
 * menu taller than the screen (by the touch's scroll events, ContextMenuContent has no drag of its
 * own) picked and closed it.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class MenuDrag {

    /**
     * Once per menu window
     */
    static void follow(ContextMenu menu) {
        var drag = new MenuDrag();
        menu.addEventFilter(MouseEvent.MOUSE_PRESSED, drag::pressed);
        menu.addEventFilter(MouseEvent.MOUSE_DRAGGED, drag::dragged);
        menu.addEventFilter(MouseEvent.MOUSE_RELEASED, drag::lifted);
        // a CustomMenuItem hides on the click that follows
        menu.addEventFilter(MouseEvent.MOUSE_CLICKED, drag::lifted);
    }

    private void pressed(MouseEvent event) {
        start = new Point2D(event.getSceneX(), event.getSceneY());
        moved = false;
    }

    private void dragged(MouseEvent event) {
        moved |= start != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP;
    }

    private void lifted(MouseEvent event) {
        if (moved) {
            event.consume();
        }
    }

    private Point2D start;
    private boolean moved;

}
