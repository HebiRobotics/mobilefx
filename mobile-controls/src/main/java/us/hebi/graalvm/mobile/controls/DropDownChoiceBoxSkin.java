package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.skin.ChoiceBoxSkin;
import javafx.stage.Screen;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ChoiceBox's own skin whose menu drops below the box like a ComboBox's and a pull-down button's,
 * or opens above it where the screen has no room below. The stock skin lays the menu over the box
 * with the selected item on it, as a desktop's popup button does.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ChoiceBox.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class DropDownChoiceBoxSkin<T> extends ChoiceBoxSkin<T> {

    public DropDownChoiceBoxSkin(ChoiceBox<T> control) {
        super(control);
        // after the stock skin's, which has shown the menu over the box
        registerChangeListener(control.showingProperty(), observable -> {
            if (control.isShowing()) {
                drop();
            }
        });
    }

    private void drop() {
        var box = getSkinnable().localToScreen(getSkinnable().getLayoutBounds());
        var menu = menu();
        if (box == null || menu == null) {
            return;
        }
        double height = menu.getSkin().getNode().getLayoutBounds().getHeight();
        var screens = Screen.getScreensForRectangle(box.getMinX(), box.getMinY(), box.getWidth(), box.getHeight());
        var screen = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
        boolean fitsBelow = box.getMaxY() + height <= screen.getMaxY();
        boolean moreRoomBelow = screen.getMaxY() - box.getMaxY() >= box.getMinY() - screen.getMinY();
        // the anchor is the menu's top left corner, inside the window's room for the shadow
        menu.setAnchorX(box.getMinX());
        menu.setAnchorY(fitsBelow || moreRoomBelow ? box.getMaxY() : box.getMinY() - height);
    }

    // the stock skin's, which keeps it private
    private ContextMenu menu() {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == getSkinnable() && menu.getSkin() != null) {
                return menu;
            }
        }
        return null;
    }

}
