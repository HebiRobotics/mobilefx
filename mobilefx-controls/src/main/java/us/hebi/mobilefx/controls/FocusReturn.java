package us.hebi.mobilefx.controls;

import javafx.scene.Node;

/**
 * Remembers the focus owner of the scene from before an overlay was shown. The focus returns to it through
 * MobileRoot.returnFocus when the overlay closes.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class FocusReturn {

    // the node of the overlay that this one replaces, otherwise the focus owner of the scene
    void capture(MobileRoot.LayerRegion host, Node previousOrNull) {
        before = previousOrNull != null ? previousOrNull : MobileRoot.rememberFocusOwner(host);
    }

    // removes and returns the node, for an overlay that returns the focus in place of this one
    Node getAndClear() {
        var node = before;
        before = null;
        return node;
    }

    // passes the node to an overlay above that closes later than this one, even if the node is null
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
