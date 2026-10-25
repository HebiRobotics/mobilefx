package us.hebi.mobile.ui.controls;

import javafx.scene.control.ToggleButton;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * FilterChip as Material 3's filter chip, a capsule token on iOS, which has no chips: a compact on/off filter, e.g.
 * one of several categories in a row above a list. A ToggleButton with the style class "chip", on Android with the
 * check ("check") in front while selected. Any ToggleButton with the class looks the
 * same, without the check. {@link AssistChip} and {@link InputChip} are the chips that are buttons.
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
        // cached while the theme gives it a shadow (elevated), as the card
        effectProperty().addListener((obs, old, value) -> setCache(value != null));
    }

    public FilterChip(String text) {
        this();
        setText(text);
    }

}
