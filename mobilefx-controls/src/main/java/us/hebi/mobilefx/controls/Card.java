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
 * A surface that groups related content (style class "card"). The kind is filled by default, or it can be outlined or
 * elevated, which are also style classes.
 * <p>
 * Similar to the cards of Material 3. On iOS it looks like the rounded surface of an inset grouped section.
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
        // In an uncached viewport, a shadow would be rendered offscreen on every frame. So the card is cached while the
        // theme gives it a shadow. A card that the app caches stays cached.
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
     * The kind of card. OUTLINED and ELEVATED add the style class "outlined" or "elevated". The default is FILLED.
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
     * Called on a tap and when a screen reader activates the card. A card with a handler is a button with press
     * feedback. Similar to Card(onClick) in Compose.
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
        if (value == (gestures != null)) {
            return;
        }
        if (value) {
            gestures = Gestures.install(this).onAfterTap(() -> fireEvent(new ActionEvent()));
            setAccessibleRole(AccessibleRole.BUTTON);
        } else {
            gestures.uninstall();
            gestures = null;
            setAccessibleRole(AccessibleRole.PARENT);
        }
    }

    // the cache is off while CacheSuspension suspends it
    void cacheShadow(Effect effect) {
        boolean cache = effect != null && !CacheSuspension.isSuspended(this);
        if (cache && !isCache()) {
            setCache(true);
            cachedShadow = true;
        } else if (!cache && cachedShadow) {
            setCache(false);
            cachedShadow = false;
        }
    }

    private boolean cachedShadow;
    private Gestures gestures;

}
