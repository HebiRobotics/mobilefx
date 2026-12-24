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
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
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
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapColorScheme;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.VisibleRegion;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polygon;
import com.google.android.gms.maps.model.PolygonOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The Google maps behind the map views in the image. The image calls these methods on any thread through JNI
 * (mobilefx_maps.c).
 * <p>
 * The methods with the id of a map do their work on the UI thread, wait until the map is ready, and do nothing after
 * the map was closed. If the view is created again in a new activity, it gets the last state. MapView has to get the
 * lifecycle events of the activity, so each view passes them on.
 * <p>
 * A map is only a plain surface if the app has no API key (com.google.android.geo.API_KEY in the manifest) or if the
 * device has no Play services. Most methods have no visible effect on a plain surface.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class DalvikMapView {

    // Whether a new map is a Google map and not a plain surface. This requires an API key and Play services
    static boolean isAvailable(Context context) {
        return hasApiKey(context) && GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
                == ConnectionResult.SUCCESS;
    }

    // Creates a light or dark map and returns the id of the NativeViewHandle in the image. The calls back into the
    // image pass the handle
    static int create(long handle, boolean dark) {
        final State state = new State(handle, dark);
        int id = MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                if (!hasApiKey(activity)) {
                    Log.i(TAG, "no Maps API key, the map is a plain surface");
                    return createPlaceholder(activity, state.dark);
                }
                int status = MapsInitializer.initialize(activity);
                if (status != 0) { // ConnectionResult.SUCCESS
                    Log.i(TAG, "no Play services for the map (" + status + "), the map is a plain surface");
                    return createPlaceholder(activity, state.dark);
                }
                MapView view = new MapView(activity, new GoogleMapOptions().mapColorScheme(getColorScheme(state.dark)));
                startLifecycle(activity, view, state);
                state.view = view;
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
            public void onLost(View view) {
                state.lost = true;
                state.forgetMarkers();
                state.forgetShapes();
            }
        });
        // on the UI thread before any later call with the id, since those are posted there too
        if (Looper.myLooper() == Looper.getMainLooper()) {
            STATES.put(id, state);
        } else {
            MAIN.post(() -> STATES.put(id, state));
        }
        return id;
    }

    // Moves the camera. A duration [ms] above 0 animates the move. The tilt is limited to the range of Google Maps from
    // 0 to 90 [deg]. The camera is then sent as type 3 with the sequence of the move. Nothing is sent for a plain
    // surface
    static void moveCamera(int id, double latitudeDeg, double longitudeDeg, double zoom,
            double bearingDeg, double tiltDeg, int durationMs, long sequence) {
        runWithState(id, state -> {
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
                        state.sequence = sequence; // before the call, whose events may come inside it
                        if (durationMs > 0) {
                            map.animateCamera(update, durationMs, null);
                        } else {
                            map.moveCamera(update);
                        }
                        state.sendCamera(3, false);
                    }
                });
            } else {
                state.sequence = sequence;
                state.unapplied = true;
            }
        });
    }

    // Sets the map type: 1 satellite, 2 hybrid, 3 terrain, and normal for any other value
    static void setType(final int id, final int type) {
        runWhenReady(id, "type", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.setMapType(type == 1 ? GoogleMap.MAP_TYPE_SATELLITE
                        : type == 2 ? GoogleMap.MAP_TYPE_HYBRID
                        : type == 3 ? GoogleMap.MAP_TYPE_TERRAIN : GoogleMap.MAP_TYPE_NORMAL);
            }
        });
    }

    // Switches the map between light and dark. A plain surface changes the color immediately
    static void setDark(int id, boolean dark) {
        runWithState(id, state -> {
            state.dark = dark;
            View view = MobileNativeViews.get(id);
            if (view instanceof MapView) {
                ((MapView) view).getMapAsync(new OnMapReadyCallback() {
                    @Override
                    public void onMapReady(GoogleMap map) {
                        map.setMapColorScheme(getColorScheme(dark));
                    }
                });
            } else if (view != null) {
                view.setBackgroundColor(getSurfaceColor(dark));
            }
        });
    }

    // Shows or hides the location of the user as the dot of Google Maps, without the location button. This requires the
    // location permission. Without the permission it is tried again when the activity resumes
    static void setUserLocationShown(final int id, final boolean shown) {
        runWhenReady(id, "userLocation", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.getUiSettings().setMyLocationButtonEnabled(false);
                State state = STATES.get(id);
                try {
                    map.setMyLocationEnabled(shown);
                    if (state != null) {
                        state.locationRefused = false;
                    }
                } catch (SecurityException e) {
                    Log.i(TAG, "no location permission for the map's dot");
                    if (state != null) {
                        state.locationRefused = true;
                    }
                }
            }
        });
    }

    // Keeps the logo, the attribution, and the controls inside the insets [dp]
    static void setPadding(final int id, final double top, final double right, final double bottom, final double left) {
        runWhenReady(id, "padding", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                View view = MobileNativeViews.get(id); // the current view, also if the change is applied again
                State state = STATES.get(id);
                if (view == null || state == null) {
                    return;
                }
                float density = view.getResources().getDisplayMetrics().density;
                state.paddingLeft = (int) Math.round(left * density);
                state.paddingTop = (int) Math.round(top * density);
                state.paddingRight = (int) Math.round(right * density);
                state.paddingBottom = (int) Math.round(bottom * density);
                map.setPadding(state.paddingLeft, state.paddingTop, state.paddingRight, state.paddingBottom);
            }
        });
    }

    // Turns an option on or off: 0 compass, 1 buildings, 2 traffic, 3 points of interest (hidden by a style), and the
    // gestures 4 scroll, 5 zoom, 6 rotate, and 7 tilt
    static void setOption(final int id, final int option, final boolean on) {
        runWhenReady(id, "option" + option, new OnMapReadyCallback() {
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

    // Limits the zoom levels of the camera, NaN for the default limit of Google Maps
    static void setZoomRange(final int id, final double min, final double max) {
        runWhenReady(id, "zoomRange", new OnMapReadyCallback() {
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

    // Limits the target of the camera to the bounds [deg], NaN for no limit
    static void setCameraBounds(final int id, final double south, final double west, final double north,
            final double east) {
        runWhenReady(id, "cameraBounds", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.setLatLngBoundsForCameraTarget(Double.isNaN(south) ? null
                        : new LatLngBounds(new LatLng(south, west), new LatLng(north, east)));
            }
        });
    }

    // Sets the description of the map for screen readers, empty for none
    static void setDescription(final int id, final String text) {
        runWhenReady(id, "description", new OnMapReadyCallback() {
            @Override
            public void onMapReady(GoogleMap map) {
                map.setContentDescription(text);
            }
        });
    }

    // ================== MARKERS ==================

    // Adds a marker at the position [deg] with the defaults of Google Maps. The index is the position in the drawing
    // order, with the lowest marker first. The marker and its options are kept for a view that is created again
    static void addMarker(int id, int marker, double latitude, double longitude, int index) {
        runWithState(id, state -> {
            MarkerOptions options = new MarkerOptions().position(new LatLng(latitude, longitude));
            state.markerOptions.put(marker, options);
            state.markerOrder.add(Math.max(0, Math.min(index, state.markerOrder.size())), marker);
            state.orderMarkers();
            state.addMarker(marker, options);
        });
    }

    static void removeMarker(int id, int marker) {
        runWithState(id, state -> {
            state.markerOptions.remove(marker);
            state.markerIcons.remove(marker);
            state.markerOrder.remove(Integer.valueOf(marker));
            if (state.selected == marker) {
                state.selected = 0;
            }
            Marker removed = state.markers.remove(marker);
            if (removed != null) {
                removed.remove();
            }
            state.orderMarkers();
        });
    }

    // Opens the info window of a marker, and 0 closes the open one. If the marker is not on the map yet, the window
    // opens once the marker is added
    static void selectMarker(int id, int marker) {
        runWithState(id, state -> {
            Marker previous = state.markers.get(state.selected);
            state.selected = marker;
            if (marker != 0) {
                Marker selected = state.markers.get(marker);
                if (selected != null) {
                    selected.showInfoWindow(); // closes any other window
                }
            } else if (previous != null) {
                previous.hideInfoWindow();
            }
        });
    }

    // Sets a property of a marker: 0 position [deg] in a and b, 1 anchor in a and b, 2 draggable if a is 1, 3 visible
    // if a is 1, and 4 the icon with the id a, or the default pin for 0
    static void setMarkerProperty(final int id, final int marker, final int property, final double a, final double b) {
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
                            googleMarker.setIcon(state.getIconDescriptor((int) a));
                        }
                        break;
                    default:
                        break;
                }
            }
        });
    }

    // Sets the title (5) or the snippet (6) of a marker, null for none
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
                if (googleMarker != null && marker == state.selected) {
                    googleMarker.showInfoWindow(); // Google draws the content of an open window only once
                }
            }
        });
    }

    // Stores the pixels as an icon for the markers of the map. The image has scale pixels per dp and is scaled to the
    // density of the screen
    static void addIcon(int id, int icon, int[] argb, int width, int height, double scale) {
        float density = Resources.getSystem().getDisplayMetrics().density;
        Bitmap pixels = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888);
        final Bitmap bitmap = Bitmap.createScaledBitmap(pixels, Math.max(1, (int) Math.round(width * density / scale)),
                Math.max(1, (int) Math.round(height * density / scale)), true);
        runWithState(id, state -> state.icons.put(icon, bitmap));
    }

    // Removes an icon that no marker uses anymore
    static void removeIcon(int id, int icon) {
        runWithState(id, state -> {
            state.icons.remove(icon);
            state.descriptors.remove(icon);
        });
    }

    // Applies a change to the options of a marker and to the Google marker, which is null until the map is ready. Does
    // nothing for a removed marker
    private static void changeMarker(int id, int marker, MarkerChange change) {
        runWithState(id, state -> {
            MarkerOptions options = state.markerOptions.get(marker);
            if (options != null) {
                change.apply(state, options, state.markers.get(marker));
            }
        });
    }

    private abstract static class MarkerChange {

        abstract void apply(State state, MarkerOptions options, Marker googleMarker);

    }

    // Runs the callback with the Google map once it is ready. The last callback of each key is kept for a view that is
    // created again
    private static void runWhenReady(int id, String key, OnMapReadyCallback callback) {
        runWithState(id, state -> {
            state.changes.put(key, callback);
            View view = MobileNativeViews.get(id);
            if (view instanceof MapView) {
                ((MapView) view).getMapAsync(callback);
            } else {
                state.unapplied = true;
            }
        });
    }

    // Runs the action later on the UI thread with the state of the map. Does nothing after the map was closed
    private static void runWithState(int id, Consumer<State> action) {
        MAIN.post(() -> {
            State state = STATES.get(id);
            if (state != null) {
                action.accept(state);
            }
        });
    }

    // ================== SHAPES ==================

    // Adds a shape with the defaults of Google Maps: 0 polyline, 1 polygon, or 2 circle. The index is the position in
    // the drawing order, with the lowest shape first. The shape is kept for a view that is created again
    static void addShape(int id, int shape, int kind, int index) {
        runWithState(id, state -> {
            Shape added = new Shape(kind);
            state.shapes.put(shape, added);
            state.shapeOrder.add(Math.max(0, Math.min(index, state.shapeOrder.size())), shape);
            state.addShape(added);
            state.orderShapes();
        });
    }

    static void removeShape(int id, int shape) {
        runWithState(id, state -> {
            Shape removed = state.shapes.remove(shape);
            if (removed == null) {
                return;
            }
            state.shapeOrder.remove(Integer.valueOf(shape));
            removed.remove();
            state.orderShapes();
        });
    }

    // Sets the points of a polyline or polygon. latLon contains the latitude and longitude [deg] of the points in all
    // rings, and ringSizes contains the number of points in each ring. The outline comes first, followed by the holes
    static void setShapePoints(final int id, final int shape, double[] latLon, int[] ringSizes) {
        final List<List<LatLng>> rings = new ArrayList<>();
        int point = 0;
        for (int size : ringSizes) {
            List<LatLng> ring = new ArrayList<>(size);
            for (int i = 0; i < size; i++, point++) {
                ring.add(new LatLng(latLon[2 * point], latLon[2 * point + 1]));
            }
            rings.add(ring);
        }
        changeShape(id, shape, new ShapeChange() {
            @Override
            void apply(Shape changed) {
                changed.rings = rings;
            }
        });
    }

    // Sets the center [deg] and the radius [m] of a circle
    static void setCircle(final int id, final int shape, final double latitude, final double longitude,
            final double radius) {
        changeShape(id, shape, new ShapeChange() {
            @Override
            void apply(Shape changed) {
                changed.center = new LatLng(latitude, longitude);
                changed.radius = radius;
            }
        });
    }

    // Sets the stroke and fill colors (0xAARRGGBB) and the stroke width [dp] of a shape
    static void setShapeStyle(final int id, final int shape, final int stroke, final double strokeWidth,
            final int fill) {
        changeShape(id, shape, new ShapeChange() {
            @Override
            void apply(Shape changed) {
                changed.styled = true;
                changed.stroke = stroke;
                changed.strokeWidth = (float) strokeWidth;
                changed.fill = fill;
            }
        });
    }

    // Applies a change to a shape, and updates the Google shape if the map is ready. Does nothing for a removed shape
    private static void changeShape(int id, int shape, ShapeChange change) {
        runWithState(id, state -> {
            Shape changed = state.shapes.get(shape);
            if (changed != null) {
                change.apply(changed);
                changed.update();
            }
        });
    }

    private abstract static class ShapeChange {

        abstract void apply(Shape shape);

    }

    // The kind, geometry, and style of a shape, which are kept for a view that is created again. Contains the Google
    // shape once a map is ready. UI thread only
    private static final class Shape {

        Shape(int kind) {
            this.kind = kind;
        }

        // adds the Google shape to the map
        void add(GoogleMap map, int zIndex, float density) {
            this.map = map;
            this.zIndex = zIndex;
            this.density = density;
            update();
        }

        // Updates the geometry and style of the Google shape if it is on a map. The stroke width is scaled by the
        // density. A polygon without points has no Google shape, since Google Maps rejects it
        void update() {
            float width = strokeWidth * density;
            List<LatLng> outline = rings.isEmpty() ? new ArrayList<LatLng>() : rings.get(0);
            if (kind == 1 && outline.isEmpty()) {
                GoogleMap kept = map;
                remove();
                map = kept;
                return;
            }
            if (google == null && map != null) {
                if (kind == 0) {
                    google = map.addPolyline(new PolylineOptions().zIndex(zIndex));
                } else if (kind == 1) {
                    google = map.addPolygon(new PolygonOptions().addAll(outline).zIndex(zIndex));
                } else {
                    google = map.addCircle(new CircleOptions().center(center).radius(radius).zIndex(zIndex));
                }
            }
            if (google instanceof Polyline) {
                Polyline polyline = (Polyline) google;
                polyline.setPoints(outline);
                if (styled) {
                    polyline.setColor(stroke);
                    polyline.setWidth(width);
                }
            } else if (google instanceof Polygon) {
                Polygon polygon = (Polygon) google;
                polygon.setPoints(outline);
                polygon.setHoles(rings.subList(Math.min(1, rings.size()), rings.size()));
                if (styled) {
                    polygon.setStrokeColor(stroke);
                    polygon.setStrokeWidth(width);
                    polygon.setFillColor(fill);
                }
            } else if (google instanceof Circle) {
                Circle circle = (Circle) google;
                circle.setCenter(center);
                circle.setRadius(radius);
                if (styled) {
                    circle.setStrokeColor(stroke);
                    circle.setStrokeWidth(width);
                    circle.setFillColor(fill);
                }
            }
        }

        // also sets the z-index of the Google shape if it is on a map
        void setZIndex(int zIndex) {
            this.zIndex = zIndex;
            if (google instanceof Polyline) {
                ((Polyline) google).setZIndex(zIndex);
            } else if (google instanceof Polygon) {
                ((Polygon) google).setZIndex(zIndex);
            } else if (google instanceof Circle) {
                ((Circle) google).setZIndex(zIndex);
            }
        }

        // removes the Google shape from the map
        void remove() {
            if (google instanceof Polyline) {
                ((Polyline) google).remove();
            } else if (google instanceof Polygon) {
                ((Polygon) google).remove();
            } else if (google instanceof Circle) {
                ((Circle) google).remove();
            }
            google = null;
            map = null;
        }

        private final int kind; // 0 polyline, 1 polygon, 2 circle
        private List<List<LatLng>> rings = new ArrayList<>(); // polyline and polygon: the outline, then each hole
        private LatLng center = new LatLng(0, 0); // circle
        private double radius; // circle [m]
        private boolean styled; // false for the defaults of Google Maps
        private int stroke; // 0xAARRGGBB
        private float strokeWidth; // [dp]
        private int fill; // 0xAARRGGBB
        private Object google; // Polyline, Polygon, or Circle, null until a map is ready and after the view is gone
        private GoogleMap map; // the map with the shape, null until it is ready and after a removal
        private int zIndex;
        private float density = 1; // [px/dp] of the view the map is in

    }

    // ================== QUERIES ==================

    // Answers the request with the visible corners [deg]: near left, near right, far left, and far right, each as
    // latitude and longitude. A plain surface answers with null
    static void requestVisibleRegion(final int id, final long request) {
        runQuery(id, request, new Query() {
            @Override
            double[] answer(GoogleMap map, float density) {
                VisibleRegion region = map.getProjection().getVisibleRegion();
                return new double[]{region.nearLeft.latitude, region.nearLeft.longitude, region.nearRight.latitude,
                        region.nearRight.longitude, region.farLeft.latitude, region.farLeft.longitude,
                        region.farRight.latitude, region.farRight.longitude};
            }
        });
    }

    // Answers the request with the point [dp] in the view that shows the position [deg]. A plain surface answers with
    // null
    static void requestPoint(final int id, final long request, final double latitude, final double longitude) {
        runQuery(id, request, new Query() {
            @Override
            double[] answer(GoogleMap map, float density) {
                Point point = map.getProjection().toScreenLocation(new LatLng(latitude, longitude));
                return new double[]{point.x / density, point.y / density};
            }
        });
    }

    // Answers the request with the position [deg] at the point [dp] in the view. A plain surface answers with null
    static void requestCoordinate(final int id, final long request, final double x, final double y) {
        runQuery(id, request, new Query() {
            @Override
            double[] answer(GoogleMap map, float density) {
                LatLng position = map.getProjection().fromScreenLocation(
                        new Point((int) Math.round(x * density), (int) Math.round(y * density)));
                return new double[]{position.latitude, position.longitude};
            }
        });
    }

    // Answers the request with the ARGB pixels of the map once the tiles have loaded. A plain surface answers with null
    static void requestSnapshot(int id, long request) {
        runWithState(id, state -> {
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
        });
    }

    // Answers the query once the Google map is ready. The answer is null for a plain surface, or if the view was
    // removed together with the activity
    private static void runQuery(int id, long request, Query query) {
        runWithState(id, state -> {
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
        });
    }

    // A query for a Google map that is ready, on the UI thread
    private abstract static class Query {
        abstract double[] answer(GoogleMap map, float density);
    }

    // Starts the view as resumed, which is the current state of the activity. The view then follows the activity until
    // it is removed from the window, e.g. by a close, or until the activity is destroyed
    private static void startLifecycle(final Activity activity, final MapView view, final State state) {
        view.onCreate(null);
        view.onStart();
        view.onResume();
        final Application application = activity.getApplication();
        final LifecycleCallbacks lifecycle = new LifecycleCallbacks(activity, view, state);
        application.registerActivityLifecycleCallbacks(lifecycle);
        application.registerComponentCallbacks(lifecycle);
        view.addOnAttachStateChangeListener(lifecycle);
    }

    private static boolean hasApiKey(Context context) {
        try {
            ApplicationInfo info = context.getPackageManager()
                    .getApplicationInfo(context.getPackageName(), PackageManager.GET_META_DATA);
            String key = info.metaData == null ? null : info.metaData.getString("com.google.android.geo.API_KEY");
            return key != null && !key.isEmpty();
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static int getColorScheme(boolean dark) {
        return dark ? MapColorScheme.DARK : MapColorScheme.LIGHT;
    }

    private static View createPlaceholder(Context context, boolean dark) {
        View view = new View(context);
        view.setBackgroundColor(getSurfaceColor(dark));
        return view;
    }

    // the surface color of Material 3
    private static int getSurfaceColor(boolean dark) {
        return dark ? 0xFF141218 : 0xFFFEF7FF;
    }

    // The state of a map, which is kept when the view is created again in the next activity. It contains the last
    // values from the setters and the last camera. It is also the listener of the Google map and sends the camera,
    // taps, and long presses to the image until the map is closed. UI thread only
    private static final class State implements OnMapReadyCallback, GoogleMap.OnCameraMoveStartedListener,
            GoogleMap.OnCameraMoveListener, GoogleMap.OnCameraIdleListener, GoogleMap.OnMapClickListener,
            GoogleMap.OnMapLongClickListener, GoogleMap.OnMarkerClickListener, GoogleMap.OnMarkerDragListener,
            GoogleMap.OnInfoWindowCloseListener {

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
            map.getUiSettings().setMapToolbarEnabled(false);
            map.getUiSettings().setMyLocationButtonEnabled(false);
            map.setOnCameraMoveStartedListener(this);
            map.setOnCameraMoveListener(this);
            map.setOnCameraIdleListener(this);
            map.setOnMapClickListener(this);
            map.setOnMapLongClickListener(this);
            map.setOnMarkerClickListener(this);
            map.setOnInfoWindowCloseListener(this);
            map.setOnMarkerDragListener(this);
            addMarkers(map);
            addShapes(map);
            if (lost || unapplied) { // only if the view was created again or the setters ran before it
                unapplied = false;
                for (OnMapReadyCallback change : changes.values()) {
                    change.onMapReady(map);
                }
                if (camera != null) {
                    map.moveCamera(CameraUpdateFactory.newCameraPosition(camera));
                    sendCamera(3, false);
                }
            }
        }

        @Override
        public void onCameraMoveStarted(int reason) {
            sendCamera(0, reason == REASON_GESTURE);
        }

        @Override
        public void onCameraMove() {
            sendCamera(1, false);
        }

        @Override
        public void onCameraIdle() {
            sendCamera(2, false);
        }

        @Override
        public void onMapClick(LatLng point) {
            if (!closed) {
                deselect(); // a marker without a title has no info window that Google would close
                nativePress(handle, 0, point.latitude, point.longitude);
            }
        }

        @Override
        public void onMapLongClick(LatLng point) {
            if (!closed) {
                nativePress(handle, 1, point.latitude, point.longitude);
            }
        }

        // 0 move started, 1 move, 2 idle, 3 a move was applied. Includes the sequence of the last move and the corners
        // of the area inside the padding, which are null if the view has no size
        private void sendCamera(int type, boolean gesture) {
            if (closed || map == null) {
                return;
            }
            camera = map.getCameraPosition();
            nativeCamera(handle, type, camera.target.latitude, camera.target.longitude, camera.zoom, camera.bearing,
                    camera.tilt, gesture, sequence, computeCorners());
        }

        // near left, near right, far left, and far right, each as x and y [dp], latitude, and longitude. Null if the
        // view has no size
        private double[] computeCorners() {
            if (view == null || view.getWidth() <= 0 || view.getHeight() <= 0) {
                return null;
            }
            float density = view.getResources().getDisplayMetrics().density;
            int left = paddingLeft;
            int right = view.getWidth() - paddingRight;
            int top = paddingTop;
            int bottom = view.getHeight() - paddingBottom;
            computeCorner(0, left, bottom, density);
            computeCorner(1, right, bottom, density);
            computeCorner(2, left, top, density);
            computeCorner(3, right, top, density);
            return corners;
        }

        private void computeCorner(int index, int x, int y, float density) {
            LatLng position = map.getProjection().fromScreenLocation(new Point(x, y));
            corners[4 * index] = x / density;
            corners[4 * index + 1] = y / density;
            corners[4 * index + 2] = position.latitude;
            corners[4 * index + 3] = position.longitude;
        }

        // markers

        @Override
        public boolean onMarkerClick(Marker marker) {
            Object id = marker.getTag();
            if (id instanceof Integer) {
                selected = (Integer) id;
            }
            sendMarker(0, marker);
            marker.showInfoWindow(); // Google's own click would also move the camera and show the toolbar
            return true;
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

        @Override
        public void onInfoWindowClose(Marker marker) {
            Object id = marker.getTag();
            if (id instanceof Integer && (Integer) id == selected) {
                deselect();
            }
        }

        // deselects the selected marker if there is one
        private void deselect() {
            if (selected == 0) {
                return;
            }
            Marker marker = markers.get(selected);
            selected = 0;
            if (marker != null) {
                sendMarker(4, marker);
            }
        }

        // 0 clicked, 1 drag started, 2 drag, 3 drag ended, 4 deselected. The position of a drag is also stored in the
        // options
        private void sendMarker(int type, Marker marker) {
            Object id = marker.getTag();
            MarkerOptions options = id instanceof Integer ? markerOptions.get(id) : null;
            if (closed || options == null) {
                return;
            }
            LatLng position = marker.getPosition();
            if (type >= 1 && type <= 3) {
                options.position(position);
            }
            nativeMarker(handle, type, (Integer) id, position.latitude, position.longitude);
        }

        // Adds all markers to a map that is ready, also after the view was created again
        private void addMarkers(GoogleMap map) {
            markerMap = map;
            for (Map.Entry<Integer, MarkerOptions> options : markerOptions.entrySet()) {
                addMarker(options.getKey(), options.getValue());
            }
        }

        // adds the marker and its icon if the map is ready
        void addMarker(int id, MarkerOptions options) {
            if (markerMap == null) {
                return;
            }
            Integer icon = markerIcons.get(id);
            options.icon(icon == null ? null : getIconDescriptor(icon));
            Marker marker = markerMap.addMarker(options);
            if (marker != null) {
                marker.setTag(id);
                markers.put(id, marker);
                if (id == selected) {
                    marker.showInfoWindow();
                }
            }
        }

        // The Google icon for the id. Requires a map that is ready, because BitmapDescriptorFactory needs it. Null for
        // 0 or a removed icon
        BitmapDescriptor getIconDescriptor(int icon) {
            BitmapDescriptor descriptor = descriptors.get(icon);
            Bitmap bitmap = icons.get(icon);
            if (descriptor == null && bitmap != null) {
                descriptor = BitmapDescriptorFactory.fromBitmap(bitmap);
                descriptors.put(icon, descriptor);
            }
            return descriptor;
        }

        // sets the z-index of each marker to its position in the order, called after a marker was added or removed
        void orderMarkers() {
            for (int i = 0; i < markerOrder.size(); i++) {
                markerOptions.get(markerOrder.get(i)).zIndex(i);
                Marker marker = markers.get(markerOrder.get(i));
                if (marker != null) {
                    marker.setZIndex(i);
                }
            }
        }

        // the markers were removed together with the view. The next view adds them again from the options
        void forgetMarkers() {
            markerMap = null;
            markers.clear();
            descriptors.clear();
        }

        // shapes

        // Adds all shapes in order to a map that is ready, also after the view was created again
        private void addShapes(GoogleMap map) {
            shapeMap = map;
            for (int i = 0; i < shapeOrder.size(); i++) {
                shapes.get(shapeOrder.get(i)).add(map, i, getDensity());
            }
        }

        // adds the shape if the map is ready. orderShapes sets the z-index afterwards
        void addShape(Shape shape) {
            if (shapeMap != null) {
                shape.add(shapeMap, 0, getDensity());
            }
        }

        // the density [px/dp] of the current view, or of the system for a plain surface
        private float getDensity() {
            return (view == null ? Resources.getSystem() : view.getResources()).getDisplayMetrics().density;
        }

        // sets the z-index of each shape to its position in the order, called after a shape was added or removed
        void orderShapes() {
            for (int i = 0; i < shapeOrder.size(); i++) {
                shapes.get(shapeOrder.get(i)).setZIndex(i);
            }
        }

        // the shapes were removed together with the view. The next view adds them again
        void forgetShapes() {
            shapeMap = null;
            for (Shape shape : shapes.values()) {
                shape.google = null;
                shape.map = null;
            }
        }

        // Called when the map is closed. Nothing may use the handle after the unregister
        void close() {
            closed = true;
            map = null;
            nativeUnregister(handle);
        }

        private final long handle;
        private GoogleMap map;
        private boolean loaded; // whether the tiles of the current map have loaded. Snapshots wait for this
        private final List<GoogleMap.SnapshotReadyCallback> snapshots = new ArrayList<>(); // requested before it loaded
        private boolean closed;
        private boolean lost; // a view was removed together with its activity
        private boolean unapplied; // a change was recorded while there was no view
        private boolean locationRefused; // the location dot waits for the permission
        private boolean dark;
        private CameraPosition camera; // set by moveCamera, then read back
        private long sequence; // of the last applied move, sent with every camera
        private MapView view; // the current view, null for a surface
        private int paddingLeft; // [px], as last set
        private int paddingTop; // [px]
        private int paddingRight; // [px]
        private int paddingBottom; // [px]
        private final double[] corners = new double[16]; // reused, since JNI copies it inside each send
        private final Map<String, OnMapReadyCallback> changes = new LinkedHashMap<>(); // the last change of each key
        private GoogleMap markerMap; // the map with the markers, null until it is ready and after the view was removed
        private final Map<Integer, MarkerOptions> markerOptions = new LinkedHashMap<>(); // by marker id, kept current
        private final Map<Integer, Integer> markerIcons = new HashMap<>(); // icon ids by marker id, none for the pin
        private final Map<Integer, Marker> markers = new HashMap<>(); // on markerMap, by marker id
        private final List<Integer> markerOrder = new ArrayList<>(); // marker ids, the lowest first
        private int selected; // the marker whose info window is open, 0 for none
        private final Map<Integer, Bitmap> icons = new HashMap<>(); // by icon id
        private final Map<Integer, BitmapDescriptor> descriptors = new HashMap<>(); // for markerMap, by icon id
        private GoogleMap shapeMap; // the map with the shapes, null until it is ready and after the view was removed
        private final Map<Integer, Shape> shapes = new HashMap<>(); // by shape id
        private final List<Integer> shapeOrder = new ArrayList<>(); // shape ids, the lowest first

    }

    // Forwards the lifecycle of an activity to a MapView until the view is destroyed
    private static final class LifecycleCallbacks implements Application.ActivityLifecycleCallbacks, ComponentCallbacks,
            View.OnAttachStateChangeListener {

        LifecycleCallbacks(Activity activity, MapView view, State state) {
            this.activity = activity;
            this.view = view;
            this.state = state;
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
                OnMapReadyCallback userLocation = state.changes.get("userLocation");
                if (state.locationRefused && userLocation != null) {
                    view.getMapAsync(userLocation);
                }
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

        // Runs only once. Pauses and stops the view first if that has not happened yet, e.g. when the map is closed
        // while the activity is resumed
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
        private final State state;
        private boolean started = true;
        private boolean resumed = true;
        private boolean destroyed;

    }

    private DalvikMapView() {
    }

    // 0 move started, 1 move, 2 idle, 3 a move was applied. gesture is only true for type 0, if the user started the
    // move with a gesture. sequence is the one of the last move, and corners contains 16 numbers or is null
    private static native void nativeCamera(long handle, int type, double latitude, double longitude, double zoom,
            double bearing, double tilt, boolean gesture, long sequence, double[] corners);

    // 0 clicked, 1 long pressed, with the position on the map under the finger
    private static native void nativePress(long handle, int type, double latitude, double longitude);

    // 0 clicked, 1 drag started, 2 drag, 3 drag ended, 4 deselected, with the position of the marker
    private static native void nativeMarker(long handle, int type, int marker, double latitude, double longitude);

    // The last step of a close, where the image releases the handle
    private static native void nativeUnregister(long handle);

    // The values that answer the request, or null for none
    private static native void nativeQuery(long handle, long request, double[] values);

    // The ARGB pixels that answer the request, or null for none
    private static native void nativeSnapshot(long handle, long request, int[] pixels, int width, int height);

    private static final Map<Integer, State> STATES = new HashMap<>(); // by id until the map is closed, UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String TAG = "mobilefx-maps";
    private static final String NO_POINTS_OF_INTEREST =
            "[{\"featureType\":\"poi\",\"stylers\":[{\"visibility\":\"off\"}]}]";

}
