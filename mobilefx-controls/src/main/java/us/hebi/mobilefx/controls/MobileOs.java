package us.hebi.mobilefx.controls;

import java.util.Locale;

/**
 * The system the app runs on, from the javafx.platform property set by the mobile ports of JavaFX before the toolkit
 * starts. The desktop plays one of the phones, Android unless -Dmobilefx.style=ios, so tests and the sampler can run
 * either on the JVM.
 * <p>
 * Code that asks which phone it is has four calls for four questions. {@code MobileTheme.getPlatform()} is the theme.
 * It decides words, icons, and which native behavior the look follows, and changes with a live switch.
 * {@code -mobile-motion} ({@code Motion.Style}) is the same per node, so a subtree can move the other way.
 * {@code current()} is the real system and never follows a switch. It is for what the OS does, such as passing touch
 * samples uncoalesced. {@code MobilePlatform.isIos()} of the host asks the same in code that never runs on the
 * desktop.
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
     * -Dmobilefx.style=ios, so an app's CSS for .root:android applies there too.
     */
    public static MobileOs getDefaultPlatform() {
        var os = current();
        if (os != DESKTOP) {
            return os;
        }
        return "ios".equalsIgnoreCase(System.getProperty(STYLE_PROPERTY)) ? IOS : ANDROID;
    }

    /**
     * Whether it is iOS. The desktop is neither iOS nor Android
     */
    public boolean isIos() {
        return this == IOS;
    }

    /**
     * Whether it is Android. The desktop is neither iOS nor Android
     */
    public boolean isAndroid() {
        return this == ANDROID;
    }

    public static final String STYLE_PROPERTY = "mobilefx.style";

}
