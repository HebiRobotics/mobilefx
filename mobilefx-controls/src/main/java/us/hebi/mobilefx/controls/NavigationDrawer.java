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
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Material 3's modal navigation drawer: destinations in a {@link SideSheet} from the start edge, the
 * selected one on the pill. iOS has no drawer, but apps with more destinations than a tab bar holds use
 * one there too, so it is the same drawer with the rows of the iPad's sidebar. {@link Shell#setDrawer}
 * opens it from a menu button. A tap on an item ("item") selects it, closes the drawer and runs the
 * item's action, as a tap on a {@link Shell.Tab} does. On a wide screen the shell tiles it beside the pages as
 * Material's permanent drawer and the iPad's tab sidebar, where a tap keeps it. A screen reader sees the items as tabs. The title is a headline ("headline") above the
 * items, the content a node below them.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class NavigationDrawer extends SideSheet {

    /**
     * An item of the drawer, which {@link #addItem} returns
     */
    public static final class Item {

        private Item(String name, Icon icon, HBox node) {
            this.name = name;
            this.icon = icon;
            this.node = node;
            badge.addListener((obs, old, value) -> {
                node.getChildren().remove(badgeNode);
                badgeNode = value == null ? null : value.isEmpty() ? dot() : count(value);
                if (badgeNode != null) {
                    node.getChildren().add(badgeNode);
                }
                node.setAccessibleText(IconButton.withBadge(name, value));
            });
        }

        public String getName() {
            return name;
        }

        public Icon getIcon() {
            return icon;
        }

        /**
         * A badge at the item's trailing end as NavigationDrawerItem's badge and the count of an iPad sidebar row, e.g.
         * bound to the tab's {@link Shell.Tab#badgeProperty()}: null for none, "" for a dot, else the text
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

        private static Label dot() {
            var dot = IconButton.badge("");
            dot.setManaged(true);
            return dot;
        }

        private static Label count(String value) {
            var count = new Label(value);
            count.getStyleClass().addAll("badge", TextRole.LABEL_LARGE.getStyleClass());
            return count;
        }

        private final String name;
        private final Icon icon;
        private final HBox node;
        private final StringProperty badge = new SimpleStringProperty(this, "badge");
        private Label badgeNode;

    }

    public NavigationDrawer() {
        super(true);
        getStyleClass().add("navigation-drawer");
        var headline = new Label();
        headline.getStyleClass().addAll("headline", TextRole.TITLE_SMALL.getStyleClass());
        headline.textProperty().bind(titleProperty());
        Nodes.bindShown(headline, titleProperty().isNotEmpty());
        getBody().getChildren().add(headline);
        contentProperty().addListener((obs, old, node) -> {
            getBody().getChildren().remove(old);
            if (node != null) {
                getBody().getChildren().add(node);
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
     * Adds an item after the others, above the content
     */
    public Item addItem(String name, Icon icon, Runnable action) {
        var label = new Label(name);
        label.getStyleClass().add(TextRole.LABEL_LARGE.getStyleClass());
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        var item = new HBox(icon.create(), label) {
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
        item.setId("drawer-" + name.toLowerCase());
        item.setAccessibleRole(AccessibleRole.TAB_ITEM);
        item.setAccessibleText(name);
        item.setMaxWidth(Double.MAX_VALUE);
        var handle = new Item(name, icon, item);
        Gestures.target(item).onTap(() -> {
            select(handle);
            hide();
            action.run();
        });
        items.add(handle);
        var body = getBody().getChildren();
        body.add(getContent() == null ? body.size() : body.indexOf(getContent()), item);
        return handle;
    }

    /**
     * The items in their order
     */
    public final ObservableList<Item> getItems() {
        return readOnlyItems;
    }

    /**
     * The item that marks the current destination, null for none
     */
    public final ReadOnlyObjectProperty<Item> selectedItemProperty() {
        return selectedItem.getReadOnlyProperty();
    }

    public final Item getSelectedItem() {
        return selectedItem.get();
    }

    /**
     * Marks the current destination without running its action, e.g. after a tab changed, null for none
     */
    public void select(Item item) {
        selectedItem.set(item);
    }

    private final ObservableList<Item> items = FXCollections.observableArrayList();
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
