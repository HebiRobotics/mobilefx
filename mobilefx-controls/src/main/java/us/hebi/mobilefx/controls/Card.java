package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.effect.Effect;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Locale;

/**
 * Card as Material 3's filled, outlined and elevated cards, on iOS the rounded surface of a grouped inset section,
 * with the style class card. The kind is the style class outlined or elevated, none for filled.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Card extends VBox {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Kind {FILLED, OUTLINED, ELEVATED}

    public Card() {
        getStyleClass().add("card");
        // cached while the theme gives it a shadow, which would otherwise render offscreen every frame in an uncached viewport.
        // A card the app caches stays cached.
        effectProperty().addListener((obs, old, value) -> cacheShadow(value));
    }

    public Card(Node... children) {
        this();
        getChildren().addAll(children);
    }

    public Card(Kind kind, Node... children) {
        this(children);
        setKind(kind);
    }

    /**
     * The style class outlined or elevated, FILLED by default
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

    private final ObjectProperty<Kind> kind = new SimpleObjectProperty<>(this, "kind", Kind.FILLED) {
        private Kind old = Kind.FILLED;

        @Override
        protected void invalidated() {
            getStyleClass().remove(old.name().toLowerCase(Locale.ROOT));
            old = get() == null ? Kind.FILLED : get();
            if (old != Kind.FILLED) {
                getStyleClass().add(old.name().toLowerCase(Locale.ROOT));
            }
        }
    };

    /**
     * Fires on a tap and for a screen reader's FIRE. A card with a handler is a button with press feedback, as
     * Compose's Card(onClick)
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

    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>(this, "onAction") {
        @Override
        protected void invalidated() {
            setEventHandler(ActionEvent.ACTION, get());
            setTappable(get() != null);
        }
    };

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (!Gestures.fire(this, action)) {
            super.executeAccessibleAction(action, parameters);
        }
    }

    // tappable while it has a handler
    private void setTappable(boolean value) {
        if (gestures == null) {
            if (!value) {
                return;
            }
            gestures = Gestures.install(this);
        } else if (!value) {
            getStyleClass().remove(Gestures.TAPPABLE);
        } else if (!getStyleClass().contains(Gestures.TAPPABLE)) {
            getStyleClass().add(Gestures.TAPPABLE);
        }
        gestures.afterTap(value ? () -> fireEvent(new ActionEvent()) : null);
        setAccessibleRole(value ? AccessibleRole.BUTTON : AccessibleRole.PARENT);
    }

    private void cacheShadow(Effect effect) {
        if (effect != null && !isCache()) {
            setCache(true);
            cachedShadow = true;
        } else if (effect == null && cachedShadow) {
            setCache(false);
            cachedShadow = false;
        }
    }

    private boolean cachedShadow;
    private Gestures gestures;

}
