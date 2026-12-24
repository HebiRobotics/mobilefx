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
 * IconButton as Material 3's icon button and UIButton with an image: a 48x48 touch target around a 24x24 icon, such
 * as back, the bulb in a row, or the app bar actions. A screen reader reads the icon's text unless the app sets the
 * accessible text.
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
     * An action that gets the button, for example as the source of an {@link ActionSheet} or a {@link BottomSheet}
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
     * Shown at the icon's top trailing corner as Compose's BadgedBox: null for none, "" for a dot, else the text,
     * such as a count formatted by the app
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
     * Whether a tap flips {@link #selectedProperty()} before the action, as Compose's IconToggleButton. Also sets the
     * pseudo-class :toggle, under which the style class filled has Compose's unselected container.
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
     * The pseudo-class :selected, with the icon in the tint. The style classes filled, tonal, and outlined are
     * Compose's variants.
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
     * Called by a tap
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
     * Flips a toggle and fires its action as a tap does, as ButtonBase.fire. A bound selectedProperty belongs to the
     * model and stays, and only the action fires, as with Compose's IconToggleButton(checked, onCheckedChange).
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

    // The badge's bottom leading corner on the icon's top trailing corner, then moved by its translate from the
    // stylesheet, as BadgedBox's offsets. Laid out from the left, which mirrors with the parent under RTL.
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
