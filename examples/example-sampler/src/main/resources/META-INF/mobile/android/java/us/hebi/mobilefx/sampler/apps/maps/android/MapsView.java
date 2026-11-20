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

    // A new map around the point [deg], light or dark, the id of its NativeViewHandle in the image
    static int create(final double latitudeDeg, final double longitudeDeg, final boolean dark) {
        return MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                if (!hasKey(activity)) {
                    Log.i(TAG, "sampler: no Maps API key, the map is a plain surface");
                    return surface(activity, dark);
                }
                int status = MapsInitializer.initialize(activity);
                if (status != 0) { // ConnectionResult.SUCCESS
                    Log.i(TAG, "sampler: no Play services for the map (" + status + "), the map is a plain surface");
                    return surface(activity, dark);
                }
                CameraPosition camera = CameraPosition.fromLatLngZoom(new LatLng(latitudeDeg, longitudeDeg), ZOOM);
                MapView view = new MapView(activity, new GoogleMapOptions()
                        .camera(camera)
                        .mapColorScheme(colorScheme(dark)));
                follow(activity, view);
                return view;
            }
        }, null);
    }

    // Moves the map of the id to the point [deg] once it is ready, on any thread. Nothing for a surface or once closed
    static void center(final int id, final double latitudeDeg, final double longitudeDeg) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                View view = MobileNativeViews.get(id);
                if (view instanceof MapView) {
                    ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                        @Override
                        public void onMapReady(GoogleMap map) {
                            LatLng point = new LatLng(latitudeDeg, longitudeDeg);
                            map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, ZOOM));
                        }
                    });
                }
            }
        });
    }

    // Shows the map of the id as the type once it is ready, on any thread: 1 satellite, 2 hybrid, else normal. Nothing
    // for a surface or once closed
    static void setType(final int id, final int type) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                View view = MobileNativeViews.get(id);
                if (view instanceof MapView) {
                    ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                        @Override
                        public void onMapReady(GoogleMap map) {
                            map.setMapType(type == 1 ? GoogleMap.MAP_TYPE_SATELLITE
                                    : type == 2 ? GoogleMap.MAP_TYPE_HYBRID : GoogleMap.MAP_TYPE_NORMAL);
                        }
                    });
                }
            }
        });
    }

    // Shows the map of the id light or dark once it is ready, a surface at once, on any thread. Nothing once closed
    static void setDark(final int id, final boolean dark) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                View view = MobileNativeViews.get(id);
                if (view instanceof MapView) {
                    ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                        @Override
                        public void onMapReady(GoogleMap map) {
                            map.setMapColorScheme(colorScheme(dark));
                        }
                    });
                } else if (view != null) {
                    view.setBackgroundColor(surfaceColor(dark));
                }
            }
        });
    }

    // Shows the user's location as Google's dot on the map of the id once it is ready, on any thread, without Google's
    // button, as the page has its own. Only once the location is permitted, nothing for a surface or once closed
    static void showUserLocation(final int id) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                View view = MobileNativeViews.get(id);
                if (view instanceof MapView) {
                    ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                        @Override
                        public void onMapReady(GoogleMap map) {
                            map.getUiSettings().setMyLocationButtonEnabled(false);
                            map.setMyLocationEnabled(true);
                        }
                    });
                }
            }
        });
    }

    // Keeps the logo, attribution and controls of the map of the id inside the insets [dp] once it is ready, on any
    // thread. Nothing for a surface or once closed
    static void setPadding(final int id, final double top, final double right, final double bottom, final double left) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                final View view = MobileNativeViews.get(id);
                if (view instanceof MapView) {
                    ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                        @Override
                        public void onMapReady(GoogleMap map) {
                            float density = view.getResources().getDisplayMetrics().density;
                            map.setPadding((int) Math.round(left * density), (int) Math.round(top * density),
                                    (int) Math.round(right * density), (int) Math.round(bottom * density));
                        }
                    });
                }
            }
        });
    }

    // The view starts in the activity's current state, resumed, and follows it until it leaves its window, which a
    // close does, or the activity is destroyed
    private static void follow(final Activity activity, final MapView view) {
        view.onCreate(null);
        view.onStart();
        view.onResume();
        final Application application = activity.getApplication();
        final Lifecycle lifecycle = new Lifecycle(activity, view);
        application.registerActivityLifecycleCallbacks(lifecycle);
        application.registerComponentCallbacks(lifecycle);
        view.addOnAttachStateChangeListener(lifecycle);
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

    private static int colorScheme(boolean dark) {
        return dark ? MapColorScheme.DARK : MapColorScheme.LIGHT;
    }

    private static View surface(Context context, boolean dark) {
        View view = new View(context);
        view.setBackgroundColor(surfaceColor(dark));
        return view;
    }

    // Material 3's surface
    private static int surfaceColor(boolean dark) {
        return dark ? 0xFF141218 : 0xFFFEF7FF;
    }

    // MapView's lifecycle calls for one activity, until the view is destroyed
    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks, ComponentCallbacks,
            View.OnAttachStateChangeListener {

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
                started = true;
            }
        }

        @Override
        public void onActivityResumed(Activity activity) {
            if (activity == this.activity) {
                view.onResume();
                resumed = true;
            }
        }

        @Override
        public void onActivityPaused(Activity activity) {
            if (activity == this.activity) {
                view.onPause();
                resumed = false;
            }
        }

        @Override
        public void onActivityStopped(Activity activity) {
            if (activity == this.activity) {
                view.onStop();
                started = false;
            }
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
            if (activity == this.activity) {
                destroy();
            }
        }

        @Override
        public void onConfigurationChanged(Configuration configuration) {
        }

        @Override
        public void onLowMemory() {
            view.onLowMemory();
        }

        @Override
        public void onViewAttachedToWindow(View view) {
        }

        @Override
        public void onViewDetachedFromWindow(View view) {
            destroy();
        }

        // Once, from the state the view is in: after a close in it, after the activity's destroy stopped
        private void destroy() {
            if (destroyed) {
                return;
            }
            destroyed = true;
            if (resumed) {
                view.onPause();
            }
            if (started) {
                view.onStop();
            }
            view.onDestroy();
            view.removeOnAttachStateChangeListener(this);
            activity.getApplication().unregisterActivityLifecycleCallbacks(this);
            activity.getApplication().unregisterComponentCallbacks(this);
        }

        private final Activity activity;
        private final MapView view;
        private boolean started = true;
        private boolean resumed = true;
        private boolean destroyed;

    }

    private MapsView() {
    }

    // Google's zoom level of a city block
    private static final float ZOOM = 17;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    // System.out of the image, where the other sampler: lines are
    private static final String TAG = "stdout";

}
