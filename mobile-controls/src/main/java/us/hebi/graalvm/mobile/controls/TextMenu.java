package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Bounds;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.stage.Popup;

import java.util.Map;

/**
 * The edit menu of a text control in a row above its selection or caret, or below it where the row does not
 * fit: UIKit's edit menu on iOS, a dark bar with hairlines between the items, or Material's floating text
 * selection toolbar on Android (style class "text-menu", items "item", lines "hairline"). A Popup, so back
 * and a tap elsewhere close it like the stock menus, and the tap still reaches what it hit.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class TextMenu {

    TextMenu() {
        bar.getStyleClass().add("text-menu");
        popup.getContent().add(bar);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        popup.setConsumeAutoHidingEvents(false);
    }

    /**
     * @param anchor  [screen px] what the menu keeps clear of
     * @param items   the labels and their actions in their order, none hides it
     * @param ios     with hairlines between the items
     */
    void show(TextInputControl control, Bounds anchor, Map<String, Runnable> items, boolean ios) {
        var scene = control.getScene();
        if (items.isEmpty() || scene == null || scene.getWindow() == null || anchor == null) {
            hide();
            return;
        }
        bar.getChildren().clear();
        for (var item : items.entrySet()) {
            if (ios && !bar.getChildren().isEmpty()) {
                var hairline = new Region();
                hairline.getStyleClass().add("hairline");
                bar.getChildren().add(hairline);
            }
            var label = Gestures.buttonLabel(item.getKey());
            label.getStyleClass().add("item");
            label.setMinWidth(Region.USE_PREF_SIZE);
            Gestures.install(label).onTap(() -> {
                hide();
                item.getValue().run();
            });
            bar.getChildren().add(label);
        }
        if (!popup.isShowing()) {
            popup.show(control, anchor.getCenterX(), anchor.getMinY());
        }
        bar.applyCss();
        bar.autosize();
        var window = scene.getWindow();
        double sceneX = window.getX() + scene.getX();
        double sceneY = window.getY() + scene.getY();
        double width = bar.getWidth();
        double height = bar.getHeight();
        double top = sceneY + MobileTheme.getSafeArea(control).getTop() + MARGIN;
        // the popup's window is larger than the bar by the shadow and takes the presses there, e.g. on a handle
        var drawn = bar.getBoundsInLocal();
        double y = anchor.getMinY() - Math.max(GAP, drawn.getMaxY() - height) - height;
        if (y < top) {
            y = anchor.getMaxY() + Math.max(GAP, -drawn.getMinY());
        }
        double x = Math.max(sceneX + MARGIN, Math.min(anchor.getCenterX() - width / 2, sceneX + scene.getWidth() - MARGIN - width));
        var shown = bar.localToScreen(0, 0);
        popup.setAnchorX(popup.getAnchorX() + x - shown.getX());
        popup.setAnchorY(popup.getAnchorY() + y - shown.getY());
    }

    void hide() {
        if (popup.isShowing()) {
            popup.hide();
        }
    }

    boolean isShowing() {
        return popup.isShowing();
    }

    private final Popup popup = new Popup();
    private final HBox bar = new HBox();

    // between the menu and the text or a handle, and from the edges of the scene
    private static final double GAP = 8;
    static final double MARGIN = 8;

}
