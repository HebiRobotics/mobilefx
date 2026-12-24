package us.hebi.mobilefx.controls;

/**
 * Enables the use of the controls in FXML files in a native image. An app that does not call
 * {@link #enableReflection()} does not contain the reflection metadata of the controls.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public final class MobileFxml {

    /**
     * Has to be called once by apps that load the controls from FXML in a native image, for example in main or start.
     * It has no effect on the JVM.
     */
    public static void enableReflection() {
        enabled = true;
    }

    private MobileFxml() {
    }

    // native-image inlines an empty method before the analysis, so the field access keeps the class reachable
    private static volatile boolean enabled;

}
