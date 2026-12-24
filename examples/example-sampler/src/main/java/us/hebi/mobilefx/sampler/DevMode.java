package us.hebi.mobilefx.sampler;

/**
 * Dev mode of the sampler, which is on if the app was started or the phone image was built with
 * -Dmobilefx.sampler.mode=dev. It adds the tools for the tests and the device scripts: the test pages, the logs, the
 * CSS reload, the auto export, and the launch page. Store builds have it off.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class DevMode {

    // a constant in the phone image, which initializes the class at build time (see the pom)
    static final boolean ON = "dev".equalsIgnoreCase(System.getProperty("mobilefx.sampler.mode", ""));

    // git archive replaces this with the commit (export-subst, see .gitattributes). The device builds start from such
    // an archive.
    private static final String COMMIT = "$Format:%h$";

    /**
     * The commit that the sampler was built from, or "a checkout" if it was not built from a git archive
     */
    static String getCommit() {
        return COMMIT.startsWith("$") ? "a checkout" : COMMIT;
    }

    private DevMode() {
    }

}
