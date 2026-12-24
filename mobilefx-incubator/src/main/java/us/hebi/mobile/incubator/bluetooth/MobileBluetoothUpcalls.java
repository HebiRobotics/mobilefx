package us.hebi.mobile.incubator.bluetooth;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointers to the upcalls of MobileBluetooth for mobile_bluetooth_watch and mobile_bluetooth_scan_start. They
 * are in a separate class, so only an image that watches the adapter or scans includes them.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileBluetoothUpcalls {

    static void watch() {
        watch0(ON_ADAPTER_STATE.getFunctionPointer());
    }

    static void startScan(CCharPointer services) {
        startScan0(ON_ADAPTER_STATE.getFunctionPointer(), ON_SCAN_RESULT.getFunctionPointer(),
                ON_SCAN_FAILED.getFunctionPointer(), services);
    }

    // see META-INF/mobile/native/android/mobile_bluetooth.c and ios/mobile_bluetooth.m
    @CFunction("mobile_bluetooth_watch")
    private static native void watch0(CFunctionPointer onAdapterState);

    @CFunction("mobile_bluetooth_scan_start")
    private static native void startScan0(CFunctionPointer onAdapterState, CFunctionPointer onScanResult,
                                          CFunctionPointer onScanFailed, CCharPointer services);

    private MobileBluetoothUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_ADAPTER_STATE = CEntryPointLiteral.create(
            MobileBluetooth.class, "onAdapterState", IsolateThread.class, int.class);

    private static final CEntryPointLiteral<CFunctionPointer> ON_SCAN_RESULT = CEntryPointLiteral.create(
            MobileBluetooth.class, "onScanResult", IsolateThread.class, CCharPointer.class, CCharPointer.class,
            int.class, CCharPointer.class, CCharPointer.class, int.class, long.class);

    private static final CEntryPointLiteral<CFunctionPointer> ON_SCAN_FAILED = CEntryPointLiteral.create(
            MobileBluetooth.class, "onScanFailed", IsolateThread.class, int.class, CCharPointer.class);

}
