package us.hebi.mobile.ui.controls;

import javafx.animation.PauseTransition;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Control;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

/**
 * The touch trigger for the stock tooltips, which JavaFX shows only on a hover: under a
 * {@link MobileRoot} a long press shows the node's tooltip above it on the root's tooltip layer
 * ({@link SceneTooltip}) until 1.5 s after the finger lifts, the next press, Escape or back
 * ({@link MobileRoot#back}). A button under the finger then does not fire. That is Android's, UIKit has no
 * tooltips on an iPhone and gets the same. A long press that opens a ContextMenu, edits a text control or runs
 * a {@link Gestures#onLongPress} shows none, nor does a root with -mobile-tooltips false. Without a root a long
 * press shows no tooltip, as in plain JavaFX.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class TooltipPress {

    /**
     * Once per scene
     */
    static void follow(Scene scene) {
        var press = new TooltipPress();
        scene.getProperties().put(TooltipPress.class, press);
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, press::pressed);
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, press::dragged);
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, press::released);
    }

    private TooltipPress() {
        longPress.setOnFinished(event -> show());
        hideLater.setOnFinished(event -> hide());
    }

    private void pressed(MouseEvent event) {
        hide();
        longPress.stop();
        owner = null;
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        owner = event.getTarget() instanceof Node node ? ownerOf(node) : null;
        if (owner != null) {
            target = (Node) event.getTarget();
            start = new Point2D(event.getSceneX(), event.getSceneY());
            longPress.playFromStart();
        }
    }

    private void dragged(MouseEvent event) {
        // a finger that moves is scrolling, not pressing
        if (owner != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            longPress.stop();
            owner = null;
        }
    }

    private void released(MouseEvent event) {
        longPress.stop();
        owner = null;
        if (isShown()) {
            hideLater.playFromStart();
        }
    }

    private void show() {
        if (owner == null || owner.getScene() == null || !(owner.getProperties().get(TOOLTIP_KEY) instanceof Tooltip tooltip)) {
            return;
        }
        var root = MobileRoot.of(owner);
        if (root == null || !root.showsTooltips() || isTaken(target, root)) {
            return;
        }
        if (owner instanceof ButtonBase button) {
            button.disarm();
        }
        // the press is over for the others too, e.g. the lift band of an iOS button, which would arm it again
        Event.fireEvent(target, new Event(Gestures.CANCELED));
        // a View's long click that shows its tooltip
        if (MobileTheme.getPlatform() == MobileOs.ANDROID) {
            MobileTheme.haptic(MobileTheme.Haptic.LONG_PRESS);
        }
        inScene = new SceneTooltip(tooltip, owner, this::hide);
        inScene.show(root);
    }

    private void hide() {
        hideLater.stop();
        if (inScene != null) {
            var tooltip = inScene;
            inScene = null;
            tooltip.hide();
        }
    }

    private boolean isShown() {
        return inScene != null;
    }

    // the node itself or the nearest parent with a tooltip
    private static Node ownerOf(Node node) {
        while (node != null && !(node.hasProperties() && node.getProperties().get(TOOLTIP_KEY) instanceof Tooltip)) {
            node = node.getParent();
        }
        return node;
    }

    // Whether the long press on the node is another's, as a View's tooltip waits for a long click that nothing
    // handled: a control's ContextMenu (ContextMenuPress), a text control's editing (TextTouch) or a Gestures'
    private static boolean isTaken(Node pressed, MobileRoot root) {
        for (Node node = pressed; node != null && node != root; node = node.getParent()) {
            if (node instanceof TextInputControl || node instanceof Control control && control.getContextMenu() != null
                    || node.hasProperties() && node.getProperties().get(Gestures.class) instanceof Gestures gestures && gestures.hasLongPress()) {
                return true;
            }
        }
        return false;
    }

    private final PauseTransition longPress = new PauseTransition(Gestures.LONG_PRESS);
    private final PauseTransition hideLater = new PauseTransition(SHOWN_AFTER_RELEASE);
    // the node with the tooltip and the one the finger went down on
    private Node owner;
    private Node target;
    private Point2D start;
    private SceneTooltip inScene;

    // Tooltip.TOOLTIP_PROP_KEY, under which Tooltip.install keeps a node's tooltip
    private static final String TOOLTIP_KEY = "javafx.scene.control.Tooltip";
    // Material 3's plain tooltip after a long press, on iOS too
    private static final Duration SHOWN_AFTER_RELEASE = Duration.millis(1500);
    // between the node and the tooltip
    static final double GAP = 4;

}
