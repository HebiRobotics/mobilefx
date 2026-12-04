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
final class CacheHolds {

    // every scroll pane and card at or above the node, kept by the caller, since the node may have left them by the
    // release
    static List<Node> hold(Node node) {
        var held = new ArrayList<Node>();
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof ScrollPane || parent instanceof Card) {
                change(parent, 1);
                held.add(parent);
            }
        }
        return held;
    }

    static void release(List<Node> held) {
        for (Node node : held) {
            change(node, -1);
        }
    }

    static boolean isHeld(Node node) {
        return node.getProperties().containsKey(CacheHolds.class);
    }

    private static void change(Node node, int delta) {
        int holds = (Integer) node.getProperties().getOrDefault(CacheHolds.class, 0) + delta;
        if (holds > 0) {
            node.getProperties().put(CacheHolds.class, holds);
        } else {
            node.getProperties().remove(CacheHolds.class);
        }
        if (node instanceof Card card) {
            card.cacheShadow(card.getEffect());
        } else if (node instanceof ScrollPane pane && pane.getSkin() instanceof ScrollingScrollPaneSkin skin) {
            skin.cacheViewport();
        }
    }

    private CacheHolds() {
    }

}
