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
 * The touch trigger for the ContextMenu of a control below a {@link MobileRoot}. A finger that rests on the control for
 * a long press opens the menu in the scene at the finger, as a UIContextMenuInteraction does. Android's long click does
 * the same. On iOS the control shrinks a little while the finger rests, then lifts out of the page as a preview with
 * the menu at it ({@link ContextMenuLift}). Compose has no lift, so on Android the menu opens at the finger over the
 * page as it is. Android's glass sends no request for a held touch. iOS's glass sends one with a right press, which
 * {@link LongPressRepair} drops. The control then releases the press as for a scroll, so the finger's lift fires nothing. A
 * mouse opens the menu with its right button as before, without a lift.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class ContextMenuPress {

    /**
     * Once per root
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
     * Whether the current touch has opened its menu, for example so that the glass's own request opens no second one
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
        // without the release's fade, which would show in the picture and change the blurred page under the lift. The
        // picture's own CSS pass and the next pulse's apply it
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
    // the control whose menu the finger asks for while it rests, and the node it went down on
    private Control owner;
    private Node target;
    // [scene px]
    private Point2D start;
    private boolean shown;
    // the control's scale while the finger rests on it on iOS
    private Scale shrink;

    // the control at the end of the press, not measured
    static final double PRESS_SCALE = 0.97;

}
