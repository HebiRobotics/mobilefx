package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.MenuItem;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Shows menus inside the scene instead of in the window of a ContextMenu. The themes draw them like UIMenu on iOS and
 * like the menu of Material 3 on Android. The methods open a ContextMenu at a point or at a node, set the preview for a
 * long press, and create the title of a section.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_METHODS)
public final class Menus {

    /**
     * Shows the items of a ContextMenu as a menu in the scene that starts at a point. The node has to be below a
     * {@link MobileRoot}, otherwise the stock window opens.
     * <p>
     * The root already does this for the ContextMenu of a control. In all other cases, call this method instead of
     * {@code menu.show(anchor, screenX, screenY)}, which still opens the stock window.
     * <p>
     * The ContextMenu calls onShowing, onShown, onHiding, and onHidden the same way as for the window, but isShowing()
     * stays false. The card of the menu gets the style classes of the ContextMenu.
     *
     * @param sceneX [scene px] where the menu starts, together with sceneY, e.g., from a ContextMenuEvent
     */
    public static void show(ContextMenu menu, Node anchor, double sceneX, double sceneY) {
        SceneMenu.show(menu, anchor, sceneX, sceneY);
    }

    /**
     * Shows the items of a ContextMenu as a menu in the scene, placed at a node like the menu of a MenuButton:
     * <ul>
     * <li>iOS: over the node. If the node is in the trailing half, the menu ends at the trailing edge of the node.</li>
     * <li>Android: at the leading edge of the node, either below it or above it if there is no room below</li>
     * </ul>
     * Without a root above the node the stock window opens below the node.
     */
    public static void show(ContextMenu menu, Node anchor) {
        SceneMenu.show(menu, anchor);
    }

    /**
     * Sets the preview that a long press on the control lifts out of the page on iOS, next to the ContextMenu. The
     * preview has its preferred size and is centered on the control. The default is null, which shows a picture of the
     * control.
     * <p>
     * Similar to previewProvider in UIKit.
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
     * Creates the title of a section above the rows, such as "Appearance". It is a disabled item with the style class
     * title, so a tap does nothing. The themes draw it small and muted.
     */
    public static MenuItem createTitle(String text) {
        var item = new MenuItem(text);
        item.getStyleClass().add(SceneMenu.TITLE);
        item.setDisable(true);
        return item;
    }

    private Menus() {
    }

    private static final Object PREVIEW = new Object(); // in the properties of a control

}
