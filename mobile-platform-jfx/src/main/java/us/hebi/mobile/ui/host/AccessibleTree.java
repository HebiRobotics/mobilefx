package us.hebi.mobile.ui.host;

import javafx.collections.FXCollections;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextInputControl;
import javafx.stage.Window;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a screen reader gets of the showing windows: the nodes that JavaFX's own accessibility gives a role
 * a reader speaks, as a flat list in the order of the scene graph, each with what it says and where it is on
 * the screen. A control is one element, the reader does not go into its skin. Spike of the screen reader bridge.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class AccessibleTree {

    /**
     * What the host makes of an element, by its order (mobile_jfx.m and FxActivity)
     */
    enum Kind {
        BUTTON, SWITCH, TOGGLE_BUTTON, CHECK_BOX, RADIO_BUTTON, TEXT_FIELD, TEXT, LIST_ITEM, LINK, SLIDER, TAB, POPUP_BUTTON,
        SPINNER, PROGRESS
    }

    /**
     * @param id     the node's, the same for as long as it lives
     * @param bounds [screen px] the part of the node that is not clipped away
     */
    record Element(Node node, int id, Kind kind, String label, String value, int flags, Bounds bounds) {
    }

    static final int DISABLED = 1;
    static final int SELECTED = 1 << 1;
    static final int FOCUSED = 1 << 2;
    static final int INDETERMINATE = 1 << 3;

    /**
     * The elements of every showing window, the stage's before its popups, which lie above it
     */
    List<Element> build() {
        elements.clear();
        List<Element> list = new ArrayList<>();
        for (Window window : Window.getWindows()) {
            Scene scene = window.getScene();
            if (window.isShowing() && scene != null && scene.getRoot() != null) {
                Bounds screen = new BoundingBox(window.getX(), window.getY(), window.getWidth(), window.getHeight());
                walk(scene.getRoot(), screen, list);
            }
        }
        return list;
    }

    /**
     * Of the last build, null for one that is gone
     */
    Element elementOf(int id) {
        return elements.get(id);
    }

    /**
     * What a double tap does: a text field takes the focus, a list's row is selected, anything else fires, which
     * the library's nodes with a role answer like a tap. A stock tab is selected by the focus, the shell's fires
     */
    static void activate(Node node, Kind kind) {
        switch (kind) {
            case TEXT_FIELD -> node.executeAccessibleAction(AccessibleAction.REQUEST_FOCUS);
            case LIST_ITEM -> {
                node.executeAccessibleAction(AccessibleAction.REQUEST_FOCUS);
                for (Node list = node.getParent(); list != null; list = list.getParent()) {
                    if (list.queryAccessibleAttribute(AccessibleAttribute.ROLE) instanceof AccessibleRole role
                            && (role == AccessibleRole.LIST_VIEW || role == AccessibleRole.TREE_VIEW)) {
                        list.executeAccessibleAction(AccessibleAction.SET_SELECTED_ITEMS, FXCollections.observableArrayList(node));
                        break;
                    }
                }
            }
            case TAB -> {
                node.executeAccessibleAction(AccessibleAction.FIRE);
                node.executeAccessibleAction(AccessibleAction.REQUEST_FOCUS);
            }
            // a ChoiceBox, ComboBox or DatePicker opens on EXPAND and ignores FIRE, a MenuButton opens on FIRE
            case POPUP_BUTTON -> {
                Object role = node.queryAccessibleAttribute(AccessibleAttribute.ROLE);
                node.executeAccessibleAction(role == AccessibleRole.COMBO_BOX || role == AccessibleRole.DATE_PICKER
                        ? AccessibleAction.EXPAND : AccessibleAction.FIRE);
            }
            default -> node.executeAccessibleAction(AccessibleAction.FIRE);
        }
    }

    static void adjust(Node node, boolean up) {
        node.executeAccessibleAction(up ? AccessibleAction.INCREMENT : AccessibleAction.DECREMENT);
    }

    private void walk(Node node, Bounds clip, List<Element> list) {
        // neither platform reads a scroll bar or indicator, nor the stock bar's end buttons
        if (!node.isVisible() || node.getOpacity() == 0 || node.queryAccessibleAttribute(AccessibleAttribute.ROLE) == AccessibleRole.SCROLL_BAR) {
            return;
        }
        if (node.getClip() != null) {
            clip = intersect(clip, node.localToScreen(node.getClip().getBoundsInParent()));
            if (clip == null) {
                return;
            }
        }
        Kind kind = kindOf(node);
        if (kind != null) {
            Bounds shown = intersect(clip, node.localToScreen(node.getBoundsInLocal()));
            Element element = shown == null ? null : element(node, kind, shown);
            if (element != null) {
                list.add(element);
                elements.put(element.id(), element);
            }
            return;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                walk(child, clip, list);
            }
        }
    }

    private static Element element(Node node, Kind kind, Bounds shown) {
        String text = string(node.queryAccessibleAttribute(AccessibleAttribute.TEXT));
        String label = text;
        String value = "";
        if (kind == Kind.TEXT_FIELD && node instanceof TextInputControl input) {
            label = input.getAccessibleText() != null ? input.getAccessibleText() : input.getPromptText();
            value = input instanceof PasswordField ? "\u2022".repeat(input.getLength()) : input.getText();
        } else if (kind == Kind.SLIDER || kind == Kind.PROGRESS) {
            value = percent(node);
        } else if (kind == Kind.SPINNER) {
            // a Spinner's text is its value, a wheel's its accessible text
            label = node.getAccessibleText();
            Object words = node.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING);
            value = words != null ? words.toString() : text;
        } else if (kind == Kind.POPUP_BUTTON && node.getAccessibleText() != null) {
            value = text;
            label = node.getAccessibleText();
        }
        label = string(label);
        // an empty label, and the empty cells below a short list's rows
        if (label.isBlank() && value.isBlank() && (kind == Kind.TEXT || kind == Kind.LIST_ITEM)) {
            return null;
        }
        int flags = (is(node, AccessibleAttribute.DISABLED) ? DISABLED : 0)
                | (is(node, AccessibleAttribute.SELECTED) ? SELECTED : 0)
                | (is(node, AccessibleAttribute.FOCUSED) ? FOCUSED : 0)
                | (is(node, AccessibleAttribute.INDETERMINATE) ? INDETERMINATE : 0);
        return new Element(node, idOf(node), kind, label, string(value), flags, shown);
    }

    private static Kind kindOf(Node node) {
        if (!(node.queryAccessibleAttribute(AccessibleAttribute.ROLE) instanceof AccessibleRole role)) {
            return null;
        }
        return switch (role) {
            case BUTTON, INCREMENT_BUTTON, DECREMENT_BUTTON, MENU_ITEM, CHECK_MENU_ITEM, RADIO_MENU_ITEM -> Kind.BUTTON;
            case TOGGLE_BUTTON -> node.getStyleClass().contains("switch") ? Kind.SWITCH : Kind.TOGGLE_BUTTON;
            case CHECK_BOX -> Kind.CHECK_BOX;
            case RADIO_BUTTON -> Kind.RADIO_BUTTON;
            case TEXT_FIELD, PASSWORD_FIELD, TEXT_AREA -> Kind.TEXT_FIELD;
            case TEXT -> Kind.TEXT;
            case LIST_ITEM, TREE_ITEM -> Kind.LIST_ITEM;
            case HYPERLINK -> Kind.LINK;
            case SLIDER -> Kind.SLIDER;
            case TAB_ITEM -> Kind.TAB;
            case COMBO_BOX, MENU_BUTTON, SPLIT_MENU_BUTTON, DATE_PICKER -> Kind.POPUP_BUTTON;
            case SPINNER -> Kind.SPINNER;
            case PROGRESS_INDICATOR -> Kind.PROGRESS;
            default -> null;
        };
    }

    // Where a slider or a progress stands, as both platforms say it: its share of the range in percent, unless the
    // control has words of its own. Nothing for an indeterminate progress
    private static String percent(Node node) {
        if (node.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING) instanceof String words) {
            return words;
        }
        if (!(node.queryAccessibleAttribute(AccessibleAttribute.VALUE) instanceof Number number)
                || number.doubleValue() < 0 || is(node, AccessibleAttribute.INDETERMINATE)) {
            return "";
        }
        double min = node.queryAccessibleAttribute(AccessibleAttribute.MIN_VALUE) instanceof Number low ? low.doubleValue() : 0;
        double max = node.queryAccessibleAttribute(AccessibleAttribute.MAX_VALUE) instanceof Number high ? high.doubleValue() : 1;
        double fraction = max > min ? (number.doubleValue() - min) / (max - min) : 0;
        return NumberFormat.getPercentInstance(Locale.getDefault(Locale.Category.FORMAT)).format(fraction);
    }

    // Stays with the node, also when it leaves the scene and comes back
    private static int idOf(Node node) {
        if (node.getProperties().get(AccessibleTree.class) instanceof Integer id) {
            return id;
        }
        int id = ++lastId;
        node.getProperties().put(AccessibleTree.class, id);
        return id;
    }

    private static boolean is(Node node, AccessibleAttribute attribute) {
        return Boolean.TRUE.equals(node.queryAccessibleAttribute(attribute));
    }

    private static String string(Object value) {
        return value == null ? "" : value.toString();
    }

    // Null for nothing in common
    private static Bounds intersect(Bounds a, Bounds b) {
        if (a == null || b == null) {
            return null;
        }
        double minX = Math.max(a.getMinX(), b.getMinX());
        double minY = Math.max(a.getMinY(), b.getMinY());
        double maxX = Math.min(a.getMaxX(), b.getMaxX());
        double maxY = Math.min(a.getMaxY(), b.getMaxY());
        return maxX - minX < 1 || maxY - minY < 1 ? null : new BoundingBox(minX, minY, maxX - minX, maxY - minY);
    }

    // FX thread only
    private final Map<Integer, Element> elements = new HashMap<>(); // of the last build by id
    private static int lastId;

}
