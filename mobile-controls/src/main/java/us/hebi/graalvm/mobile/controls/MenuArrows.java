package us.hebi.graalvm.mobile.controls;

import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.stage.WindowEvent;

/**
 * The scroll arrows of a stock menu that scrolls float over its rows, which run to the menu's edges as
 * UIMenu's and Material 3's do. The stock menu clips its rows above and below the arrows, so the row at
 * an arrow was cut off at a band that held only the arrow. The theme gives the arrows a fade.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class MenuArrows {

    /**
     * Once per menu window
     */
    static void follow(ContextMenu menu) {
        menu.addEventHandler(WindowEvent.WINDOW_SHOWN, event -> overlay(menu));
    }

    private static void overlay(ContextMenu menu) {
        if (menu.getSkin() == null || !(menu.getSkin().getNode() instanceof Region content)
                || content.getProperties().containsKey(MenuArrows.class)) {
            return;
        }
        var row = content.lookup(".menu-item");
        if (row == null || !(row.getParent().getClip() instanceof Rectangle stock)) {
            return;
        }
        content.getProperties().put(MenuArrows.class, Boolean.TRUE);

        // the stock layout keeps resizing its own clip, which still keeps a keyboard's row clear of the arrows. Rounded
        // as the menu inside its padding, a rectangle let a row's separator at the bottom show past the corners.
        var clip = new Rectangle();
        clip.widthProperty().bind(stock.widthProperty());
        clip.heightProperty().bind(Bindings.createDoubleBinding(
                () -> content.getHeight() - content.snappedTopInset() - content.snappedBottomInset(),
                content.heightProperty(), content.insetsProperty()));
        var arc = Bindings.createDoubleBinding(() -> 2 * innerRadius(content), content.backgroundProperty(), content.insetsProperty());
        clip.arcWidthProperty().bind(arc);
        clip.arcHeightProperty().bind(arc);
        row.getParent().setClip(clip);

        for (Node arrow : content.lookupAll(".scroll-arrow")) {
            arrow.pseudoClassStateChanged(arrow.lookup(".menu-up-arrow") != null ? TOP : BOTTOM, true);
        }
    }

    // as the theme's arrow fades, the menu's corner radius less its padding
    private static double innerRadius(Region content) {
        var background = content.getBackground();
        if (background == null || background.getFills().isEmpty()) {
            return 0;
        }
        double radius = background.getFills().get(0).getRadii().getBottomLeftHorizontalRadius();
        return Math.max(0, radius - content.snappedBottomInset());
    }

    private static final PseudoClass TOP = PseudoClass.getPseudoClass("top");
    private static final PseudoClass BOTTOM = PseudoClass.getPseudoClass("bottom");

}
