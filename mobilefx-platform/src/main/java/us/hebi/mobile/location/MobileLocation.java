package us.hebi.mobile.location;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.internal.Listeners;
import us.hebi.mobile.platform.MobileNatives;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * The phone's location while the app is in use, about one fix a second at the phone's best
 * accuracy. On Android with only the approximate location allowed, the fixes are far fewer and
 * coarser. The module adds Android's ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION
 * permissions and the when-in-use usage description of iOS. Android's fixes come from
 * LocationManager, so it needs no Play services.
 * <p>
 * Each method says which thread it calls back on. MobilePlatform's class doc explains how to move a
 * future to another thread.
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
         * The height above mean sea level, as on a map or a sign: CLLocation.altitude on iOS,
         * Location.getMslAltitudeMeters on Android 14 and later. NaN where the fix has none, and always
         * before Android 14.
         *
         * @return [m] above mean sea level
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
         * @return [deg] direction of travel clockwise from true north, 0 to 360. Not the compass
         * direction the phone points to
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
     * @return whether the phone has a location at all, regardless of the permission and of the
     * location being switched off in the settings. False on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * @return whether the location is switched on in the system's settings, from any thread,
     * regardless of the permission
     */
    public static boolean isEnabled() {
        return isEnabled0() != 0;
    }

    /**
     * Whether the location may be started, from any thread. GRANTED on Android with only the
     * approximate location allowed. BLOCKED on iOS once the user denied it, since iOS asks only once.
     * DENIED on the desktop
     */
    public static PermissionStatus checkPermission() {
        if (!MobilePlatform.isAndroid()) {
            return IOS_LOCATION.check();
        }
        return isGranted0() != 0 ? PermissionStatus.GRANTED : ANDROID_LOCATION.check();
    }

    /**
     * Asks the user for the location while the app is in use. The system shows its question only
     * the first time. Android counts the approximate location as allowed, and asks for the precise
     * one again while only the approximate one is granted.
     *
     * @return GRANTED, also with only the approximate location on Android, otherwise what
     * checkPermission() returns after the question. Already completed when the user is not asked and
     * on the desktop (DENIED), otherwise completed on the host's main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        if (MobilePlatform.isAndroid()) {
            // not GRANTED with only the approximate one of the two granted
            return ANDROID_LOCATION.request()
                    .thenApply(both -> both.isGranted() || isGranted0() != 0 ? PermissionStatus.GRANTED : both);
        }
        return IOS_LOCATION.request();
    }

    /**
     * @param listener called with each fix while started
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 OS's thread for locations. That is the main thread on both systems, so the listener
     *                 must not block
     */
    public static void addLocationListener(LocationListener listener, Executor executor) {
        listeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeLocationListener(LocationListener listener) {
        listeners.remove(listener);
    }

    /**
     * Starts the fixes for the listeners, also while they run. Start again after the permission was
     * granted or the location was switched on.
     *
     * @return false when the location is not available, switched off, or not permitted. In that
     * case nothing starts
     */
    public static boolean start() {
        if (!isAvailable() || !isEnabled() || !checkPermission().isGranted()) {
            return false;
        }
        start0();
        return true;
    }

    /**
     * Does nothing while not running. A fix already on its way may still reach the listeners
     */
    public static void stop() {
        stop0();
    }

    // Upcall on the OS's thread, which the natives attach to the image
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onLocation(IsolateThread thread, long nanos, long utcMillis, double latitude, double longitude,
                           double altitude, double ellipsoidalAltitude, double horizontalAccuracy,
                           double verticalAccuracy, double speed, double course) {
        if (listeners.isEmpty()) {
            return;
        }
        Location fix = new Location(nanos, utcMillis, latitude, longitude, altitude, ellipsoidalAltitude,
                horizontalAccuracy, verticalAccuracy, speed, course);
        listeners.deliver(listener -> listener.onLocation(fix));
    }

    private MobileLocation() {
    }

    private static final String FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION";
    private static final String COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION";
    private static final MobilePermission ANDROID_LOCATION = MobilePermission.ofAndroid(FINE_LOCATION, COARSE_LOCATION);
    private static final MobilePermission IOS_LOCATION = MobilePermission.of(() -> permission0(), request -> request0(request));
    private static final Listeners<LocationListener> listeners = new Listeners<>();

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    private static int isEnabled0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // Android only: either of the two permissions
    private static int isGranted0() {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void start0() {
        MobileNatives.requireLinked();
    }

    private static void stop0() {
        MobileNatives.requireLinked();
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

// see META-INF/mobile/native/android/mobile_location.c and ios/mobile_location.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileLocation.class)
final class MobileLocationSubstitutions {

    @Substitute
    @CFunction("mobile_location_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_location_is_enabled")
    private static native int isEnabled0();

    @Substitute
    private static void start0() {
        MobileLocationUpcalls.start();
    }

    @Substitute
    @CFunction("mobile_location_stop")
    private static native void stop0();

}

// see META-INF/mobile/native/android/mobile_location.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobileLocation.class)
final class MobileLocationAndroid {

    @Substitute
    @CFunction("mobile_location_is_granted")
    private static native int isGranted0();

}

// see META-INF/mobile/native/ios/mobile_location.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileLocation.class)
final class MobileLocationIos {

    @Substitute
    @CFunction("mobile_location_permission")
    private static native int permission0();

    @Substitute
    @CFunction("mobile_location_request_permission")
    private static native int request0(long request);

}
