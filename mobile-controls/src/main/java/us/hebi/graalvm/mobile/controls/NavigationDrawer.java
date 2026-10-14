package us.hebi.graalvm.mobile.controls;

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
 * item's action. A screen reader sees the items as tabs.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class NavigationDrawer extends SideSheet {

    public NavigationDrawer() {
        this(null);
    }

    /**
     * @param title a headline above the items, null for none
     */
    public NavigationDrawer(String title) {
        super(true);
        getStyleClass().add("navigation-drawer");
        if (title != null) {
            var headline = new Label(title);
            headline.getStyleClass().add("headline");
            getBody().getChildren().add(headline);
        }
    }

    public NavigationDrawer addItem(String name, Icon icon, Runnable action) {
        var item = new HBox(icon.create(), new Label(name)) {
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
            close();
            action.run();
        });
        items.put(name, item);
        getBody().getChildren().add(item);
        return this;
    }

    /**
     * Marks the item as the current destination without running its action, e.g. after a tab changed
     *
     * @param name null for none
     */
    public void setSelected(String name) {
        selected = name;
        items.forEach((key, item) -> {
            item.pseudoClassStateChanged(SELECTED, key.equals(name));
            item.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
        });
    }

    public String getSelected() {
        return selected;
    }

    private final Map<String, HBox> items = new LinkedHashMap<>();
    private String selected;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
