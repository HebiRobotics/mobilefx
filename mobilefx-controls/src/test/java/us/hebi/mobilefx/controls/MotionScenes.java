package us.hebi.mobilefx.controls;

import javafx.scene.Scene;

/**
 * Sets the motion of a scene like MobileTheme does, through the package-private pseudo-classes
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MotionScenes {

    /**
     * Sets the reduced motion preference and :motion-reduced, :motion-cross-fade, or :motion-off on the root for the
     * level. SYSTEM is not supported. Has to be called on the FX thread.
     */
    public static void setAnimations(Scene scene, MobileTheme.Animations level) {
        scene.getPreferences().setReducedMotion(level != MobileTheme.Animations.FULL);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_REDUCED, level == MobileTheme.Animations.REDUCED
                || level == MobileTheme.Animations.CROSS_FADE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_CROSS_FADE, level == MobileTheme.Animations.CROSS_FADE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_OFF, level == MobileTheme.Animations.OFF);
    }

    /**
     * Sets :motion-standard, :motion-expressive, or :motion-views on the root for the motion scheme of Android. The
     * stylesheet turns them into -mobile-motion-scheme. Has to be called on the FX thread.
     */
    public static void setAndroidMotion(Scene scene, MobileTheme.AndroidMotion scheme) {
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_STANDARD, scheme == MobileTheme.AndroidMotion.STANDARD);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_EXPRESSIVE, scheme == MobileTheme.AndroidMotion.EXPRESSIVE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_VIEWS, scheme == MobileTheme.AndroidMotion.VIEWS);
    }

}
