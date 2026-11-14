package us.hebi.mobilefx.controls;

import javafx.scene.Scene;

/**
 * A scene's motion settings as MobileTheme leaves them, through its package-private pseudo-classes
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MotionScenes {

    /**
     * The scene as MobileTheme leaves it for the level, any but SYSTEM, without the theme's other changes: the reduced
     * motion preference and :motion-reduced, :motion-cross-fade or :motion-off on its root. On the FX thread.
     */
    public static void setAnimations(Scene scene, MobileTheme.Animations level) {
        scene.getPreferences().setReducedMotion(level != MobileTheme.Animations.FULL);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_REDUCED, level == MobileTheme.Animations.REDUCED
                || level == MobileTheme.Animations.CROSS_FADE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_CROSS_FADE, level == MobileTheme.Animations.CROSS_FADE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_OFF, level == MobileTheme.Animations.OFF);
    }

    /**
     * The scene as MobileTheme leaves it for Android's motion scheme: :motion-standard, :motion-expressive or
     * :motion-views on its root, and through them -mobile-motion-scheme. On the FX thread.
     */
    public static void setAndroidMotion(Scene scene, MobileTheme.AndroidMotion scheme) {
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_STANDARD, scheme == MobileTheme.AndroidMotion.STANDARD);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_EXPRESSIVE, scheme == MobileTheme.AndroidMotion.EXPRESSIVE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_VIEWS, scheme == MobileTheme.AndroidMotion.VIEWS);
    }

}
