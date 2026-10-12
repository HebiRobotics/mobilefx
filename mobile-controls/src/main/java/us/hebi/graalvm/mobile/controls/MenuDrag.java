package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

/**
 * A finger that moves in a stock menu, also MenuButton's and ChoiceBox's, scrolls a menu taller than
 * the screen and picks nothing when it lifts, and a finger on one of its scroll arrows scrolls it for
 * as long as it stays down. The stock menu fires the item it was pressed on at any release, has no
 * drag of its own, scrolls only on scroll events, and runs its arrows only on MOUSE_ENTERED, which a
 * touch makes only once it moves. The drag and the arrows scroll it through the scroll events that the
 * menu takes, a touch screen's own ones would scroll it a second time. The row under a finger that has not
 * moved is {@link Gestures#ACTIVE}, a touch leaves :hover and :pressed on the row it lifted from, also when
 * the menu opens again.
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
        menu.addEventFilter(MouseEvent.MOUSE_PRESSED, drag::pressed);
        menu.addEventFilter(MouseEvent.MOUSE_DRAGGED, drag::dragged);
        menu.addEventFilter(MouseEvent.MOUSE_RELEASED, drag::lifted);
        // a CustomMenuItem hides on the click that follows
        menu.addEventFilter(MouseEvent.MOUSE_CLICKED, drag::lifted);
        menu.addEventFilter(ScrollEvent.ANY, drag::touchScrolled);
        menu.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> {
            drag.arrowTimer.stop();
            drag.activate(null);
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

    private MenuDrag(ContextMenu menu) {
        this.menu = menu;
        arrowTimer.setCycleCount(Animation.INDEFINITE);
    }

    private void pressed(MouseEvent event) {
        start = new Point2D(event.getSceneX(), event.getSceneY());
        moved = false;
        arrowTimer.stop();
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
            scroll(menu, event.getSceneY() - lastY);
            lastY = event.getSceneY();
        }
    }

    private void lifted(MouseEvent event) {
        arrowTimer.stop();
        activate(null);
        if (moved) {
            event.consume();
        }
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
    private final Timeline arrowTimer = new Timeline(new KeyFrame(ARROW_INTERVAL, event -> stepArrow()));
    private Point2D start;
    private double lastY;
    private boolean moved;
    private Node arrow;
    private Node activeRow;

    private static final Duration ARROW_INTERVAL = Duration.millis(60);
    private static final double ARROW_STEP = 12;

}
