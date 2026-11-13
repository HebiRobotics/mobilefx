package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.layout.Region;

/**
 * The dimming region behind an overlay, which the overlay sizes to itself
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class Scrim {

    static Region create(Runnable onTap) {
        var scrim = new Region();
        scrim.getStyleClass().add("scrim");
        Gestures.area(scrim).onTap(onTap);
        return scrim;
    }

    /**
     * UIKit's "Dismiss popup" over the dimming view, a screen reader cannot tap outside
     */
    static Region dismissing(Runnable onTap) {
        var scrim = new Region() {
            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!Gestures.fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        scrim.getStyleClass().add("scrim");
        scrim.setAccessibleRole(AccessibleRole.BUTTON);
        scrim.setAccessibleText(Strings.get("popup.dismiss"));
        Gestures.area(scrim).onTap(onTap);
        return scrim;
    }

    private Scrim() {
    }

}
