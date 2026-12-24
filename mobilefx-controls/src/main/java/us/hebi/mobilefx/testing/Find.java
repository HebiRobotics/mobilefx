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
 * Looks up the nodes a user sees: in a scene, visible with all their parents, and of some size. Each byX returns the
 * one such node, and throws with the matches for none or several. Each allByX lists them in the scene graph's order.
 * Each lays out the scene first, as a pulse does before a touch. FX thread only.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class Find {

    /**
     * The Labeled or Text whose own text it is, not the Text a Labeled's skin shows it in
     */
    public static Node byText(Node root, String text) {
        return byText(root, text, Node.class);
    }

    public static Node byText(Scene scene, String text) {
        return byText(scene.getRoot(), text);
    }

    /**
     * Of the type only, such as the Button and not a Label with the same text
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
     * By a CSS selector of {@link Node#lookupAll}, such as ".action-sheet .destructive"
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
     * By {@link Node#getAccessibleText()}. A button without one, such as an icon button, is found by the text a screen
     * reader reads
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
     * True for a node in a scene that is visible with all its parents and has a width and height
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

    // the scene's CSS and layout as a pulse runs them before a touch, so a node added since the last pulse has its
    // bounds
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
