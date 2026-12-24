package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.layout.Region;

/**
 * The dimming region behind an overlay, sized by the overlay to itself
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class Scrims {

    static Region create(Runnable onTap) {
        var scrim = new Region();
        scrim.getStyleClass().add("scrim");
        Gestures.installUnstyled(scrim).onTap(onTap);
        return scrim;
    }

    /**
     * UIKit's "Dismiss popup" over the dimming view, as a screen reader cannot tap outside
     */
    static Region createWithDismissButton(Runnable onTap) {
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
        scrim.setAccessibleText(Messages.get("popup.dismiss"));
        Gestures.installUnstyled(scrim).onTap(onTap);
        return scrim;
    }

    private Scrims() {
    }

}
