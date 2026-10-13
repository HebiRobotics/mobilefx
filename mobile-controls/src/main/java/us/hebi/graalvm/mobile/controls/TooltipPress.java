package us.hebi.graalvm.mobile.controls;

import javafx.animation.PauseTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

/**
 * Android's touch trigger for the stock tooltips, which JavaFX shows only on a hover: a long press
 * shows the node's tooltip above it until 1.5 s after the finger lifts, the next press, Escape or
 * back through {@link Shell#back}. A button under the finger then does not fire, as on Android. Under a
 * {@link MobileRoot} it shows on the root's tooltip layer ({@link SceneTooltip}), else in its window.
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
        // on the release, where the shell's Escape goes back, so one Escape takes one step
        scene.addEventFilter(KeyEvent.KEY_RELEASED, press::keyReleased);
    }

    /**
     * Hides the tooltip that a long press showed over the scene, e.g. for back
     *
     * @return false when none was showing
     */
    static boolean hide(Scene scene) {
        if (scene != null && scene.getProperties().get(TooltipPress.class) instanceof TooltipPress press && press.isShown()) {
            press.hide();
            return true;
        }
        return false;
    }

    private TooltipPress() {
        longPress.setOnFinished(event -> show());
        hideLater.setOnFinished(event -> hide());
    }

    private void pressed(MouseEvent event) {
        hide();
        longPress.stop();
        owner = null;
        if (MobileTheme.getPlatform() != MobileOs.ANDROID || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        owner = event.getTarget() instanceof Node node ? ownerOf(node) : null;
        if (owner != null) {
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

    private void keyReleased(KeyEvent event) {
        if (event.getCode() == KeyCode.ESCAPE && isShown()) {
            hide();
            event.consume();
        }
    }

    private void show() {
        if (owner == null || owner.getScene() == null || !(owner.getProperties().get(TOOLTIP_KEY) instanceof Tooltip tooltip)) {
            return;
        }
        var root = MobileRoot.of(owner);
        if (root == null && owner.getScene().getWindow() == null) {
            return;
        }
        if (owner instanceof ButtonBase button) {
            button.disarm();
        }
        if (root != null) {
            inScene = new SceneTooltip(tooltip, owner, this::hide);
            inScene.show(root);
            return;
        }
        var window = owner.getScene().getWindow();
        Bounds bounds = owner.localToScreen(owner.getLayoutBounds());
        // shown first, so it has its size
        tooltip.show(window, bounds.getMinX(), bounds.getMinY());
        double above = bounds.getMinY() - GAP - tooltip.getHeight();
        double top = window.getY() + owner.getScene().getY();
        tooltip.setAnchorX(bounds.getCenterX() - tooltip.getWidth() / 2);
        tooltip.setAnchorY(above >= top ? above : bounds.getMaxY() + GAP);
        shown = tooltip;
    }

    private void hide() {
        hideLater.stop();
        if (shown != null) {
            shown.hide();
            shown = null;
        }
        if (inScene != null) {
            var tooltip = inScene;
            inScene = null;
            tooltip.hide();
        }
    }

    private boolean isShown() {
        return shown != null || inScene != null;
    }

    // the node itself or the nearest parent with a tooltip
    private static Node ownerOf(Node node) {
        while (node != null && !(node.hasProperties() && node.getProperties().get(TOOLTIP_KEY) instanceof Tooltip)) {
            node = node.getParent();
        }
        return node;
    }

    private final PauseTransition longPress = new PauseTransition(Gestures.LONG_PRESS);
    private final PauseTransition hideLater = new PauseTransition(SHOWN_AFTER_RELEASE);
    private Node owner;
    private Point2D start;
    // in its window
    private Tooltip shown;
    private SceneTooltip inScene;

    // Tooltip.TOOLTIP_PROP_KEY, under which Tooltip.install keeps a node's tooltip
    private static final String TOOLTIP_KEY = "javafx.scene.control.Tooltip";
    // Material 3's plain tooltip after a long press
    private static final Duration SHOWN_AFTER_RELEASE = Duration.millis(1500);
    // between the node and the tooltip
    static final double GAP = 4;

}
