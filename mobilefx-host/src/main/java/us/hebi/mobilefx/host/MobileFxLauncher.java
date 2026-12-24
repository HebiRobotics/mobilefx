package us.hebi.mobilefx.host;

import javafx.application.Application;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.internal.AppLanguages;
import us.hebi.mobilefx.host.internal.HostApplication;
import us.hebi.mobilefx.host.internal.gtk.GtkTouch;

/**
 * Starts a {@link MobileApplication} on Android, iOS, and the desktop.
 * <p>
 * On the phones the host loads the library and starts it. The host then calls mobilefx_host_launch on a separate thread
 * with the name of the main class in the image. This runs the main method of the app.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobileFxLauncher {

    /**
     * Launches the app from the main method on every OS, and blocks for the lifetime of the application.
     * <p>
     * The default locale is the language of the app. It is picked from the languages in -Dmobile.app.languages to match
     * the languages of the user. If the app does not declare any languages, it is English.
     */
    public static void launch(MobileApplication app, String[] args) {
        // on a phone, mobile_platform_init sets it before a background handler runs
        if (!MobilePlatform.isMobile()) {
            AppLanguages.setDefaultLocale();
        }
        HostApplication.app = app;
        HostApplication.systemSettings = HostBridge::setSystemSettings;
        GtkTouch.setTouchProperties();
        if (DesktopKeyboard.isEnabled()) {
            HostBridge.setSystemKeyboard();
            TextInput.install();
        }
        Application.launch(HostApplication.class, args);
    }

    /**
     * Sets up glass for the phone and calls the main method of the class, which blocks for the lifetime of the
     * application
     */
    private static void launch(Class<?> mainClass) throws ReflectiveOperationException {
        if (MobilePlatform.isAndroid()) {
            setAndroidProperties();
            AndroidStageBounds.install();
            TextInput.install();
            ScreenReader.install();
        } else if (MobilePlatform.isIos()) {
            setIosProperties();
            TextInput.install();
            ScreenReader.install();
        }
        // MobileLinkFeature registers the main class of the image and the main method
        mainClass.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
    }

    // Returns 0 once the application exited, and 1 if it could not be loaded or the launch threw. This is not an
    // overload of launch, because callers would then need the types of the image API on the class path
    @CEntryPoint(name = "mobilefx_host_launch")
    static int launchByName(IsolateThread thread, CCharPointer mainClass) {
        String name = CTypeConversion.toJavaString(mainClass);
        try {
            launch(Class.forName(name));
            return 0;
        } catch (Throwable t) {
            System.getLogger("mobilefx-host").log(System.Logger.Level.ERROR, "could not launch the JavaFX application " + name, t);
            return 1;
        }
    }

    // Monocle renders into the ANativeWindow of the host
    private static void setAndroidProperties() {
        // Read by PlatformUtil.isAndroid and MobileOs. It also keeps PlatformUtil from counting Android as Linux
        System.setProperty("javafx.platform", "android");
        // Glass does not pick a platform by itself if the OS is not Linux
        System.setProperty("glass.platform", "Monocle");
        // Skips the probes of the boards that come first in the default list of Monocle
        System.setProperty("monocle.platform", "Android");
        // No window manager, so Prism presents after the last window and offsets each one itself
        System.setProperty("use.egl", "true");
        // PlatformUtil.isEmbedded, read by the texture settings of Prism and the caching in the skins
        System.setProperty("com.sun.javafx.isEmbedded", "true");
        // The touch device of Monocle registers later, and until then controls would see no touch
        System.setProperty("com.sun.javafx.touch", "true");
        // Quantum recognizes these gestures from touches only when asked
        System.setProperty("com.sun.javafx.gestures.zoom", "true");
        System.setProperty("com.sun.javafx.gestures.rotate", "true");
        System.setProperty("com.sun.javafx.gestures.scroll", "true");
        // Monocle passes a move under this radius as stationary, 20 pixels by default
        System.setProperty("monocle.input.touchRadius", "1");
        // MonocleGLDrawable clears to transparent instead of black after the swap, for the native views below
        System.setProperty("com.sun.javafx.transparentFramebuffer", "true");
        // Text above the limit, 80 device px by default, is filled as paths every frame. The display sizes of M3 pass
        // it at 3x
        if (System.getProperty("prism.fontSizeLimit") == null) {
            System.setProperty("prism.fontSizeLimit", "200");
        }
    }

    // Glass makes its window in the scene of the host and always reports touch
    private static void setIosProperties() {
        // Read by MobileOs. JavaFX itself detects iOS from os.name
        System.setProperty("javafx.platform", "ios");
        // PlatformUtil.isEmbedded, read by the texture settings of Prism and the caching in the skins
        System.setProperty("com.sun.javafx.isEmbedded", "true");
        // Quantum recognizes these gestures from touches only when asked
        System.setProperty("com.sun.javafx.gestures.zoom", "true");
        System.setProperty("com.sun.javafx.gestures.rotate", "true");
        System.setProperty("com.sun.javafx.gestures.scroll", "true");
        // Text above the limit, 80 device px by default, is filled as paths every frame. Large titles pass it at 3x
        if (System.getProperty("prism.fontSizeLimit") == null) {
            System.setProperty("prism.fontSizeLimit", "200");
        }
    }

    private MobileFxLauncher() {
    }

}
