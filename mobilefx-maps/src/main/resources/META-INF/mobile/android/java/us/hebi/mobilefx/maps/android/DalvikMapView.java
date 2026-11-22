package us.hebi.mobilefx.maps.android;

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
import com.google.android.gms.maps.CameraUpdate;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.MapsInitializer;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapColorScheme;
import com.google.android.gms.maps.model.MapStyleOptions;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Google maps of the image's map views, called by the image through JNI (mobilefx_maps.c) on any thread, which get
 * their activity's lifecycle as MapView asks. A flat surface instead when the app has no API key
 * (com.google.android.geo.API_KEY in its manifest) or the device no Play services.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class DalvikMapView {

    // A new map, light or dark, the id of its NativeViewHandle in the image, whose upcalls pass the image's handle
    static int create(long handle, boolean dark) {
        final State state = new State(handle, dark);
        int id = MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                if (!hasKey(activity)) {
                    Log.i(TAG, "no Maps API key, the map is a plain surface");
                    return surface(activity, state.dark);
                }
                int status = MapsInitializer.initialize(activity);
                if (status != 0) { // ConnectionResult.SUCCESS
                    Log.i(TAG, "no Play services for the map (" + status + "), the map is a plain surface");
                    return surface(activity, state.dark);
                }
                MapView view = new MapView(activity, new GoogleMapOptions().mapColorScheme(colorScheme(state.dark)));
                follow(activity, view);
                view.getMapAsync(state);
                return view;
            }
        }, new MobileNativeViews.Closer() {
            @Override
            public void close(View view) {
                STATES.values().remove(state);
                state.close();
            }

            @Override
            public void lost(View view) {
                state.lost = true;
            }
        });
        STATES.put(id, state);
        return id;
    }

    // Moves the camera of the map of the id once it is ready, on any thread, animated for a duration [ms] above 0, the
    // tilt within Google's 0 to 90 [deg]. Nothing for a surface or once closed
    static void moveCamera(final int id, final double latitudeDeg, final double longitudeDeg, final double zoom,
            final double bearingDeg, final double tiltDeg, final int durationMs) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                if (state == null) {
                    return;
                }
                float tilt = (float) Math.max(0, Math.min(90, tiltDeg));
                final CameraPosition camera = new CameraPosition(
                        new LatLng(latitudeDeg, longitudeDeg), (float) zoom, tilt, (float) bearingDeg);
                state.camera = camera;
                View view = MobileNativeViews.get(id);
                if (view instanceof MapView) {
                    ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                        @Override
                        public void onMapReady(GoogleMap map) {
                            CameraUpdate update = CameraUpdateFactory.newCameraPosition(camera);
                            if (durationMs > 0) {
                                map.animateCamera(update, durationMs, null);
                            } else {
                                map.moveCamera(update);
                            }
                        }
                    });
                }
            }
        });
    }

    // Shows the map of the id as the type once it is ready, on any thread: 1 satellite, 2 hybrid, 3 terrain, else
    // normal. Nothing for a surface or once closed
    static void setType(final int id, final int type) {
        whenReady(id, "type", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.setMapType(type == 1 ? GoogleMap.MAP_TYPE_SATELLITE
                        : type == 2 ? GoogleMap.MAP_TYPE_HYBRID
                        : type == 3 ? GoogleMap.MAP_TYPE_TERRAIN : GoogleMap.MAP_TYPE_NORMAL);
            }
        });
    }

    // Shows the map of the id light or dark once it is ready, a surface at once, on any thread. Nothing once closed
    static void setDark(final int id, final boolean dark) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                if (state == null) {
                    return;
                }
                state.dark = dark;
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

    // Shows or hides the user's location as Google's dot on the map of the id once it is ready, on any thread, without
    // Google's button. Only once the location is permitted, nothing for a surface or once closed
    static void showUserLocation(final int id, final boolean shown) {
        whenReady(id, "userLocation", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.getUiSettings().setMyLocationButtonEnabled(false);
                try {
                    map.setMyLocationEnabled(shown);
                } catch (SecurityException e) {
                    Log.i(TAG, "no location permission for the map's dot");
                }
            }
        });
    }

    // Keeps the logo, attribution and controls of the map of the id inside the insets [dp] once it is ready, on any
    // thread. Nothing for a surface or once closed
    static void setPadding(final int id, final double top, final double right, final double bottom, final double left) {
        whenReady(id, "padding", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                View view = MobileNativeViews.get(id); // the current view in a replay
                if (view == null) {
                    return;
                }
                float density = view.getResources().getDisplayMetrics().density;
                map.setPadding((int) Math.round(left * density), (int) Math.round(top * density),
                        (int) Math.round(right * density), (int) Math.round(bottom * density));
            }
        });
    }

    // Turns an option of the map of the id on or off once it is ready, on any thread: 0 compass, 1 buildings, 2 traffic,
    // 3 points of interest (as a style that hides them), 4 scroll, 5 zoom, 6 rotate and 7 tilt gestures. Nothing for a
    // surface or once closed
    static void setOption(final int id, final int option, final boolean on) {
        whenReady(id, "option" + option, new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                switch (option) {
                    case 0: map.getUiSettings().setCompassEnabled(on); break;
                    case 1: map.setBuildingsEnabled(on); break;
                    case 2: map.setTrafficEnabled(on); break;
                    case 3: map.setMapStyle(on ? null : new MapStyleOptions(NO_POINTS_OF_INTEREST)); break;
                    case 4: map.getUiSettings().setScrollGesturesEnabled(on); break;
                    case 5: map.getUiSettings().setZoomGesturesEnabled(on); break;
                    case 6: map.getUiSettings().setRotateGesturesEnabled(on); break;
                    case 7: map.getUiSettings().setTiltGesturesEnabled(on); break;
                    default: break;
                }
            }
        });
    }

    // Keeps the camera of the map of the id within the zoom levels once it is ready, on any thread, NaN for Google's
    // own. Nothing for a surface or once closed
    static void setZoomRange(final int id, final double min, final double max) {
        whenReady(id, "zoomRange", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.resetMinMaxZoomPreference();
                if (!Double.isNaN(min)) {
                    map.setMinZoomPreference((float) min);
                }
                if (!Double.isNaN(max)) {
                    map.setMaxZoomPreference((float) max);
                }
            }
        });
    }

    // Keeps the camera's target of the map of the id within the bounds [deg] once it is ready, on any thread, anywhere
    // for NaN. Nothing for a surface or once closed
    static void setCameraBounds(final int id, final double south, final double west, final double north,
            final double east) {
        whenReady(id, "cameraBounds", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.setLatLngBoundsForCameraTarget(Double.isNaN(south) ? null
                        : new LatLngBounds(new LatLng(south, west), new LatLng(north, east)));
            }
        });
    }

    // Describes the map of the id to screen readers once it is ready, on any thread, empty for none. Nothing for a
    // surface or once closed
    static void setDescription(final int id, final String text) {
        whenReady(id, "description", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.setContentDescription(text);
            }
        });
    }

    // The callback with the Google map of the id once it is ready, on the UI thread, kept in the map's state as the last
    // of its key for a view created again. Nothing for a surface or once closed
    private static void whenReady(final int id, final String key, final OnMapReadyCallback callback) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                if (state == null) {
                    return;
                }
                state.changes.put(key, callback);
                View view = MobileNativeViews.get(id);
                if (view instanceof MapView) {
                    ((MapView) view).getMapAsync(callback);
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

    // What the setters last set on a map and the camera last read back, which a view created again in the next activity
    // starts with, and the listeners of each view's Google map, which read its camera, taps and long presses back into
    // the image until the map's close. On the UI thread
    private static final class State implements OnMapReadyCallback, GoogleMap.OnCameraMoveStartedListener,
            GoogleMap.OnCameraMoveListener, GoogleMap.OnCameraIdleListener, GoogleMap.OnMapClickListener,
            GoogleMap.OnMapLongClickListener {

        State(long handle, boolean dark) {
            this.handle = handle;
            this.dark = dark;
        }

        @Override
        public void onMapReady(GoogleMap map) {
            if (closed) {
                return;
            }
            this.map = map;
            map.getUiSettings().setZoomControlsEnabled(false);
            map.getUiSettings().setMyLocationButtonEnabled(false);
            map.setOnCameraMoveStartedListener(this);
            map.setOnCameraMoveListener(this);
            map.setOnCameraIdleListener(this);
            map.setOnMapClickListener(this);
            map.setOnMapLongClickListener(this);
            if (lost) { // the first view gets the setters' callbacks from the setters
                for (OnMapReadyCallback change : changes.values()) {
                    change.onMapReady(map);
                }
                if (camera != null) {
                    map.moveCamera(CameraUpdateFactory.newCameraPosition(camera));
                }
            }
        }

        @Override
        public void onCameraMoveStarted(int reason) {
            send(0, reason == REASON_GESTURE);
        }

        @Override
        public void onCameraMove() {
            send(1, false);
        }

        @Override
        public void onCameraIdle() {
            send(2, false);
        }

        @Override
        public void onMapClick(LatLng point) {
            if (!closed) {
                nativePress(handle, 0, point.latitude, point.longitude);
            }
        }

        @Override
        public void onMapLongClick(LatLng point) {
            if (!closed) {
                nativePress(handle, 1, point.latitude, point.longitude);
            }
        }

        // 0 move started, 1 move, 2 idle
        private void send(int type, boolean gesture) {
            if (closed || map == null) {
                return;
            }
            camera = map.getCameraPosition();
            nativeCamera(handle, type, camera.target.latitude, camera.target.longitude, camera.zoom, camera.bearing,
                    camera.tilt, gesture);
        }

        // The close hook: no upcall passes the handle after the unregister
        void close() {
            closed = true;
            map = null;
            nativeUnregister(handle);
        }

        private final long handle;
        private GoogleMap map;
        private boolean closed;
        private boolean lost; // a view went with its activity
        private boolean dark;
        private CameraPosition camera; // set by moveCamera, then read back
        private final Map<String, OnMapReadyCallback> changes = new LinkedHashMap<>(); // the setters' last, by key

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

    private DalvikMapView() {
    }

    // 0 move started, 1 move, 2 idle, gesture only for a start by the user's gesture
    private static native void nativeCamera(long handle, int type, double latitude, double longitude, double zoom,
            double bearing, double tilt, boolean gesture);

    // 0 clicked, 1 long pressed, at the point of the map under the finger
    private static native void nativePress(long handle, int type, double latitude, double longitude);

    // The close's last step: the image releases the handle
    private static native void nativeUnregister(long handle);

    private static final Map<Integer, State> STATES = new ConcurrentHashMap<>(); // by id, until the close
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String TAG = "mobilefx-maps";
    private static final String NO_POINTS_OF_INTEREST =
            "[{\"featureType\":\"poi\",\"stylers\":[{\"visibility\":\"off\"}]}]";

}
