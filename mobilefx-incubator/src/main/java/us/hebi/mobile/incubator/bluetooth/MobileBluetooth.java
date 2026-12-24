package us.hebi.mobile.incubator.bluetooth;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.internal.Listeners;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Finds nearby Bluetooth LE devices and connects to them. The phone always has the role of the central. This class also
 * provides the state of the Bluetooth adapter. Scans and connections only work in the foreground, because iOS and
 * Android throttle or stop them in the background.
 * <p>
 * The module declares the required permissions:
 * <ul>
 * <li>Android 12 and later: BLUETOOTH_SCAN and BLUETOOTH_CONNECT. The scan is declared as never used for the location,
 * so Android leaves out the advertisements of some beacons.</li>
 * <li>Android 11 and older: ACCESS_FINE_LOCATION and the legacy permissions BLUETOOTH and BLUETOOTH_ADMIN</li>
 * <li>iOS: the usage description for Bluetooth</li>
 * </ul>
 * The threads of the callbacks are described at each method.
 * <p>
 * This uses CoreBluetooth on iOS, and BluetoothLeScanner and BluetoothGatt on Android.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileBluetooth {

    public enum AdapterState {
        /** The device has no Bluetooth LE. This is always the case on the desktop. */
        UNSUPPORTED,
        /** iOS only: the app may not use Bluetooth, so iOS does not tell whether it is on */
        UNAUTHORIZED,
        OFF,
        ON,
        /**
         * iOS only: the system has not reported the state yet, or Bluetooth is restarting. iOS only reports it while
         * there is a listener, a scan, or a connection.
         */
        UNKNOWN
    }

    public interface AdapterStateListener {

        void onAdapterState(AdapterState state);

    }

    public interface ScanListener {

        void onScanResult(ScanResult result);

        /**
         * Called once if the scan can't start or ends early. There are no more results after this. See
         * MobileBluetooth.scan for the reasons.
         */
        void onScanFailed(MobileServiceException failure);

    }

    /**
     * @return whether the device has Bluetooth LE, even if the permission is missing or Bluetooth is switched off.
     * False on the desktop and in the iOS simulator.
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Returns the current state, from any thread. The desktop is always UNSUPPORTED. On iOS the state is UNAUTHORIZED
     * until the permission is granted. After that it is UNKNOWN unless there is a listener, a scan, or a connection,
     * because iOS only reports the state to an active central.
     */
    public static AdapterState getAdapterState() {
        return AdapterState.values()[state0()];
    }

    /**
     * Adds a listener for the state of the adapter. The listener gets the current state once, and then every change. If
     * the state changes while the listener is being added, it may get the newest state twice. Never called on the
     * desktop.
     *
     * @param listener called with the current state and each new one
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the thread of the system (iOS: queue of the central manager, Android: Bluetooth
     *                 thread), so the listener must not block
     */
    public static void addAdapterStateListener(AdapterStateListener listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        boolean current;
        synchronized (lock) {
            boolean first = listeners.isEmpty();
            listeners.add(listener, executor);
            if (first) {
                watch0();
            }
            // otherwise the listener gets the first report together with the others
            current = watched;
        }
        // reads the state when the call runs, so an older state can't overtake a newer one
        if (current) {
            executor.execute(() -> {
                AdapterState state;
                synchronized (lock) {
                    state = last;
                }
                listener.onAdapterState(state);
            });
        }
    }

    /**
     * Removes a listener. The class stops watching the adapter once the last listener is removed. The listener has to
     * be the same object that was added, also for a method reference.
     */
    public static void removeAdapterStateListener(AdapterStateListener listener) {
        synchronized (lock) {
            if (listeners.isEmpty()) {
                return;
            }
            listeners.remove(listener);
            if (listeners.isEmpty()) {
                watched = false;
                unwatch0();
            }
        }
    }

    /**
     * Whether scans and connections are permitted, from any thread. This never asks the user.
     * <ul>
     * <li>Android 12 and later: the nearby devices permission (BLUETOOTH_SCAN and BLUETOOTH_CONNECT)</li>
     * <li>Android 11 and older: the precise location, which is only needed for scans</li>
     * <li>iOS: the Bluetooth permission. BLOCKED once the user has denied it, because iOS only asks once.</li>
     * <li>Desktop: always DENIED</li>
     * </ul>
     */
    public static PermissionStatus checkPermission() {
        return getPermission().check();
    }

    /**
     * Asks the user for the Bluetooth permission. The system no longer asks once the permission is granted or blocked.
     *
     * @return GRANTED, or the result of checkPermission() after the user answered. The future may already be completed,
     * e.g., if the permission is granted or on the desktop (DENIED). Otherwise it completes on the main thread of the
     * host on Android, and on the queue of the central on iOS.
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return getPermission().request();
    }

    /**
     * Starts a scan for the advertisements that pass the filter. A device is reported at most about ten times a second.
     * <p>
     * All sessions share one scan of the system, so a session that adds services restarts the scan. Android allows five
     * starts in 30 seconds and then returns no results for the rest of that time. Keep a scan open while it is needed
     * instead of starting it again and again.
     * <p>
     * This never asks for the permission. If a scan can't start or ends early, the listener gets a
     * MobileServiceException:
     * <ul>
     * <li>UNAVAILABLE if there is no Bluetooth LE, and on the desktop</li>
     * <li>NOT_PERMITTED if the permission is missing</li>
     * <li>DISABLED if Bluetooth is switched off. Before Android 12 this also happens if the location is switched off,
     * because the scan would find nothing. In that case getAdapterState() is ON and MobileLocation.isEnabled() is
     * false.</li>
     * <li>FAILED if the system refused the scan</li>
     * </ul>
     * The failure arrives after this method has returned, except on the desktop with Runnable::run.
     *
     * @param listener gets the results until the session is closed or fails. Only a failure calls onScanFailed
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the thread of the system (iOS: queue of the central manager, Android: Bluetooth
     *                 thread), so the listener must not block
     * @return the session. Call close() to stop the scan.
     */
    public static ScanSession scan(ScanFilter filter, ScanListener listener, Executor executor) {
        ScanSession session = new ScanSession(filter, listener, executor);
        if (MobilePlatform.isMobile()) {
            start(session);
        } else {
            session.fail(createException(FAILURE_UNSUPPORTED, null));
        }
        return session;
    }

    /**
     * Connects to a device by the id that a scan reported. iOS only knows devices that were found by a scan or that are
     * already connected to the system. Like scans, connections are meant for the foreground. Pairing and bonding are
     * not supported yet.
     * <p>
     * This never asks for the permission. Canceling the future ends the attempt. The future fails with a
     * MobileServiceException, or with a TimeoutException:
     * <ul>
     * <li>UNAVAILABLE if there is no Bluetooth LE, and on the desktop</li>
     * <li>NOT_PERMITTED if the permission is missing</li>
     * <li>DISABLED if Bluetooth is switched off</li>
     * <li>FAILED if iOS does not know the device, or if Android gives up early, e.g., because the device is out of
     * range</li>
     * <li>TimeoutException if the device does not connect within about 10 seconds</li>
     * </ul>
     * After FAILED or a TimeoutException, scan again and connect to the new result.
     *
     * @return completes on a thread of the system (iOS: the queue of the central, Android: the Bluetooth thread), or on
     * a thread of CompletableFuture.delayedExecutor after a timeout
     * @throws IllegalArgumentException if the device id is malformed. It has to be a Bluetooth address on Android and a
     * UUID on iOS.
     * @throws IllegalStateException if there already is a connection to the device, or if one is being opened
     */
    public static CompletableFuture<BleConnection> connect(String deviceId) {
        return connect(deviceId, BleConnection.CONNECT_TIMEOUT.toNanos(), TimeUnit.NANOSECONDS);
    }

    /**
     * Same as connect(deviceId) with a custom timeout
     *
     * @param timeout capped at Long.MAX_VALUE ns (about 292 years), like in TimeUnit.toNanos
     * @throws IllegalArgumentException if the timeout is not positive
     */
    public static CompletableFuture<BleConnection> connect(String deviceId, long timeout, TimeUnit unit) {
        Objects.requireNonNull(deviceId, "deviceId");
        Objects.requireNonNull(unit, "unit");
        if (timeout <= 0) {
            throw new IllegalArgumentException("timeout " + timeout + " " + unit);
        }
        if (!MobilePlatform.isMobile()) {
            return CompletableFuture.failedFuture(createException(FAILURE_UNSUPPORTED, null));
        }
        checkDeviceId(deviceId, MobilePlatform.isAndroid());
        return BleConnection.open(deviceId, Duration.ofNanos(unit.toNanos(timeout)));
    }

    // A Bluetooth address on Android, a UUID on iOS
    static void checkDeviceId(String id, boolean android) {
        if (android ? !isAddress(id) : !isIdentifier(id)) {
            throw new IllegalArgumentException("device id " + id);
        }
    }

    private static boolean isAddress(String id) {
        if (id.length() != 17) {
            return false;
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean valid = i % 3 == 2 ? c == ':' : c >= '0' && c <= '9' || c >= 'A' && c <= 'F';
            if (!valid) {
                return false;
            }
        }
        return true;
    }

    private static boolean isIdentifier(String id) {
        try {
            return id.length() == 36 && UUID.fromString(id).toString().equalsIgnoreCase(id);
        } catch (IllegalArgumentException notUuid) {
            return false;
        }
    }

    static void start(ScanSession session) {
        synchronized (lock) {
            sessions.add(session);
            Set<UUID> wanted = new LinkedHashSet<>();
            for (ScanSession open : sessions) {
                if (open.getFilter().getServices().isEmpty()) {
                    wanted.clear();
                    break;
                }
                wanted.addAll(open.getFilter().getServices());
            }
            // the services of a closed session stay in the scan, since each restart counts against the five of Android
            if (scanned == null || !scanned.isEmpty() && (wanted.isEmpty() || !scanned.containsAll(wanted))) {
                scanned = wanted;
                startScan0(wanted.stream().map(UUID::toString).collect(Collectors.joining(",")));
            }
        }
    }

    static void stop(ScanSession session) {
        synchronized (lock) {
            if (sessions.remove(session) && sessions.isEmpty()) {
                scanned = null;
                stopScan0();
            }
        }
    }

    // The services in the scan of the system. Empty if it scans for all, null if there is no scan
    static Set<UUID> getScannedServices() {
        synchronized (lock) {
            return scanned;
        }
    }

    static void deliverAdapterState(AdapterState state) {
        int failure = getFailureCode(state);
        List<ScanSession> failed = List.of();
        boolean report;
        synchronized (lock) {
            if (failure >= 0 && !sessions.isEmpty()) {
                failed = new ArrayList<>(sessions);
                sessions.clear();
                scanned = null;
                stopScan0();
            }
            // the first report goes out to all, later ones only when they differ
            report = !listeners.isEmpty() && !(watched && state == last);
            if (report) {
                watched = true;
                last = state;
            }
        }
        for (ScanSession session : failed) {
            session.fail(createException(failure, null));
        }
        if (report) {
            listeners.deliver(listener -> listener.onAdapterState(state));
        }
    }

    static void deliver(ScanResult result) {
        List<ScanSession> open;
        synchronized (lock) {
            open = new ArrayList<>(sessions);
        }
        for (ScanSession session : open) {
            session.deliver(result);
        }
    }

    // Takes a failure code of the native code and the text of the system, which may be null
    static void fail(int code, String reason) {
        MobileServiceException failure = createException(code,
                "the system refused the scan" + (reason != null ? ": " + reason : ""));
        List<ScanSession> failed;
        synchronized (lock) {
            failed = new ArrayList<>(sessions);
            sessions.clear();
            scanned = null;
            stopScan0();
        }
        for (ScanSession session : failed) {
            session.fail(failure);
        }
    }

    // The failure code for a state that ends the scan, -1 if the scan can go on
    private static int getFailureCode(AdapterState state) {
        switch (state) {
            case UNSUPPORTED:
                return FAILURE_UNSUPPORTED;
            case UNAUTHORIZED:
                return FAILURE_UNAUTHORIZED;
            case OFF:
                return FAILURE_BLUETOOTH_OFF;
            default:
                return -1;
        }
    }

    // Converts a failure code of the native code. The failed text is only used for FAILURE_FAILED
    static MobileServiceException createException(int code, String failed) {
        switch (code) {
            case FAILURE_UNSUPPORTED:
                return new MobileServiceException(Reason.UNAVAILABLE, "no Bluetooth LE on this device");
            case FAILURE_UNAUTHORIZED:
                return new MobileServiceException(Reason.NOT_PERMITTED, "Bluetooth is not permitted");
            case FAILURE_BLUETOOTH_OFF:
                return new MobileServiceException(Reason.DISABLED, "Bluetooth is switched off");
            case FAILURE_LOCATION_OFF:
                return new MobileServiceException(Reason.DISABLED, "the location is switched off");
            case FAILURE_FAILED:
            default:
                return new MobileServiceException(Reason.FAILED, failed);
        }
    }

    private static MobilePermission getPermission() {
        if (!MobilePlatform.isAndroid()) {
            return IOS_BLUETOOTH;
        }
        return sdk0() >= 31
                ? MobilePermission.ofAndroid(BLUETOOTH_SCAN, BLUETOOTH_CONNECT)
                : MobilePermission.ofAndroid(FINE_LOCATION);
    }

    // Upcalls on a thread of the system, which the natives attach to the image

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onAdapterState(IsolateThread thread, int state) {
        deliverAdapterState(AdapterState.values()[state]);
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onScanResult(IsolateThread thread, CCharPointer deviceId, CCharPointer name, int rssi,
                             CCharPointer services, CCharPointer data, int length, long nanos) {
        byte[] packed = new byte[length];
        for (int i = 0; i < length; i++) {
            packed[i] = data.read(i);
        }
        deliver(new ScanResult(CTypeConversion.toJavaString(deviceId),
                name.isNull() ? null : CTypeConversion.toJavaString(name), rssi,
                ScanResult.parseUuids(CTypeConversion.toJavaString(services)), ScanResult.parseManufacturerData(packed), nanos));
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onScanFailed(IsolateThread thread, int code, CCharPointer reason) {
        fail(code, reason.isNull() ? null : CTypeConversion.toJavaString(reason));
    }

    private MobileBluetooth() {
    }

    private static final String BLUETOOTH_SCAN = "android.permission.BLUETOOTH_SCAN";
    private static final String BLUETOOTH_CONNECT = "android.permission.BLUETOOTH_CONNECT";
    private static final String FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION";
    private static final MobilePermission IOS_BLUETOOTH = MobilePermission.of(() -> permission0(),
            request -> request0(request));

    // The codes of the native code for a failed scan or connection. A connection never fails with LOCATION_OFF
    static final int FAILURE_UNSUPPORTED = 0;
    static final int FAILURE_UNAUTHORIZED = 1;
    static final int FAILURE_BLUETOOTH_OFF = 2;
    static final int FAILURE_LOCATION_OFF = 3;
    static final int FAILURE_FAILED = 4;

    private static final Object lock = new Object();
    private static final Listeners<AdapterStateListener> listeners = new Listeners<>();
    private static AdapterState last; // the last state passed to the listeners
    private static boolean watched; // whether the system has reported a state since the first listener
    private static final List<ScanSession> sessions = new ArrayList<>(); // only the open ones
    private static Set<UUID> scanned; // see getScannedServices

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // The ordinal of AdapterState
    private static int state0() {
        MobileNatives.requireLinked();
        return AdapterState.UNSUPPORTED.ordinal();
    }

    private static void watch0() {
        MobileNatives.requireLinked();
    }

    private static void unwatch0() {
        MobileNatives.requireLinked();
    }

    // The comma separated UUIDs, "" for all. Restarts a running scan
    private static void startScan0(String services) {
        MobileNatives.requireLinked();
    }

    private static void stopScan0() {
        MobileNatives.requireLinked();
    }

    // Android only: Build.VERSION.SDK_INT
    private static int sdk0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // iOS only: the ordinal of PermissionStatus
    private static int permission0() {
        MobileNatives.requireLinked();
        return PermissionStatus.DENIED.ordinal();
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows later
    private static int request0(long request) {
        MobileNatives.requireLinked();
        return 0;
    }

}

// see META-INF/mobile/native/android/mobile_bluetooth.c and ios/mobile_bluetooth.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileBluetooth.class)
final class MobileBluetoothSubstitutions {

    @Substitute
    @CFunction("mobile_bluetooth_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_bluetooth_state")
    private static native int state0();

    @Substitute
    private static void watch0() {
        MobileBluetoothUpcalls.watch();
    }

    @Substitute
    @CFunction("mobile_bluetooth_unwatch")
    private static native void unwatch0();

    @Substitute
    private static void startScan0(String services) {
        try (CTypeConversion.CCharPointerHolder chars = CTypeConversion.toCString(services)) {
            MobileBluetoothUpcalls.startScan(chars.get());
        }
    }

    @Substitute
    @CFunction("mobile_bluetooth_scan_stop")
    private static native void stopScan0();

}

// see META-INF/mobile/native/android/mobile_bluetooth.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobileBluetooth.class)
final class MobileBluetoothAndroid {

    @Substitute
    @CFunction("mobile_bluetooth_sdk")
    private static native int sdk0();

}

// see META-INF/mobile/native/ios/mobile_bluetooth.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileBluetooth.class)
final class MobileBluetoothIos {

    @Substitute
    @CFunction("mobile_bluetooth_permission")
    private static native int permission0();

    @Substitute
    @CFunction("mobile_bluetooth_request_permission")
    private static native int request0(long request);

}
