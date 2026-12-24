package us.hebi.mobilefx.controls;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Holds more destinations than a tab bar can show. The drawer slides in from the start edge as a {@link SideSheet} and
 * has a row for each destination, with the selected row on a pill. {@link Shell#setDrawer} adds a menu button that
 * opens the drawer.
 * <p>
 * A tap on an item selects it, closes the drawer, and runs the action of the item. On a wide screen the shell shows the
 * items next to the pages instead, and they stay visible after a tap. On Android the items are on the navigation rail,
 * and on the iPad they are in a sidebar. Screen readers announce the items as tabs.
 * <p>
 * The title is a headline above the items, and the content is a node below them. On the rail the content is above the
 * items, see {@link Shell#drawerTileableProperty()}. The style classes are "item" and "headline".
 * <p>
 * Similar to the modal navigation drawer in Material 3 and to ModalWideNavigationRail with hideOnCollapse, which
 * replaces it in Compose. iOS has no drawer, but iOS apps with many destinations use one too. There the rows look like
 * the sidebar of the iPad.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class NavigationDrawer extends SideSheet {

    /**
     * An item of the drawer, created by {@link #addItem}
     */
    public static final class Item {

        private Item(String text, Icon icon, HBox node, Runnable action) {
            this.text = text;
            this.icon = icon;
            this.node = node;
            this.action = action;
            badge.addListener((obs, old, value) -> {
                placeBadge();
                node.setAccessibleText(IconButton.getTextWithBadge(text, value));
            });
        }

        public String getText() {
            return text;
        }

        public Icon getIcon() {
            return icon;
        }

        /**
         * The badge of the item, such as a count. Null shows no badge, an empty string shows a dot, and any other value
         * is shown as text. The badge can be bound to the {@link Shell.Tab#badgeProperty()} of a tab.
         * <p>
         * On Android the badge is at the icon, like on the navigation rail. On iOS it is at the trailing end of the
         * row, like the count in a sidebar row of the iPad.
         */
        public StringProperty badgeProperty() {
            return badge;
        }

        public String getBadge() {
            return badge.get();
        }

        public void setBadge(String value) {
            badge.set(value);
        }

        // On Material the badge is at the icon, as on the rail. On iOS it is at the end of the row. On Material the row
        // is only as wide as its icon and label, like the indicator of the rail.
        private void setMaterial(boolean material) {
            this.material = material;
            node.setMaxWidth(material ? Region.USE_PREF_SIZE : Double.MAX_VALUE);
            placeBadge();
        }

        private void placeBadge() {
            String value = badge.get();
            node.getChildren().remove(badgeNode);
            badgeNode = value == null ? null : material ? IconButton.createBadge(value) : value.isEmpty() ? createDot() : createCount(value);
            if (badgeNode != null) {
                node.getChildren().add(badgeNode);
            }
        }

        private static Label createDot() {
            var dot = IconButton.createBadge("");
            dot.setManaged(true);
            return dot;
        }

        private static Label createCount(String value) {
            var count = new Label(value);
            count.getStyleClass().addAll("badge", TextRole.LABEL_LARGE.getStyleClass());
            return count;
        }

        private final String text;
        private final Icon icon;
        private final HBox node;
        private final Runnable action;
        private final StringProperty badge = new SimpleStringProperty(this, "badge");
        private Label badgeNode;
        private boolean material;

    }

    public NavigationDrawer() {
        super(true);
        getStyleClass().add("navigation-drawer");
        motionProperty().addListener((obs, old, value) -> setMaterial(value.isAndroid()));
        var headline = new Label();
        headline.getStyleClass().addAll("headline", TextRole.TITLE_SMALL.getStyleClass());
        headline.textProperty().bind(titleProperty());
        Nodes.bindShown(headline, titleProperty().isNotEmpty());
        getBody().getChildren().add(headline);
        contentProperty().addListener((obs, old, node) -> {
            getContentHost().getChildren().remove(old);
            if (node != null) {
                getContentHost().getChildren().add(node);
            }
        });
    }

    /**
     * @param title a headline above the items, null for none
     */
    public NavigationDrawer(String title) {
        this();
        setTitle(title);
    }

    /**
     * Adds an item below the existing ones. The text comes before the icon, as in
     * {@link Shell#addTab(String, Icon, Page)}.
     */
    public Item addItem(String text, Icon icon, Runnable action) {
        var label = new Label(text);
        label.getStyleClass().add(TextRole.LABEL_LARGE.getStyleClass());
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        var item = new HBox(icon.create(), label) {
            // places a badge at the corner of the icon, since the row does not lay it out, as in IconButton
            @Override
            protected void layoutChildren() {
                super.layoutChildren();
                for (Node child : getChildren()) {
                    if (!child.isManaged() && child instanceof Label badge) {
                        IconButton.layoutBadge(badge, getChildren().getFirst());
                    }
                }
            }

            @Override
            public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                if (attribute == AccessibleAttribute.SELECTED) {
                    return getPseudoClassStates().contains(SELECTED);
                }
                return super.queryAccessibleAttribute(attribute, parameters);
            }

            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!Gestures.fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        item.getStyleClass().add("item");
        item.setId("drawer-" + text.toLowerCase());
        item.setAccessibleRole(AccessibleRole.TAB_ITEM);
        item.setAccessibleText(text);
        var handle = new Item(text, icon, item, action);
        handle.setMaterial(material);
        Gestures.install(item).onTap(() -> activate(handle));
        items.add(handle);
        var body = getBody().getChildren();
        int content = body.indexOf(getContent());
        body.add(content < 0 ? body.size() : content, item);
        return handle;
    }

    /**
     * The items from top to bottom. The list is read-only, see {@link #addItem}.
     */
    public final ObservableList<Item> getItems() {
        return readOnlyItems;
    }

    /**
     * The item of the current destination, null for none
     */
    public final ReadOnlyObjectProperty<Item> selectedItemProperty() {
        return selectedItem.getReadOnlyProperty();
    }

    public final Item getSelectedItem() {
        return selectedItem.get();
    }

    /**
     * Marks an item as the current destination without running its action, e.g., after the app switched to another tab.
     * Null clears the selection.
     */
    public void select(Item item) {
        selectedItem.set(item);
    }

    // a tap on the item, also on the rail that shows the items in the shell
    void activate(Item item) {
        select(item);
        hide();
        item.action.run();
    }

    // Moves the content to the host while the items are on the rail of the shell. Null moves it back below the items.
    void setContentHost(Pane host) {
        contentHost = host;
        var node = getContent();
        if (node != null && node.getParent() != getContentHost()) {
            getContentHost().getChildren().add(node);
        }
    }

    private Pane getContentHost() {
        return contentHost != null ? contentHost : getBody();
    }

    // follows the platform of the stylesheet, see Item.setMaterial
    private void setMaterial(boolean material) {
        if (material != this.material) {
            this.material = material;
            for (Item item : items) {
                item.setMaterial(material);
            }
        }
    }

    private final ObservableList<Item> items = FXCollections.observableArrayList();
    private boolean material;
    private Pane contentHost;
    private final ObservableList<Item> readOnlyItems = FXCollections.unmodifiableObservableList(items);
    private final ReadOnlyObjectWrapper<Item> selectedItem = new ReadOnlyObjectWrapper<>(this, "selectedItem") {
        @Override
        protected void invalidated() {
            for (Item item : items) {
                item.node.pseudoClassStateChanged(SELECTED, item == get());
                item.node.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
            }
        }
    };

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
