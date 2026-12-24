package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.transform.Scale;

/**
 * Opens the ContextMenu of a control below a {@link MobileRoot} with a long press. The menu opens in the scene at the
 * finger, similar to UIContextMenuInteraction in UIKit and a long click on Android. A mouse still opens the menu with
 * the right button and without a lift.
 * <p>
 * On iOS the control shrinks a little while the finger rests on it. It then lifts out of the page as a preview with the
 * menu next to it ({@link ContextMenuLift}). Compose has no lift, so on Android the menu opens at the finger over the
 * unchanged page.
 * <p>
 * On Android glass does not request a context menu for a held touch. On iOS it sends a request with a right press,
 * which {@link LongPressRepair} drops. The control releases the press the same way as for a scroll, so lifting the
 * finger does not fire anything.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class ContextMenuPress {

    /**
     * Installs the gesture. This is called once per root.
     */
    static ContextMenuPress install(MobileRoot root) {
        var press = new ContextMenuPress(root);
        root.addEventFilter(MouseEvent.MOUSE_PRESSED, press::onMousePressed);
        root.addEventFilter(MouseEvent.MOUSE_DRAGGED, press::onMouseDragged);
        root.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> press.onMouseReleased());
        // another gesture took over the touch, such as a scroll
        root.addEventFilter(Gestures.CANCELED, event -> press.cancel());
        return press;
    }

    private ContextMenuPress(MobileRoot root) {
        this.root = root;
        longPress.setOnFinished(event -> show());
    }

    /**
     * Whether the current touch has already opened a menu, so a request from glass does not open a second one
     */
    boolean hasOpenedMenu() {
        return shown;
    }

    private void onMousePressed(MouseEvent event) {
        onMouseReleased();
        if (!event.isSynthesized() || event.getButton() != MouseButton.PRIMARY || !(event.getTarget() instanceof Node node)) {
            return;
        }
        owner = root.findContextMenuOwner(node);
        if (owner != null) {
            target = node;
            start = new Point2D(event.getSceneX(), event.getSceneY());
            if (MobileTheme.getPlatform().isIos() && Motion.isAnimated(owner) && !Motion.isReduced(owner)) {
                var bounds = owner.getLayoutBounds();
                shrink = new Scale(1, 1, bounds.getCenterX(), bounds.getCenterY());
                owner.getTransforms().add(shrink);
            }
            longPress.playFromStart();
        }
    }

    private void onMouseDragged(MouseEvent event) {
        // a finger that moves is scrolling, not pressing
        if (owner != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            cancel();
        }
    }

    private void onMouseReleased() {
        cancel();
        shown = false;
    }

    private void cancel() {
        longPress.stop();
        if (shrink != null) {
            owner.getTransforms().remove(shrink);
            shrink = null;
        }
        owner = null;
        target = null;
    }

    private void show() {
        var control = owner;
        var pressed = target;
        cancel();
        if (control == null || control.getScene() == null || control.getContextMenu() == null) {
            return;
        }
        Gestures.cancelPress(this, pressed, root);
        // Skip the fade of the release, because it would show in the picture and change the blurred page under the
        // lift. This covers the CSS pass of the picture and the one in the next pulse.
        Gestures.skipNextFades(control);
        shown = true;
        MobileTheme.playHaptic(MobileTheme.Haptic.LONG_PRESS);
        SceneMenu.showLifted(control.getContextMenu(), control, start.getX(), start.getY());
    }

    private final MobileRoot root;
    private final Transition longPress = Motion.createTransition(Gestures.LONG_PRESS, Interpolator.EASE_IN, fraction -> {
        if (this.shrink != null) {
            this.shrink.setX(1 - (1 - PRESS_SCALE) * fraction);
            this.shrink.setY(1 - (1 - PRESS_SCALE) * fraction);
        }
    });
    // the control with the menu while the finger rests on it, and the node where the finger went down
    private Control owner;
    private Node target;
    // [scene px]
    private Point2D start;
    private boolean shown;
    // scales the control while the finger rests on it, only on iOS
    private Scale shrink;

    // the scale of the control at the end of the press, not measured
    static final double PRESS_SCALE = 0.97;

}
