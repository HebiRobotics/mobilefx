package us.hebi.mobile.ui.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * FloatingActionButton as Material 3's FAB, on iOS, which has no FAB, the last button of the top bar: the main
 * action of a page, e.g. a new recording. A Button with the style class "fab" with the ripple of Android's buttons,
 * medium or large by {@link #sizeProperty()}, extended with a label, and small, which Material 3 Expressive
 * deprecates. On iOS a {@link Shell} shows the action in the top bar, with the text as its title after the icon.
 * A screen reader says the label, or the icon's text unless the app sets the accessible text. On a
 * {@link Page} the shell controls its visibility.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class FloatingActionButton extends Button {

    /**
     * Material 3's sizes, each but REGULAR also a style class
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Size {SMALL, REGULAR, MEDIUM, LARGE}

    /**
     * Extended while it has a text, the label after the icon
     */
    public FloatingActionButton() {
        getStyleClass().add("fab");
        icon.addListener((obs, old, value) -> setGraphic(value == null ? null : value.create()));
        size.addListener((obs, old, value) -> {
            if (old != null) {
                getStyleClass().remove(old.name().toLowerCase());
            }
            if (value != null && value != Size.REGULAR) {
                getStyleClass().add(value.name().toLowerCase());
            }
        });
        textProperty().addListener((obs, old, text) -> {
            if (isEmpty(text)) {
                getStyleClass().remove("extended");
            } else if (!getStyleClass().contains("extended")) {
                getStyleClass().add("extended");
            }
        });
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        setCache(true);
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
     * REGULAR by default, SMALL is deprecated by Material 3 Expressive
     */
    public final ObjectProperty<Size> sizeProperty() {
        return size;
    }

    public final Size getSize() {
        return size.get();
    }

    public final void setSize(Size value) {
        size.set(value);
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

    // the same action as an icon button for the top bar or the toolbar on iOS, while the FAB has a text a bar item with
    // it as the title after the icon, as SwiftUI's toolbar Label with titleAndIcon
    IconButton toolbarButton() {
        if (toolbarButton == null) {
            var title = new Label();
            title.getStyleClass().addAll("title", TextRole.BODY.getStyleClass());
            title.textProperty().bind(textProperty());
            title.visibleProperty().bind(textProperty().isNotEmpty());
            title.managedProperty().bind(title.visibleProperty());
            title.setMinWidth(Region.USE_PREF_SIZE);
            toolbarButton = new IconButton(null, this::fire) {
                @Override
                protected double computePrefWidth(double height) {
                    if (!title.isManaged()) {
                        return super.computePrefWidth(height);
                    }
                    var icon = icon();
                    double iconWidth = icon == null ? 0 : icon.prefWidth(-1) + title.getGraphicTextGap();
                    return snappedLeftInset() + iconWidth + title.prefWidth(-1) + snappedRightInset();
                }

                @Override
                protected void layoutChildren() {
                    if (!title.isManaged()) {
                        super.layoutChildren();
                        return;
                    }
                    double x = snappedLeftInset();
                    double y = snappedTopInset();
                    double height = getHeight() - y - snappedBottomInset();
                    var icon = icon();
                    if (icon != null) {
                        double iconWidth = icon.prefWidth(-1);
                        layoutInArea(icon, x, y, iconWidth, height, 0, HPos.LEFT, VPos.CENTER);
                        x += iconWidth + title.getGraphicTextGap();
                    }
                    layoutInArea(title, x, y, title.prefWidth(-1), height, 0, HPos.LEFT, VPos.CENTER);
                }

                private Node icon() {
                    var first = getChildren().getFirst();
                    return first == title ? null : first;
                }
            };
            toolbarButton.getChildren().add(title);
            toolbarButton.getStyleClass().add("fab-action");
            InvalidationListener titled = obs -> toolbarButton.pseudoClassStateChanged(TITLED, title.isVisible());
            title.visibleProperty().addListener(titled);
            titled.invalidated(null);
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
    private final ObjectProperty<Size> size = new SimpleObjectProperty<>(this, "size", Size.REGULAR);
    private IconButton toolbarButton;
    private FloatingActionButton railButton;

    private static final PseudoClass TITLED = PseudoClass.getPseudoClass("titled");

}
