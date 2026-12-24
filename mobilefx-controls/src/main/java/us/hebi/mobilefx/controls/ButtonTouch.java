package us.hebi.mobilefx.controls;

import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.MenuButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

/**
 * Lets the stock buttons in the iOS theme track a finger like UIControl. This applies to a Button, ToggleButton,
 * CheckBox, RadioButton, or Hyperlink.
 * <p>
 * The button looks pressed while the finger is within {@link Gestures#LIFT_BAND} of its bounds, and it acts if the
 * finger lifts within that band. The stock behavior releases the press at the edge of the button, like a View on
 * Android. A touch that another gesture took over, such as a scroll, is ignored ({@link Gestures#CANCELED}).
 * <p>
 * When a finger lifts from an armed button, the button gets {@link #RELEASED} for the CSS pass that fades it back.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class ButtonTouch {

    /**
     * Has to be called once per window, after {@link LongPressRepair}, which sends the drags and the release of a held
     * finger to the pressed node
     */
    static void install(Window window) {
        var touch = new ButtonTouch();
        window.addEventFilter(MouseEvent.MOUSE_PRESSED, touch::onMousePressed);
        window.addEventFilter(MouseEvent.MOUSE_DRAGGED, touch::onMouseMoved);
        window.addEventFilter(MouseEvent.MOUSE_RELEASED, touch::onMouseMoved);
        window.addEventFilter(MouseEvent.MOUSE_RELEASED, touch::onMouseReleased);
        window.addEventFilter(Gestures.CANCELED, event -> touch.taken = true);
    }

    private void onMousePressed(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY) {
            taken = false;
        }
    }

    // Runs before the behavior of the button, which fires an armed button at the release. It uses arm() and disarm(),
    // because a synthetic enter event would also arm a pressed button that a scroller released.
    private void onMouseMoved(MouseEvent event) {
        if (taken || event.getButton() != MouseButton.PRIMARY || !MobileTheme.getPlatform().isIos()) {
            return;
        }
        var button = findPressedButton(event.getTarget());
        if (button == null) {
            return;
        }
        var bounds = button.getLayoutBounds();
        var finger = button.sceneToLocal(event.getSceneX(), event.getSceneY());
        if (finger.getX() >= bounds.getMinX() - Gestures.LIFT_BAND && finger.getX() <= bounds.getMaxX() + Gestures.LIFT_BAND
                && finger.getY() >= bounds.getMinY() - Gestures.LIFT_BAND && finger.getY() <= bounds.getMaxY() + Gestures.LIFT_BAND) {
            button.arm();
        } else {
            button.disarm();
        }
    }

    // Runs before the button is released. UIButton only fades back after a lift, and colors set by code change
    // immediately.
    private void onMouseReleased(MouseEvent event) {
        if (taken || event.getButton() != MouseButton.PRIMARY || !MobileTheme.getPlatform().isIos()) {
            return;
        }
        for (var node = event.getTarget() instanceof Node hit ? hit : null; node != null; node = node.getParent()) {
            if (node instanceof IconButton) {
                return;
            }
            if (node instanceof ButtonBase button) {
                if (button.isArmed()) {
                    button.pseudoClassStateChanged(RELEASED, true);
                    // a style class set by the action changes immediately, like a new configuration of a UIButton
                    ListChangeListener<String> restyled = change -> button.pseudoClassStateChanged(RELEASED, false);
                    button.getStyleClass().addListener(restyled);
                    // A fade that has already started continues, because CSS does not restart a transition to the same
                    // value.
                    MobileRoot.runAfterNextLayout(button, () -> {
                        button.getStyleClass().removeListener(restyled);
                        button.pseudoClassStateChanged(RELEASED, false);
                    });
                }
                return;
            }
        }
    }

    // The stock button that the scene keeps :pressed until the release of the touch. A MenuButton has MenuTouch, and a
    // switch and the segments of a SegmentedControl handle it in their skins. An IconButton inside of a button is a
    // separate target, such as the close button of an InputChip.
    private static ButtonBase findPressedButton(EventTarget target) {
        for (var node = target instanceof Node hit ? hit : null; node != null; node = node.getParent()) {
            if (node instanceof IconButton) {
                return null;
            }
            if (node instanceof ButtonBase button) {
                boolean stock = !(button instanceof MenuButton) && !(button.getSkin() instanceof SwitchSkin)
                        && !(button.getParent() instanceof SegmentedControl);
                return stock && button.isPressed() ? button : null;
            }
        }
        return null;
    }

    // another gesture has taken over the touch, until the next press
    private boolean taken;

    // only set for the CSS pass in which a lift releases the button. The iOS rules for it fade the button back.
    static final PseudoClass RELEASED = PseudoClass.getPseudoClass("released");

}
