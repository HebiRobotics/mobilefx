package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Label;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Short status label in a tinted box, such as a temperature warning in a device row.
 * <p>
 * Neither UIKit nor Compose has a control for this. The badge in Material 3 is something else, which is a dot or a
 * count on an icon.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Tag extends Label {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Kind {OK, WARNING, ERROR, MUTED}

    public Tag() {
        getStyleClass().addAll("tag", TextRole.BADGE.getStyleClass());
        kind.addListener((obs, old, value) -> {
            if (old != null) {
                getStyleClass().remove(old.name().toLowerCase());
            }
            if (value != null) {
                getStyleClass().add(value.name().toLowerCase());
            }
        });
    }

    public Tag(Kind kind, String text) {
        this();
        setText(text);
        setKind(kind);
    }

    /**
     * The kind sets the tint and is also added as a style class. Null for no tint.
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
