package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;

/**
 * An icon of a button, a tab or a row. {@link Icons} is the built-in set, an app's own set is usually an enum
 * of its own that draws in the same 24x24 box.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public interface Icon {

    /**
     * What a screen reader says for a button that shows only this icon, e.g. "Back"
     */
    String getText();

    /**
     * A new node for each use, sized by the stylesheet (.icon)
     */
    Node create();

}
