package us.hebi.mobile.ui.controls;

import java.util.Locale;

/**
 * The system the app runs on, from the javafx.platform property that the mobile ports of JavaFX
 * set before the toolkit starts. The desktop plays one of the phones, Android unless
 * -Dmobile.controls.platform=ios, so tests and the sampler can run either on the JVM.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public enum MobileOs {

    IOS, ANDROID, DESKTOP;

    public static MobileOs current() {
        String platform = System.getProperty("javafx.platform", "desktop").toLowerCase(Locale.ROOT);
        if (platform.contains("android")) {
            return ANDROID;
        } else if (platform.contains("ios")) {
            return IOS;
        }
        return DESKTOP;
    }

    /**
     * The phone whose look and motion the controls follow, IOS or ANDROID. On the desktop it is Android unless
     * -Dmobile.controls.platform=ios, so an app's CSS for .root:android applies there too.
     */
    public static MobileOs family() {
        var os = current();
        if (os != DESKTOP) {
            return os;
        }
        return "ios".equalsIgnoreCase(System.getProperty(PLATFORM_PROPERTY)) ? IOS : ANDROID;
    }

    public static final String PLATFORM_PROPERTY = "mobile.controls.platform";

}
