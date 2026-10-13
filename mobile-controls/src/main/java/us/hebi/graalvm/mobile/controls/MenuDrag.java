package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

import java.util.List;

/**
 * A finger that moves in a stock menu, also MenuButton's and ChoiceBox's, scrolls a menu taller than
 * the screen and picks nothing when it lifts, and a finger on one of its scroll arrows scrolls it for
 * as long as it stays down.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class MenuDrag {

    /**
     * Once per menu window
     */
    static void follow(ContextMenu menu) {
        var drag = new MenuDrag(menu);
        menu.getProperties().put(MenuDrag.class, drag);
        // The stock menu fires the item it was pressed on at any release, has no drag of its own, scrolls only on
        // scroll events, and runs its arrows from MOUSE_ENTERED to MOUSE_EXITED. A touch enters an arrow at its
        // press or at a lift on it, and Android's glass makes no exit after the lift, so the arrows run here for a
        // touch only while it is down. The drag and the arrows scroll it through the scroll events that the menu
        // takes, a touch screen's own ones would scroll it a second time. A touch leaves :hover and :pressed on the
        // row it lifted from, also when the menu opens again, so the row under a finger that has not moved is
        // Gestures.ACTIVE instead. iOS's glass turns a touch held still into a right press and leaves out its
        // release, so the touch's release ends it too.
        menu.addEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, drag::hovered);
        menu.addEventFilter(MouseEvent.MOUSE_EXITED_TARGET, drag::hovered);
        menu.addEventFilter(MouseEvent.MOUSE_PRESSED, drag::pressed);
        menu.addEventFilter(MouseEvent.MOUSE_DRAGGED, drag::dragged);
        menu.addEventFilter(MouseEvent.MOUSE_RELEASED, drag::released);
        // a CustomMenuItem hides on the click that follows
        menu.addEventFilter(MouseEvent.MOUSE_CLICKED, drag::released);
        menu.addEventFilter(TouchEvent.TOUCH_RELEASED, event -> drag.lifted());
        menu.addEventFilter(ScrollEvent.ANY, drag::touchScrolled);
        menu.addEventHandler(WindowEvent.WINDOW_SHOWN, event -> drag.overscroll.shown());
        menu.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> {
            drag.arrowTimer.stop();
            drag.activate(null);
            drag.overscroll.reset();
            drag.enteredArrow = null;
        });
    }

    /**
     * Moves the menu's rows by the distance [px], down for a positive one, as far as they go
     */
    static void scroll(ContextMenu menu, double distance) {
        if (distance == 0 || menu.getSkin() == null || menu.getSkin().getNode() == null) {
            return;
        }
        var content = menu.getSkin().getNode();
        var center = content.localToScene(content.getLayoutBounds().getCenterX(), content.getLayoutBounds().getCenterY());
        Event.fireEvent(content, new ScrollEvent(ScrollEvent.SCROLL, center.getX(), center.getY(), center.getX(), center.getY(),
                false, false, false, false, false, false, 0, distance, 0, distance,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
    }

    /**
     * Lights the row under a finger that went down outside the menu, e.g. on the button that opened it
     *
     * @param screenX of the finger, as screenY
     */
    static void slideOver(ContextMenu menu, double screenX, double screenY) {
        if (menu.getProperties().get(MenuDrag.class) instanceof MenuDrag drag) {
            drag.activate(drag.rowAt(screenX, screenY));
        }
    }

    /**
     * Chooses the row that such a finger lifts on, like a tap on it
     */
    static void liftOver(ContextMenu menu, double screenX, double screenY) {
        if (!(menu.getProperties().get(MenuDrag.class) instanceof MenuDrag drag)) {
            return;
        }
        Node row = drag.rowAt(screenX, screenY);
        drag.activate(null);
        if (row == null) {
            return;
        }
        var point = row.localToScene(row.screenToLocal(screenX, screenY));
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            Event.fireEvent(row, new MouseEvent(type, point.getX(), point.getY(), screenX, screenY, MouseButton.PRIMARY, 1,
                    false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, true, false, true, null));
        }
    }

    // the row that shows at the point, none under a scroll arrow
    private Node rowAt(double screenX, double screenY) {
        Node content = menu.getSkin() == null ? null : menu.getSkin().getNode();
        if (content == null || !isAt(content, screenX, screenY)) {
            return null;
        }
        for (Node arrow : content.lookupAll(".scroll-arrow")) {
            if (arrow.isVisible() && isAt(arrow, screenX, screenY)) {
                return null;
            }
        }
        for (Node row : content.lookupAll(".menu-item")) {
            if (isAt(row, screenX, screenY)) {
                return row;
            }
        }
        return null;
    }

    private static boolean isAt(Node node, double screenX, double screenY) {
        var point = node.screenToLocal(screenX, screenY);
        return point != null && node.getLayoutBounds().contains(point);
    }

    private MenuDrag(ContextMenu menu) {
        this.menu = menu;
        overscroll = new MenuOverscroll(menu);
        arrowTimer.setCycleCount(Animation.INDEFINITE);
    }

    // the stock arrow's enter from a touch, and an exit without a mouse's enter, which fails, e.g. headless glass's at the hide
    private void hovered(MouseEvent event) {
        if (!(event.getTarget() instanceof Node target) || !target.getStyleClass().contains("scroll-arrow")) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_ENTERED_TARGET) {
            if (event.isSynthesized()) {
                event.consume();
            } else {
                enteredArrow = target;
            }
        } else if (target == enteredArrow) {
            enteredArrow = null;
        } else {
            event.consume();
        }
    }

    private void pressed(MouseEvent event) {
        if (event.isSynthesized() && event.getButton() != MouseButton.PRIMARY) {
            // iOS's long press, the finger is still down
            event.consume();
            return;
        }
        if (event.isConsumed()) {
            // in the room for the shadow, where the touch only closes the menu (OutsideTap)
            start = null;
            moved = false;
            return;
        }
        start = new Point2D(event.getSceneX(), event.getSceneY());
        moved = false;
        arrowTimer.stop();
        overscroll.pressed();
        arrow = event.isSynthesized() ? part(event, "scroll-arrow") : null;
        if (arrow != null) {
            stepArrow();
            arrowTimer.playFromStart();
        }
        activate(arrow == null ? part(event, "menu-item") : null);
    }

    private void dragged(MouseEvent event) {
        if (start == null) {
            return;
        }
        if (!moved && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            moved = true;
            arrowTimer.stop();
            activate(null);
            lastY = event.getSceneY();
        }
        if (moved) {
            overscroll.scrollBy(lastY - event.getSceneY());
            lastY = event.getSceneY();
        }
    }

    private void released(MouseEvent event) {
        lifted();
        if (moved) {
            event.consume();
        }
    }

    private void lifted() {
        arrowTimer.stop();
        activate(null);
        overscroll.released();
    }

    private void touchScrolled(ScrollEvent event) {
        if (event.isDirect()) {
            event.consume();
        }
    }

    // the stock arrow's pace, until it hides at the end
    private void stepArrow() {
        if (arrow == null || !arrow.isVisible()) {
            arrowTimer.stop();
            return;
        }
        scroll(menu, arrow.lookup(".menu-up-arrow") != null ? ARROW_STEP : -ARROW_STEP);
    }

    private void activate(Node row) {
        if (activeRow != null) {
            activeRow.pseudoClassStateChanged(Gestures.ACTIVE, false);
        }
        activeRow = row;
        if (row != null) {
            row.pseudoClassStateChanged(Gestures.ACTIVE, true);
        }
    }

    // the stock menu's part with the style class under the press, a scroll arrow or a row, if any
    private static Node part(MouseEvent event, String styleClass) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null; node = node.getParent()) {
            if (node.getStyleClass().contains(styleClass)) {
                return node;
            }
        }
        return null;
    }

    private final ContextMenu menu;
    private final MenuOverscroll overscroll;
    private final Timeline arrowTimer = new Timeline(new KeyFrame(ARROW_INTERVAL, event -> stepArrow()));
    private Point2D start;
    private double lastY;
    private boolean moved;
    private Node arrow;
    // the arrow the stock one runs for, under a mouse
    private Node enteredArrow;
    private Node activeRow;

    private static final Duration ARROW_INTERVAL = Duration.millis(60);
    private static final double ARROW_STEP = 12;

}
