/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.stage.Window;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobileNatives;

/**
 * Presented frames and JavaFX's pulses per second in a label of the host over the app, a debug aid. The host
 * counts the presents at the native swap and shows both from its own timer, outside JavaFX, so the counter
 * never causes a pulse itself. The pulses are those of the first showing window's scene, so a second window, e.g. a
 * popup, does not count them twice.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class FrameCounter {

    // FX thread only
    static void show(boolean on) {
        if (on == shown) {
            return;
        }
        shown = on;
        if (on) {
            Window.getWindows().addListener(windowsChanged);
        } else {
            Window.getWindows().removeListener(windowsChanged);
        }
        count();
        frameCounter0(on ? 1 : 0);
    }

    // A window is added again whenever it shows, a new scene of a window is taken at the next change of the windows
    private static void count() {
        Scene scene = null;
        if (shown) {
            for (Window window : Window.getWindows()) {
                if (window.getScene() != null) {
                    scene = window.getScene();
                    break;
                }
            }
        }
        if (scene != counted) {
            if (counted != null) {
                counted.removePostLayoutPulseListener(PULSED);
            }
            if (scene != null) {
                scene.addPostLayoutPulseListener(PULSED);
            }
            counted = scene;
        }
    }

    private FrameCounter() {
    }

    private static final Runnable PULSED = FrameCounter::pulsed0;
    private static final ListChangeListener<Window> windowsChanged = change -> count();
    private static boolean shown;
    private static Scene counted;

    // ================== NATIVE SECTION ==================

    // From the FX thread
    private static void pulsed0() {
        MobileNatives.missing();
    }

    // From the FX thread
    private static void frameCounter0(int on) {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobilefx_host.c and ios/mobilefx_host.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(FrameCounter.class)
final class FrameCounterSubstitutions {

    @Substitute
    @CFunction("mobilefx_host_pulsed")
    private static native void pulsed0();

    @Substitute
    @CFunction("mobilefx_host_frame_counter")
    private static native void frameCounter0(int on);

}
