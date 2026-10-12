package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.skin.ChoiceBoxSkin;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;

/**
 * ChoiceBox's own skin whose menu drops below the box like a ComboBox's and a pull-down button's,
 * or opens above it where the screen has no room below, and stays clear of the system bars
 * ({@link MobileTheme#setSystemSafeArea}), scrolled to the selected item where it is taller than the
 * room. The stock skin lays the menu over the box with the selected item on it, as a desktop's popup
 * button does.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ChoiceBox.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class DropDownChoiceBoxSkin<T> extends ChoiceBoxSkin<T> {

    public DropDownChoiceBoxSkin(ChoiceBox<T> control) {
        super(control);
        label = Skins.part(this, "label");
        openButton = Skins.part(this, "open-button");
        // after the stock skin's, which has shown the menu over the box
        registerChangeListener(control.showingProperty(), observable -> {
            if (control.isShowing()) {
                drop();
            }
        });
    }

    // As wide as its label and arrow. The stock skin takes the menu window's width, shadow included, once the
    // menu has a skin, so the box grew the first time it opened, which a menu that drops below it does not need.
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        if (getSkinnable().getItems().isEmpty()) {
            return super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        }
        double width = 0;
        for (Node child : getChildren()) {
            width += child.prefWidth(-1);
        }
        return leftInset + width + rightInset;
    }

    // The label ends at the arrow, the stock skin lays it across the box under the arrow
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        super.layoutChildren(x, y, w, h);
        label.resize(Math.max(0, w - openButton.prefWidth(-1)), h);
    }

    // Below the box where the menu fits, else above where it fits, else on the side with more room and as
    // tall as that room, where it scrolls
    private void drop() {
        var box = getSkinnable().localToScreen(getSkinnable().getLayoutBounds());
        var menu = menu();
        if (box == null || menu == null || !(menu.getSkin().getNode() instanceof Region content)) {
            return;
        }
        menu.setAutoFix(true);
        content.setPrefHeight(Region.USE_COMPUTED_SIZE);
        double height = content.prefHeight(-1);
        var area = area(getSkinnable(), box);
        double below = area.getMaxY() - box.getMaxY();
        double above = box.getMinY() - area.getMinY();
        boolean down = height <= below || height > above && below >= above;
        double room = Math.max(0, down ? below : above);
        if (height > room) {
            height = room;
            content.setPrefHeight(height);
            // the window keeps its height until the next pulse, where the stock fix would push it back over the bars
            menu.setAutoFix(false);
            revealSelected(menu, content, height);
        }
        // the anchor is the menu's top left corner, inside the window's room for the shadow. A menu of short
        // items is as wide as the theme's min width.
        double width = Math.max(content.minWidth(-1), content.prefWidth(-1));
        menu.setAnchorX(Math.max(area.getMinX() + TextMenu.MARGIN, Math.min(box.getMinX(), area.getMaxX() - TextMenu.MARGIN - width)));
        menu.setAnchorY(down ? box.getMaxY() : box.getMinY() - height);
    }

    // The selected item in the middle of a menu that scrolls, as far as its rows go
    private void revealSelected(ContextMenu menu, Region content, double height) {
        var selection = getSkinnable().getSelectionModel();
        int index = selection == null ? -1 : selection.getSelectedIndex();
        var rows = List.copyOf(content.lookupAll(".menu-item"));
        if (index < 0 || index >= rows.size()) {
            return;
        }
        // at its new height now, the window gives it that in the next pulse, so that it has its arrows to scroll by
        content.resize(content.prefWidth(-1), height);
        content.layout();
        var row = rows.get(index);
        var bounds = content.sceneToLocal(row.localToScene(row.getLayoutBounds()));
        MenuDrag.scroll(menu, height / 2 - bounds.getCenterY());
    }

    // The screen without what the system bars and a landscape cutout cover of the control's scene, Android's
    // visual bounds include them
    static Rectangle2D area(Node control, Bounds box) {
        var screens = Screen.getScreensForRectangle(box.getMinX(), box.getMinY(), box.getWidth(), box.getHeight());
        var screen = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
        var safe = MobileTheme.getSafeArea(control);
        var scene = control.getScene();
        if (safe.equals(Insets.EMPTY) || scene == null || scene.getWindow() == null) {
            return screen;
        }
        double sceneX = scene.getWindow().getX() + scene.getX();
        double sceneY = scene.getWindow().getY() + scene.getY();
        double left = Math.max(screen.getMinX(), sceneX + safe.getLeft());
        double right = Math.min(screen.getMaxX(), sceneX + scene.getWidth() - safe.getRight());
        double top = Math.max(screen.getMinY(), sceneY + safe.getTop());
        double bottom = Math.min(screen.getMaxY(), sceneY + scene.getHeight() - safe.getBottom());
        return new Rectangle2D(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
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

    private final Region label;
    private final Region openButton;

}
