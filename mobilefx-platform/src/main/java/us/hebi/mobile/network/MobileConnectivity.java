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
import java.util.function.Consumer;

/**
 * The state of the default network, as reported by NWPathMonitor on iOS and ConnectivityManager's
 * default network callback on Android. Connected means the OS has a network the app may use, not
 * that the internet or a given host answers. The module adds Android's ACCESS_NETWORK_STATE
 * permission, a normal one that needs no request.
 * <p>
 * From Android 10, Android reports a network the app is kept off as blocked. That includes Data
 * Saver and battery restrictions while the app is in the background.
 * <p>
 * Each method says which thread it calls back on.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileConnectivity {

    /**
     * Later releases may add more kinds of interface. Until then, those read OTHER
     */
    public enum Transport {
        WIFI,
        CELLULAR,
        ETHERNET,
        VPN,
        OTHER
    }

    /**
     * Whether the app may use the default network
     */
    public enum Status {

        /**
         * There is a default network the app may use: a satisfied path on iOS, one that is not
         * blocked on Android, and an interface other than loopback that is up on the desktop. This
         * does not mean the internet is reachable, so a captive portal or a WiFi without uplink is
         * connected
         */
        CONNECTED,

        /**
         * A network exists, but the OS keeps this app off it. On Android 10 and later that is an
         * always-on VPN in lockdown while the VPN is down, data restricted for the app, or Data Saver
         * and battery restrictions in the background. On iOS it is data switched off for the app in
         * Settings
         */
        BLOCKED,

        /**
         * No network the app could use
         */
        DISCONNECTED
    }

    /**
     * The default network at one point in time
     */
    public static final class NetworkState {

        /**
         * @return whether the app may use the default network. Not whether a given host is
         * reachable, nor on iOS whether the app may talk to the local network
         */
        public Status getStatus() {
            return status;
        }

        /**
         * @return whether traffic may cost the user: cellular or a hotspot on iOS (isExpensive), and
         * a network without NOT_METERED on Android
         */
        public boolean isMetered() {
            return metered;
        }

        /**
         * @return whether the user asked to save data: Low Data Mode on iOS, and on Android Data Saver
         * on a metered network or a bandwidth constrained network (Android 15)
         */
        public boolean isConstrained() {
            return constrained;
        }

        /**
         * @return the kinds of interface of the default network, empty without one. Also while it
         * is blocked, except from getState() without a listener on Android. iOS has no VPN type and
         * reports a VPN as OTHER, like other interfaces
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
            return status == other.status && metered == other.metered && constrained == other.constrained
                    && transports.equals(other.transports);
        }

        @Override
        public int hashCode() {
            return Objects.hash(status, metered, constrained, transports);
        }

        @Override
        public String toString() {
            return "NetworkState{status=" + status + ", metered=" + metered + ", constrained=" + constrained
                    + ", transports=" + transports + "}";
        }

        // The natives' bits: connected, metered, constrained, blocked, then one per Transport in its order
        static NetworkState of(int flags) {
            EnumSet<Transport> transports = EnumSet.noneOf(Transport.class);
            for (Transport transport : Transport.values()) {
                if ((flags & (TRANSPORT_BIT << transport.ordinal())) != 0) {
                    transports.add(transport);
                }
            }
            Status status = (flags & CONNECTED) != 0 ? Status.CONNECTED
                    : (flags & BLOCKED) != 0 ? Status.BLOCKED : Status.DISCONNECTED;
            return new NetworkState(status, (flags & METERED) != 0, (flags & CONSTRAINED) != 0,
                    Collections.unmodifiableSet(transports));
        }

        private NetworkState(Status status, boolean metered, boolean constrained, Set<Transport> transports) {
            this.status = status;
            this.metered = metered;
            this.constrained = constrained;
            this.transports = transports;
        }

        private final Status status;
        private final boolean metered;
        private final boolean constrained;
        private final Set<Transport> transports;

    }

    /**
     * @return whether the OS reports the network's state and its changes. False on the desktop,
     * where getState() reads the network interfaces and the listeners are never called
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * The current state, from any thread. Once the OS reported to the listeners, it is the state
     * they got last, otherwise the OS is asked. On iOS that waits up to a second for the first path
     * of a separate monitor. After that it returns the state read before, or else disconnected. On
     * the desktop it is connected when any interface other than loopback is up, then with the
     * transport OTHER, and never metered or constrained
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
     * Starts watching the network with the first listener. A listener gets the current state
     * once after it was added, then each state that differs from the one before. It ends on the
     * newest state, which it may get twice when one arrives while it is added. Never called on
     * the desktop
     *
     * @param listener called with the current state and each new one
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the OS's thread. That is the monitor's own queue on iOS and the main thread on
     *                 Android, so the listener must not block
     */
    public static void addStateListener(Consumer<NetworkState> listener, Executor executor) {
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
                listener.accept(state);
            });
        }
    }

    /**
     * Stops watching the network with the last listener. A state already on its way may still
     * reach the remaining listeners. The listener has to be the same object that was added, also for a method reference
     */
    public static void removeStateListener(Consumer<NetworkState> listener) {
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
        deliverState(NetworkState.of(flags));
    }

    static void deliverState(NetworkState state) {
        synchronized (lock) {
            // a state that was on its way when the last listener was removed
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
        listeners.deliver(listener -> listener.accept(state));
    }

    private MobileConnectivity() {
    }

    private static final int CONNECTED = 1;
    private static final int METERED = 1 << 1;
    private static final int CONSTRAINED = 1 << 2;
    private static final int BLOCKED = 1 << 3;
    private static final int TRANSPORT_BIT = 1 << 4;

    private static final Object lock = new Object();
    private static final Listeners<Consumer<NetworkState>> listeners = new Listeners<>();
    private static NetworkState last; // the one handed out last
    private static boolean monitored; // the OS reported since the first listener

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // The bits of NetworkState.of, -1 when iOS had no path in time. On the desktop from the network interfaces
    private static int state0() {
        MobileNatives.requireLinked();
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
        MobileNatives.requireLinked();
    }

    private static void stop0() {
        MobileNatives.requireLinked();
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
