package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.layout.Region;

/**
 * Creates the dimmed background (scrim) behind an overlay. The overlay sets the size.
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
     * Creates a scrim that screen readers see as a button, because they can't tap outside of the overlay. Similar to
     * "Dismiss popup" over the dimming view in UIKit.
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
