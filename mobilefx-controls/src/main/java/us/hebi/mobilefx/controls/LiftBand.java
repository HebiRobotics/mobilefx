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
 * UIControl's tracking for the stock buttons in the iOS theme: a Button, ToggleButton, CheckBox, RadioButton or
 * Hyperlink that a finger went down on shows its press while the finger is within {@link Gestures#LIFT_BAND} of
 * its bounds and acts at a lift there. The stock behavior lets go at the button's own edge, as a View on Android
 * does. A touch that another gesture took stays without, e.g. a scroll ({@link Gestures#CANCELED}). A lift that lets
 * go of an armed button gives it {@link #RELEASED} for the CSS pass that fades it back.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class LiftBand {

    /**
     * Once per window, after {@link TouchHold}, which sends a held finger's drags and release to the pressed node
     */
    static void follow(Window window) {
        var band = new LiftBand();
        window.addEventFilter(MouseEvent.MOUSE_PRESSED, band::pressed);
        window.addEventFilter(MouseEvent.MOUSE_DRAGGED, band::moved);
        window.addEventFilter(MouseEvent.MOUSE_RELEASED, band::moved);
        window.addEventFilter(MouseEvent.MOUSE_RELEASED, band::released);
        window.addEventFilter(Gestures.CANCELED, event -> band.taken = true);
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY) {
            taken = false;
        }
    }

    // Before the button's behavior, which fires an armed button at the release. By arm() and disarm(), an enter
    // made for it would also arm a pressed button that a scroller has let go.
    private void moved(MouseEvent event) {
        if (taken || event.getButton() != MouseButton.PRIMARY || MobileTheme.getPlatform() != MobileOs.IOS) {
            return;
        }
        var button = pressedButton(event.getTarget());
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

    // Before the button lets go. UIButton fades back only after a lift, its colors set by code change at once.
    private void released(MouseEvent event) {
        if (taken || event.getButton() != MouseButton.PRIMARY || MobileTheme.getPlatform() != MobileOs.IOS) {
            return;
        }
        for (var node = event.getTarget() instanceof Node hit ? hit : null; node != null; node = node.getParent()) {
            if (node instanceof IconButton) {
                return;
            }
            if (node instanceof ButtonBase button) {
                if (button.isArmed()) {
                    button.pseudoClassStateChanged(RELEASED, true);
                    // a style class that the action sets changes at once, as a UIButton's new configuration
                    ListChangeListener<String> restyled = change -> button.pseudoClassStateChanged(RELEASED, false);
                    button.getStyleClass().addListener(restyled);
                    // a fade that has started runs on, CSS restarts none for a value that it already goes to
                    MobileRoot.afterNextLayout(button, () -> {
                        button.getStyleClass().removeListener(restyled);
                        button.pseudoClassStateChanged(RELEASED, false);
                    });
                }
                return;
            }
        }
    }

    // The stock button that the scene keeps :pressed until the touch's release. A MenuButton has MenuTouch, a
    // switch and the segments of a SegmentedControl their skins. An IconButton in a button is a target of its own,
    // e.g. an InputChip's close.
    private static ButtonBase pressedButton(EventTarget target) {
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

    // another gesture has the touch, until the next press
    private boolean taken;

    // only for the CSS pass in which a lift lets go of the button, whose rules fade it back on iOS
    static final PseudoClass RELEASED = PseudoClass.getPseudoClass("released");

}
