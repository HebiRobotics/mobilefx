package us.hebi.mobilefx.controls;

/**
 * The condition of the controls' reflection metadata for FXML in a native image, so an app without FXML
 * carries none of it
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public final class MobileFxml {

    /**
     * An app that loads the controls from FXML in a native image calls this once, for example in main or start. On
     * the JVM it does nothing.
     */
    public static void enableReflection() {
        enabled = true;
    }

    private MobileFxml() {
    }

    // native-image inlines an empty method before the analysis, so the field access keeps the class reachable
    private static volatile boolean enabled;

}
