package us.hebi.mobile.example.natives.hostlib.android;

import android.content.Context;
import android.os.BatteryManager;

/**
 * The Android side of HostLibStub. Loads the module's library into Dalvik, which the image loads
 * a second time for its own natives (mobile_stub_hostlib.c).
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class DalvikHostLibStub {

    static {
        System.loadLibrary("mobile_stub_hostlib");
    }

    /**
     * Hands the library the application Context. Call before the image uses HostLibStub.
     */
    public static void start(Context context) {
        nativeStart(context.getApplicationContext());
    }

    static double batteryLevel(Context context) {
        BatteryManager manager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        return manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    private static native void nativeStart(Context context);

    private DalvikHostLibStub() {
    }

}
