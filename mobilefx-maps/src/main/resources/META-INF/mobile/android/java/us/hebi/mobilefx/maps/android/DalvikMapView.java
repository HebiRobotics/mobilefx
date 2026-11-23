package us.hebi.mobilefx.maps.android;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.content.res.Resources;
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
import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapColorScheme;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.VisibleRegion;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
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
                state.markersLost();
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

    // ================== MARKERS ==================

    // Adds a marker of the id at the point [deg] with Google's defaults to the map of the id, on any thread, kept with
    // its options for a view created again. Nothing for a surface or once closed
    static void addMarker(final int id, final int marker, final double latitude, final double longitude) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                if (state == null) {
                    return;
                }
                MarkerOptions options = new MarkerOptions().position(new LatLng(latitude, longitude));
                state.markerOptions.put(marker, options);
                state.addMarker(marker, options);
            }
        });
    }

    // Removes the marker of the id from the map of the id, on any thread. Nothing once closed
    static void removeMarker(final int id, final int marker) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                if (state == null) {
                    return;
                }
                state.markerOptions.remove(marker);
                state.markerIcons.remove(marker);
                Marker removed = state.markers.remove(marker);
                if (removed != null) {
                    removed.remove();
                }
            }
        });
    }

    // Sets a property of the marker of the id on the map of the id, on any thread: 0 position [deg] and 1 anchor in a
    // and b, 2 draggable and 3 visible for a 1, 4 the icon of the id a, Google's pin for 0. Nothing once closed
    static void setMarker(final int id, final int marker, final int property, final double a, final double b) {
        changeMarker(id, marker, new MarkerChange() {
            @Override
            void apply(State state, MarkerOptions options, Marker googleMarker) {
                switch (property) {
                    case 0:
                        options.position(new LatLng(a, b));
                        if (googleMarker != null) {
                            googleMarker.setPosition(options.getPosition());
                        }
                        break;
                    case 1:
                        options.anchor((float) a, (float) b);
                        if (googleMarker != null) {
                            googleMarker.setAnchor((float) a, (float) b);
                        }
                        break;
                    case 2:
                        options.draggable(a != 0);
                        if (googleMarker != null) {
                            googleMarker.setDraggable(a != 0);
                        }
                        break;
                    case 3:
                        options.visible(a != 0);
                        if (googleMarker != null) {
                            googleMarker.setVisible(a != 0);
                        }
                        break;
                    case 4:
                        state.markerIcons.put(marker, (int) a);
                        if (googleMarker != null) {
                            googleMarker.setIcon(state.descriptor((int) a));
                        }
                        break;
                    default:
                        break;
                }
            }
        });
    }

    // Sets the 5 title or 6 snippet of the marker of the id on the map of the id, on any thread, null for none.
    // Nothing once closed
    static void setMarkerText(final int id, final int marker, final int property, final String text) {
        changeMarker(id, marker, new MarkerChange() {
            @Override
            void apply(State state, MarkerOptions options, Marker googleMarker) {
                if (property == 5) {
                    options.title(text);
                    if (googleMarker != null) {
                        googleMarker.setTitle(text);
                    }
                } else {
                    options.snippet(text);
                    if (googleMarker != null) {
                        googleMarker.setSnippet(text);
                    }
                }
            }
        });
    }

    // Keeps the pixels [px] as the icon of the id for the markers of the map of the id, on any thread, scaled by the
    // screen's density. Nothing once closed
    static void addIcon(final int id, final int icon, int[] argb, int width, int height) {
        float density = Resources.getSystem().getDisplayMetrics().density;
        Bitmap pixels = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888);
        final Bitmap bitmap = Bitmap.createScaledBitmap(pixels, Math.max(1, Math.round(width * density)),
                Math.max(1, Math.round(height * density)), true);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                if (state != null) {
                    state.icons.put(icon, bitmap);
                }
            }
        });
    }

    // Drops the icon of the id of the map of the id, which no marker shows any more, on any thread
    static void removeIcon(final int id, final int icon) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                if (state != null) {
                    state.icons.remove(icon);
                    state.descriptors.remove(icon);
                }
            }
        });
    }

    // The change to the options of the marker of the id on the map of the id and to its Google marker, null until the
    // map is ready, on the UI thread. Nothing once closed or for a removed marker
    private static void changeMarker(final int id, final int marker, final MarkerChange change) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = STATES.get(id);
                MarkerOptions options = state == null ? null : state.markerOptions.get(marker);
                if (options != null) {
                    change.apply(state, options, state.markers.get(marker));
                }
            }
        });
    }

    private abstract static class MarkerChange {

        abstract void apply(State state, MarkerOptions options, Marker googleMarker);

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

    // ================== QUERIES ==================

    // Answers the request with the corners [deg] of the map of the id once it is ready, on any thread: near left, near
    // right, far left and far right, each latitude and longitude. None for a surface, nothing once closed
    static void visibleRegion(final int id, final long request) {
        query(id, request, new Query() {
            @Override
            double[] answer(GoogleMap map, float density) {
                VisibleRegion region = map.getProjection().getVisibleRegion();
                return new double[]{region.nearLeft.latitude, region.nearLeft.longitude, region.nearRight.latitude,
                        region.nearRight.longitude, region.farLeft.latitude, region.farLeft.longitude,
                        region.farRight.latitude, region.farRight.longitude};
            }
        });
    }

    // Answers the request with the point [dp] of the view of the id that shows the position [deg] once it is ready, on
    // any thread. None for a surface, nothing once closed
    static void toLocal(final int id, final long request, final double latitude, final double longitude) {
        query(id, request, new Query() {
            @Override
            double[] answer(GoogleMap map, float density) {
                Point point = map.getProjection().toScreenLocation(new LatLng(latitude, longitude));
                return new double[]{point.x / density, point.y / density};
            }
        });
    }

    // Answers the request with the position [deg] the view of the id shows at the point [dp] once it is ready, on any
    // thread. None for a surface, nothing once closed
    static void fromLocal(final int id, final long request, final double x, final double y) {
        query(id, request, new Query() {
            @Override
            double[] answer(GoogleMap map, float density) {
                LatLng position = map.getProjection().fromScreenLocation(
                        new Point((int) Math.round(x * density), (int) Math.round(y * density)));
                return new double[]{position.latitude, position.longitude};
            }
        });
    }

    // Answers the request with the ARGB pixels of the map of the id once it is ready and its tiles have loaded, on any
    // thread. None for a surface, nothing once closed
    static void snapshot(final int id, final long request) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                final State state = STATES.get(id);
                if (state == null) {
                    return;
                }
                View view = MobileNativeViews.get(id);
                if (!(view instanceof MapView)) {
                    nativeSnapshot(state.handle, request, null, 0, 0);
                    return;
                }
                ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                    @Override
                    public void onMapReady(GoogleMap map) {
                        if (state.closed) {
                            return;
                        }
                        GoogleMap.SnapshotReadyCallback callback = new GoogleMap.SnapshotReadyCallback() {
                            @Override
                            public void onSnapshotReady(Bitmap bitmap) {
                                if (state.closed) {
                                    return;
                                }
                                if (bitmap == null) {
                                    nativeSnapshot(state.handle, request, null, 0, 0);
                                    return;
                                }
                                int width = bitmap.getWidth();
                                int height = bitmap.getHeight();
                                int[] pixels = new int[width * height];
                                bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
                                nativeSnapshot(state.handle, request, pixels, width, height);
                            }
                        };
                        if (state.loaded) {
                            map.snapshot(callback);
                        } else {
                            state.snapshots.add(callback);
                        }
                    }
                });
            }
        });
    }

    // The query's answer once the Google map of the id is ready, on the UI thread, none for a surface or the view gone
    // with its activity. Nothing once closed
    private static void query(final int id, final long request, final Query query) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                final State state = STATES.get(id);
                if (state == null) {
                    return;
                }
                final View view = MobileNativeViews.get(id);
                if (!(view instanceof MapView)) {
                    nativeQuery(state.handle, request, null);
                    return;
                }
                ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                    @Override
                    public void onMapReady(GoogleMap map) {
                        if (!state.closed) {
                            nativeQuery(state.handle, request,
                                    query.answer(map, view.getResources().getDisplayMetrics().density));
                        }
                    }
                });
            }
        });
    }

    // A question to a ready Google map, on the UI thread
    private abstract static class Query {
        abstract double[] answer(GoogleMap map, float density);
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
            GoogleMap.OnMapLongClickListener, GoogleMap.OnMarkerClickListener, GoogleMap.OnMarkerDragListener {

        State(long handle, boolean dark) {
            this.handle = handle;
            this.dark = dark;
        }

        @Override
        public void onMapReady(final GoogleMap map) {
            if (closed) {
                return;
            }
            this.map = map;
            loaded = false;
            map.setOnMapLoadedCallback(new GoogleMap.OnMapLoadedCallback() {
                @Override
                public void onMapLoaded() {
                    if (closed || State.this.map != map) {
                        return;
                    }
                    loaded = true;
                    for (GoogleMap.SnapshotReadyCallback snapshot : snapshots) {
                        map.snapshot(snapshot);
                    }
                    snapshots.clear();
                }
            });
            map.getUiSettings().setZoomControlsEnabled(false);
            map.getUiSettings().setMyLocationButtonEnabled(false);
            map.setOnCameraMoveStartedListener(this);
            map.setOnCameraMoveListener(this);
            map.setOnCameraIdleListener(this);
            map.setOnMapClickListener(this);
            map.setOnMapLongClickListener(this);
            map.setOnMarkerClickListener(this);
            map.setOnMarkerDragListener(this);
            addMarkers(map);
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

        // markers

        @Override
        public boolean onMarkerClick(Marker marker) {
            sendMarker(0, marker);
            return false; // Google's info window still opens
        }

        @Override
        public void onMarkerDragStart(Marker marker) {
            sendMarker(1, marker);
        }

        @Override
        public void onMarkerDrag(Marker marker) {
            sendMarker(2, marker);
        }

        @Override
        public void onMarkerDragEnd(Marker marker) {
            sendMarker(3, marker);
        }

        // 0 clicked, 1 drag started, 2 drag, 3 drag ended, a drag's position kept in the options
        private void sendMarker(int type, Marker marker) {
            Object id = marker.getTag();
            MarkerOptions options = id instanceof Integer ? markerOptions.get(id) : null;
            if (closed || options == null) {
                return;
            }
            LatLng position = marker.getPosition();
            if (type != 0) {
                options.position(position);
            }
            nativeMarker(handle, type, (Integer) id, position.latitude, position.longitude);
        }

        // The markers of the options on the map that is ready, all of them again on a view created again
        private void addMarkers(GoogleMap map) {
            markerMap = map;
            for (Map.Entry<Integer, MarkerOptions> options : markerOptions.entrySet()) {
                addMarker(options.getKey(), options.getValue());
            }
        }

        // the marker of the id on the map once it is ready, with its icon
        void addMarker(int id, MarkerOptions options) {
            if (markerMap == null) {
                return;
            }
            Integer icon = markerIcons.get(id);
            options.icon(icon == null ? null : descriptor(icon));
            Marker marker = markerMap.addMarker(options);
            if (marker != null) {
                marker.setTag(id);
                markers.put(id, marker);
            }
        }

        // Google's icon of the id once a map is ready, which BitmapDescriptorFactory needs. Null for 0 or a removed one
        BitmapDescriptor descriptor(int icon) {
            BitmapDescriptor descriptor = descriptors.get(icon);
            Bitmap bitmap = icons.get(icon);
            if (descriptor == null && bitmap != null) {
                descriptor = BitmapDescriptorFactory.fromBitmap(bitmap);
                descriptors.put(icon, descriptor);
            }
            return descriptor;
        }

        // the view's markers went with it, the next one adds them from the options
        void markersLost() {
            markerMap = null;
            markers.clear();
            descriptors.clear();
        }

        // The close hook: no upcall passes the handle after the unregister
        void close() {
            closed = true;
            map = null;
            nativeUnregister(handle);
        }

        private final long handle;
        private GoogleMap map;
        private boolean loaded; // the current map's tiles have loaded, which snapshots wait for
        private final List<GoogleMap.SnapshotReadyCallback> snapshots = new ArrayList<>(); // asked before it loaded
        private boolean closed;
        private boolean lost; // a view went with its activity
        private boolean dark;
        private CameraPosition camera; // set by moveCamera, then read back
        private final Map<String, OnMapReadyCallback> changes = new LinkedHashMap<>(); // the setters' last, by key
        private GoogleMap markerMap; // the map the markers are on, null until it is ready and once its view went
        private final Map<Integer, MarkerOptions> markerOptions = new LinkedHashMap<>(); // by marker id, kept current
        private final Map<Integer, Integer> markerIcons = new HashMap<>(); // icon ids by marker id, none for the pin
        private final Map<Integer, Marker> markers = new HashMap<>(); // markerMap's, by marker id
        private final Map<Integer, Bitmap> icons = new HashMap<>(); // by icon id
        private final Map<Integer, BitmapDescriptor> descriptors = new HashMap<>(); // markerMap's, by icon id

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

    // markers: 0 clicked, 1 drag started, 2 drag, 3 drag ended, at the marker's position
    private static native void nativeMarker(long handle, int type, int marker, double latitude, double longitude);

    // The close's last step: the image releases the handle
    private static native void nativeUnregister(long handle);

    // The numbers that answer the request, none for null
    private static native void nativeQuery(long handle, long request, double[] values);

    // The ARGB pixels that answer the request, none for null
    private static native void nativeSnapshot(long handle, long request, int[] pixels, int width, int height);

    private static final Map<Integer, State> STATES = new ConcurrentHashMap<>(); // by id, until the close
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String TAG = "mobilefx-maps";
    private static final String NO_POINTS_OF_INTEREST =
            "[{\"featureType\":\"poi\",\"stylers\":[{\"visibility\":\"off\"}]}]";

}
