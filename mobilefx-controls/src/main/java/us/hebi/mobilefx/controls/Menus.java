package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.MenuItem;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The menus that the themes draw in the scene instead of a ContextMenu's window, UIMenu on iOS and Material 3's menu
 * on Android: an app's own ContextMenu at a point, the preview of a long press, and a section's title
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_METHODS)
public final class Menus {

    /**
     * Shows a ContextMenu's items as a menu in the scene, at a point of a node below a {@link MobileRoot}. The root
     * shows this for the ContextMenu of a control. An app calls it instead of
     * {@code menu.show(anchor, screenX, screenY)}, which still opens the stock window. The menu's onShowing, onShown,
     * onHiding, and onHidden run as they would for its window. Its isShowing() stays false. Its style classes go to the
     * card of the menu, as they would to its window. Without a root above the node the stock window shows.
     *
     * @param sceneX [scene px] where the menu starts, such as a ContextMenuEvent's, as sceneY
     */
    public static void show(ContextMenu menu, Node anchor, double sceneX, double sceneY) {
        SceneMenu.show(menu, anchor, sceneX, sceneY);
    }

    /**
     * Shows a ContextMenu's items as a menu in the scene, placed at a node like the menu of a MenuButton. On iOS it
     * lies over the node and ends at its trailing edge when the node is in the trailing half. On Android it starts at
     * the leading edge of the node, below it, or above it when there is no room below. Without a root above the node
     * the stock window shows below it
     */
    public static void show(ContextMenu menu, Node anchor) {
        SceneMenu.show(menu, anchor);
    }

    /**
     * The preview lifted by a long press on the control with its ContextMenu on iOS, as UIKit's previewProvider. It
     * shows at its preferred size around the control's middle. Null, the default, uses a picture of the control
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
     * A section's caption above its rows, such as "Appearance". It is a disabled item with the style class title,
     * drawn small and muted by the themes, and no tap chooses it
     */
    public static MenuItem createTitle(String text) {
        var item = new MenuItem(text);
        item.getStyleClass().add(SceneMenu.TITLE);
        item.setDisable(true);
        return item;
    }

    private Menus() {
    }

    private static final Object PREVIEW = new Object(); // in a control's properties

}
