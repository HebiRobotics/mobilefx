package us.hebi.mobile.platform.internal;

import org.graalvm.nativeimage.hosted.Feature;
import org.graalvm.nativeimage.hosted.RuntimeSystemProperties;

/**
 * Copies properties of the build into the system properties of the image, since a -D of native-image does not get there
 * by itself:
 * <ul>
 * <li>-Dmobile.app.name: the name of the support directory on the desktop
 * <li>-Dmobile.app.languages: the languages of the texts
 * <li>-Dmobile.app.appStoreId: the App Store page for MobileStore
 * <li>the four -Dmobile.push.firebase.*: the Firebase project of MobilePush on Android
 * </ul>
 * <p>
 * Not API. Enabled with --features.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class MobileBuildPropertiesFeature implements Feature {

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

    // the Firebase project for MobilePush on Android
    private static final String[] FIREBASE = {"mobile.push.firebase.applicationId", "mobile.push.firebase.apiKey",
            "mobile.push.firebase.projectId", "mobile.push.firebase.senderId"};

}
