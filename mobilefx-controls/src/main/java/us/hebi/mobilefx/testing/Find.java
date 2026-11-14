package us.hebi.mobilefx.testing;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Looks up the nodes a user sees: in a scene, visible with all their parents, and of some size. Each byX returns the
 * one such node and throws with the matches on none or several, each allByX lists them in the scene graph's order.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class Find {

    /**
     * The Labeled or Text whose own text it is, not the Text a Labeled's skin shows it in
     */
    public static Node byText(Node root, String text) {
        return one(root, "text \"" + text + "\"", hasText(text));
    }

    public static Node byText(Scene scene, String text) {
        return byText(scene.getRoot(), text);
    }

    public static List<Node> allByText(Node root, String text) {
        return showing(matches(root, hasText(text)));
    }

    public static List<Node> allByText(Scene scene, String text) {
        return allByText(scene.getRoot(), text);
    }

    /**
     * By a CSS selector of {@link Node#lookupAll}, e.g. ".action-sheet .destructive"
     */
    public static Node byStyle(Node root, String selector) {
        return one(root, "style " + selector, new ArrayList<>(root.lookupAll(selector)));
    }

    public static Node byStyle(Scene scene, String selector) {
        return byStyle(scene.getRoot(), selector);
    }

    public static List<Node> allByStyle(Node root, String selector) {
        return showing(new ArrayList<>(root.lookupAll(selector)));
    }

    public static List<Node> allByStyle(Scene scene, String selector) {
        return allByStyle(scene.getRoot(), selector);
    }

    /**
     * By {@link Node#getAccessibleText()}, e.g. of an icon button that a screen reader names
     */
    public static Node byAccessibleText(Node root, String text) {
        return one(root, "accessible text \"" + text + "\"", hasAccessibleText(text));
    }

    public static Node byAccessibleText(Scene scene, String text) {
        return byAccessibleText(scene.getRoot(), text);
    }

    public static List<Node> allByAccessibleText(Node root, String text) {
        return showing(matches(root, hasAccessibleText(text)));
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
        return node -> Objects.equals(text, node.getAccessibleText());
    }

    private static Node one(Node root, String what, Predicate<Node> matches) {
        return one(root, what, matches(root, matches));
    }

    private static Node one(Node root, String what, List<Node> matches) {
        var showing = showing(matches);
        if (showing.size() == 1) {
            return showing.getFirst();
        }
        if (showing.isEmpty()) {
            var hidden = matches.isEmpty() ? "" : ", hidden: " + matches;
            throw new IllegalStateException("no showing node with " + what + " in " + root + hidden);
        }
        throw new IllegalStateException(showing.size() + " showing nodes with " + what + ": " + showing);
    }

    private static List<Node> matches(Node root, Predicate<Node> matches) {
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

    private static List<Node> showing(List<Node> nodes) {
        return nodes.stream().filter(Find::isShowing).toList();
    }

    private Find() {
    }

}
