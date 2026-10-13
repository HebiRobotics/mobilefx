package us.hebi.graalvm.mobile.location;

import org.graalvm.nativeimage.Platform;
import us.hebi.graalvm.mobile.platform.MobilePlatform;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * The phone's location while the app is in use, about one fix a second at the best accuracy the
 * phone has, on Android far fewer and coarser with only the approximate location allowed. The
 * module brings Android's ACCESS_FINE_LOCATION and ACCESS_COARSE_LOCATION
 * permissions and the when-in-use usage description of iOS. Android's fixes come from
 * LocationManager, so it needs no Play services.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileLocation {

    static {
        System.loadLibrary("mobile_location");
    }

    public interface LocationListener {

        void onLocation(Location fix);

    }

    /**
     * One fix. Values the OS does not know are NaN.
     */
    public static final class Location {

        /**
         * @return [ns] the OS's time of the fix on the sensor clock of mobile-sensors:
         * elapsedRealtimeNanos on Android, uptime on iOS
         */
        public long getNanos() {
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
         * geoid, about 45 m in the Alps and up to about 100 m elsewhere. Flutter's geolocator and
         * Gluon Attach report this one.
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
         * @return [deg] direction of travel clockwise from true north, 0 to 360. The course of
         * the movement, not where the phone points
         */
        public double getHeading() {
            return heading;
        }

        private Location(long nanos, long utcMillis, double latitude, double longitude, double altitude,
                         double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy,
                         double speed, double heading) {
            this.nanos = nanos;
            this.utcMillis = utcMillis;
            this.latitude = latitude;
            this.longitude = longitude;
            this.altitude = altitude;
            this.ellipsoidalAltitude = ellipsoidalAltitude;
            this.horizontalAccuracy = horizontalAccuracy;
            this.verticalAccuracy = verticalAccuracy;
            this.speed = speed;
            this.heading = heading;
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
        private final double heading;

    }

    /**
     * @return whether the phone has a location at all. Says nothing about the permission or about
     * the location being switched off in the settings
     */
    public static boolean isAvailable() {
        return isAvailableNative();
    }

    /**
     * Asks the user for the location while the app is in use. The system shows its question only
     * the first time. Android counts the approximate location as allowed, and asks for the precise
     * one again while only that is granted.
     *
     * @return whether the location may be started. On Android completed already where nobody is
     * asked, otherwise and on iOS on the host's main thread
     */
    public static CompletableFuture<Boolean> request() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            // false with only the approximate one of the two granted
            return MobilePlatform.requestPermissions(FINE_LOCATION, COARSE_LOCATION)
                    .thenApply(both -> both || isGrantedNative());
        }
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        synchronized (requests) {
            requests.add(result);
        }
        requestNative();
        return result;
    }

    /**
     * Starts the fixes, or changes the listener while they run. Without the permission nothing
     * arrives, and a start after it was granted is needed.
     *
     * @param listener called on the OS's thread for locations, the main thread on both systems,
     *                 so it must not block
     */
    public static void start(LocationListener listener) {
        MobileLocation.listener = Objects.requireNonNull(listener, "listener");
        startNative();
    }

    /**
     * Does nothing while not running. A fix that is on its way may still reach the listener
     */
    public static void stop() {
        listener = null;
        stopNative();
    }

    // Upcall on the OS's thread, which the natives attach to the image
    private static void onLocation(long nanos, long utcMillis, double latitude, double longitude, double altitude,
                                   double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy,
                                   double speed, double heading) {
        LocationListener current = listener;
        if (current == null) {
            return;
        }
        try {
            current.onLocation(new Location(nanos, utcMillis, latitude, longitude, altitude, ellipsoidalAltitude,
                    horizontalAccuracy, verticalAccuracy, speed, heading));
        } catch (Throwable t) {
            // the OS's thread has no Java frame below to catch it
            t.printStackTrace();
        }
    }

    // Upcall on the main thread of iOS, once per requestNative
    private static void onRequestAnswered(boolean granted) {
        List<CompletableFuture<Boolean>> answered;
        synchronized (requests) {
            answered = new ArrayList<>(requests);
            requests.clear();
        }
        for (CompletableFuture<Boolean> request : answered) {
            request.complete(granted);
        }
    }

    // see src/main/native/android/mobile_location.c and ios/mobile_location.m
    private static native boolean isAvailableNative();

    private static native void startNative();

    private static native void stopNative();

    // Android only: either of the two permissions
    private static native boolean isGrantedNative();

    // iOS only: answers with onRequestAnswered
    private static native void requestNative();

    private MobileLocation() {
    }

    private static final String FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION";
    private static final String COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION";
    private static final List<CompletableFuture<Boolean>> requests = new ArrayList<>();
    private static volatile LocationListener listener;

}
