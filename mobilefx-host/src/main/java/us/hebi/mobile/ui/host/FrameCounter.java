package us.hebi.mobile.ui.host;

import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.stage.Window;
import org.graalvm.nativeimage.c.function.CFunction;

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
        frameCounter(on ? 1 : 0);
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

    // mobile_jfx.c and mobile_jfx.m
    @CFunction("mobile_jfx_pulsed")
    private static native void pulsed();

    // mobile_jfx.c and mobile_jfx.m
    @CFunction("mobile_jfx_frame_counter")
    private static native void frameCounter(int on);

    private FrameCounter() {
    }

    private static final Runnable PULSED = FrameCounter::pulsed;
    private static final ListChangeListener<Window> windowsChanged = change -> count();
    private static boolean shown;
    private static Scene counted;

}
