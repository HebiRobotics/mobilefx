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
 * Reports the location of the phone while the app is in use, with about one fix per second and the best accuracy of the
 * phone. On Android the user may allow only the approximate location. The fixes are then much less frequent and less
 * accurate.
 * <p>
 * The module adds the ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION permissions on Android and the when-in-use usage
 * description on iOS. On Android the fixes come from the LocationManager of the system, so Play services are not
 * needed.
 * <p>
 * Each method says which thread it calls back on. The Javadoc of MobilePlatform explains how to move a future to
 * another thread.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileLocation {

    public interface LocationListener {

        void onLocation(Location fix);

    }

    /**
     * A single fix. Values that the system does not know are NaN.
     */
    public static final class Location {

        /**
         * @return [ns] time of the fix as reported by the system, on the clock of MobilePlatform.clockNanos()
         */
        public long getClockNanos() {
            return nanos;
        }

        /**
         * @return [ms] time of the fix since the Unix epoch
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
         * The height above mean sea level, like on a map or a sign. This is CLLocation.altitude on iOS and
         * Location.getMslAltitudeMeters on Android 14 and later. NaN if the fix has no altitude, and always on Android
         * 13 and older.
         *
         * @return [m] above mean sea level
         * @see #getEllipsoidalAltitude()
         */
        public double getAltitude() {
            return altitude;
        }

        /**
         * The height above the WGS84 ellipsoid, which is what satellite fixes are computed in. It is the same quantity
         * on both systems, but differs from the height on a map or a sign, which is above sea level.
         *
         * @return [m] above the WGS84 ellipsoid
         */
        public double getEllipsoidalAltitude() {
            return ellipsoidalAltitude;
        }

        /**
         * @return [m] radius with 68 % confidence
         */
        public double getHorizontalAccuracy() {
            return horizontalAccuracy;
        }

        /**
         * @return [m] 68 % confidence, for both altitudes
         */
        public double getVerticalAccuracy() {
            return verticalAccuracy;
        }

        /**
         * @return [m/s] speed over ground
         */
        public double getSpeed() {
            return speed;
        }

        /**
         * @return [deg] direction of travel clockwise from true north, 0 to 360. This is not the compass direction that
         * the phone points to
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
     * @return whether the phone can report a location at all, regardless of the permission and of the location switch
     * in the system settings. False on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * @return whether the location is turned on in the system settings, regardless of the permission. Can be called
     * from any thread
     */
    public static boolean isEnabled() {
        return isEnabled0() != 0;
    }

    /**
     * Whether the app may start the location. Can be called from any thread.
     * <ul>
     * <li>Android: also GRANTED if the user only allowed the approximate location</li>
     * <li>iOS: BLOCKED as soon as the user has denied the permission, because iOS asks only once</li>
     * <li>Desktop: DENIED</li>
     * </ul>
     */
    public static PermissionStatus checkPermission() {
        if (!MobilePlatform.isAndroid()) {
            return IOS_LOCATION.check();
        }
        return isGranted0() != 0 ? PermissionStatus.GRANTED : ANDROID_LOCATION.check();
    }

    /**
     * Asks the user for the permission to get the location while the app is in use. The system no longer asks once it
     * is granted or blocked. If the user only allowed the approximate location on Android, another request asks for the
     * precise location.
     *
     * @return GRANTED, or the result of checkPermission() after the user answered. The approximate location on Android
     *         counts as GRANTED. The future may already be completed, e.g., if the permission is granted or on the
     *         desktop (DENIED). Otherwise it completes on the platform thread, see MobilePlatform
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        if (MobilePlatform.isAndroid()) {
            // request() does not return GRANTED if the user only allowed the approximate location
            return ANDROID_LOCATION.request()
                    .thenApply(both -> both.isGranted() || isGranted0() != 0 ? PermissionStatus.GRANTED : both);
        }
        return IOS_LOCATION.request();
    }

    /**
     * @param listener called with each fix while the location is running
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 location thread of the system. This is the main thread on both systems, so the listener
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
     * Starts reporting fixes to the listeners. Calling it again while the location is running is fine. The app has to
     * call this again after the user granted the permission or turned the location on.
     *
     * @return false if nothing was started because the location is not available, turned off, or not permitted
     */
    public static boolean start() {
        if (!isAvailable() || !isEnabled() || !checkPermission().isGranted()) {
            return false;
        }
        start0();
        return true;
    }

    /**
     * Stops the location. Does nothing if it is not running. The listeners may still receive a fix that is already on
     * its way.
     */
    public static void stop() {
        stop0();
    }

    // Upcall on a thread of the system, which the natives attach to the image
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
