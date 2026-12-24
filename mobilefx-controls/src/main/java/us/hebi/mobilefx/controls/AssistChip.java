package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Button;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * A compact button for a suggested action, such as "Add to calendar" below a message. It has an icon before the text
 * and the style classes "chip" and "assist". A tap runs the action, and unlike a {@link FilterChip} it can't be
 * selected.
 * <p>
 * Similar to the outlined assist chip of Material 3. Without an icon it is the suggestion chip, which has the same
 * outline and height. iOS has no chips, so there it is a plain capsule button.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class AssistChip extends Button {

    public AssistChip() {
        getStyleClass().addAll("chip", "assist", TextRole.CHIP.getStyleClass());
        icon.addListener((obs, old, value) -> setGraphic(value == null ? null : value.create()));
    }

    public AssistChip(Icon icon, String text, Runnable action) {
        this();
        setIcon(icon);
        setText(text);
        setOnAction(event -> action.run());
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

    private final ObjectProperty<Icon> icon = new SimpleObjectProperty<>(this, "icon");

}
