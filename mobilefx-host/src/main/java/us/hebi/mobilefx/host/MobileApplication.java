package us.hebi.mobilefx.host;

import javafx.geometry.Dimension2D;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Shell;

/**
 * An app that runs on Android, iOS, and the desktop. It is started by
 * {@link MobileFxLauncher#launch(MobileApplication, String[])} from the main method of the app. The app fills a
 * {@link MobileRoot} and never sees the stage or the scene. On the phones the theme is connected to the settings, the
 * keyboard, the back action, and the app state of the system.
 * <p>
 * On the desktop the root is shown in a window with the {@link #getDesktopSize()} and the {@link #getDesktopTitle()}. The
 * safe area of a phone can be previewed with {@code -Dmobilefx.safeArea=iphone}, {@code android-tall}, or
 * {@code top,right,bottom,left} in scene px.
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
     * Left the background, once per return, and not before the app was active once. On iOS before the app is active
     * again
     */
    default void onForeground() {
    }

    /**
     * Takes input again after being inactive or in the background, not at the start
     */
    default void onActive() {
    }

    /**
     * Stopped taking input while visible: a call, Control Center, and on the way to the background. Not before the
     * app was active once
     */
    default void onInactive() {
    }

    /**
     * Went to the background, the place to save the app's state. The system may end the app from there without stop().
     * Not before the app was active once, so an app sent home before that gets no call
     */
    default void onBackground() {
    }

    /**
     * A clean exit only, e.g. the desktop's window closed. A phone may never call it
     */
    default void stop() {
    }

    /**
     * Android's system back as MobilePlatform's back handler, on the FX thread. Returns true if the app went back
     * itself, otherwise the app goes to the background. By default an open popup window of JavaFX closes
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
    default Dimension2D getDesktopSize() {
        return new Dimension2D(420, 900);
    }

    /**
     * The window's title on the desktop, the app class's simple name by default (empty for an anonymous class)
     */
    default String getDesktopTitle() {
        return getClass().getSimpleName();
    }

}
