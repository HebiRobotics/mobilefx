package us.hebi.mobilefx.sampler.apps.maps.android;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.MapsInitializer;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MapColorScheme;
import us.hebi.mobile.platform.android.MobileNativeViews;

/**
 * The Maps app's Google map, which gets its activity's lifecycle as MapView asks. A flat surface instead when the
 * app has no API key (com.google.android.geo.API_KEY, empty unless the Gradle build is given one) or the device no
 * Play services.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class MapsView {

    // A new map around the point [deg], the id of its NativeViewHandle in the image
    static int create(final double latitudeDeg, final double longitudeDeg) {
        return MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                if (!hasKey(activity)) {
                    Log.i(TAG, "sampler: no Maps API key, the map is a plain surface");
                    return surface(activity);
                }
                int status = MapsInitializer.initialize(activity);
                if (status != 0) { // ConnectionResult.SUCCESS
                    Log.i(TAG, "sampler: no Play services for the map (" + status + "), the map is a plain surface");
                    return surface(activity);
                }
                CameraPosition camera = CameraPosition.fromLatLngZoom(new LatLng(latitudeDeg, longitudeDeg), ZOOM);
                MapView view = new MapView(activity, new GoogleMapOptions()
                        .camera(camera)
                        .mapColorScheme(MapColorScheme.FOLLOW_SYSTEM));
                follow(activity, view);
                view.getMapAsync(new OnMapReadyCallback() {
                    @Override
                    public void onMapReady(GoogleMap ready) {
                        map = ready;
                    }
                });
                return view;
            }
        });
    }

    // Moves the map to the point [deg], on any thread
    static void center(final double latitudeDeg, final double longitudeDeg) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (map != null) {
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(latitudeDeg, longitudeDeg), ZOOM));
                }
            }
        });
    }

    // The view starts in the activity's current state, resumed, and follows it until the activity is destroyed
    private static void follow(final Activity activity, final MapView view) {
        view.onCreate(null);
        view.onStart();
        view.onResume();
        final Application application = activity.getApplication();
        final Lifecycle lifecycle = new Lifecycle(activity, view);
        application.registerActivityLifecycleCallbacks(lifecycle);
        application.registerComponentCallbacks(lifecycle);
    }

    private static boolean hasKey(Context context) {
        try {
            ApplicationInfo info = context.getPackageManager()
                    .getApplicationInfo(context.getPackageName(), PackageManager.GET_META_DATA);
            String key = info.metaData == null ? null : info.metaData.getString("com.google.android.geo.API_KEY");
            return key != null && !key.isEmpty();
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    // Material 3's surface, light or dark as the system
    private static View surface(Context context) {
        View view = new View(context);
        int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        view.setBackgroundColor(night == Configuration.UI_MODE_NIGHT_YES ? 0xFF141218 : 0xFFFEF7FF);
        return view;
    }

    // MapView's lifecycle calls for one activity
    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks, ComponentCallbacks {

        Lifecycle(Activity activity, MapView view) {
            this.activity = activity;
            this.view = view;
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
        }

        @Override
        public void onActivityStarted(Activity activity) {
            if (activity == this.activity) {
                view.onStart();
            }
        }

        @Override
        public void onActivityResumed(Activity activity) {
            if (activity == this.activity) {
                view.onResume();
            }
        }

        @Override
        public void onActivityPaused(Activity activity) {
            if (activity == this.activity) {
                view.onPause();
            }
        }

        @Override
        public void onActivityStopped(Activity activity) {
            if (activity == this.activity) {
                view.onStop();
            }
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
            if (activity == this.activity) {
                view.onDestroy();
                map = null;
                activity.getApplication().unregisterActivityLifecycleCallbacks(this);
                activity.getApplication().unregisterComponentCallbacks(this);
            }
        }

        @Override
        public void onConfigurationChanged(Configuration configuration) {
        }

        @Override
        public void onLowMemory() {
            view.onLowMemory();
        }

        private final Activity activity;
        private final MapView view;

    }

    private MapsView() {
    }

    // Google's zoom level of a city block
    private static final float ZOOM = 17;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static GoogleMap map; // UI thread only
    // System.out of the image, where the other sampler: lines are
    private static final String TAG = "stdout";

}
