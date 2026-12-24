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
 * Material 3's modal navigation drawer as Compose's replacement for it, ModalWideNavigationRail with hideOnCollapse.
 * It shows destinations in a {@link SideSheet} from the start edge as the expanded rail's rows, the selected one on
 * the pill. iOS has no drawer, but iOS apps with more destinations than a tab bar holds use one too. So on iOS it is
 * the same drawer with the rows of the iPad's sidebar. {@link Shell#setDrawer} opens it from a menu button.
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
     * An item of the drawer, which {@link #addItem} returns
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
         * A badge at the item's trailing end as NavigationDrawerItem's badge and the count of an iPad sidebar row, such
         * as bound to the tab's {@link Shell.Tab#badgeProperty()}. Null for none, "" for a dot, otherwise the text.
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

        // Material's at the icon, as on the rail. iOS's at the end of the row. On Material the row hugs its icon and
        // label, as the rail's indicator does.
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
     * Adds an item after the others, above the content. The text comes before the icon, as in
     * {@link Shell#addTab(String, Icon, Page)}.
     */
    public Item addItem(String text, Icon icon, Runnable action) {
        var label = new Label(text);
        label.getStyleClass().add(TextRole.LABEL_LARGE.getStyleClass());
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        var item = new HBox(icon.create(), label) {
            // a badge out of the row at the icon's corner, as IconButton's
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
     * Marks the current destination without running its action, such as after a tab changed. Null for none.
     */
    public void select(Item item) {
        selectedItem.set(item);
    }

    // an item's tap, also on the rail that shows the items in the shell
    void activate(Item item) {
        select(item);
        hide();
        item.action.run();
    }

    // The content in the shell's rail while the items are on the rail. Back below the items for null.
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

    // its stylesheet's platform, see Item.setMaterial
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
