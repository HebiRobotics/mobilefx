package us.hebi.mobile.location;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.PermissionStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

/**
 * The phone's location while the app is in use, about one fix a second at the best accuracy the
 * phone has, on Android far fewer and coarser with only the approximate location allowed. The
 * module brings Android's ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION
 * permissions and the when-in-use usage description of iOS. Android's fixes come from
 * LocationManager, so it needs no Play services.
 * <p>
 * Each method names the thread it calls back on, MobilePlatform's class doc has how to move a
 * future to another.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileLocation {

    public interface LocationListener {

        void onLocation(Location fix);

    }

    /**
     * One fix. Values the OS does not know are NaN.
     */
    public static final class Location {

        /**
         * @return [ns] the OS's time of the fix on MobilePlatform.clockNanos()
         */
        public long getClockNanos() {
            return nanos;
        }

        /**
         * @return [ms] the fix's time since the Unix epoch
         */
        public long getUtcMillis() {
            return utcMillis;
        }

        /**
         * @return [deg] WGS84, north positive
         */
        public double getLatitude() {
            return latitude;
        }

        /**
         * @return [deg] WGS84, east positive
         */
        public double getLongitude() {
            return longitude;
        }

        /**
         * The altitude as the system's own API reports it, which is not the same quantity on the
         * two: above mean sea level on iOS (CLLocation.altitude), above the WGS84 ellipsoid on
         * Android (Location.getAltitude). One spot reads differently by the local height of the
         * geoid, about 45 m in the Alps and up to about 100 m elsewhere. Flutter's geolocator reports
         * the same.
         *
         * @return [m] above sea level on iOS, above the ellipsoid on Android
         * @see #getEllipsoidalAltitude()
         */
        public double getAltitude() {
            return altitude;
        }

        /**
         * The altitude a satellite fix is computed in, the same quantity on both systems. Not the
         * height on a map or a sign, which is above sea level.
         *
         * @return [m] above the WGS84 ellipsoid
         */
        public double getEllipsoidalAltitude() {
            return ellipsoidalAltitude;
        }

        /**
         * @return [m] radius of 68 % confidence
         */
        public double getHorizontalAccuracy() {
            return horizontalAccuracy;
        }

        /**
         * @return [m] 68 % confidence, of either altitude
         */
        public double getVerticalAccuracy() {
            return verticalAccuracy;
        }

        /**
         * @return [m/s] over ground
         */
        public double getSpeed() {
            return speed;
        }

        /**
         * @return [deg] direction of travel clockwise from true north, 0 to 360. Not the compass,
         * where the phone points
         */
        public double getCourse() {
            return course;
        }

        private Location(long nanos, long utcMillis, double latitude, double longitude, double altitude,
                         double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy,
                         double speed, double course) {
            this.nanos = nanos;
            this.utcMillis = utcMillis;
            this.latitude = latitude;
            this.longitude = longitude;
            this.altitude = altitude;
            this.ellipsoidalAltitude = ellipsoidalAltitude;
            this.horizontalAccuracy = horizontalAccuracy;
            this.verticalAccuracy = verticalAccuracy;
            this.speed = speed;
            this.course = course;
        }

        private final long nanos;
        private final long utcMillis;
        private final double latitude;
        private final double longitude;
        private final double altitude;
        private final double ellipsoidalAltitude;
        private final double horizontalAccuracy;
        private final double verticalAccuracy;
        private final double speed;
        private final double course;

    }

    /**
     * @return whether the phone has a location at all. Says nothing about the permission or about
     * the location being switched off in the settings
     */
    public static boolean isAvailable() {
        return isAvailableNative() != 0;
    }

    /**
     * @return whether the location is switched on in the system's settings, from any thread. Says
     * nothing about the permission
     */
    public static boolean isEnabled() {
        return isEnabledNative() != 0;
    }

    /**
     * Whether the location may be started, from any thread. GRANTED on Android with only the
     * approximate location allowed. BLOCKED on iOS once the user denied it, as iOS asks only once
     */
    public static PermissionStatus checkPermission() {
        if (!Platform.includedIn(Platform.ANDROID.class)) {
            return MobilePlatform.checkAndroidPermission(FINE_LOCATION);
        }
        if (isGrantedNative() != 0) {
            return PermissionStatus.GRANTED;
        }
        return MobilePlatform.checkAndroidPermission(FINE_LOCATION) == PermissionStatus.BLOCKED
                || MobilePlatform.checkAndroidPermission(COARSE_LOCATION) == PermissionStatus.BLOCKED
                ? PermissionStatus.BLOCKED : PermissionStatus.DENIED;
    }

    /**
     * Asks the user for the location while the app is in use. The system shows its question only
     * the first time. Android counts the approximate location as allowed, and asks for the precise
     * one again while only that is granted.
     *
     * @return GRANTED, also with only the approximate location on Android, otherwise what
     * checkPermission() answers after the question. On Android completed already where nobody is
     * asked, otherwise and on iOS on the host's main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            // not GRANTED with only the approximate one of the two granted
            return MobilePlatform.requestAndroidPermissions(FINE_LOCATION, COARSE_LOCATION)
                    .thenApply(both -> both == PermissionStatus.GRANTED || isGrantedNative() != 0 ? PermissionStatus.GRANTED : both);
        }
        CompletableFuture<PermissionStatus> result = new CompletableFuture<>();
        synchronized (requests) {
            requests.add(result);
        }
        requestNative();
        return result;
    }

    /**
     * @param listener called with each fix while started
     * @param executor runs the listener
     */
    public static void addListener(LocationListener listener, Executor executor) {
        listeners.add(new Registration(listener, Objects.requireNonNull(executor, "executor")));
    }

    /**
     * @param listener called on the OS's thread for locations, the main thread on both systems,
     *                 so it must not block
     */
    public static void addListener(LocationListener listener) {
        listeners.add(new Registration(listener, null));
    }

    public static void removeListener(LocationListener listener) {
        for (Registration registration : listeners) {
            if (registration.listener.equals(listener)) {
                listeners.remove(registration);
                return;
            }
        }
    }

    /**
     * Starts the fixes for the listeners, also while they run. A start after the permission was
     * granted or the location switched on is needed.
     *
     * @return false when the location is not available, switched off or not permitted, and
     * nothing starts
     */
    public static boolean start() {
        if (!isAvailable() || !isEnabled() || checkPermission() != PermissionStatus.GRANTED) {
            return false;
        }
        startNative();
        return true;
    }

    /**
     * Does nothing while not running. A fix that is on its way may still reach the listeners
     */
    public static void stop() {
        stopNative();
    }

    // Upcall on the OS's thread, which the natives attach to the image
    @CEntryPoint(name = "mobile_location_on_location")
    static void onLocation(IsolateThread thread, long nanos, long utcMillis, double latitude, double longitude,
                           double altitude, double ellipsoidalAltitude, double horizontalAccuracy,
                           double verticalAccuracy, double speed, double course) {
        if (listeners.isEmpty()) {
            return;
        }
        Location fix = new Location(nanos, utcMillis, latitude, longitude, altitude, ellipsoidalAltitude,
                horizontalAccuracy, verticalAccuracy, speed, course);
        for (Registration registration : listeners) {
            try {
                registration.deliver(() -> registration.listener.onLocation(fix));
            } catch (Throwable t) {
                // the OS's thread has no Java frame below to catch it
                t.printStackTrace();
            }
        }
    }

    private static final class Registration {

        Registration(LocationListener listener, Executor executor) {
            this.listener = Objects.requireNonNull(listener, "listener");
            this.executor = executor;
        }

        void deliver(Runnable call) {
            if (executor == null) {
                call.run();
            } else {
                executor.execute(call);
            }
        }

        final LocationListener listener;
        final Executor executor; // null runs it directly

    }

    // Upcall on the main thread of iOS, once per requestNative
    @CEntryPoint(name = "mobile_location_on_request_answered")
    static void onRequestAnswered(IsolateThread thread, int granted) {
        List<CompletableFuture<PermissionStatus>> answered;
        synchronized (requests) {
            answered = new ArrayList<>(requests);
            requests.clear();
        }
        PermissionStatus status = granted != 0 ? PermissionStatus.GRANTED : checkPermission();
        for (CompletableFuture<PermissionStatus> request : answered) {
            request.complete(status);
        }
    }

    // see src/main/native/android/mobile_location.c and ios/mobile_location.m
    @CFunction("mobile_location_is_available")
    private static native int isAvailableNative();

    @CFunction("mobile_location_is_enabled")
    private static native int isEnabledNative();

    @CFunction("mobile_location_start")
    private static native void startNative();

    @CFunction("mobile_location_stop")
    private static native void stopNative();

    // Android only: either of the two permissions
    @CFunction("mobile_location_is_granted")
    private static native int isGrantedNative();

    // iOS only: answers with onRequestAnswered
    @CFunction("mobile_location_request")
    private static native void requestNative();

    private MobileLocation() {
    }

    private static final String FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION";
    private static final String COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION";
    private static final List<CompletableFuture<PermissionStatus>> requests = new ArrayList<>();
    private static final List<Registration> listeners = new CopyOnWriteArrayList<>();

}
