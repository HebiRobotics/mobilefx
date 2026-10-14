package us.hebi.graalvm.mobile.controls;

/**
 * The condition of the controls' reflection metadata for FXML in a native image, so an app without FXML
 * carries none of it
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public final class MobileFXML {

    /**
     * An app that loads the controls from FXML in a native image calls this once, e.g. in main or start. On the
     * JVM it does nothing.
     */
    public static void enableReflection() {
        enabled = true;
    }

    private MobileFXML() {
    }

    // native-image inlines an empty method before the analysis, the field access keeps the class reachable
    private static volatile boolean enabled;

}
