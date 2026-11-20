package us.hebi.mobilefx.sampler;

/**
 * Whether the sampler was started or its phone image built with -Dmobilefx.sampler.mode=dev, which adds the tools
 * of the tests and the device scripts: the test pages, the logs, the CSS reload, the auto export and the launch page.
 * Off in a store build.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class DevMode {

    // a constant in the phone image, which initializes the class at build time (see the pom)
    static final boolean ON = "dev".equalsIgnoreCase(System.getProperty("mobilefx.sampler.mode", ""));

    private DevMode() {
    }

}
