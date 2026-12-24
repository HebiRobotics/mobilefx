package us.hebi.mobilefx.controls;

import javafx.scene.Node;

/**
 * The scene's focus owner when an overlay showed. It gets the focus back through MobileRoot.returnFocus
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class FocusReturn {

    // the node of an overlay that this one replaces, else the scene's focus owner
    void capture(MobileRoot.LayerRegion host, Node previousOrNull) {
        before = previousOrNull != null ? previousOrNull : MobileRoot.rememberFocusOwner(host);
    }

    // removes and returns the node, for an overlay that returns the focus in place of this one
    Node getAndClear() {
        var node = before;
        before = null;
        return node;
    }

    // gives the node to an overlay above that leaves after this one, also when the node is null
    void handOver(FocusReturn to) {
        to.before = getAndClear();
    }

    void restore(MobileRoot.LayerRegion host, Motion.Style style) {
        MobileRoot.returnFocus(host, before, style);
    }

    void clear() {
        before = null;
    }

    Node getFocusBefore() {
        return before;
    }

    private Node before;

}
