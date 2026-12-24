package us.hebi.mobile.network;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;

/**
 * Function pointer to MobileConnectivity.onState for mobile_connectivity_start. It is in a separate class, so that only
 * images that add a listener include it.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileConnectivityUpcalls {

    static void start() {
        start0(ON_STATE.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_connectivity.c and ios/mobile_connectivity.m
    @CFunction("mobile_connectivity_start")
    private static native void start0(CFunctionPointer onState);

    private MobileConnectivityUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_STATE = CEntryPointLiteral.create(
            MobileConnectivity.class, "onState", IsolateThread.class, int.class);

}
