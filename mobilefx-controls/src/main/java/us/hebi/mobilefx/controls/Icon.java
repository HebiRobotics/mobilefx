package us.hebi.mobilefx.controls;

import javafx.scene.Node;

/**
 * An icon for a button, a tab, or a row. {@link Icons} contains the built-in icons. An app can add an enum with more
 * icons that use the same 24x24 box, for example with {@link #ofPath}.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public interface Icon {

    /**
     * The text that a screen reader reads for a button that only shows this icon, such as "Back"
     */
    String getText();

    /**
     * Creates a new node on every call. The stylesheet sets the size (.icon).
     */
    Node create();

    /**
     * Creates an icon from an SVG path in a 24x24 box. It is drawn like the {@link Icons} and has the style classes
     * "icon" and "icon-&lt;name&gt;".
     */
    static Icon ofPath(String name, String text, String svgPath) {
        return new PathIcon(name, text, svgPath);
    }

}
