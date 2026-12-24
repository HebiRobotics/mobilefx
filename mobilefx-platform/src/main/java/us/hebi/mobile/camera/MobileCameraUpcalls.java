package us.hebi.mobile.camera;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointers to the upcalls of MobileCamera for mobile_camera_start. They are in a separate class, so only an
 * image that starts the camera includes them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileCameraUpcalls {

    static int start() {
        return start0(ON_STARTED.getFunctionPointer(), ON_FRAME.getFunctionPointer(),
                ON_FAILED.getFunctionPointer(), ON_STILL.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_camera.c and ios/mobile_camera.m
    @CFunction("mobile_camera_start")
    private static native int start0(CFunctionPointer onStarted, CFunctionPointer onFrame,
                                     CFunctionPointer onFailed, CFunctionPointer onStill);

    private MobileCameraUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_STARTED = CEntryPointLiteral.create(
            MobileCamera.class, "onStarted", IsolateThread.class, int.class, int.class, int.class, int.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_FRAME = CEntryPointLiteral.create(
            MobileCamera.class, "onFrame", IsolateThread.class, long.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_FAILED = CEntryPointLiteral.create(
            MobileCamera.class, "onFailed", IsolateThread.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_STILL = CEntryPointLiteral.create(
            MobileCamera.class, "onStill", IsolateThread.class, long.class, CCharPointer.class);

}
