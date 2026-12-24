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
 * Shows the presented frames and the JavaFX pulses per second in a label over the app, as a debug aid. The host counts
 * the presents at the native swap and updates the label from a native timer, so the counter never causes a pulse
 * itself. The pulses are counted for the scene of the first showing window, so a second window, e.g., a popup, does not
 * count them twice.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class FrameCounter {

    // FX thread only
    static void setVisible(boolean on) {
        if (on == shown) {
            return;
        }
        shown = on;
        if (on) {
            Window.getWindows().addListener(windowsChanged);
        } else {
            Window.getWindows().removeListener(windowsChanged);
        }
        moveListenerToFirstScene();
        frameCounter0(on ? 1 : 0);
    }

    // Window.getWindows() adds a window each time it shows. If a window gets a new scene, the listener only moves to it
    // once another window opens or closes
    private static void moveListenerToFirstScene() {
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
    private static final ListChangeListener<Window> windowsChanged = change -> moveListenerToFirstScene();
    private static boolean shown;
    private static Scene counted;

    // ================== NATIVE SECTION ==================

    // From the FX thread
    private static void pulsed0() {
        MobileNatives.requireLinked();
    }

    // From the FX thread
    private static void frameCounter0(int on) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobilefx_host.c and ios/mobilefx_host.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(FrameCounter.class)
final class FrameCounterSubstitutions {

    @Substitute
    @CFunction("mobilefx_host_count_pulse")
    private static native void pulsed0();

    @Substitute
    @CFunction("mobilefx_host_set_frame_counter_visible")
    private static native void frameCounter0(int on);

}
