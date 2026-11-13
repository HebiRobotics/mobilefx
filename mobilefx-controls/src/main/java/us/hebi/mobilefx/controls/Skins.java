package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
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
     * @return in the control's own coordinates
     */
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

    /**
     * For the CSS metadata of a skin's property once the control has another skin, through which a stylesheet change
     * still resets what the old skin had from CSS. Without a style origin it resets nothing.
     */
    static <T> StyleableProperty<T> detached(CssMetaData<? extends Styleable, T> metaData) {
        return new SimpleStyleableObjectProperty<>(metaData);
    }

    // at the width of its viewport, scrolling only up and down
    static void verticalOnly(ScrollPane scroll) {
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    }

    private Skins() {
    }

}
