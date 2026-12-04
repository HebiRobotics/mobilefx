package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.scene.control.ToggleButton;
import javafx.scene.effect.Effect;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * FilterChip as Material 3's filter chip. iOS has no chips, so on iOS it is a capsule token. It is a compact on/off
 * filter, such as one of several categories in a row above a list. A ToggleButton with the style class "chip", on
 * Android with the check ("check") in front while selected. A chip without the check is setGraphic(null), as
 * Compose's FilterChip without a leading icon. {@link AssistChip} and {@link InputChip} are the chips that are
 * buttons.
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
        // cached while the theme gives it a shadow (elevated), as the card. A chip cached by the app stays cached.
        effectProperty().addListener((obs, old, value) -> cacheShadow(value));
    }

    public FilterChip(String text) {
        this();
        setText(text);
    }

    /**
     * Fires the action alone while selectedProperty is bound, as Compose's FilterChip(selected, onClick)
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
