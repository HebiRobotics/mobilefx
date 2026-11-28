/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import javafx.geometry.Dimension2D;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Shell;

/**
 * An app with one {@link MobileRoot} as its scene's root and the theme wired to the phone's settings, keyboard,
 * back and app state, started by {@link MobileFxLauncher#launch(MobileApplication, String[])} from the app's main.
 * On the desktop it gets the theme only and the root in a window of {@link #desktopSize()} and
 * {@link #desktopTitle()}, and with {@code -Dmobilefx.safeArea=iphone}, {@code android-tall} or {@code top,right,bottom,left} in
 * scene px a phone's safe area. The app never sees the stage or the scene.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public interface MobileApplication {

    /**
     * Fills the root before the window shows, e.g. with {@code root.setContent(content)}. The root is in its scene
     * already. The content keeps out of the system's bars itself, e.g.
     * {@code content.paddingProperty().bind(MobileFx.safeAreaProperty())}.
     */
    void start(MobileRoot root);

    /**
     * Left the background, once per return. On iOS before the app is active again
     */
    default void foreground() {
    }

    /**
     * Takes input again after being inactive or in the background, not at the start
     */
    default void active() {
    }

    /**
     * Stopped taking input while visible: a call, Control Center, and on the way to the background
     */
    default void inactive() {
    }

    /**
     * Went to the background, the place to save the app's state. The system may end the app from there without stop()
     */
    default void background() {
    }

    /**
     * A clean exit only, e.g. the desktop's window closed. A phone may never call it
     */
    default void stop() {
    }

    /**
     * Android's system back as MobilePlatform's back handler, on the FX thread, true if the app went back itself.
     * Without, the app goes to the background. By default an open popup window of JavaFX closes
     * ({@link MobileTheme#hidePopup}), else the root's last overlay, else its topmost full-screen content goes back
     * ({@link MobileRoot#back}), else the root's shell.
     * On the desktop Escape calls it, unless a focused control took the key's press
     */
    default boolean back(MobileRoot root) {
        return root.getScene() != null && MobileTheme.hidePopup(root.getScene().getWindow())
                || root.back() || root.lookup(".shell") instanceof Shell shell && shell.back();
    }

    /**
     * The window's size on the desktop, a phone's by default
     */
    default Dimension2D desktopSize() {
        return new Dimension2D(420, 900);
    }

    /**
     * The window's title on the desktop, the app class's simple name by default (empty for an anonymous class)
     */
    default String desktopTitle() {
        return getClass().getSimpleName();
    }

}
