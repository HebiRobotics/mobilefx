package us.hebi.mobile.example.natives.inimage.android;

import android.content.Context;
import android.os.BatteryManager;

/**
 * The Android API calls of InImageStub. The natives in the image load it by name and call it
 * through JNI (mobile_stub_inimage.c). The android profile compiles it against android.jar into
 * the jar's META-INF/substrate/dalvik/precompiled/classes, from where it gets into the APK.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class DalvikInImageStub {

    static double batteryLevel(Context context) {
        BatteryManager manager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        return manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    private DalvikInImageStub() {
    }

}
