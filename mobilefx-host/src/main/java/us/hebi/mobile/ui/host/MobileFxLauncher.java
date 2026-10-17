package us.hebi.mobile.ui.host;

import javafx.application.Application;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;

/**
 * Starts a JavaFX application in a library the host app loaded. The host calls mobile_jfx_launch
 * on a thread of its own after the start, with the name of the Application subclass.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobileFxLauncher {

    /**
     * Sets up glass for the phone and blocks for the lifetime of the application
     */
    private static void launch(Class<? extends Application> applicationClass) {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            setAndroidProperties();
            AndroidStageBounds.watch();
            TextInput.watch();
            ScreenReader.watch();
        } else if (Platform.includedIn(Platform.IOS.class)) {
            setIosProperties();
            TextInput.watch();
            ScreenReader.watch();
        }
        Application.launch(applicationClass);
    }

    // 0 once the application exited, 1 when it could not be loaded or the launch threw
    @CEntryPoint(name = "mobile_jfx_launch")
    static int launch(IsolateThread thread, CCharPointer applicationClass) {
        String name = CTypeConversion.toJavaString(applicationClass);
        try {
            launch(Class.forName(name).asSubclass(Application.class));
            return 0;
        } catch (Throwable t) {
            System.err.println("Could not launch the JavaFX application " + name);
            t.printStackTrace();
            return 1;
        }
    }

    // Monocle renders into the host's ANativeWindow
    private static void setAndroidProperties() {
        // PlatformUtil.isAndroid, which also keeps it from counting as Linux, and MobileOs
        System.setProperty("javafx.platform", "android");
        // Glass picks no platform by itself when it is not Linux
        System.setProperty("glass.platform", "Monocle");
        // Skips the probes of the boards that come first in Monocle's default list
        System.setProperty("monocle.platform", "Android");
        // No window manager, Prism presents after the last window and offsets each one itself
        System.setProperty("use.egl", "true");
        // PlatformUtil.isEmbedded, read by Prism's texture settings and the skins' caching
        System.setProperty("com.sun.javafx.isEmbedded", "true");
        // Monocle's touch device registers later, until then controls would see no touch
        System.setProperty("com.sun.javafx.touch", "true");
        // Quantum recognizes these gestures from touches only when asked
        System.setProperty("com.sun.javafx.gestures.zoom", "true");
        System.setProperty("com.sun.javafx.gestures.rotate", "true");
        System.setProperty("com.sun.javafx.gestures.scroll", "true");
        // Monocle passes a move under this radius as stationary, 20 pixels by default
        System.setProperty("monocle.input.touchRadius", "1");
    }

    // Glass makes its own window in the host's scene and always reports touch
    private static void setIosProperties() {
        // MobileOs, JavaFX itself knows iOS from os.name
        System.setProperty("javafx.platform", "ios");
        // PlatformUtil.isEmbedded, read by Prism's texture settings and the skins' caching
        System.setProperty("com.sun.javafx.isEmbedded", "true");
        // Quantum recognizes these gestures from touches only when asked
        System.setProperty("com.sun.javafx.gestures.zoom", "true");
        System.setProperty("com.sun.javafx.gestures.rotate", "true");
        System.setProperty("com.sun.javafx.gestures.scroll", "true");
    }

    private MobileFxLauncher() {
    }

}
