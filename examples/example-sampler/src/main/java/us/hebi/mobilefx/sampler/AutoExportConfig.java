package us.hebi.mobilefx.sampler;

/**
 * The zip that the sampler exports its pages into at the start, when the phone image was built with it. See
 * {@link SamplerExport#startAutoExport}.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
final class AutoExportConfig {

    // a constant in the phone image, which initializes the class at build time (see the pom)
    static final String BUILT = System.getProperty("mobilefx.sampler.autoExport", "");

    private AutoExportConfig() {
    }

}
