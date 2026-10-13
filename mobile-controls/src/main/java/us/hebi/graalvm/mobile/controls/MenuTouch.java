package us.hebi.graalvm.mobile.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

import java.util.List;

/**
 * The phones' touch on a MenuButton in place of the stock behavior's press and release, which opens the menu
 * at the press and closes it at a lift beside the button. For -mobile-motion ios the menu opens at the press
 * as UIMenu does and takes that finger: it no longer scrolls the page, lights the row it slides over, chooses
 * the row it lifts on and leaves the menu open at a lift anywhere else. A MenuButton's menu lies over the
 * button there, as {@link DropDownChoiceBoxSkin}'s. For android the button is armed while
 * held and opens the menu when the finger lifts on it, as a View's click. Either way the menu keeps the
 * drop-downs' margin from the sides of the screen.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class MenuTouch {

    /**
     * @param opener what a press opens the menu on, the button itself or a SplitMenuButton's arrow
     */
    MenuTouch(MenuButton button, Node opener, ObservableValue<Motion.Style> motion) {
        this.button = button;
        this.opener = opener;
        this.motion = motion;
        opener.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        opener.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        opener.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        opener.addEventHandler(Gestures.CANCELED, onCanceled);
        // before the stock skin's, which shows the menu's window: a property tells those that listen for a change last
        button.showingProperty().addListener(beforeShowing);
        // after the stock skin's, which has shown the menu
        button.showingProperty().addListener(onShowing);
    }

    void dispose() {
        button.showingProperty().removeListener(beforeShowing);
        button.showingProperty().removeListener(onShowing);
        follow(null);
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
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
        if (motion.getValue() == Motion.Style.ANDROID) {
            button.arm();
            return;
        }
        button.show();
        if (button.isShowing()) {
            opened = true;
            sliding = false;
            start = new Point2D(event.getScreenX(), event.getScreenY());
            // a scroller under the finger lets go of it
            Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
        }
        button.arm();
    }

    private void dragged(MouseEvent event) {
        if (opened) {
            // a finger that rests on the button is not on a row of a menu that opened over it
            sliding = sliding || start.distance(event.getScreenX(), event.getScreenY()) > Gestures.TOUCH_SLOP;
            var menu = menu();
            if (sliding && inScene) {
                sceneMenu.slideOver(event.getSceneX(), event.getSceneY());
            } else if (sliding && menu != null) {
                MenuDrag.slideOver(menu, event.getScreenX(), event.getScreenY());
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
            var menu = menu();
            if (sliding && inScene) {
                sceneMenu.liftOver(event.getSceneX(), event.getSceneY());
            } else if (sliding && menu != null) {
                MenuDrag.liftOver(menu, event.getScreenX(), event.getScreenY());
            }
        } else if (clicked && motion.getValue() == Motion.Style.ANDROID) {
            button.show();
        }
    }

    // With a MobileRoot above the button the menu shows in the scene (SceneMenu). The stock skin shows its window
    // from a listener of its own that it keeps private, and ContextMenu.show returns for a menu without items:
    // its menu is empty while the stock skin is told.
    // TODO: a SplitMenuButton's menu is still a window (B.57 step 3)
    private void beforeShowing() {
        root = button.isShowing() && opener == button ? MobileRoot.of(button) : null;
        if (root == null) {
            return;
        }
        for (MenuItem item : button.getItems()) {
            if (item.getParentPopup() != null) {
                stock = item.getParentPopup();
                stockItems = List.copyOf(stock.getItems());
                stock.getItems().clear();
                return;
            }
        }
    }

    private void showing(boolean showing) {
        if (stock != null) {
            // the stock skin keeps them in step with the button's by index
            stock.getItems().setAll(stockItems);
            stock = null;
            stockItems = null;
        }
        inScene = showing && root != null && !button.getItems().isEmpty();
        if (inScene) {
            if (sceneMenu == null) {
                sceneMenu = new SceneMenu(button, false, button::hide);
            }
            sceneMenu.show(root, button.getItems(), -1, motion.getValue() == Motion.Style.IOS);
        } else if (sceneMenu != null) {
            sceneMenu.hide();
        }
        root = null;
        follow(showing && !inScene ? menu() : null);
    }

    // The stock fix only keeps the menu on the screen, where its side lies on the screen's edge or in a cutout.
    // With the margin of the other drop-downs.
    private void keepFromTheEdges() {
        var menu = followed;
        var box = button.localToScreen(button.getLayoutBounds());
        if (!button.isShowing() || menu == null || box == null || menu.getSkin() == null) {
            return;
        }
        // the anchor is the menu's left edge, inside the window's room for the shadow. Not its bounds on the
        // screen, which the open motion scales (PopupMotion).
        double shown = menu.getAnchorX();
        double width = menu.getSkin().getNode().getLayoutBounds().getWidth();
        var area = DropDownChoiceBoxSkin.area(button, box);
        double left = Math.max(area.getMinX() + TextMenu.MARGIN, Math.min(shown, area.getMaxX() - TextMenu.MARGIN - width));
        if (left != shown) {
            menu.setAnchorX(left);
        }
        layOver(menu, Skins.drawnOnScreen(button), area);
    }

    // UIMenu lies over its button, from the far edge of the capsule that the theme draws toward the middle of the
    // screen, as DropDownChoiceBoxSkin's menu. The stock skin drops it below the button, where Android's stays,
    // and a SplitMenuButton's, whose label is a button beside the arrow.
    private void layOver(ContextMenu menu, Bounds box, Rectangle2D area) {
        // the window's root has the menu's new height when the window reports it, the menu itself a layout later
        double height = menu.getScene().getRoot().getLayoutBounds().getHeight();
        // one taller than the safe area stays where the stock fix has it
        if (motion.getValue() != Motion.Style.IOS || opener != button || height > area.getHeight()) {
            return;
        }
        boolean down = box.getCenterY() < area.getMinY() + area.getHeight() / 2;
        double top = Math.max(area.getMinY(), Math.min(down ? box.getMinY() : box.getMaxY() - height, area.getMaxY() - height));
        // glass puts a window on whole px of the screen and reports that as a move, which is none to undo
        if (Math.abs(top - menu.getAnchorY()) >= 1) {
            menu.setAnchorY(top);
        }
    }

    // Also when the menu gets its size after it showed, where the stock fix moves it to the edge again
    private void follow(ContextMenu menu) {
        if (followed != null) {
            followed.anchorXProperty().removeListener(onMenuMoved);
            followed.anchorYProperty().removeListener(onMenuMoved);
            followed.widthProperty().removeListener(onMenuMoved);
            followed.heightProperty().removeListener(onMenuMoved);
        }
        followed = menu;
        if (menu != null) {
            menu.anchorXProperty().addListener(onMenuMoved);
            menu.anchorYProperty().addListener(onMenuMoved);
            menu.widthProperty().addListener(onMenuMoved);
            menu.heightProperty().addListener(onMenuMoved);
        }
        keepFromTheEdges();
    }

    // another gesture took the finger, e.g. the edge swipe back
    private void canceled(Event event) {
        button.disarm();
    }

    private boolean isOn(MouseEvent event) {
        return opener.getLayoutBounds().contains(opener.sceneToLocal(event.getSceneX(), event.getSceneY()));
    }

    // the stock skin's, which keeps it private
    private ContextMenu menu() {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == button) {
                return menu;
            }
        }
        return null;
    }

    private final MenuButton button;
    private final Node opener;
    private final ObservableValue<Motion.Style> motion;
    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onDragged = this::dragged;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final EventHandler<Event> onCanceled = this::canceled;
    private final InvalidationListener beforeShowing = observable -> beforeShowing();
    private final ChangeListener<Boolean> onShowing = (observable, old, showing) -> showing(showing);
    private final ChangeListener<Number> onMenuMoved = (observable, old, value) -> keepFromTheEdges();
    // the menu's window while it shows
    private ContextMenu followed;
    // the menu in the scene, once it showed there
    private SceneMenu sceneMenu;
    private boolean inScene;
    // of the show that is being told
    private MobileRoot root;
    // the stock skin's menu and its items while it is empty
    private ContextMenu stock;
    private List<MenuItem> stockItems;
    // this touch opened the menu
    private boolean opened;
    // [screen px]
    private Point2D start;
    private boolean sliding;

}
