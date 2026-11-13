package us.hebi.mobile.platform.internal;

import org.graalvm.nativeimage.hosted.Feature;
import org.graalvm.nativeimage.hosted.RuntimeSystemProperties;

/**
 * Carries the build's -Dmobile.app.name and -Dmobile.app.languages into the image's system properties, which a -D
 * of native-image does not reach on its own. The desktop's support directory is named after the first, the
 * texts' language comes from the second.
 * <p>
 * Named in --features, not API.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class MobileAppNameFeature implements Feature {

    @Override
    public void beforeAnalysis(BeforeAnalysisAccess access) {
        String name = System.getProperty("mobile.app.name");
        if (name != null) {
            RuntimeSystemProperties.register("mobile.app.name", name);
        }
        String languages = System.getProperty("mobile.app.languages");
        if (languages != null) {
            RuntimeSystemProperties.register("mobile.app.languages", languages);
        }
    }

}
