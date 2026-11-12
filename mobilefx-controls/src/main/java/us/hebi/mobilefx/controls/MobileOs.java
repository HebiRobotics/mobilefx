package us.hebi.mobilefx.controls;

import java.util.Locale;

/**
 * The system the app runs on, from the javafx.platform property that the mobile ports of JavaFX
 * set before the toolkit starts. The desktop plays one of the phones, Android unless
 * -Dmobilefx.controls.platform=ios, so tests and the sampler can run either on the JVM.
 * <p>
 * Code that asks which phone it is has four calls for four questions. {@code MobileTheme.getPlatform()} is the theme,
 * for words, icons and which native behavior the look follows, and changes with a live switch. {@code -mobile-motion}
 * ({@code Motion.Scheme}) is the same per node, so a subtree can move the other way. {@code current()} is the real
 * system and never follows a switch, for what the OS does, such as handing over touch samples uncoalesced.
 * {@code MobilePlatform.isIos()} of the host is that question in code that never runs on the desktop.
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
     * -Dmobilefx.controls.platform=ios, so an app's CSS for .root:android applies there too.
     */
    public static MobileOs family() {
        var os = current();
        if (os != DESKTOP) {
            return os;
        }
        return "ios".equalsIgnoreCase(System.getProperty(PLATFORM_PROPERTY)) ? IOS : ANDROID;
    }

    public static final String PLATFORM_PROPERTY = "mobilefx.controls.platform";

}
