/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;

/**
 * Pauses the display link of iOS glass while quantum is idle and has it run at up to 120 Hz while it is not. Glass
 * leaves quantum's pause empty, so its display link pulsed on every frame of the display, also with nothing to do.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
@Platforms(Platform.IOS.class)
final class IosFrames {

    // mobilefx_host.m
    @CFunction("mobilefx_host_frames")
    static native void frames(int on);

    private IosFrames() {
    }

}

@Platforms(Platform.IOS.class)
@TargetClass(className = "com.sun.glass.ui.ios.IosTimer")
final class Target_com_sun_glass_ui_ios_IosTimer {

    @Substitute
    void _pause(long timer) {
        IosFrames.frames(0);
    }

    @Substitute
    void _resume(long timer) {
        IosFrames.frames(1);
    }

}
