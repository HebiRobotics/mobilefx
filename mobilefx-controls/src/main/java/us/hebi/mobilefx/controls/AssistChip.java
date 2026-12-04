package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Button;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * AssistChip as Material 3's outlined assist chip. iOS has no chips, so on iOS it is a plain capsule button. It is a
 * compact suggested action with an icon before the text, such as "Add to calendar" under a message. A Button with the
 * style classes "chip" and "assist". Unlike {@link FilterChip} it has no selection, and a tap runs the action. Without
 * an icon it is Material 3's suggestion chip, which has the same outline and height.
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
