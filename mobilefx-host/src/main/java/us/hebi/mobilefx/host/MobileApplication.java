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
     * Fills the root before the window shows, e.g., with {@code root.setContent(content)}. The root is already in the
     * scene.
     * <p>
     * The content has to stay clear of the system bars. {@link Shell} does this automatically. Other content can use
     * {@code content.paddingProperty().bind(MobileFx.safeAreaProperty())}.
     */
    void start(MobileRoot root);

    /**
     * Called once each time the app returns from the background, but not before the app was active for the first time.
     * On iOS this happens before the app is active again.
     */
    default void onForeground() {
    }

    /**
     * Called when the app takes input again after it was inactive or in the background. Not called at the start.
     */
    default void onActive() {
    }

    /**
     * Called when the app stops taking input but is still visible, such as during a call, for the Control Center, or on
     * the way to the background. Not called before the app was active for the first time.
     */
    default void onInactive() {
    }

    /**
     * Called when the app goes to the background. This is the place to save the state of the app, because the system
     * may end the app without calling {@link #stop()}. Not called before the app was active for the first time, e.g.,
     * if the user leaves the app during the launch.
     */
    default void onBackground() {
    }

    /**
     * Called only for a clean exit, e.g., after the desktop window was closed. A phone may never call this.
     */
    default void stop() {
    }

    /**
     * Called on the FX thread for the back action on Android. On the desktop the Escape key calls this as well, unless
     * the focused control consumes the key press.
     * <p>
     * The default goes back in the first of these that has something to close:
     * <ol>
     * <li>An open popup window of JavaFX, see {@link MobileTheme#hidePopup}</li>
     * <li>The last overlay of the root or the topmost full-screen content, see {@link MobileRoot#back}</li>
     * <li>The shell in the root</li>
     * </ol>
     *
     * @return true if the app went back, otherwise Android moves the app to the background
     */
    default boolean back(MobileRoot root) {
        return root.getScene() != null && MobileTheme.hidePopup(root.getScene().getWindow())
                || root.back() || root.lookup(".shell") instanceof Shell shell && shell.back();
    }

    /**
     * The size of the window on the desktop. The default is the size of a phone.
     */
    default Dimension2D getDesktopSize() {
        return new Dimension2D(420, 900);
    }

    /**
     * The title of the window on the desktop. The default is the simple name of the app class, which is empty for an
     * anonymous class.
     */
    default String getDesktopTitle() {
        return getClass().getSimpleName();
    }

}
