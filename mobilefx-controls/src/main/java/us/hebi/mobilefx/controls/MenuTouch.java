package us.hebi.mobilefx.controls;

import javafx.beans.value.ObservableValue;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.MenuButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

/**
 * Touch handling for a MenuButton on phones. It replaces the stock behavior, which opens the menu at the press
 * and closes it when the finger lifts beside the button. For -mobile-motion ios the menu opens at the press and
 * keeps that touch, as UIMenu does. The page stops scrolling, rows of a menu in the scene highlight as the finger
 * slides over them, a lift on a row chooses it, and a lift anywhere else leaves the menu open. For android the
 * button is armed while held and opens the menu when the finger lifts on it, as a View's click does.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class MenuTouch {

    /**
     * @param opener what a press opens the menu on, the button itself or a SplitMenuButton's arrow
     */
    MenuTouch(MenuButton button, Node opener, ObservableValue<Motion.Scheme> motion) {
        this.button = button;
        this.opener = opener;
        this.motion = motion;
        opener.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        opener.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        opener.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        opener.addEventHandler(Gestures.CANCELED, onCanceled);
    }

    void dispose() {
        shown(null);
        opener.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        opener.removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        opener.removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        opener.removeEventHandler(Gestures.CANCELED, onCanceled);
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        event.consume();
        opened = false;
        if (!button.isFocused() && button.isFocusTraversable()) {
            button.requestFocus();
        }
        if (button.isShowing()) {
            button.hide();
            return;
        }
        if (motion.getValue() == Motion.Scheme.ANDROID) {
            button.arm();
            return;
        }
        button.show();
        if (button.isShowing()) {
            opened = true;
            sliding = false;
            start = new Point2D(event.getScreenX(), event.getScreenY());
            // a scroller under the finger releases it
            Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
        }
        button.arm();
    }

    private void dragged(MouseEvent event) {
        if (opened) {
            // a finger resting on the button is not on a row of a menu opened over it
            sliding = sliding || start.distance(event.getScreenX(), event.getScreenY()) > Gestures.TOUCH_SLOP;
            if (sliding && sceneMenu != null) {
                sceneMenu.slideOver(event.getSceneX(), event.getSceneY());
            }
        } else if (!isOn(event)) {
            // a View's press is gone once the finger leaves it
            button.disarm();
        }
    }

    private void released(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        event.consume();
        boolean clicked = button.isArmed() && isOn(event);
        button.disarm();
        if (opened) {
            opened = false;
            if (sliding && sceneMenu != null) {
                sceneMenu.liftOver(event.getSceneX(), event.getSceneY());
            }
        } else if (clicked && motion.getValue() == Motion.Scheme.ANDROID) {
            button.show();
        }
    }

    /**
     * The menu shown by the skin in the scene, null for the stock menu's window and after the menu closed
     */
    void shown(SceneMenu inScene) {
        sceneMenu = inScene;
    }

    // another gesture took over the touch, such as the edge swipe back
    private void canceled(Event event) {
        button.disarm();
    }

    private boolean isOn(MouseEvent event) {
        return opener.getLayoutBounds().contains(opener.sceneToLocal(event.getSceneX(), event.getSceneY()));
    }

    private final MenuButton button;
    private final Node opener;
    private final ObservableValue<Motion.Scheme> motion;
    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onDragged = this::dragged;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final EventHandler<Event> onCanceled = this::canceled;
    // the menu in the scene while it shows
    private SceneMenu sceneMenu;
    // this touch opened the menu
    private boolean opened;
    // [screen px]
    private Point2D start;
    private boolean sliding;

}
