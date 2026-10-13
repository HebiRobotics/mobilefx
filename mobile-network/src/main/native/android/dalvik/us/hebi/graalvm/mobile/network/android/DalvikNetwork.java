package us.hebi.graalvm.mobile.network.android;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.util.Log;

/**
 * The Android API calls of MobileNetwork, called by the image through JNI (mobile_network.c).
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class DalvikNetwork {

    static synchronized void setMulticastLock(Context context, boolean held) {
        if (multicastLock == null) {
            WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) {
                Log.w("mobile-network", "no WifiManager for the multicast lock");
                return;
            }
            multicastLock = wifi.createMulticastLock("mobile-network");
            multicastLock.setReferenceCounted(false);
        }
        if (held) {
            multicastLock.acquire();
        } else {
            multicastLock.release();
        }
    }

    private DalvikNetwork() {
    }

    private static WifiManager.MulticastLock multicastLock;

}
