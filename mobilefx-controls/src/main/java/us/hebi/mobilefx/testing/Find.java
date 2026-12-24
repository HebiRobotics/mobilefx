package us.hebi.mobilefx.testing;

import javafx.application.Platform;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Finds the nodes that a user can see. A node has to be in a scene, it has to be visible together with all parents, and
 * it needs a width and a height.
 * <p>
 * The byX methods return the only node that matches, and throw an exception with the candidates if there is none or
 * more than one. The allByX methods return all matches in the order of the scene graph. Every method first runs the CSS
 * and layout of the scene, as a pulse would do before a touch. FX thread only.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class Find {

    /**
     * Finds the Labeled or the Text with this text. The internal Text node in the skin of a Labeled does not count.
     */
    public static Node byText(Node root, String text) {
        return byText(root, text, Node.class);
    }

    public static Node byText(Scene scene, String text) {
        return byText(scene.getRoot(), text);
    }

    /**
     * Finds only nodes of the given type, e.g., the Button and not a Label with the same text
     */
    public static <T extends Node> T byText(Node root, String text, Class<T> type) {
        return getOnlyMatch(root, type, "text \"" + text + "\"", findMatches(layOut(root), hasText(text)));
    }

    public static <T extends Node> T byText(Scene scene, String text, Class<T> type) {
        return byText(scene.getRoot(), text, type);
    }

    public static List<Node> allByText(Node root, String text) {
        return filterShowing(findMatches(layOut(root), hasText(text)));
    }

    public static List<Node> allByText(Scene scene, String text) {
        return allByText(scene.getRoot(), text);
    }

    /**
     * Finds a node by a CSS selector such as ".action-sheet .destructive", see {@link Node#lookupAll}
     */
    public static Node byStyle(Node root, String selector) {
        return byStyle(root, selector, Node.class);
    }

    public static Node byStyle(Scene scene, String selector) {
        return byStyle(scene.getRoot(), selector);
    }

    public static <T extends Node> T byStyle(Node root, String selector, Class<T> type) {
        return getOnlyMatch(root, type, "style " + selector, new ArrayList<>(layOut(root).lookupAll(selector)));
    }

    public static <T extends Node> T byStyle(Scene scene, String selector, Class<T> type) {
        return byStyle(scene.getRoot(), selector, type);
    }

    public static List<Node> allByStyle(Node root, String selector) {
        return filterShowing(new ArrayList<>(layOut(root).lookupAll(selector)));
    }

    public static List<Node> allByStyle(Scene scene, String selector) {
        return allByStyle(scene.getRoot(), selector);
    }

    /**
     * Finds a node by the {@link Node#getAccessibleText() accessible text}. An
     * {@link us.hebi.mobilefx.controls.IconButton} or another node with the role BUTTON that has no accessible text is
     * found by the text that a screen reader reads. This does not apply to a Labeled, which can be found with
     * {@link #byText(Node, String)}.
     */
    public static Node byAccessibleText(Node root, String text) {
        return byAccessibleText(root, text, Node.class);
    }

    public static Node byAccessibleText(Scene scene, String text) {
        return byAccessibleText(scene.getRoot(), text);
    }

    public static <T extends Node> T byAccessibleText(Node root, String text, Class<T> type) {
        return getOnlyMatch(root, type, "accessible text \"" + text + "\"", findMatches(layOut(root), hasAccessibleText(text)));
    }

    public static <T extends Node> T byAccessibleText(Scene scene, String text, Class<T> type) {
        return byAccessibleText(scene.getRoot(), text, type);
    }

    public static List<Node> allByAccessibleText(Node root, String text) {
        return filterShowing(findMatches(layOut(root), hasAccessibleText(text)));
    }

    public static List<Node> allByAccessibleText(Scene scene, String text) {
        return allByAccessibleText(scene.getRoot(), text);
    }

    /**
     * Whether the node is in a scene, is visible together with all parents, and has a width and a height
     */
    public static boolean isShowing(Node node) {
        if (node.getScene() == null) {
            return false;
        }
        for (Node at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        var bounds = node.getLayoutBounds();
        return bounds.getWidth() > 0 && bounds.getHeight() > 0;
    }

    private static Predicate<Node> hasText(String text) {
        return node -> switch (node) {
            case Labeled labeled -> text.equals(labeled.getText());
            case Text shown -> text.equals(shown.getText())
                    && !(shown.getParent() instanceof Labeled labeled && text.equals(labeled.getText()));
            default -> false;
        };
    }

    private static Predicate<Node> hasAccessibleText(String text) {
        return node -> switch (node) {
            case Labeled labeled -> text.equals(labeled.getAccessibleText());
            case Text shown -> text.equals(shown.getAccessibleText());
            default -> text.equals(node.getAccessibleText() != null || node.getAccessibleRole() != AccessibleRole.BUTTON
                    ? node.getAccessibleText() : node.queryAccessibleAttribute(AccessibleAttribute.TEXT));
        };
    }

    private static <T extends Node> T getOnlyMatch(Node root, Class<T> type, String what, List<Node> matches) {
        var typed = matches.stream().filter(type::isInstance).toList();
        var showing = filterShowing(typed);
        String kind = type == Node.class ? "node" : type.getSimpleName();
        if (showing.size() == 1) {
            return type.cast(showing.getFirst());
        }
        if (showing.isEmpty()) {
            var hidden = typed.isEmpty() ? "" : ", hidden: " + typed.stream().map(node -> node + " (" + describeWhyHidden(node) + ")").toList();
            throw new IllegalStateException("no showing " + kind + " with " + what + " in " + root + hidden);
        }
        String kinds = type == Node.class ? "nodes" : type.getSimpleName() + " nodes";
        throw new IllegalStateException(showing.size() + " showing " + kinds + " with " + what + ": " + showing);
    }

    private static String describeWhyHidden(Node node) {
        if (node.getScene() == null) {
            return "in no scene";
        }
        for (Node at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return "invisible: " + at;
            }
        }
        var bounds = node.getLayoutBounds();
        var laidOut = node instanceof Parent parent ? parent : node.getParent();
        return "%.0f x %.0f".formatted(bounds.getWidth(), bounds.getHeight())
                + (laidOut != null && laidOut.isNeedsLayout() ? ", not laid out" : "");
    }

    // Runs the CSS and layout of the scene, as a pulse would do before a touch. A node that was added since the last
    // pulse then has its bounds.
    private static Node layOut(Node root) {
        checkFxThread();
        if (root.getScene() != null) {
            root.getScene().getRoot().applyCss();
            root.getScene().getRoot().layout();
        }
        return root;
    }

    private static List<Node> findMatches(Node root, Predicate<Node> matches) {
        var found = new ArrayList<Node>();
        collect(root, matches, found);
        return found;
    }

    private static void collect(Node node, Predicate<Node> matches, List<Node> found) {
        if (matches.test(node)) {
            found.add(node);
        }
        if (node instanceof Parent parent) {
            for (var child : parent.getChildrenUnmodifiable()) {
                collect(child, matches, found);
            }
        }
    }

    private static List<Node> filterShowing(List<Node> nodes) {
        return nodes.stream().filter(Find::isShowing).toList();
    }

    private static void checkFxThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("not on the FX thread: " + Thread.currentThread().getName());
        }
    }

    private Find() {
    }

}
