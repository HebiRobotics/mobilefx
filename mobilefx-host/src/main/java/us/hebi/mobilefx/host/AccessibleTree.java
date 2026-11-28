/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import javafx.collections.FXCollections;
import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Window;
import us.hebi.mobilefx.controls.NativeView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

/**
 * What a screen reader gets of the showing windows: the nodes that JavaFX's own accessibility gives a role
 * a reader speaks, as a flat list in the order of the scene graph, each with what it says and where it is on
 * the screen, a list's rows in their order with their place and the scroll pane or list they scroll in. A control
 * is one element, the reader does not go into its skin.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class AccessibleTree {

    /**
     * What the host makes of an element, by its order (mobilefx_host.m and FxActivity)
     */
    enum Kind {
        BUTTON, SWITCH, TOGGLE_BUTTON, CHECK_BOX, RADIO_BUTTON, TEXT_FIELD, TEXT, LIST_ITEM, LINK, SLIDER, TAB, POPUP_BUTTON,
        SPINNER, PROGRESS,
        NATIVE // the platform's own view, the value its NativeViewHandle id
    }

    /**
     * @param id       the node's, the same for as long as it lives
     * @param bounds   [screen px] the part of the node that is not clipped away
     * @param scroller the scroll pane or list that the node scrolls in, null for none
     * @param index    of a list's row among all its rows, -1 for another element
     * @param count    the list's rows, -1 for another element
     */
    record Element(Node node, int id, Kind kind, String label, String value, int flags, Bounds bounds, Node scroller,
                   int index, int count) {
    }

    static final int DISABLED = 1;
    static final int SELECTED = 1 << 1;
    static final int FOCUSED = 1 << 2;
    static final int INDETERMINATE = 1 << 3;
    static final int SCROLLS_FORWARD = 1 << 4; // the element's scroller, down or to the end
    static final int SCROLLS_BACKWARD = 1 << 5;
    static final int HEADING = 1 << 6; // a text with the role description "heading", JavaFX has no role for it
    static final int LIVE = 1 << 7; // a text with the role description "live", read out as it appears, e.g. a snackbar's
    static final int NATIVE_CONTENT = 1 << 8; // a native view whose own content the reader enters

    /**
     * The elements of every showing window, the stage's before its popups, which lie above it. A native view reads
     * after the window's elements drawn over it, e.g. a map's buttons before its streets
     */
    List<Element> build() {
        elements.clear();
        List<Element> list = new ArrayList<>();
        for (Window window : Window.getWindows()) {
            Scene scene = window.getScene();
            if (window.isShowing() && scene != null && scene.getRoot() != null) {
                Bounds screen = new BoundingBox(window.getX(), window.getY(), window.getWidth(), window.getHeight());
                int start = list.size();
                walk(scene.getRoot(), screen, null, list);
                for (int i = list.size() - 1; i >= start; i--) {
                    if (list.get(i).kind() == Kind.NATIVE) {
                        int over = i;
                        for (int j = i + 1; j < list.size(); j++) {
                            if (intersect(list.get(i).bounds(), list.get(j).bounds()) != null) {
                                over = j;
                            }
                        }
                        list.add(over, list.remove(i));
                    }
                }
            }
        }
        return list;
    }

    /**
     * The sheet, dialog, menu or page that the node is in, the nearest node above it with the role description
     * "pane", whose text is the pane's title as Compose's paneTitle. Null for none
     */
    static Node paneOf(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if ("pane".equals(parent.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION))) {
                return parent;
            }
        }
        return null;
    }

    /**
     * Of the last build, null for one that is gone
     */
    Element elementOf(int id) {
        return elements.get(id);
    }

    /**
     * What a double tap does: a text field takes the focus with its keyboard up, as a tap on it, a list's row is selected and the list fired, a text does
     * nothing as native static text, anything else fires, which the library's nodes with a role answer like a tap. A
     * stock tab is selected by the focus, the shell's fires. A disabled node does nothing, as Compose's delegate
     * refuses the click of a disabled node
     */
    static void activate(Node node, Kind kind) {
        if (is(node, AccessibleAttribute.DISABLED)) {
            return;
        }
        switch (kind) {
            case TEXT -> {
            }
            case TEXT_FIELD -> TextInput.showKeyboard(node);
            case LIST_ITEM -> {
                node.executeAccessibleAction(AccessibleAction.REQUEST_FOCUS);
                for (Node list = node.getParent(); list != null; list = list.getParent()) {
                    if (list.queryAccessibleAttribute(AccessibleAttribute.ROLE) instanceof AccessibleRole role
                            && (role == AccessibleRole.LIST_VIEW || role == AccessibleRole.TREE_VIEW)) {
                        list.executeAccessibleAction(AccessibleAction.SET_SELECTED_ITEMS, FXCollections.observableArrayList(node));
                        // the choice made, as ENTER in the stock list, on which a combo box's list closes
                        list.executeAccessibleAction(AccessibleAction.FIRE);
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

    // A disabled slider stays, a stock Slider would step by INCREMENT. PaginationSkin takes neither action
    static void adjust(Node node, boolean up) {
        if (is(node, AccessibleAttribute.DISABLED)) {
            return;
        }
        if (node instanceof Pagination pagination) {
            pagination.setCurrentPageIndex(pagination.getCurrentPageIndex() + (up ? 1 : -1));
        } else {
            node.executeAccessibleAction(up ? AccessibleAction.INCREMENT : AccessibleAction.DECREMENT);
        }
    }

    /**
     * VoiceOver's two-finger scrub, which UIKit takes to dismiss a presented view controller or pop a pushed one: the
     * Escape key of a keyboard, on which the library's MobileRoot closes its top menu, popover or sheet or cancels its
     * dialog, and else its Shell goes back a page
     */
    static void escape(Node node) {
        Scene scene = node.getScene();
        if (scene == null) {
            return;
        }
        EventTarget target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene;
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
    }

    /**
     * A page on along the element's scroll pane or list, as the platforms' scroll actions do: a list's last row
     * that shows becomes its first. A carousel steps by its own increment
     */
    static void scroll(Element element, boolean forward) {
        Node scroller = element.scroller();
        if (scroller == null) {
            return;
        }
        if (bar(scroller) instanceof ScrollBar bar) {
            // as a tap on the track beyond the thumb, which a list's bar takes for a page
            if (scrolls(bar, forward)) {
                bar.adjustValue(forward ? bar.getMax() : bar.getMin());
            }
        } else {
            scroller.executeAccessibleAction(forward ? AccessibleAction.INCREMENT : AccessibleAction.DECREMENT);
        }
    }

    private void walk(Node node, Bounds clip, Node scroller, List<Element> list) {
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
        // the platform's view is one element that the host reads through to, a placeholder without a handle is none
        if (node instanceof NativeView view) {
            Bounds shown = intersect(clip, node.localToScreen(node.getBoundsInLocal()));
            if (shown != null && view.getNativeId() != 0) {
                Element element = new Element(node, idOf(node), Kind.NATIVE, string(node.getAccessibleText()),
                        String.valueOf(view.getNativeId()), view.isNativeAccessibility() ? NATIVE_CONTENT : 0, shown,
                        scroller, -1, -1);
                list.add(element);
                elements.put(element.id(), element);
            }
            return;
        }
        // a Pagination's dots, arrows and page number are one adjustable page control after its page, as UIPageControl
        Node read = node.getParent() instanceof Pagination pagination && node.getStyleClass().contains("pagination-control")
                ? pagination : node;
        Kind kind = read != node ? Kind.SPINNER : kindOf(node);
        if (kind != null) {
            Bounds shown = intersect(clip, node.localToScreen(node.getBoundsInLocal()));
            Element element = shown == null ? null : element(read, kind, shown, scroller);
            if (element != null) {
                list.add(element);
                elements.put(element.id(), element);
            }
            return;
        }
        if (node.queryAccessibleAttribute(AccessibleAttribute.ROLE) instanceof AccessibleRole role && switch (role) {
            case SCROLL_PANE, LIST_VIEW, TREE_VIEW, TABLE_VIEW, TREE_TABLE_VIEW -> true;
            default -> false;
        }) {
            scroller = node;
        }
        int start = list.size();
        // the node's own word on which of its children a reader gets, e.g. only the dialog over a page
        if (node.queryAccessibleAttribute(AccessibleAttribute.CHILDREN) instanceof List<?> children) {
            for (Object child : children) {
                walk((Node) child, clip, scroller, list);
            }
        }
        // a list reuses its cells in any order once it scrolled
        if (scroller == node && node.queryAccessibleAttribute(AccessibleAttribute.ROLE) != AccessibleRole.SCROLL_PANE) {
            list.subList(start, list.size()).sort(Comparator.comparingInt(Element::index));
        }
    }

    private static Element element(Node node, Kind kind, Bounds shown, Node scroller) {
        String text = string(node.queryAccessibleAttribute(AccessibleAttribute.TEXT));
        String label = text;
        String value = "";
        if (kind == Kind.TEXT_FIELD && node instanceof TextInputControl input) {
            label = input.getAccessibleText() != null ? input.getAccessibleText()
                    : labeledBy(node) instanceof String by ? by : input.getPromptText();
            value = input instanceof PasswordField ? "\u2022".repeat(input.getLength()) : input.getText();
        } else if (kind == Kind.SLIDER || kind == Kind.PROGRESS) {
            value = percent(node);
        } else if (kind == Kind.SPINNER && node instanceof Pagination pagination) {
            label = node.getAccessibleText() != null ? node.getAccessibleText() : word("page");
            value = pagination.getPageCount() == Pagination.INDETERMINATE ? String.valueOf(pagination.getCurrentPageIndex() + 1)
                    : String.format(word("page.position"), pagination.getCurrentPageIndex() + 1, pagination.getPageCount());
        } else if (kind == Kind.SPINNER) {
            // a Spinner's text is its value, a wheel's its accessible text
            label = node.getAccessibleText();
            Object words = node.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING);
            value = words != null ? words.toString() : text;
        } else if (kind == Kind.POPUP_BUTTON && choice(node) instanceof String choice) {
            // a picker says its choice, after its name when it has one, a menu button just its text
            label = node.getAccessibleText() != null ? node.getAccessibleText() : choice;
            value = node.getAccessibleText() != null ? choice : "";
        } else if (kind == Kind.BUTTON && node.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING) instanceof String words) {
            // a button's state, as the detent of iOS's sheet grabber
            value = words;
        }
        label = string(label);
        if (label.isBlank() && labeledBy(node) instanceof String by) {
            label = by;
        }
        // a label of an element is read as that element's label, not on its own
        if (kind == Kind.TEXT && node instanceof Label named && named.getLabelFor() instanceof Node labeled
                && labeled.isVisible() && labeled.getScene() == node.getScene() && kindOf(labeled) != null) {
            return null;
        }
        // an empty label, and the empty cells below a short list's rows
        if (label.isBlank() && value.isBlank() && (kind == Kind.TEXT || kind == Kind.LIST_ITEM)) {
            return null;
        }
        int flags = (is(node, AccessibleAttribute.DISABLED) ? DISABLED : 0)
                | (is(node, AccessibleAttribute.SELECTED) ? SELECTED : 0)
                | (is(node, AccessibleAttribute.FOCUSED) ? FOCUSED : 0)
                | (is(node, AccessibleAttribute.INDETERMINATE) ? INDETERMINATE : 0)
                | (kind == Kind.TEXT && "heading".equals(node.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION)) ? HEADING : 0)
                | (kind == Kind.TEXT && "live".equals(node.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION)) ? LIVE : 0);
        ScrollBar bar = scroller == null ? null : bar(scroller);
        if (bar != null) {
            flags |= (scrolls(bar, true) ? SCROLLS_FORWARD : 0) | (scrolls(bar, false) ? SCROLLS_BACKWARD : 0);
        }
        // a row's place in its list, which the list's cells and a carousel's items know
        int index = -1;
        int count = -1;
        if (kind == Kind.LIST_ITEM && scroller != null && node.queryAccessibleAttribute(AccessibleAttribute.INDEX) instanceof Integer at
                && scroller.queryAccessibleAttribute(AccessibleAttribute.ITEM_COUNT) instanceof Integer rows) {
            index = at;
            count = rows;
        }
        return new Element(node, idOf(node), kind, label, string(value), flags, shown, scroller, index, count);
    }

    private static Kind kindOf(Node node) {
        if (!(node.queryAccessibleAttribute(AccessibleAttribute.ROLE) instanceof AccessibleRole role)) {
            return null;
        }
        return switch (role) {
            case BUTTON, INCREMENT_BUTTON, DECREMENT_BUTTON, MENU, MENU_ITEM, CHECK_MENU_ITEM, RADIO_MENU_ITEM -> Kind.BUTTON;
            // the library's switch skin says so, also for a settings row that reads as its switch
            case TOGGLE_BUTTON -> node.getStyleClass().contains("switch") || "switch".equals(node.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION))
                    ? Kind.SWITCH : Kind.TOGGLE_BUTTON;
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

    // The scroller's bar along which its content overflows, the vertical one first, null for none (a carousel)
    private static ScrollBar bar(Node scroller) {
        for (var attribute : List.of(AccessibleAttribute.VERTICAL_SCROLLBAR, AccessibleAttribute.HORIZONTAL_SCROLLBAR)) {
            if (scroller.queryAccessibleAttribute(attribute) instanceof ScrollBar bar
                    && bar.getVisibleAmount() < bar.getMax() - bar.getMin() - EPSILON) {
                return bar;
            }
        }
        return null;
    }

    private static boolean scrolls(ScrollBar bar, boolean forward) {
        return forward ? bar.getValue() < bar.getMax() - EPSILON : bar.getValue() > bar.getMin() + EPSILON;
    }

    // The text of a Label whose labelFor is the node, null for none
    private static String labeledBy(Node node) {
        return node.queryAccessibleAttribute(AccessibleAttribute.LABELED_BY) instanceof Node label
                ? string(label.queryAccessibleAttribute(AccessibleAttribute.TEXT)) : null;
    }

    // What a choice box, combo box or date picker shows, null for a menu button
    private static String choice(Node node) {
        if (node instanceof ChoiceBox<?> box) {
            return shown(box);
        } else if (node instanceof ComboBox<?> box) {
            return box.isEditable() ? box.getEditor().getText() : shown(box);
        } else if (node instanceof DatePicker picker) {
            return picker.getEditor().getText();
        }
        return null;
    }

    private static <T> String shown(ChoiceBox<T> box) {
        T value = box.getValue();
        return value == null ? "" : box.getConverter() != null ? box.getConverter().toString(value) : value.toString();
    }

    private static <T> String shown(ComboBox<T> box) {
        T value = box.getValue();
        return value == null ? "" : box.getConverter() != null ? box.getConverter().toString(value) : value.toString();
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

    // A word of the host in the default locale's language, see Strings.properties
    private static String word(String key) {
        return ResourceBundle.getBundle("us.hebi.mobilefx.host.Strings").getString(key);
    }

    // Stays with the node, also when it leaves the scene and comes back
    static int idOf(Node node) {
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

    private static final double EPSILON = 1e-6;

    // FX thread only
    private final Map<Integer, Element> elements = new HashMap<>(); // of the last build by id
    private static int lastId;

}
