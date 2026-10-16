package us.hebi.mobile.ui.host;

import com.sun.javafx.tk.TKPulseListener;
import com.sun.javafx.tk.Toolkit;
import org.graalvm.nativeimage.c.function.CFunction;

/**
 * Presented frames and JavaFX's pulses per second in a label of the host over the app, a debug aid. The host
 * counts the presents at the native swap and shows both from its own timer, outside JavaFX, so the counter
 * never causes a pulse itself.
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
            Toolkit.getToolkit().addPostSceneTkPulseListener(PULSED);
        } else {
            Toolkit.getToolkit().removePostSceneTkPulseListener(PULSED);
        }
        frameCounter(on ? 1 : 0);
    }

    // mobile_jfx.c and mobile_jfx.m
    @CFunction("mobile_jfx_pulsed")
    private static native void pulsed();

    // mobile_jfx.c and mobile_jfx.m
    @CFunction("mobile_jfx_frame_counter")
    private static native void frameCounter(int on);

    private FrameCounter() {
    }

    // the toolkit keeps its listeners weakly
    private static final TKPulseListener PULSED = FrameCounter::pulsed;
    private static boolean shown;

}
