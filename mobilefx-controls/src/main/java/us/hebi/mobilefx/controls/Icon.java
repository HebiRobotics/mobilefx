package us.hebi.mobilefx.controls;

import javafx.scene.Node;

/**
 * An icon of a button, a tab, or a row. {@link Icons} is the built-in set. An app's own set is usually an enum of its
 * own that draws in the same 24x24 box, for example with {@link #ofPath}.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public interface Icon {

    /**
     * What a screen reader reads for a button that shows only this icon, such as "Back"
     */
    String getText();

    /**
     * A new node for each use, sized by the stylesheet (.icon)
     */
    Node create();

    /**
     * An icon of an SVG path in the 24x24 box of {@link Icons}, drawn like them, with the style classes "icon" and
     * "icon-&lt;name&gt;"
     */
    static Icon ofPath(String name, String text, String svgPath) {
        return new PathIcon(name, text, svgPath);
    }

}
