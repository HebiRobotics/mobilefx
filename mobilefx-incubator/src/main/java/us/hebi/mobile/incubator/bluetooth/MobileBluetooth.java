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
 * Bluetooth LE as a central: the adapter's state, scans for the advertisements of devices nearby,
 * and connections to them, through CoreBluetooth on iOS and BluetoothLeScanner and BluetoothGatt on
 * Android. Foreground only: nothing keeps a scan or a connection going in the background, where iOS
 * and Android throttle or stop them.
 * <p>
 * The module adds Android's BLUETOOTH_SCAN, declared as never used for the location, and
 * BLUETOOTH_CONNECT from Android 12, ACCESS_FINE_LOCATION and the legacy BLUETOOTH and
 * BLUETOOTH_ADMIN before, and the Bluetooth usage description of iOS. Since BLUETOOTH_SCAN is never
 * used for the location, Android leaves out the advertisements of some beacons.
 * <p>
 * Each method says which thread it calls back on.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileBluetooth {

    public enum AdapterState {
        /** no Bluetooth LE on this device, or the desktop */
        UNSUPPORTED,
        /** iOS only: the app may not use Bluetooth, which hides whether it is on */
        UNAUTHORIZED,
        OFF,
        ON,
        /** iOS has not reported yet, or knows nothing without a listener or a scan, or Bluetooth restarts */
        UNKNOWN
    }

    public interface AdapterStateListener {

        void onAdapterState(AdapterState state);

    }

    public interface ScanListener {

        void onScanResult(ScanResult result);

        /** The scan ended and reports no more. MobileBluetooth.scan lists the reasons */
        void onScanFailed(MobileServiceException failure);

    }

    /**
     * @return whether the device has Bluetooth LE, regardless of the permission and of Bluetooth
     * being switched off. False on the desktop and the iOS simulator
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * The current state, from any thread. On iOS UNAUTHORIZED until the permission is granted, since iOS
     * reports more only after the grant. Also UNKNOWN unless a listener watches or a scan runs, since only then the
     * app has a central to ask. UNSUPPORTED on the desktop
     */
    public static AdapterState getAdapterState() {
        return AdapterState.values()[state0()];
    }

    /**
     * Starts watching the adapter with the first listener. A listener gets the current state
     * once after it was added, then each state that differs from the one before. It ends on the
     * newest state, which it may get twice when one arrives while it is added. Never called on the
     * desktop
     *
     * @param listener called with the current state and each new one
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the OS's thread (iOS: central's queue, Android: Bluetooth thread), so the
     *                 listener must not block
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
            // otherwise the first report reaches it with the others
            current = watched;
        }
        // the state when it runs, so one that came in between is not overtaken by an older one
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
     * Stops watching the adapter with the last listener. A state already on its way may still reach
     * the remaining listeners. The listener has to be the same object that was added, also for a method reference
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
     * Whether scans and connections may start, from any thread. Never asks. On Android 12 and
     * later this is the nearby devices permission, BLUETOOTH_SCAN and BLUETOOTH_CONNECT. Before
     * Android 12 it is the precise location, which only a scan needs.
     * On iOS the Bluetooth permission, BLOCKED once the user denied it, since iOS asks only once.
     * DENIED on the desktop
     */
    public static PermissionStatus checkPermission() {
        return getPermission().check();
    }

    /**
     * Asks the user for Bluetooth. iOS asks when the app starts its central, which this does, and
     * only the first time.
     *
     * @return GRANTED, otherwise what checkPermission() returns after the question. Already
     * completed when the user is not asked and on the desktop (DENIED), otherwise completed on the
     * host's main thread on Android and the central's queue on iOS
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return getPermission().request();
    }

    /**
     * Starts a scan for the advertisements that pass the filter, at most about ten a second per
     * device, since the natives drop more. The system runs one scan for all sessions, so a session
     * that adds services restarts it. Android allows five starts in 30 seconds and then delivers no
     * results for the rest of them, so keep a scan open while it is needed instead of starting it
     * again and again.
     * <p>
     * A scan that cannot start or ends on its own fails through the listener with a
     * MobileServiceException:
     * <ul>
     * <li>UNAVAILABLE without Bluetooth LE and on the desktop</li>
     * <li>NOT_PERMITTED without the permission</li>
     * <li>DISABLED with Bluetooth switched off, and before Android 12 also with the location switched
     * off, since such a scan would find nothing. getAdapterState() is ON then and
     * MobileLocation.isEnabled() false</li>
     * <li>FAILED when the system refused the scan</li>
     * </ul>
     * It never asks for the permission. The failure comes after scan returned, except on the desktop
     * with Runnable::run
     *
     * @param listener gets the results until the session is closed or fails, then onScanFailed once
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the OS's thread (iOS: central's queue, Android: Bluetooth thread), so the
     *                 listener must not block
     * @return the session, which close() stops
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
     * Connects to a device by the id that a scan reported. On iOS it has to be a device found by a
     * scan or already connected to the system. Pairing and bonding are not supported yet, and the
     * connection is for the foreground, as scans are.
     * <p>
     * The future fails with a MobileServiceException: UNAVAILABLE without Bluetooth LE and on the
     * desktop, NOT_PERMITTED without the permission, DISABLED with Bluetooth switched off, and
     * FAILED when iOS does not know the device, or when Android gives up early, e.g., for a device
     * out of range. It fails with a TimeoutException if the device does not connect within about 10
     * seconds. In both cases, scan again and connect to the result. It never asks for the
     * permission. cancel() ends the attempt.
     *
     * @return completes on the OS's thread (iOS: central's queue, Android: Bluetooth thread), or
     * on a CompletableFuture.delayedExecutor thread after a timeout
     * @throws IllegalArgumentException for a malformed device id (Android: Bluetooth address, iOS:
     * UUID)
     * @throws IllegalStateException while a connection to the device is open or under way
     */
    public static CompletableFuture<BleConnection> connect(String deviceId) {
        return connect(deviceId, BleConnection.CONNECT_TIMEOUT.toNanos(), TimeUnit.NANOSECONDS);
    }

    /**
     * Same as connect(deviceId) with a custom timeout
     *
     * @param timeout capped at Long.MAX_VALUE ns, about 292 years, as TimeUnit.toNanos does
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

    // A Bluetooth address on Android, the system's UUID on iOS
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
            // a closed session's services stay in the scan, since each restart counts against Android's five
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

    // One of the natives' codes, with the system's text or null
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

    // Upcalls on the OS's thread, which the natives attach to the image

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

    // The natives' codes of a failed scan, and of a connection's, which has no LOCATION_OFF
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
