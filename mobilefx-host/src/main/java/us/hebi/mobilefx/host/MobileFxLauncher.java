/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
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
 * Starts a JavaFX application in a library the host app loaded. The host calls mobilefx_host_launch
 * on a thread of its own after the start, with the name of the app's main class, the image's.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobileFxLauncher {

    /**
     * Launches the app from its main on every OS, blocks for the lifetime of the application. The default locale
     * becomes the app's language of -Dmobile.app.languages for the phone's, English when it declares none
     */
    public static void launch(MobileApplication app, String[] args) {
        AppLanguages.setDefaultLocale();
        HostApplication.app = app;
        HostApplication.systemSettings = HostBridge::setSystemSettings;
        GtkTouch.prepare();
        if (DesktopKeyboard.isEnabled()) {
            HostBridge.setSystemKeyboard();
            TextInput.watch();
        }
        Application.launch(HostApplication.class, args);
    }

    /**
     * Sets up glass for the phone, then runs the main class's main, which blocks for the lifetime of the application
     */
    private static void launch(Class<?> mainClass) throws ReflectiveOperationException {
        if (MobilePlatform.isAndroid()) {
            setAndroidProperties();
            AndroidStageBounds.watch();
            TextInput.watch();
            ScreenReader.watch();
        } else if (MobilePlatform.isIos()) {
            setIosProperties();
            TextInput.watch();
            ScreenReader.watch();
        }
        // MobileLinkFeature registers the image's main class and its main
        mainClass.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
    }

    // 0 once the application exited, 1 when it could not be loaded or the launch threw. Not an overload of
    // launch, whose callers would need the types of the image's API on their class path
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
        // MonocleGLDrawable clears to transparent instead of black after the swap, for the native views below
        System.setProperty("com.sun.javafx.transparentFramebuffer", "true");
        // Text above the limit, 80 device px by default, is filled as paths every frame, M3's display sizes pass it at 3x
        if (System.getProperty("prism.fontSizeLimit") == null) {
            System.setProperty("prism.fontSizeLimit", "200");
        }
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
        // Text above the limit, 80 device px by default, is filled as paths every frame, large titles pass it at 3x
        if (System.getProperty("prism.fontSizeLimit") == null) {
            System.setProperty("prism.fontSizeLimit", "200");
        }
    }

    private MobileFxLauncher() {
    }

}
