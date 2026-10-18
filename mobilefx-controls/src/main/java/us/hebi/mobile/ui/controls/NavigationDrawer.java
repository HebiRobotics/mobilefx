package us.hebi.mobile.ui.controls;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Material 3's modal navigation drawer: destinations in a {@link SideSheet} from the start edge, the
 * selected one on the pill. iOS has no drawer, but apps with more destinations than a tab bar holds use
 * one there too, so it is the same drawer with the rows of the iPad's sidebar. {@link Shell#setDrawer}
 * opens it from a menu button. A tap on an item ("item") selects it, closes the drawer and runs the
 * item's action. A screen reader sees the items as tabs. The title is a headline ("headline") above the
 * items, the content a node below them.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class NavigationDrawer extends SideSheet {

    public NavigationDrawer() {
        super(true);
        getStyleClass().add("navigation-drawer");
        var headline = new Label();
        headline.getStyleClass().addAll("headline", TextRole.SECTION.getStyleClass());
        headline.textProperty().bind(titleProperty());
        headline.managedProperty().bind(titleProperty().isNotEmpty());
        headline.visibleProperty().bind(headline.managedProperty());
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

    public NavigationDrawer addItem(String name, Icon icon, Runnable action) {
        var label = new Label(name);
        label.getStyleClass().add(TextRole.LABEL.getStyleClass());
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
        Gestures.install(item).onTap(() -> {
            setSelected(name);
            hide();
            action.run();
        });
        items.put(name, item);
        var body = getBody().getChildren();
        body.add(getContent() == null ? body.size() : body.indexOf(getContent()), item);
        return this;
    }

    /**
     * The name of the item that marks the current destination, null for none. Setting it runs no action, e.g. after
     * a tab changed.
     */
    public final StringProperty selectedProperty() {
        return selected;
    }

    public final String getSelected() {
        return selected.get();
    }

    public final void setSelected(String name) {
        selected.set(name);
    }

    private final Map<String, HBox> items = new LinkedHashMap<>();
    private final StringProperty selected = new SimpleStringProperty(this, "selected") {
        @Override
        protected void invalidated() {
            items.forEach((key, item) -> {
                item.pseudoClassStateChanged(SELECTED, key.equals(get()));
                item.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
            });
        }
    };

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
