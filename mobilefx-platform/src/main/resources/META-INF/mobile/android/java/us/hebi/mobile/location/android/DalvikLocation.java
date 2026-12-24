package us.hebi.mobile.location.android;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.LocationRequest;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.util.Log;

/**
 * The Android API calls of MobileLocation, called by the image through JNI (mobile_location.c). They use the
 * LocationManager without Play services and get about one fix per second. Android 12 and later use the fused provider
 * at high accuracy if the phone has one. Otherwise the fixes come from GPS, or from the network if the user only
 * allowed the approximate location.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class DalvikLocation {

    static boolean isAvailable(Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LOCATION)
                && context.getSystemService(Context.LOCATION_SERVICE) != null;
    }

    // The location switch in the settings. isLocationEnabled only reports it since Android 9
    static boolean isEnabled(Context context) {
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 28) {
            return manager.isLocationEnabled();
        }
        return manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    // Approximate counts, since the fused and the network provider work with it
    static boolean isGranted(Context context) {
        return isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)
                || isGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    // A second call replaces the request of the first, since the listener is the same
    static void start(Context context) {
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) {
            return;
        }
        boolean fused = Build.VERSION.SDK_INT >= 31 && manager.hasProvider(LocationManager.FUSED_PROVIDER);
        String provider = fused ? LocationManager.FUSED_PROVIDER
                : isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION) ? LocationManager.GPS_PROVIDER
                : LocationManager.NETWORK_PROVIDER;
        try {
            if (fused) {
                // The plain call asks for balanced power. A Galaxy S20 served this from the network alone
                LocationRequest request = new LocationRequest.Builder(INTERVAL_MILLIS)
                        .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                        .build();
                manager.requestLocationUpdates(provider, request, context.getMainExecutor(), listener);
            } else {
                manager.requestLocationUpdates(provider, INTERVAL_MILLIS, 0, listener, Looper.getMainLooper());
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.e(TAG, "no location from " + provider, e);
        }
    }

    static void stop(Context context) {
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager != null) {
            manager.removeUpdates(listener);
        }
    }

    private static boolean isGranted(Context context, String permission) {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    // Main thread. The status methods are abstract before Android 11
    private static final LocationListener listener = new LocationListener() {

        @Override
        public void onLocationChanged(Location fix) {
            nativeLocation(fix.getElapsedRealtimeNanos(), fix.getTime(), fix.getLatitude(), fix.getLongitude(),
                    Build.VERSION.SDK_INT >= 34 && fix.hasMslAltitude() ? fix.getMslAltitudeMeters() : Double.NaN,
                    fix.hasAltitude() ? fix.getAltitude() : Double.NaN,
                    fix.hasAccuracy() ? fix.getAccuracy() : Double.NaN,
                    fix.hasVerticalAccuracy() ? fix.getVerticalAccuracyMeters() : Double.NaN,
                    fix.hasSpeed() ? fix.getSpeed() : Double.NaN,
                    fix.hasBearing() ? fix.getBearing() : Double.NaN);
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }

    };

    // Calls MobileLocation.onLocation in the image (mobile_location.c)
    private static native void nativeLocation(long nanos, long utcMillis, double latitude, double longitude,
                                              double altitude, double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy,
                                              double speed, double heading);

    private DalvikLocation() {
    }

    private static final String TAG = "mobile-location";
    private static final long INTERVAL_MILLIS = 1000;

}
