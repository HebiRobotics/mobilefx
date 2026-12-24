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
 * The content of all showing windows for a screen reader. It contains every node with an accessible role that a reader
 * announces, as a flat list in the order of the scene graph. Each element has the spoken text and the bounds on the
 * screen. The rows of a list are in the order of the list and also have their position and the scroll pane or list that
 * contains them. A control is a single element, so the reader does not see the nodes inside the skin.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class AccessibleTree {

    /**
     * The type of the element in the host. The host uses the ordinal (mobilefx_host.m and DalvikAccessibilityProvider).
     */
    enum Kind {
        BUTTON, SWITCH, TOGGLE_BUTTON, CHECK_BOX, RADIO_BUTTON, TEXT_FIELD, TEXT, LIST_ITEM, LINK, SLIDER, TAB, POPUP_BUTTON,
        SPINNER, PROGRESS,
        NATIVE // a platform view, the value is the id of the NativeViewHandle
    }

    /**
     *
     * @param id       the id of the node, which stays the same for as long as the node lives
     * @param bounds   [screen px] the part of the node that is not clipped away
     * @param scroller the scroll pane or list that the node scrolls in, null for none
     * @param index    the index of a list row among all rows, -1 for any other element
     * @param count    the number of rows in the list, -1 for any other element
     */
    record Element(Node node, int id, Kind kind, String label, String value, int flags, Bounds bounds, Node scroller,
                   int index, int count) {
    }

    static final int DISABLED = 1;
    static final int SELECTED = 1 << 1;
    static final int FOCUSED = 1 << 2;
    static final int INDETERMINATE = 1 << 3;
    static final int SCROLLS_FORWARD = 1 << 4; // the scroller of the element can scroll down or to the end
    static final int SCROLLS_BACKWARD = 1 << 5;
    static final int HEADING = 1 << 6; // a text with the role description "heading", since JavaFX has no role for it
    static final int LIVE = 1 << 7; // a text with the role description "live", read out as it appears, e.g. a snackbar
    static final int NATIVE_CONTENT = 1 << 8; // a native view with content that the reader can enter

    /**
     * Creates the elements of every showing window. The popups come after the stage, since they are on top of it. A
     * native view comes after the elements of the same window that are drawn over it, e.g. the buttons on a map are
     * read before the streets.
     */
    List<Element> build() {
        elements.clear();
        List<Element> list = new ArrayList<>();
        for (Window window : Window.getWindows()) {
            Scene scene = window.getScene();
            if (window.isShowing() && scene != null && scene.getRoot() != null) {
                Bounds screen = new BoundingBox(window.getX(), window.getY(), window.getWidth(), window.getHeight());
                int start = list.size();
                addElements(scene.getRoot(), screen, null, list);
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
     * The sheet, dialog, menu, or page that contains the node. This is the nearest parent or the node itself with the
     * role description "pane". The accessible text is the title of the pane, similar to paneTitle in Compose. Null if
     * there is none.
     */
    static Node findPane(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if ("pane".equals(parent.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION))) {
                return parent;
            }
        }
        return null;
    }

    /**
     * The element from the last build, or null if it no longer exists
     */
    Element getElement(int id) {
        return elements.get(id);
    }

    /**
     * Runs the action for a double tap:
     * <ul>
     * <li>A text field gets the focus and shows the keyboard, like with a tap.</li>
     * <li>A list row gets selected, and then the list fires.</li>
     * <li>A text does nothing, like native static text.</li>
     * <li>A stock tab gets selected by the focus. The tab of the shell fires.</li>
     * <li>A choice box, combo box, or date picker opens.</li>
     * <li>All others fire. The nodes in the library that have a role handle this like a tap.</li>
     * </ul>
     * A disabled node does nothing, since Compose also ignores the click of a disabled node.
     */
    static void activate(Node node, Kind kind) {
        if (isTrue(node, AccessibleAttribute.DISABLED)) {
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
                        // confirms the choice like ENTER in the stock list, which closes the list of a combo box
                        list.executeAccessibleAction(AccessibleAction.FIRE);
                        break;
                    }
                }
            }
            case TAB -> {
                node.executeAccessibleAction(AccessibleAction.FIRE);
                node.executeAccessibleAction(AccessibleAction.REQUEST_FOCUS);
            }
            // a ChoiceBox, ComboBox, or DatePicker opens on EXPAND and ignores FIRE. A MenuButton opens on FIRE
            case POPUP_BUTTON -> {
                Object role = node.queryAccessibleAttribute(AccessibleAttribute.ROLE);
                node.executeAccessibleAction(role == AccessibleRole.COMBO_BOX || role == AccessibleRole.DATE_PICKER
                        ? AccessibleAction.EXPAND : AccessibleAction.FIRE);
            }
            default -> node.executeAccessibleAction(AccessibleAction.FIRE);
        }
    }

    static void increment(Node node) {
        adjust(node, true);
    }

    static void decrement(Node node) {
        adjust(node, false);
    }

    // A disabled node does not change, although a stock Slider would still handle INCREMENT. PaginationSkin handles
    // neither of the actions, so the page is set directly
    private static void adjust(Node node, boolean up) {
        if (isTrue(node, AccessibleAttribute.DISABLED)) {
            return;
        }
        if (node instanceof Pagination pagination) {
            pagination.setCurrentPageIndex(pagination.getCurrentPageIndex() + (up ? 1 : -1));
        } else {
            node.executeAccessibleAction(up ? AccessibleAction.INCREMENT : AccessibleAction.DECREMENT);
        }
    }

    /**
     * Handles the two-finger scrub of VoiceOver, which UIKit uses to dismiss a presented view controller or to pop a
     * pushed one. It sends the Escape key, so the MobileRoot of the library closes the top menu, popover, or sheet, or
     * cancels the dialog. If nothing is open, the Shell goes back a page.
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
     * Scrolls the scroll pane or list of the element forward by a page, like the scroll actions of the platforms. The
     * last visible row of a list becomes the first one. A carousel moves by its regular increment.
     */
    static void scrollForward(Element element) {
        scroll(element, true);
    }

    /** Scrolls back by a page, see {@link #scrollForward(Element)} */
    static void scrollBackward(Element element) {
        scroll(element, false);
    }

    private static void scroll(Element element, boolean forward) {
        Node scroller = element.scroller();
        if (scroller == null) {
            return;
        }
        if (findScrollBar(scroller) instanceof ScrollBar bar) {
            // like a tap on the track beyond the thumb, which the scroll bar of a list treats as a page
            if (canScroll(bar, forward)) {
                bar.adjustValue(forward ? bar.getMax() : bar.getMin());
            }
        } else {
            scroller.executeAccessibleAction(forward ? AccessibleAction.INCREMENT : AccessibleAction.DECREMENT);
        }
    }

    private void addElements(Node node, Bounds clip, Node scroller, List<Element> list) {
        // the platforms do not read scroll bars or indicators. This also skips the end buttons of the stock scroll bar
        if (!node.isVisible() || node.getOpacity() == 0 || node.queryAccessibleAttribute(AccessibleAttribute.ROLE) == AccessibleRole.SCROLL_BAR) {
            return;
        }
        if (node.getClip() != null) {
            clip = intersect(clip, node.localToScreen(node.getClip().getBoundsInParent()));
            if (clip == null) {
                return;
            }
        }
        // a platform view is a single element, and the host reads what is inside. A placeholder without a handle is
        // skipped
        if (node instanceof NativeView view) {
            Bounds shown = intersect(clip, node.localToScreen(node.getBoundsInLocal()));
            if (shown != null && view.getNativeId() != 0) {
                Element element = new Element(node, getId(node), Kind.NATIVE, toStringOrEmpty(node.getAccessibleText()),
                        String.valueOf(view.getNativeId()), view.isNativeAccessibility() ? NATIVE_CONTENT : 0, shown,
                        scroller, -1, -1);
                list.add(element);
                elements.put(element.id(), element);
            }
            return;
        }
        // the dots, arrows, and page number of a Pagination are one adjustable element after the page, like
        // UIPageControl
        Node read = node.getParent() instanceof Pagination pagination && node.getStyleClass().contains("pagination-control")
                ? pagination : node;
        Kind kind = read != node ? Kind.SPINNER : getKind(node);
        if (kind != null) {
            Bounds shown = intersect(clip, node.localToScreen(node.getBoundsInLocal()));
            Element element = shown == null ? null : createElement(read, kind, shown, scroller);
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
        // the node decides which children the reader gets, e.g. only the dialog and not the page behind it
        if (node.queryAccessibleAttribute(AccessibleAttribute.CHILDREN) instanceof List<?> children) {
            for (Object child : children) {
                addElements((Node) child, clip, scroller, list);
            }
        }
        // a list reuses its cells in any order after scrolling
        if (scroller == node && node.queryAccessibleAttribute(AccessibleAttribute.ROLE) != AccessibleRole.SCROLL_PANE) {
            list.subList(start, list.size()).sort(Comparator.comparingInt(Element::index));
        }
    }

    private static Element createElement(Node node, Kind kind, Bounds shown, Node scroller) {
        String text = toStringOrEmpty(node.queryAccessibleAttribute(AccessibleAttribute.TEXT));
        String label = text;
        String value = "";
        if (kind == Kind.TEXT_FIELD && node instanceof TextInputControl input) {
            label = input.getAccessibleText() != null ? input.getAccessibleText()
                    : getLabelText(node) instanceof String by ? by : input.getPromptText();
            value = input instanceof PasswordField ? "\u2022".repeat(input.getLength()) : input.getText();
        } else if (kind == Kind.SLIDER || kind == Kind.PROGRESS) {
            value = getValueText(node);
        } else if (kind == Kind.SPINNER && node instanceof Pagination pagination) {
            label = node.getAccessibleText() != null ? node.getAccessibleText() : getMessage("page");
            value = pagination.getPageCount() == Pagination.INDETERMINATE ? String.valueOf(pagination.getCurrentPageIndex() + 1)
                    : String.format(getMessage("page.position"), pagination.getCurrentPageIndex() + 1, pagination.getPageCount());
        } else if (kind == Kind.SPINNER) {
            // a Spinner has the value in its text. A wheel has a value string, since its text is the accessible text
            label = node.getAccessibleText();
            Object words = node.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING);
            value = words != null ? words.toString() : text;
        } else if (kind == Kind.POPUP_BUTTON && getChoiceText(node) instanceof String choice) {
            // a picker reads its choice, with the name before it if there is one. A menu button only reads its text
            label = node.getAccessibleText() != null ? node.getAccessibleText() : choice;
            value = node.getAccessibleText() != null ? choice : "";
        } else if (kind == Kind.BUTTON && node.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING) instanceof String words) {
            // the state of a button, e.g. the detent for the sheet grabber on iOS
            value = words;
        }
        label = toStringOrEmpty(label);
        if (label.isBlank() && getLabelText(node) instanceof String by) {
            label = by;
        }
        // a Label with labelFor is read as part of the labeled element, so it is skipped here
        if (kind == Kind.TEXT && node instanceof Label named && named.getLabelFor() instanceof Node labeled
                && labeled.isVisible() && labeled.getScene() == node.getScene() && getKind(labeled) != null) {
            return null;
        }
        // skips empty labels and the empty cells below the rows of a short list
        if (label.isBlank() && value.isBlank() && (kind == Kind.TEXT || kind == Kind.LIST_ITEM)) {
            return null;
        }
        int flags = (isTrue(node, AccessibleAttribute.DISABLED) ? DISABLED : 0)
                | (isTrue(node, AccessibleAttribute.SELECTED) ? SELECTED : 0)
                | (isTrue(node, AccessibleAttribute.FOCUSED) ? FOCUSED : 0)
                | (isTrue(node, AccessibleAttribute.INDETERMINATE) ? INDETERMINATE : 0)
                | (kind == Kind.TEXT && "heading".equals(node.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION)) ? HEADING : 0)
                | (kind == Kind.TEXT && "live".equals(node.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION)) ? LIVE : 0);
        ScrollBar bar = scroller == null ? null : findScrollBar(scroller);
        if (bar != null) {
            flags |= (canScroll(bar, true) ? SCROLLS_FORWARD : 0) | (canScroll(bar, false) ? SCROLLS_BACKWARD : 0);
        }
        // the position of a row in the list, which is available for list cells and carousel items
        int index = -1;
        int count = -1;
        if (kind == Kind.LIST_ITEM && scroller != null && node.queryAccessibleAttribute(AccessibleAttribute.INDEX) instanceof Integer at
                && scroller.queryAccessibleAttribute(AccessibleAttribute.ITEM_COUNT) instanceof Integer rows) {
            index = at;
            count = rows;
        }
        return new Element(node, getId(node), kind, label, toStringOrEmpty(value), flags, shown, scroller, index, count);
    }

    private static Kind getKind(Node node) {
        if (!(node.queryAccessibleAttribute(AccessibleAttribute.ROLE) instanceof AccessibleRole role)) {
            return null;
        }
        return switch (role) {
            case BUTTON, INCREMENT_BUTTON, DECREMENT_BUTTON, MENU, MENU_ITEM, CHECK_MENU_ITEM, RADIO_MENU_ITEM -> Kind.BUTTON;
            // the skin of the switch in the library sets this, also for a settings row that reads as a switch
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

    // The scroll bar of the direction in which the content overflows, vertical first. Null if there is none, e.g. for a
    // carousel
    private static ScrollBar findScrollBar(Node scroller) {
        for (var attribute : List.of(AccessibleAttribute.VERTICAL_SCROLLBAR, AccessibleAttribute.HORIZONTAL_SCROLLBAR)) {
            if (scroller.queryAccessibleAttribute(attribute) instanceof ScrollBar bar
                    && bar.getVisibleAmount() < bar.getMax() - bar.getMin() - EPSILON) {
                return bar;
            }
        }
        return null;
    }

    private static boolean canScroll(ScrollBar bar, boolean forward) {
        return forward ? bar.getValue() < bar.getMax() - EPSILON : bar.getValue() > bar.getMin() + EPSILON;
    }

    // The text of a Label whose labelFor is the node, null for none
    private static String getLabelText(Node node) {
        return node.queryAccessibleAttribute(AccessibleAttribute.LABELED_BY) instanceof Node label
                ? toStringOrEmpty(label.queryAccessibleAttribute(AccessibleAttribute.TEXT)) : null;
    }

    // The text that a choice box, combo box, or date picker shows, null for a menu button
    private static String getChoiceText(Node node) {
        if (node instanceof ChoiceBox<?> box) {
            return getChoiceText(box);
        } else if (node instanceof ComboBox<?> box) {
            return box.isEditable() ? box.getEditor().getText() : getChoiceText(box);
        } else if (node instanceof DatePicker picker) {
            return picker.getEditor().getText();
        }
        return null;
    }

    private static <T> String getChoiceText(ChoiceBox<T> box) {
        T value = box.getValue();
        return value == null ? "" : box.getConverter() != null ? box.getConverter().toString(value) : value.toString();
    }

    private static <T> String getChoiceText(ComboBox<T> box) {
        T value = box.getValue();
        return value == null ? "" : box.getConverter() != null ? box.getConverter().toString(value) : value.toString();
    }

    // The position of a slider or progress in percent of the range, like on both platforms. A control with a value
    // string uses that instead. Empty for an indeterminate progress
    private static String getValueText(Node node) {
        if (node.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING) instanceof String words) {
            return words;
        }
        if (!(node.queryAccessibleAttribute(AccessibleAttribute.VALUE) instanceof Number number)
                || number.doubleValue() < 0 || isTrue(node, AccessibleAttribute.INDETERMINATE)) {
            return "";
        }
        double min = node.queryAccessibleAttribute(AccessibleAttribute.MIN_VALUE) instanceof Number low ? low.doubleValue() : 0;
        double max = node.queryAccessibleAttribute(AccessibleAttribute.MAX_VALUE) instanceof Number high ? high.doubleValue() : 1;
        double fraction = max > min ? (number.doubleValue() - min) / (max - min) : 0;
        return NumberFormat.getPercentInstance(Locale.getDefault(Locale.Category.FORMAT)).format(fraction);
    }

    // A word from Messages.properties of the host in the language of the default locale
    private static String getMessage(String key) {
        return ResourceBundle.getBundle("us.hebi.mobilefx.host.Messages").getString(key);
    }

    // The id stays with the node, even if the node leaves the scene and comes back
    static int getId(Node node) {
        if (node.getProperties().get(AccessibleTree.class) instanceof Integer id) {
            return id;
        }
        int id = ++lastId;
        node.getProperties().put(AccessibleTree.class, id);
        return id;
    }

    private static boolean isTrue(Node node, AccessibleAttribute attribute) {
        return Boolean.TRUE.equals(node.queryAccessibleAttribute(attribute));
    }

    private static String toStringOrEmpty(Object value) {
        return value == null ? "" : value.toString();
    }

    // Null if the bounds do not overlap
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
    private final Map<Integer, Element> elements = new HashMap<>(); // from the last build, by id
    private static int lastId;

}
