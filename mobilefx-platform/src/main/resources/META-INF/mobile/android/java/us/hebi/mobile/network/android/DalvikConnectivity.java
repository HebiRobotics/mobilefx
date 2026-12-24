package us.hebi.mobile.network.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * The Android API calls of MobileConnectivity, called by the image through JNI (mobile_connectivity.c):
 * the default network of ConnectivityManager with its callback, and the Data Saver switch.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikConnectivity {

    // The bits of MobileConnectivity.NetworkState.of. Android has no active network for an app that it blocks. Only the
    // deprecated NetworkInfo can tell that the network is blocked, but it does not have the capabilities of the network
    static int getState(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        Network network = manager == null ? null : manager.getActiveNetwork();
        if (network == null) {
            return manager != null && Build.VERSION.SDK_INT >= 29 && isBlocked(manager) ? BLOCKED : 0;
        }
        return toFlags(manager, manager.getNetworkCapabilities(network), false);
    }

    @SuppressWarnings("deprecation")
    private static boolean isBlocked(ConnectivityManager manager) {
        NetworkInfo info = manager.getActiveNetworkInfo();
        return info != null && info.getDetailedState() == NetworkInfo.DetailedState.BLOCKED;
    }

    // Android refuses the same callback twice, so a second start does nothing. Without a default network Android
    // calls nothing, so that is reported as 0 unless a callback came first. Since Android 10 a blocked network gets
    // callbacks like any other
    static synchronized void start(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        if (manager == null || registered) {
            return;
        }
        DalvikConnectivity.manager = manager;
        capabilities = null;
        blocked = false;
        reported = false;
        pending = false;
        try {
            manager.registerDefaultNetworkCallback(callback, main);
        } catch (RuntimeException e) {
            Log.w("mobile-connectivity", "no default network callback", e);
            return;
        }
        try {
            IntentFilter filter = new IntentFilter(ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(dataSaver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                context.registerReceiver(dataSaver, filter);
            }
        } catch (RuntimeException e) {
            manager.unregisterNetworkCallback(callback);
            Log.w("mobile-connectivity", "no Data Saver receiver", e);
            return;
        }
        registered = true;
        if (getState(context) == 0) {
            main.post(() -> {
                if (!reported) {
                    report(null);
                }
            });
        }
    }

    static synchronized void stop(Context context) {
        if (registered) {
            manager.unregisterNetworkCallback(callback);
            context.unregisterReceiver(dataSaver);
            registered = false;
        }
    }

    // The main thread
    private static void report(NetworkCapabilities current) {
        capabilities = current;
        reported = true;
        nativeState(toFlags(manager, current, blocked));
    }

    private static int toFlags(ConnectivityManager manager, NetworkCapabilities capabilities, boolean blocked) {
        if (capabilities == null) {
            return 0;
        }
        int flags = blocked ? BLOCKED : CONNECTED;
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) {
            flags |= METERED;
        }
        // Data Saver holds back only metered networks, and not for an app the user exempted
        boolean saving = (flags & METERED) != 0
                && manager.getRestrictBackgroundStatus() == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED;
        if (saving || Build.VERSION.SDK_INT >= 35
                && !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_BANDWIDTH_CONSTRAINED)) {
            flags |= CONSTRAINED;
        }
        // hasTransport is false for numbers a version does not know, so later transports count as other
        for (int transport = 0; transport < 32; transport++) {
            if (capabilities.hasTransport(transport)) {
                flags |= getTransportBit(transport);
            }
        }
        return flags;
    }

    private static int getTransportBit(int transport) {
        switch (transport) {
            case NetworkCapabilities.TRANSPORT_WIFI:
                return WIFI;
            case NetworkCapabilities.TRANSPORT_CELLULAR:
                return CELLULAR;
            case NetworkCapabilities.TRANSPORT_ETHERNET:
                return ETHERNET;
            case NetworkCapabilities.TRANSPORT_VPN:
                return VPN;
            default:
                return OTHER;
        }
    }

    private static final Handler main = new Handler(Looper.getMainLooper());

    // Called on the main thread through the handler. Since Android 8 every onAvailable is followed by
    // onCapabilitiesChanged. Since Android 10 onBlockedStatusChanged comes after that, so the report waits for it
    private static final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {

        @Override
        public void onAvailable(Network network) {
            blocked = false;
            pending = Build.VERSION.SDK_INT >= 29;
        }

        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
            if (pending) {
                DalvikConnectivity.capabilities = capabilities;
            } else {
                report(capabilities);
            }
        }

        @Override
        public void onBlockedStatusChanged(Network network, boolean blocked) {
            DalvikConnectivity.blocked = blocked;
            if (pending || reported) {
                pending = false;
                report(capabilities);
            }
        }

        @Override
        public void onLost(Network network) {
            blocked = false;
            report(null);
        }

    };

    // The main thread, only while registered. The capabilities of the network stay the same when the switch changes, so
    // the last ones are evaluated again
    private static final BroadcastReceiver dataSaver = new BroadcastReceiver() {

        @Override
        public void onReceive(Context context, Intent intent) {
            if (reported) {
                report(capabilities);
            }
        }

    };

    // Calls MobileConnectivity.onState in the image (mobile_connectivity.c)
    private static native void nativeState(int flags);

    private DalvikConnectivity() {
    }

    private static volatile ConnectivityManager manager; // the one with the registered callback
    private static boolean registered;
    private static volatile NetworkCapabilities capabilities; // last value from the callback, null without a network
    private static volatile boolean blocked; // last value from the callback for the default network
    private static volatile boolean reported; // since the start
    private static volatile boolean pending; // from onAvailable to onBlockedStatusChanged

    private static final int CONNECTED = 1;
    private static final int METERED = 1 << 1;
    private static final int CONSTRAINED = 1 << 2;
    private static final int BLOCKED = 1 << 3;
    private static final int WIFI = 1 << 4;
    private static final int CELLULAR = 1 << 5;
    private static final int ETHERNET = 1 << 6;
    private static final int VPN = 1 << 7;
    private static final int OTHER = 1 << 8;

}
