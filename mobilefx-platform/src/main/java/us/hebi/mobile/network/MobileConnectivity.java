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
 * Reports the state of the default network, such as whether the app can use it and whether traffic may cost the user.
 * Connected means that the OS has a network that the app may use. It does not mean that the internet or a specific host
 * can be reached.
 * <p>
 * On Android 10 and later, a network that the app is not allowed to use is reported as blocked. This includes Data
 * Saver and battery restrictions while the app is in the background.
 * <p>
 * The state comes from NWPathMonitor on iOS and from the default network callback of ConnectivityManager on Android.
 * The module adds the ACCESS_NETWORK_STATE permission on Android, which is a normal permission that needs no request.
 * <p>
 * Each method says which thread it calls back on.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileConnectivity {

    /**
     * The kinds of network interfaces. Later releases may add more kinds, which are reported as OTHER until then.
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
         * There is a default network that the app may use. This does not mean that the internet can be reached, so a
         * captive portal or a WiFi without an uplink also counts as connected.
         * <ul>
         * <li>iOS: the network path is satisfied</li>
         * <li>Android: the default network is not blocked</li>
         * <li>Desktop: an interface other than loopback is up</li>
         * </ul>
         */
        CONNECTED,

        /**
         * A network exists, but the OS does not let this app use it.
         * <ul>
         * <li>iOS: the user switched off data for the app in the Settings</li>
         * <li>Android 10 and later: an always-on VPN in lockdown is down, data is restricted for the app, or Data Saver
         * or battery restrictions apply in the background</li>
         * </ul>
         */
        BLOCKED,

        /**
         * There is no network that the app could use
         */
        DISCONNECTED
    }

    /**
     * The default network at one point in time
     */
    public static final class NetworkState {

        /**
         * @return whether the app may use the default network. This does not tell whether a specific host can be
         * reached, or whether the app may use the local network on iOS
         */
        public Status getStatus() {
            return status;
        }

        /**
         * @return whether traffic may cost the user. On iOS this is cellular or a hotspot (isExpensive), and on Android
         * any network without NOT_METERED
         */
        public boolean isMetered() {
            return metered;
        }

        /**
         * @return whether the app should save data. On iOS this is Low Data Mode. On Android it is Data Saver on a
         * metered network, or a bandwidth constrained network (Android 15)
         */
        public boolean isConstrained() {
            return constrained;
        }

        /**
         * @return the kinds of interfaces of the default network, empty if there is no network. A blocked network also
         * has them, except when getState() is called without a listener on Android. iOS has no type for a VPN, so a VPN
         * is reported as OTHER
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

        // The bits of the natives: connected, metered, constrained, blocked, then one per Transport in the enum order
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
     * @return whether the OS reports the state of the network and its changes. False on the desktop, where getState()
     * checks the network interfaces and the listeners are never called
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * The current state. Can be called from any thread. Once the OS reports to the listeners, this is the last state
     * that was reported. Otherwise, this asks the OS.
     * <p>
     * On iOS asking the OS can take up to a second. If there is no answer by then, this returns the previous state, or
     * disconnected if there is none.
     * <p>
     * On the desktop the state is connected if any interface other than loopback is up. The transport is then OTHER,
     * and the network is never metered or constrained.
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
     * Adds a listener that gets the current state once, and then every state that differs from the one before. The
     * first listener starts watching the network. Never called on the desktop.
     * <p>
     * The last call always has the newest state. If the state changes while the listener is added, the listener may get
     * the newest state twice.
     *
     * @param listener called with the current state and each new one
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the thread of the OS. This is the queue of the monitor on iOS and the main thread on Android, so
     *                 the listener must not block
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
            // without a report so far, the new listener gets the first one together with the other listeners
            current = monitored;
        }
        // reads the state when the executor runs, so that an older state can't arrive after a newer one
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
     * Removes a listener. Needs the same object that was added. A method reference usually creates a new one each time
     * it is evaluated.
     * <p>
     * Removing the last listener stops watching the network. If there are other listeners, a state that is already on
     * the way may still reach them.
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

    // Upcall on a thread of the system, which the natives attach to the image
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

    // The bits of NetworkState.of, or -1 if iOS had no path in time. The desktop checks the network interfaces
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
            // the interfaces cannot be read, so the network counts as disconnected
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
