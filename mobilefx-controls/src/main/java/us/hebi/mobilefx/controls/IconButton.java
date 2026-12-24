package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * A button that only shows a 24x24 icon inside of a larger touch target, such as the back button or the actions of an
 * app bar. The touch target is 48x48 on Android and 44x44 on iOS. Screen readers read the text of the icon unless the
 * app sets the accessible text.
 * <p>
 * Similar to the icon button of Material 3 and to a UIButton with an image.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class IconButton extends StackPane {

    public IconButton() {
        getStyleClass().add("icon-button");
        setAccessibleRole(AccessibleRole.BUTTON);
        icon.addListener((obs, old, value) -> {
            getChildren().remove(iconNode);
            iconNode = value == null ? null : value.create();
            if (iconNode != null) {
                getChildren().add(0, iconNode);
            }
        });
        badge.addListener((obs, old, value) -> {
            getChildren().remove(badgeLabel);
            badgeLabel = value == null ? null : createBadge(value);
            if (badgeLabel != null) {
                getChildren().add(badgeLabel);
            }
        });
        Gestures.install(this).onTap(this::fire);
    }

    public IconButton(Icon icon, Runnable action) {
        this();
        Objects.requireNonNull(action, "action");
        setIcon(icon);
        setOnAction(event -> action.run());
    }

    /**
     * Creates a button whose action gets the button as a parameter, for example as the source of an {@link ActionSheet}
     * or a {@link BottomSheet}
     */
    public IconButton(Icon icon, Consumer<IconButton> action) {
        this();
        Objects.requireNonNull(action, "action");
        setIcon(icon);
        setOnAction(event -> action.accept(this));
    }

    public final ObjectProperty<Icon> iconProperty() {
        return icon;
    }

    public final Icon getIcon() {
        return icon.get();
    }

    public final void setIcon(Icon value) {
        icon.set(value);
    }

    /**
     * The badge at the top trailing corner of the icon. It shows the text, such as a count that was formatted by the
     * app. An empty text shows a dot, and null removes the badge. Similar to BadgedBox in Compose.
     */
    public final StringProperty badgeProperty() {
        return badge;
    }

    public final String getBadge() {
        return badge.get();
    }

    public final void setBadge(String value) {
        badge.set(value);
    }

    /**
     * Whether a tap toggles {@link #selectedProperty()} before the action runs. This also sets the pseudo-class
     * :toggle, so a button with the style class filled gets the unselected container of Compose while it is not
     * selected. Similar to IconToggleButton in Compose.
     */
    public final BooleanProperty toggleableProperty() {
        return toggleable;
    }

    public final boolean isToggleable() {
        return toggleable.get();
    }

    public final void setToggleable(boolean value) {
        toggleable.set(value);
    }

    /**
     * Whether the button is selected. This sets the pseudo-class :selected, which shows the icon in the tint color. The
     * style classes filled, tonal, and outlined select the other variants from Compose.
     */
    public final BooleanProperty selectedProperty() {
        return selected;
    }

    public final boolean isSelected() {
        return selected.get();
    }

    public final void setSelected(boolean value) {
        selected.set(value);
    }

    /**
     * Called on a tap
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    /**
     * Does the same as a tap: a toggle changes the selection, and then the action fires. If selectedProperty is bound,
     * it belongs to the model and only the action fires. Similar to ButtonBase.fire in JavaFX and to
     * IconToggleButton(checked, onCheckedChange) in Compose.
     */
    public void fire() {
        if (isToggleable() && !selected.isBound()) {
            setSelected(!isSelected());
        }
        fireEvent(new ActionEvent(this, this));
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        if (badgeLabel != null && iconNode != null) {
            layoutBadge(badgeLabel, iconNode);
        }
    }

    // creates the badge for a tab or an icon button. The parent places it with layoutBadge.
    static Label createBadge(String value) {
        var label = new Label(value);
        if (value.isEmpty()) {
            label.getStyleClass().setAll("badge-dot");
        } else {
            label.getStyleClass().setAll("badge-count", TextRole.COUNT.getStyleClass());
        }
        label.setManaged(false);
        label.setMouseTransparent(true);
        return label;
    }

    // Places the bottom leading corner of the badge on the top trailing corner of the icon. The translate from the
    // stylesheet then moves it, like the offsets of BadgedBox. The layout starts from the left and is mirrored with the
    // parent under RTL.
    static void layoutBadge(Label badge, Node icon) {
        badge.autosize();
        var box = icon.getLayoutBounds();
        badge.relocate(icon.getLayoutX() + box.getMaxX(), icon.getLayoutY() + box.getMinY() - badge.getHeight());
    }

    // the text that a screen reader reads for an item with a badge
    static String getTextWithBadge(String text, String badge) {
        if (badge == null) {
            return text;
        }
        return text + ", " + (badge.isEmpty() ? Messages.get("badge.dot", MobileTheme.getPlatform().isIos()) : badge);
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT) {
            String text = getAccessibleText() != null ? getAccessibleText() : getIcon() != null ? getIcon().getText() : null;
            if (text != null) {
                return getTextWithBadge(text, getBadge());
            }
        }
        if (attribute == AccessibleAttribute.SELECTED && isToggleable()) {
            return isSelected();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (!Gestures.fire(this, action)) {
            super.executeAccessibleAction(action, parameters);
        }
    }

    private final ObjectProperty<Icon> icon = new SimpleObjectProperty<>(this, "icon");
    private final StringProperty badge = new SimpleStringProperty(this, "badge");
    private Node iconNode;
    private Label badgeLabel;
    private final BooleanProperty toggleable = new SimpleBooleanProperty(this, "toggleable") {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(TOGGLE, get());
        }
    };
    private final BooleanProperty selected = new SimpleBooleanProperty(this, "selected") {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(SELECTED, get());
            notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
        }
    };
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new ObjectPropertyBase<>() {
        @Override
        protected void invalidated() {
            setEventHandler(ActionEvent.ACTION, get());
        }

        @Override
        public Object getBean() {
            return IconButton.this;
        }

        @Override
        public String getName() {
            return "onAction";
        }
    };

    private static final PseudoClass TOGGLE = PseudoClass.getPseudoClass("toggle");
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
