package us.hebi.mobile.incubator.bluetooth;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointers to the upcalls of BleConnection for mobile_bluetooth_connect. They are in a separate class, so only
 * an image that connects includes them. The class also has the native calls that take C strings, which
 * BleConnectionSubstitutions converts.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class BleConnectionUpcalls {

    static void connect(int connection, CCharPointer deviceId) {
        connect0(ON_CONNECTION.getFunctionPointer(), ON_RESULT.getFunctionPointer(), connection, deviceId);
    }

    // see META-INF/mobile/native/android/mobile_bluetooth.c and ios/mobile_bluetooth.m
    @CFunction("mobile_bluetooth_connect")
    private static native void connect0(CFunctionPointer onConnection, CFunctionPointer onResult, int connection,
                                        CCharPointer deviceId);

    @CFunction("mobile_bluetooth_read")
    static native void read(int connection, long request, CCharPointer service, CCharPointer characteristic);

    @CFunction("mobile_bluetooth_write")
    static native void write(int connection, long request, CCharPointer service, CCharPointer characteristic,
                             CCharPointer bytes, int length, int withResponse);

    @CFunction("mobile_bluetooth_subscribe")
    static native void subscribe(int connection, long request, CCharPointer service, CCharPointer characteristic,
                                 int notificationId, int on);

    private BleConnectionUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_CONNECTION = CEntryPointLiteral.create(
            BleConnection.class, "onConnection", IsolateThread.class, int.class, int.class, CCharPointer.class);

    private static final CEntryPointLiteral<CFunctionPointer> ON_RESULT = CEntryPointLiteral.create(
            BleConnection.class, "onResult", IsolateThread.class, int.class, long.class, int.class, CCharPointer.class,
            int.class, CCharPointer.class);

}
