package us.hebi.graalvm.mobile.controls;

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

    private Skins() {
    }

}
