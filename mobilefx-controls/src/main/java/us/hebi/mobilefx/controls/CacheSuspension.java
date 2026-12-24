package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.ScrollPane;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns off the built-in caches above a node for a while: the viewport cache of a scroll pane and the shadow cache of a
 * card. For example, the hole of a native view inside a cached texture would only erase the texture. The suspensions
 * are counted per node, so each one needs a separate resume. A pane can also be suspended before it has a skin.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class CacheSuspension {

    // Suspends every scroll pane and card at or above the node. The caller keeps the list for the resume, because the
    // node may be somewhere else by then.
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
