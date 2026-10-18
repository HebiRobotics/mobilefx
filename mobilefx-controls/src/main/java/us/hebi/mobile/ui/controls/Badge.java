package us.hebi.mobile.ui.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Label;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Badge, an invented control that neither platform ships: a short status label in a tinted box, e.g. a
 * temperature warning in a device row. Material 3's badge is the dot or count on an icon instead
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Badge extends Label {

    @Reachable(condition = MobileFXML.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Kind {OK, WARNING, ERROR, MUTED}

    public Badge() {
        getStyleClass().addAll("badge", TextRole.BADGE.getStyleClass());
        kind.addListener((obs, old, value) -> {
            if (old != null) {
                getStyleClass().remove(old.name().toLowerCase());
            }
            if (value != null) {
                getStyleClass().add(value.name().toLowerCase());
            }
        });
    }

    public Badge(Kind kind, String text) {
        this();
        setText(text);
        setKind(kind);
    }

    /**
     * The tint, also a style class, null for none
     */
    public final ObjectProperty<Kind> kindProperty() {
        return kind;
    }

    public final Kind getKind() {
        return kind.get();
    }

    public final void setKind(Kind value) {
        kind.set(value);
    }

    private final ObjectProperty<Kind> kind = new SimpleObjectProperty<>(this, "kind");

}
