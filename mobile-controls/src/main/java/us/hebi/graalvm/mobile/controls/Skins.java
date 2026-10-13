package us.hebi.graalvm.mobile.controls;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;

/**
 * Sizes and parts that several skins look up the same way
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class Skins {

    // the themes size the parts with min and max, which a pref size alone ignores
    static double width(Region part) {
        return Math.max(part.minWidth(-1), Math.min(part.prefWidth(-1), part.maxWidth(-1)));
    }

    static double height(Region part) {
        return Math.max(part.minHeight(-1), Math.min(part.prefHeight(-1), part.maxHeight(-1)));
    }

    /**
     * The part with the style class that the stock skin, which the skin extends, created
     */
    static Region part(SkinBase<?> skin, String styleClass) {
        for (Node child : skin.getChildren()) {
            if (child instanceof Region region && region.getStyleClass().contains(styleClass)) {
                return region;
            }
        }
        throw new IllegalStateException(skin.getClass().getSuperclass().getSimpleName() + " has no ." + styleClass);
    }

    /**
     * The control's first background fill, which the themes draw inside its bounds by the fill's insets, e.g.
     * UIButton's capsule in the touch target. The bounds of a control without a background.
     *
     * @return [screen px] null for a control that is not in a window
     */
    static Bounds drawnOnScreen(Region control) {
        return control.localToScreen(drawn(control));
    }

    // the same in the control's own coordinates
    static Bounds drawn(Region control) {
        var bounds = control.getLayoutBounds();
        var background = control.getBackground();
        if (background != null && !background.getFills().isEmpty()) {
            var insets = background.getFills().get(0).getInsets();
            bounds = new BoundingBox(bounds.getMinX() + insets.getLeft(), bounds.getMinY() + insets.getTop(),
                    bounds.getWidth() - insets.getLeft() - insets.getRight(), bounds.getHeight() - insets.getTop() - insets.getBottom());
        }
        return bounds;
    }

    private Skins() {
    }

}
