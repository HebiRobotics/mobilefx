package us.hebi.mobile.ui.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * EmptyState as UIContentUnavailableConfiguration, which Compose has no component for: a centered icon, title and
 * one line of explanation for a screen with nothing to show yet
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class EmptyState extends VBox {

    public EmptyState() {
        getStyleClass().add("empty-state");
        titleLabel.getStyleClass().addAll("title", TextRole.DISPLAY.getStyleClass());
        textLabel.getStyleClass().add("text");
        textLabel.setWrapText(true);
        getChildren().addAll(titleLabel, textLabel);
        icon.addListener((obs, old, value) -> {
            if (old != null) {
                getChildren().remove(0);
            }
            if (value != null) {
                getChildren().add(0, value.create());
            }
        });
    }

    public EmptyState(Icon icon, String title, String text) {
        this();
        setIcon(icon);
        setTitle(title);
        setText(text);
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

    public final StringProperty titleProperty() {
        return titleLabel.textProperty();
    }

    public final String getTitle() {
        return titleLabel.getText();
    }

    public final void setTitle(String value) {
        titleLabel.setText(value);
    }

    /**
     * The explanation under the title
     */
    public final StringProperty textProperty() {
        return textLabel.textProperty();
    }

    public final String getText() {
        return textLabel.getText();
    }

    public final void setText(String value) {
        textLabel.setText(value);
    }

    private final ObjectProperty<Icon> icon = new SimpleObjectProperty<>(this, "icon");
    private final Label titleLabel = new Label();
    private final Label textLabel = new Label();

}
