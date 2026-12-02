package us.hebi.mobile.platform.internal;

import org.graalvm.nativeimage.hosted.Feature;
import org.graalvm.nativeimage.hosted.RuntimeSystemProperties;

/**
 * Carries the build's -Dmobile.app.name, -Dmobile.app.languages, -Dmobile.app.appStoreId and the four
 * -Dmobile.push.firebase.* into the image's system properties, which a -D of native-image does not reach on its own.
 * The desktop's support directory is named after the first, the texts' language comes from the second, MobileStore's
 * App Store page from the third, MobilePush's Firebase project on Android from the others.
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
        String appStoreId = System.getProperty("mobile.app.appStoreId");
        if (appStoreId != null) {
            RuntimeSystemProperties.register("mobile.app.appStoreId", appStoreId);
        }
        for (String firebase : FIREBASE) {
            String value = System.getProperty(firebase);
            if (value != null) {
                RuntimeSystemProperties.register(firebase, value);
            }
        }
    }

    // MobilePush's Firebase project on Android
    private static final String[] FIREBASE = {"mobile.push.firebase.applicationId", "mobile.push.firebase.apiKey",
            "mobile.push.firebase.projectId", "mobile.push.firebase.senderId"};

}
