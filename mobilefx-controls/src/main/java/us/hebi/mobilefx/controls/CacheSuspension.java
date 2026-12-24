package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.ScrollPane;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds that keep the library's own caches off above a node while they last: the viewport cache of a scroll pane and
 * a card's shadow cache. For example above a native view's hole, which inside a cached texture would only erase the
 * texture. Counted per node, so several holds need as many releases. A hold can also be taken before a pane has its
 * skin.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class CacheSuspension {

    // every scroll pane and card at or above the node, kept by the caller, since the node may have left them by the
    // release
    static List<Node> suspendCaches(Node node) {
        var suspended = new ArrayList<Node>();
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof ScrollPane || parent instanceof Card) {
                addSuspensions(parent, 1);
                suspended.add(parent);
            }
        }
        return suspended;
    }

    static void resumeCaches(List<Node> suspended) {
        for (Node node : suspended) {
            addSuspensions(node, -1);
        }
    }

    static boolean isSuspended(Node node) {
        return node.getProperties().containsKey(CacheSuspension.class);
    }

    private static void addSuspensions(Node node, int delta) {
        int holds = (Integer) node.getProperties().getOrDefault(CacheSuspension.class, 0) + delta;
        if (holds > 0) {
            node.getProperties().put(CacheSuspension.class, holds);
        } else {
            node.getProperties().remove(CacheSuspension.class);
        }
        if (node instanceof Card card) {
            card.cacheShadow(card.getEffect());
        } else if (node instanceof ScrollPane pane && pane.getSkin() instanceof ScrollingScrollPaneSkin skin) {
            skin.cacheViewport();
        }
    }

    private CacheSuspension() {
    }

}
