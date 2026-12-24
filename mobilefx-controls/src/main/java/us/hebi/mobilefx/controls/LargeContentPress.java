package us.hebi.mobilefx.controls;

import javafx.animation.PauseTransition;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.util.List;

/**
 * The touch trigger for UIKit's Large Content Viewer of the shell's tab bar. On iOS from the first accessibility text
 * size (AX1) on, the tab labels keep their fixed size. There a finger that rests on a tab shows its icon and name
 * large in the middle of the root ({@link LargeContentViewer}). While the finger stays down the viewer shows the tab
 * under it, pressed, and the page and the selection stay. The lift selects that tab as its tap does. A tap selects as
 * at any size. Compose has no such viewer, since its labels scale, so Android shows none.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
final class LargeContentPress {

    /**
     * Once per shell, with the tabs as the shell keeps them
     */
    static void install(Region tabBar, List<Shell.Tab> tabs) {
        var press = new LargeContentPress(tabBar, tabs);
        tabBar.addEventFilter(MouseEvent.MOUSE_PRESSED, press::onMousePressed);
        tabBar.addEventFilter(MouseEvent.MOUSE_DRAGGED, press::onMouseDragged);
        tabBar.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> press.onMouseReleased());
        // cancels if another gesture takes over the touch, but not for the event that show() fires
        tabBar.addEventFilter(Gestures.CANCELED, event -> {
            if (!Gestures.isCanceling(press)) {
                press.cancel();
            }
        });
    }

    private LargeContentPress(Region tabBar, List<Shell.Tab> tabs) {
        this.tabBar = tabBar;
        this.tabs = tabs;
        longPress.setOnFinished(event -> show());
    }

    private void onMousePressed(MouseEvent event) {
        cancel();
        if (event.getButton() != MouseButton.PRIMARY || !MobileTheme.getPlatform().isIos()
                || !FontScaleTables.isAccessibilityCategory(MobileTheme.getFontScale()) || !(event.getTarget() instanceof Node node)) {
            return;
        }
        tab = findTab(node);
        if (tab != null) {
            target = node;
            start = new Point2D(event.getSceneX(), event.getSceneY());
            longPress.playFromStart();
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (tab == null) {
            return;
        }
        if (!viewer.isShowing()) {
            // a finger that moves before the viewer shows is not resting
            if (start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
                cancel();
            }
            return;
        }
        var under = findNearestTab(event.getSceneX());
        if (under != null && under != tab) {
            tab.button.pseudoClassStateChanged(Gestures.ACTIVE, false);
            tab = under;
            tab.button.pseudoClassStateChanged(Gestures.ACTIVE, true);
            viewer.setTab(tab);
        }
    }

    private void onMouseReleased() {
        var selected = viewer.isShowing() ? tab : null;
        cancel();
        if (selected != null) {
            Gestures.fire(selected.button, AccessibleAction.FIRE);
        }
    }

    private void show() {
        var root = MobileRoot.of(tabBar);
        if (tab == null || root == null) {
            return;
        }
        // the tab's Gestures releases the press, so its own release fires nothing, and the tab stays pressed by this
        // press
        Gestures.cancelPress(this, target, tabBar);
        tab.button.pseudoClassStateChanged(Gestures.ACTIVE, true);
        viewer.show(root, tab);
    }

    private void cancel() {
        longPress.stop();
        if (tab != null && viewer.isShowing()) {
            tab.button.pseudoClassStateChanged(Gestures.ACTIVE, false);
        }
        viewer.hide();
        tab = null;
        target = null;
    }

    // the tab whose button holds the node
    private Shell.Tab findTab(Node node) {
        for (; node != null && node != tabBar; node = node.getParent()) {
            for (var tab : tabs) {
                if (tab.button == node) {
                    return tab;
                }
            }
        }
        return null;
    }

    // the tab at the horizontal position of the finger, otherwise the closest one, because the finger may leave the bar
    private Shell.Tab findNearestTab(double sceneX) {
        Shell.Tab nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var tab : tabs) {
            var button = tab.button;
            if (button.getParent() != tabBar || !button.isVisible() || button.isMouseTransparent()) {
                continue;
            }
            var bounds = Nodes.getSceneBounds(button);
            double off = Math.max(0, Math.max(bounds.getMinX() - sceneX, sceneX - bounds.getMaxX()));
            if (off < distance) {
                distance = off;
                nearest = tab;
            }
        }
        return nearest;
    }

    private final Region tabBar;
    private final List<Shell.Tab> tabs;
    private final LargeContentViewer viewer = new LargeContentViewer();
    private final PauseTransition longPress = new PauseTransition(DELAY);
    // the tab the finger rests on, or while the viewer shows the one under it, and the node it went down on
    private Shell.Tab tab;
    private Node target;
    // [scene px]
    private Point2D start;

    // the viewer starts to fade in about 0.18 s after the touch-down, iOS 27 simulator (+-0.05 s)
    static final Duration DELAY = Duration.millis(180);

}
