package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.scene.control.ToggleButton;
import javafx.scene.effect.Effect;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * A compact on/off filter, such as one of several categories in a row above a list. It is a ToggleButton with the style
 * class "chip". On Android a selected chip shows a check mark ("check") in front of the text, and setGraphic(null)
 * removes it.
 * <p>
 * {@link AssistChip} and {@link InputChip} are the chips that work as buttons.
 * <p>
 * Similar to the filter chip of Material 3. iOS has no chips, so there it looks like a capsule token.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class FilterChip extends ToggleButton {

    public FilterChip() {
        getStyleClass().addAll("chip", TextRole.CHIP.getStyleClass());
        var check = Icons.CHECK.create();
        check.getStyleClass().add("check");
        setGraphic(check);
        // Cached while the theme gives it a shadow (elevated), the same as a card. A chip that the app caches stays
        // cached.
        effectProperty().addListener((obs, old, value) -> cacheShadow(value));
    }

    public FilterChip(String text) {
        this();
        setText(text);
    }

    /**
     * Toggles the chip and fires the action. If selectedProperty is bound, only the action fires. Similar to
     * FilterChip(selected, onClick) in Compose.
     */
    @Override
    public void fire() {
        if (!selectedProperty().isBound()) {
            super.fire();
        } else if (!isDisabled()) {
            fireEvent(new ActionEvent());
        }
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

}
