package us.hebi.mobile.ui.controls;

import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.MenuItem;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The menus that the themes draw in the scene in place of a ContextMenu's window, UIMenu on iOS and Material 3's menu
 * on Android: an app's own ContextMenu at a point, the preview of a long press and a section's title
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_METHODS)
public final class Menus {

    /**
     * Shows a ContextMenu's items as a menu in the scene, at a point of a node below a {@link MobileRoot}. It is
     * what the root shows for the ContextMenu of a control, and what an app calls in place of
     * {@code menu.show(anchor, screenX, screenY)}, which still opens the stock window. The menu's onShowing,
     * onShown, onHiding and onHidden run as for its window, its isShowing() stays false. Without a root above the
     * node the stock window shows.
     *
     * @param sceneX [scene px] where the menu starts, e.g. a ContextMenuEvent's, as sceneY
     */
    public static void show(ContextMenu menu, Node anchor, double sceneX, double sceneY) {
        SceneMenu.show(menu, anchor, sceneX, sceneY);
    }

    /**
     * The preview that a long press on the control lifts with its ContextMenu on iOS, as UIKit's previewProvider,
     * shown at its preferred size around the control's middle; null, the default, for a picture of the control
     */
    public static void setPreview(Control control, Node preview) {
        if (preview == null) {
            control.getProperties().remove(PREVIEW);
        } else {
            control.getProperties().put(PREVIEW, preview);
        }
    }

    public static Node getPreview(Control control) {
        return control.getProperties().get(PREVIEW) instanceof Node preview ? preview : null;
    }

    /**
     * A section's caption above its rows, e.g. "Appearance": a disabled item with the style class title, which
     * the themes draw small and muted and no tap chooses
     */
    public static MenuItem title(String text) {
        var item = new MenuItem(text);
        item.getStyleClass().add(SceneMenu.TITLE);
        item.setDisable(true);
        return item;
    }

    private Menus() {
    }

    private static final Object PREVIEW = new Object(); // in a control's properties

}
