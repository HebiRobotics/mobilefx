/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;

/**
 * Pulses JavaFX once per frame of the display, from the Choreographer of FxActivity. Monocle has no vsync
 * timer, so quantum pulsed from a 60 Hz timer and again after each frame it rendered, which alternated
 * 4 and 12 ms apart on a 120 Hz display and moved animations in uneven steps. With a refresh period
 * quantum takes the system's vsync, starts its timer without a period and sends no pulses of its own.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
@Platforms(Platform.ANDROID.class)
final class AndroidVsync {

    // From quantum's timer, under its lock
    static void start(Runnable pulse) {
        AndroidVsync.pulse = pulse;
        resume();
    }

    static void pause() {
        if (running) {
            running = false;
            frames(0);
        }
    }

    static void resume() {
        if (!running && pulse != null) {
            running = true;
            frames(1);
        }
    }

    static void stop() {
        pause();
        pulse = null;
    }

    // From FxActivity's Choreographer, on the main thread
    @CEntryPoint(name = "mobilefx_host_vsync")
    static void vsync(IsolateThread thread) {
        Runnable next = pulse;
        if (next != null) {
            next.run();
        }
    }

    // mobilefx_host.c
    @CFunction("mobilefx_host_frames")
    private static native void frames(int on);

    private AndroidVsync() {
    }

    private static volatile Runnable pulse;
    private static boolean running;

}

@Platforms(Platform.ANDROID.class)
@TargetClass(className = "com.sun.glass.ui.monocle.MonocleApplication")
final class Target_com_sun_glass_ui_monocle_MonocleApplication {

    // Quantum only asks whether it is 0, as with the fixed period of iOS glass
    @Substitute
    double staticScreen_getVideoRefreshPeriod() {
        return 1000.0 / 60;
    }

}

@Platforms(Platform.ANDROID.class)
@TargetClass(className = "com.sun.glass.ui.monocle.MonocleTimer")
final class Target_com_sun_glass_ui_monocle_MonocleTimer {

    @Substitute
    long _start(Runnable runnable) {
        AndroidVsync.start(runnable);
        return 1;
    }

    @Substitute
    void _stop(long timer) {
        AndroidVsync.stop();
    }

    @Substitute
    void _pause(long timer) {
        AndroidVsync.pause();
    }

    @Substitute
    void _resume(long timer) {
        AndroidVsync.resume();
    }

}
