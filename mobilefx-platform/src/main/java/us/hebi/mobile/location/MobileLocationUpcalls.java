package us.hebi.mobile.location;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;

/**
 * Function pointer to MobileLocation.onLocation for mobile_location_start, so only an image that starts the location has it
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileLocationUpcalls {

    static void start() {
        start0(ON_LOCATION.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_location.c and ios/mobile_location.m
    @CFunction("mobile_location_start")
    private static native void start0(CFunctionPointer onLocation);

    private MobileLocationUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_LOCATION = CEntryPointLiteral.create(
            MobileLocation.class, "onLocation", IsolateThread.class, long.class, long.class, double.class, double.class,
            double.class, double.class, double.class, double.class, double.class, double.class);

}
