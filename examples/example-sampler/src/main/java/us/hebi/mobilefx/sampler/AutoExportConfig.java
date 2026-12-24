package us.hebi.mobilefx.sampler;

/**
 * The name of the zip that the sampler exports the pages to at the start, if the phone image was built with one. See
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
