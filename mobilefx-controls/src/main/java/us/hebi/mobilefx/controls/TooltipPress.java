package us.hebi.mobilefx.controls;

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
 * Opens the stock tooltips with a touch, because JavaFX only shows them on a hover. A long press below a
 * {@link MobileRoot} shows the tooltip of the node above it on the tooltip layer ({@link SceneTooltip}). It stays until
 * 1.5 s after the finger lifts, the next press, Escape, or back ({@link MobileRoot#back}). If a tooltip was shown,
 * lifting the finger does not fire the button below it. This is the behavior of Android. UIKit has no tooltips on an
 * iPhone, so iOS does the same.
 * <p>
 * A long press shows no tooltip in the following cases:
 * <ul>
 * <li>It opens a ContextMenu, edits a text control, or runs a {@link Gestures#onLongPress}.</li>
 * <li>The root has -mobile-tooltips false.</li>
 * <li>There is no root, which is the same as in plain JavaFX.</li>
 * </ul>
 * A {@link RichTooltip} stays until a tap outside or on the node, a tap on the action, or Escape. On Android an outside
 * tap also reaches the page, like with the popup in Compose. On iOS the card takes the tap, like the popover of TipKit.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class TooltipPress {

    /**
     * Installs the gesture. This is called once per scene.
     */
    static void install(Scene scene) {
        var press = new TooltipPress();
        scene.getProperties().put(TooltipPress.class, press);
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, press::onMousePressed);
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, press::onMouseDragged);
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, press::onMouseReleased);
        scene.addEventFilter(MouseEvent.MOUSE_CLICKED, press::consumeDismissTap);
        // another gesture took over the touch, such as a scroll
        scene.addEventFilter(Gestures.CANCELED, event -> press.cancel());
    }

    private TooltipPress() {
        longPress.setOnFinished(event -> show());
    }

    // for RichTooltip.showInScene, replaces an open tooltip and returns false for a node without a scene
    static boolean show(RichTooltip tooltip, Node owner) {
        if (owner.getScene() == null) {
            return false;
        }
        var root = MobileRoot.of(owner);
        if (root == null) {
            throw new IllegalStateException("No MobileRoot above " + owner + " to show the rich tooltip on");
        }
        if (!(owner.getScene().getProperties().get(TooltipPress.class) instanceof TooltipPress press)) {
            throw new IllegalStateException("MobileTheme.install does not follow the scene of " + owner + " yet");
        }
        press.hide();
        press.showRich(tooltip, owner, root);
        return true;
    }

    private void onMousePressed(MouseEvent event) {
        swallowing = false;
        if (rich != null && rich.contains(event.getTarget() instanceof Node node ? node : null)) {
            return;
        }
        if (rich != null && MobileTheme.getPlatform().isIos()) {
            hide();
            swallowing = true;
            event.consume();
            return;
        }
        hide();
        cancel();
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        owner = event.getTarget() instanceof Node node ? findOwner(node) : null;
        if (owner != null) {
            target = (Node) event.getTarget();
            start = new Point2D(event.getSceneX(), event.getSceneY());
            longPress.playFromStart();
        }
    }

    private void onMouseDragged(MouseEvent event) {
        consumeDismissTap(event);
        // a finger that moves is scrolling, not pressing
        if (owner != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            cancel();
        }
    }

    private void onMouseReleased(MouseEvent event) {
        consumeDismissTap(event);
        cancel();
        if (inScene != null) {
            hideLater.start(SHOWN_AFTER_RELEASE);
        }
    }

    // does not keep any nodes, because a node would keep the whole page in memory after it is gone
    private void cancel() {
        longPress.stop();
        owner = null;
        target = null;
        start = null;
    }

    private void show() {
        // the CANCELED event below clears the field
        var owner = this.owner;
        if (owner == null || owner.getScene() == null || !(owner.getProperties().get(TOOLTIP_KEY) instanceof Tooltip tooltip)) {
            return;
        }
        var root = MobileRoot.of(owner);
        if (root == null || !root.isTooltipsEnabled() || isTaken(target, root)) {
            return;
        }
        if (owner instanceof ButtonBase button) {
            button.disarm();
        }
        // The lift band of an iOS button would arm the button again, so the press ends for all other listeners as well.
        Event.fireEvent(target, new Event(Gestures.CANCELED));
        // like the long click of a View that shows a tooltip
        if (MobileTheme.getPlatform().isAndroid()) {
            MobileTheme.playHaptic(MobileTheme.Haptic.LONG_PRESS);
        }
        // replaces a card that the app opened during the press
        hide();
        if (tooltip instanceof RichTooltip richTooltip) {
            showRich(richTooltip, owner, root);
        } else {
            inScene = new SceneTooltip(tooltip, owner, this::hide);
            inScene.show(root);
        }
    }

    private void showRich(RichTooltip tooltip, Node owner, MobileRoot root) {
        rich = new SceneRichTooltip(tooltip, owner, this::hide);
        rich.show(root);
    }

    private void hide() {
        hideLater.stop();
        if (inScene != null) {
            var tooltip = inScene;
            inScene = null;
            tooltip.close();
        }
        if (rich != null) {
            var tooltip = rich;
            rich = null;
            tooltip.close();
        }
    }

    // the rest of an iOS tap that closed a rich tooltip
    private void consumeDismissTap(MouseEvent event) {
        if (swallowing) {
            event.consume();
        }
    }

    // Escape in MobileRoot hides a rich tooltip before it goes back. Back skips the tooltip.
    static boolean hideRich(Scene scene) {
        if (scene.getProperties().get(TooltipPress.class) instanceof TooltipPress press && press.rich != null) {
            press.hide();
            return true;
        }
        return false;
    }

    // the node itself or the nearest parent with a tooltip
    private static Node findOwner(Node node) {
        while (node != null && !(node.hasProperties() && node.getProperties().get(TOOLTIP_KEY) instanceof Tooltip)) {
            node = node.getParent();
        }
        return node;
    }

    // Whether the long press on the node belongs to something else: the ContextMenu of a control (ContextMenuPress),
    // the editing of a text control (TextTouch), or a long press of Gestures. The tooltip of a View also waits for a
    // long click that nothing handled.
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
    private final Delay hideLater = new Delay(this::hide);
    // the node with the tooltip and the node where the finger went down, null after the press
    private Node owner;
    private Node target;
    private Point2D start;
    private SceneTooltip inScene;
    private SceneRichTooltip rich;
    private boolean swallowing;

    // Tooltip.TOOLTIP_PROP_KEY, which Tooltip.install uses as the key in the properties of a node
    private static final String TOOLTIP_KEY = "javafx.scene.control.Tooltip";
    // how long the plain tooltip of Material 3 stays after a long press, also used on iOS
    private static final Duration SHOWN_AFTER_RELEASE = Duration.millis(1500);
    // between the node and the tooltip
    static final double GAP = 4;

}
