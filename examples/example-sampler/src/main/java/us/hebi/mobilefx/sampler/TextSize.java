package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.host.MobileFx;

/**
 * The text size that the look menu previews in place of the system's. It is one of five steps of each platform's
 * settings, the same step on either platform, or the system's own.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
enum TextSize {

    SYSTEM, SMALLEST, DEFAULT, LARGE, LARGER, LARGEST;

    String getLabel(MobileOs platform) {
        boolean ios = platform.isIos();
        return switch (this) {
            case SYSTEM -> "System";
            case SMALLEST -> ios ? "xSmall" : "80 %";
            case DEFAULT -> ios ? "Large" : "100 %";
            case LARGE -> ios ? "xxxLarge" : "130 %";
            case LARGER -> ios ? "AX1" : "150 %";
            case LARGEST -> ios ? "AX5" : "200 %";
        };
    }

    // on iOS the size of Body divided by 17, on Android the font scale
    double getScale(MobileOs platform) {
        boolean ios = platform.isIos();
        return switch (this) {
            case SYSTEM -> MobileFx.fontScaleProperty().get();
            case SMALLEST -> ios ? 14 / 17.0 : 0.8;
            case DEFAULT -> 1;
            case LARGE -> ios ? 23 / 17.0 : 1.3;
            case LARGER -> ios ? 28 / 17.0 : 1.5;
            case LARGEST -> ios ? 53 / 17.0 : 2;
        };
    }

    static ObjectProperty<TextSize> selectedProperty() {
        return selected;
    }

    /**
     * Passes the chosen step to the theme as the system's text size, once at the start
     */
    static void install() {
        binding = Bindings.createDoubleBinding(() -> selected.get().getScale(MobileTheme.getPlatform()),
                selected, MobileTheme.platformProperty(), MobileFx.fontScaleProperty());
        // replaces the launcher's, as a phone's settings would
        SystemServices.setSystemFontScale(binding);
    }

    private static final ObjectProperty<TextSize> selected = new SimpleObjectProperty<>(SYSTEM);
    private static DoubleBinding binding;

}
