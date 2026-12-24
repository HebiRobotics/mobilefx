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
 * Opens the {@link LargeContentViewer} for the tab bar of the shell. This only applies to iOS from the first
 * accessibility text size (AX1) on, because the labels of the tabs do not grow with the text size.
 * <p>
 * If a finger rests on a tab, the viewer shows the icon and the name of the tab large in the middle of the root. While
 * the finger moves over the tab bar, the viewer follows to the tab under the finger. The page and the selection do not
 * change until the finger lifts, which selects that tab. A short tap selects a tab as usual.
 * <p>
 * Similar to the Large Content Viewer in UIKit. Compose does not have one because the labels scale, so nothing is shown
 * on Android.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
final class LargeContentPress {

    /**
     * Installs the gesture. This is called once per shell, and the list has to be the live list of the tabs.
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
        // This releases the press in the Gestures of the tab, so lifting the finger does not fire the tab a second
        // time. This class keeps the tab in the pressed state.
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
    // The tab that the finger rests on. While the viewer shows, this is the tab under the finger, and target stays the
    // node where the touch started.
    private Shell.Tab tab;
    private Node target;
    // [scene px]
    private Point2D start;

    // the viewer starts to fade in about 0.18 s after the touch-down, iOS 27 simulator (+-0.05 s)
    static final Duration DELAY = Duration.millis(180);

}
