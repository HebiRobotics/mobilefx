package us.hebi.mobilefx.controls;

import java.util.Locale;

/**
 * The system that the app runs on. The mobile versions of JavaFX set the javafx.platform property before the toolkit
 * starts. On the desktop the look follows Android by default, or iOS with -Dmobilefx.style=ios, so tests and the
 * sampler can run either one on the JVM.
 * <p>
 * There are several ways to get the platform:
 * <ul>
 * <li>{@code MobileTheme.getPlatform()} is the platform of the theme. It is meant for texts, icons, and behavior that
 * belong to the look. It changes if the app switches the theme at runtime.</li>
 * <li>{@code -mobile-motion} ({@code Motion.Style}) is the same for a single node, so a part of the scene can use the
 * motion of the other platform.</li>
 * <li>{@code current()} is the real system and does not change with the theme. It is meant for things that depend on
 * the OS, such as passing on all touch samples.</li>
 * <li>{@code MobilePlatform.isIos()} in mobilefx-platform is also the real system, for code that never runs on the
 * desktop</li>
 * </ul>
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
     * The platform that the look and the motion of the controls follow by default, IOS or ANDROID. On the desktop this
     * is ANDROID unless -Dmobilefx.style=ios is set, so CSS rules for .root:android also apply there.
     */
    public static MobileOs getDefaultPlatform() {
        var os = current();
        if (os != DESKTOP) {
            return os;
        }
        return "ios".equalsIgnoreCase(System.getProperty(STYLE_PROPERTY)) ? IOS : ANDROID;
    }

    /**
     * Whether this is iOS. The desktop is neither iOS nor Android.
     */
    public boolean isIos() {
        return this == IOS;
    }

    /**
     * Whether this is Android. The desktop is neither iOS nor Android.
     */
    public boolean isAndroid() {
        return this == ANDROID;
    }

    public static final String STYLE_PROPERTY = "mobilefx.style";

}
