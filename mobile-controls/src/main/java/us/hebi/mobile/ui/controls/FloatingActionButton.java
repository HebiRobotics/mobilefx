package us.hebi.mobile.ui.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.AccessibleAttribute;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The main action of a page, e.g. a new recording. A Button with the style class "fab": Material 3's
 * FAB with the ripple of Android's buttons, medium, large or extended with a label by style class, and small,
 * which Material 3 Expressive deprecates. iOS has no FAB, so a {@link Shell} shows the action as the last
 * button of the top bar there instead.
 * A screen reader says the label, or the icon's text unless the app sets the accessible text. On a
 * {@link Page} the shell controls its visibility.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class FloatingActionButton extends Button {

    /**
     * Extended while it has a text, the label after the icon
     */
    public FloatingActionButton() {
        getStyleClass().add("fab");
        icon.addListener((obs, old, value) -> setGraphic(value == null ? null : value.create()));
        textProperty().addListener((obs, old, text) -> {
            if (isEmpty(text)) {
                getStyleClass().remove("extended");
            } else if (!getStyleClass().contains("extended")) {
                getStyleClass().add("extended");
            }
        });
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    }

    public FloatingActionButton(Icon icon, Runnable action) {
        this(icon, null, action);
    }

    /**
     * The extended FAB, the label after the icon
     */
    public FloatingActionButton(Icon icon, String text, Runnable action) {
        this();
        setIcon(icon);
        setText(text == null ? "" : text);
        setOnAction(event -> action.run());
    }

    /**
     * Adds a style class, medium or large for the other sizes (small is deprecated by Material 3 Expressive)
     */
    public FloatingActionButton withStyle(String styleClass) {
        getStyleClass().add(styleClass);
        return this;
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

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT && getAccessibleText() == null && isEmpty(getText()) && getIcon() != null) {
            return getIcon().getText();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    // the same action as a plain icon button, for the top bar or the toolbar on iOS
    IconButton toolbarButton() {
        if (toolbarButton == null) {
            toolbarButton = new IconButton(null, this::fire);
            toolbarButton.getStyleClass().add("fab-action");
            toolbarButton.iconProperty().bind(iconProperty());
            toolbarButton.disableProperty().bind(disableProperty());
            toolbarButton.accessibleTextProperty().bind(Bindings.createStringBinding(() -> {
                String text = getAccessibleText() != null ? getAccessibleText() : getText();
                return isEmpty(text) && getIcon() != null ? getIcon().getText() : text;
            }, accessibleTextProperty(), textProperty(), iconProperty()));
        }
        return toolbarButton;
    }

    // the same action as a FAB without a label, for the navigation rail on Android
    FloatingActionButton railButton() {
        if (railButton == null) {
            railButton = new FloatingActionButton(null, this::fire);
            railButton.iconProperty().bind(iconProperty());
            railButton.disableProperty().bind(disableProperty());
            railButton.accessibleTextProperty().bind(toolbarButton().accessibleTextProperty());
        }
        return railButton;
    }

    private static boolean isEmpty(String text) {
        return text == null || text.isEmpty();
    }

    private final ObjectProperty<Icon> icon = new SimpleObjectProperty<>(this, "icon");
    private IconButton toolbarButton;
    private FloatingActionButton railButton;

}
