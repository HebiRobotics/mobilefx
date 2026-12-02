package us.hebi.mobile.network;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.internal.Listeners;

import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Enumeration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * The state of the default network as NWPathMonitor on iOS and ConnectivityManager's default
 * network callback on Android report it. Connected means the OS has a usable path to the internet,
 * not that a given host answers. The module brings Android's ACCESS_NETWORK_STATE permission, a
 * normal one that needs no request.
 * <p>
 * The state is the foreground's: while Android blocks the app's traffic in the background, as Data
 * Saver and Doze do, listeners still get the network as connected and getState() without a listener
 * reads it as not connected.
 * <p>
 * Each method names the thread it calls back on.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileConnectivity {

    public interface NetworkStateListener {

        void onNetworkState(NetworkState state);

    }

    public enum Transport {
        WIFI,
        CELLULAR,
        ETHERNET,
        VPN,
        OTHER
    }

    /**
     * The default network at one point in time
     */
    public static final class NetworkState {

        /**
         * @return whether the OS reports a usable path: a satisfied path on iOS, a network with
         * internet that Android validated, so not behind a captive portal. Not whether a given host
         * is reachable, nor on iOS whether the app may talk to the local network
         */
        public boolean isConnected() {
            return connected;
        }

        /**
         * @return whether traffic may cost the user: cellular or a hotspot on iOS (isExpensive), a
         * network without NOT_METERED on Android
         */
        public boolean isMetered() {
            return metered;
        }

        /**
         * @return whether the user asked to save data: Low Data Mode on iOS, Data Saver on a
         * metered network or a bandwidth constrained network (Android 15) on Android
         */
        public boolean isConstrained() {
            return constrained;
        }

        /**
         * @return the kinds of interface of the default network, also while it is not connected,
         * as on a WiFi without internet, and empty without one. iOS has no VPN type and reports one
         * as OTHER, which other interfaces are as well
         */
        public Set<Transport> getTransports() {
            return transports;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof NetworkState)) {
                return false;
            }
            NetworkState other = (NetworkState) obj;
            return connected == other.connected && metered == other.metered && constrained == other.constrained
                    && transports.equals(other.transports);
        }

        @Override
        public int hashCode() {
            return Objects.hash(connected, metered, constrained, transports);
        }

        @Override
        public String toString() {
            return "NetworkState{connected=" + connected + ", metered=" + metered + ", constrained=" + constrained
                    + ", transports=" + transports + "}";
        }

        // The natives' bits: connected, metered, constrained, then one per Transport in its order
        static NetworkState of(int flags) {
            EnumSet<Transport> transports = EnumSet.noneOf(Transport.class);
            for (Transport transport : Transport.values()) {
                if ((flags & (TRANSPORT_BIT << transport.ordinal())) != 0) {
                    transports.add(transport);
                }
            }
            return new NetworkState((flags & CONNECTED) != 0, (flags & METERED) != 0, (flags & CONSTRAINED) != 0,
                    Collections.unmodifiableSet(transports));
        }

        private NetworkState(boolean connected, boolean metered, boolean constrained, Set<Transport> transports) {
            this.connected = connected;
            this.metered = metered;
            this.constrained = constrained;
            this.transports = transports;
        }

        private final boolean connected;
        private final boolean metered;
        private final boolean constrained;
        private final Set<Transport> transports;

    }

    /**
     * @return whether the OS reports the network's state and its changes. False on the desktop,
     * where getState() reads the network interfaces and listeners are never called
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * The current state, from any thread. Once the OS reported to the listeners it is the one they
     * got last, otherwise the OS is asked. On iOS that waits for the first path of a monitor of its
     * own, at most a second, and after that the state read before or else not connected. On the
     * desktop connected when any interface other than loopback is up, then with the transport
     * OTHER, never metered or constrained
     */
    public static NetworkState getState() {
        synchronized (lock) {
            if (monitored) {
                return last;
            }
        }
        int flags = state0();
        synchronized (lock) {
            if (monitored) {
                return last;
            }
            // iOS had no path in time
            if (flags < 0) {
                return last != null ? last : NetworkState.of(0);
            }
            last = NetworkState.of(flags);
            return last;
        }
    }

    /**
     * Starts watching the network with the first listener. A listener is told the current state
     * once after it was added, then each state that differs from the one before. It ends on the
     * newest state, which it may hear twice when one arrives while it is added. Never called on
     * the desktop
     *
     * @param listener called with the current state and each new one
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the OS's thread, a queue of the monitor's own on iOS and the main thread on
     *                 Android, so it must not block
     */
    public static void addListener(NetworkStateListener listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        boolean current;
        synchronized (lock) {
            boolean first = listeners.isEmpty();
            listeners.add(listener, executor);
            if (first) {
                start0();
            }
            // otherwise the first report reaches it with the others
            current = monitored;
        }
        // the state when it runs, so one that came in between is not overtaken by an older one
        if (current) {
            executor.execute(() -> {
                NetworkState state;
                synchronized (lock) {
                    state = last;
                }
                listener.onNetworkState(state);
            });
        }
    }

    /**
     * Stops watching the network with the last listener. A state that is on its way may still
     * reach the listeners that remain
     */
    public static void removeListener(NetworkStateListener listener) {
        synchronized (lock) {
            if (listeners.isEmpty()) {
                return;
            }
            listeners.remove(listener);
            if (listeners.isEmpty()) {
                monitored = false;
                stop0();
            }
        }
    }

    // Upcall on the OS's thread, which the natives attach to the image
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onState(IsolateThread thread, int flags) {
        update(NetworkState.of(flags));
    }

    static void update(NetworkState state) {
        synchronized (lock) {
            // one that was on its way when the last listener left
            if (listeners.isEmpty()) {
                return;
            }
            // the first report goes out to all, later ones only when they differ
            if (monitored && state.equals(last)) {
                return;
            }
            monitored = true;
            last = state;
        }
        listeners.deliver(listener -> listener.onNetworkState(state));
    }

    private MobileConnectivity() {
    }

    private static final int CONNECTED = 1;
    private static final int METERED = 1 << 1;
    private static final int CONSTRAINED = 1 << 2;
    private static final int TRANSPORT_BIT = 1 << 3;

    private static final Object lock = new Object();
    private static final Listeners<NetworkStateListener> listeners = new Listeners<>();
    private static NetworkState last; // the one handed out last
    private static boolean monitored; // the OS reported since the first listener

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.missing();
        return 0;
    }

    // The bits of NetworkState.of, -1 when iOS had no path in time, on the desktop from the network interfaces
    private static int state0() {
        MobileNatives.missing();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (network.isUp() && !network.isLoopback()) {
                    return CONNECTED | TRANSPORT_BIT << Transport.OTHER.ordinal();
                }
            }
        } catch (SocketException e) {
            // none that can be read
        }
        return 0;
    }

    private static void start0() {
        MobileNatives.missing();
    }

    private static void stop0() {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobile_connectivity.c and ios/mobile_connectivity.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileConnectivity.class)
final class MobileConnectivitySubstitutions {

    @Substitute
    private static int isAvailable0() {
        return 1;
    }

    @Substitute
    @CFunction("mobile_connectivity_state")
    private static native int state0();

    @Substitute
    private static void start0() {
        MobileConnectivityUpcalls.start();
    }

    @Substitute
    @CFunction("mobile_connectivity_stop")
    private static native void stop0();

}
