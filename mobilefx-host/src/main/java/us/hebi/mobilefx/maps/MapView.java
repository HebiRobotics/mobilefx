package us.hebi.mobilefx.maps;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ModifiableObservableListBase;
import javafx.collections.ObservableList;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.image.PixelReader;
import javafx.scene.paint.Color;
import javafx.util.Duration;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CDoublePointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.CIntPointer;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobile.platform.internal.NativeHandles;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.internal.FxThread;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Shows the native map in the scene, which is MKMapView on iOS and the MapView of Google Maps on Android. The map is
 * light or dark like the scene, and screen readers can enter it. It has to be closed once it is no longer needed.
 * <p>
 * On Android the map needs Play services and an API key (com.google.android.geo.API_KEY in the app manifest). Without
 * them it is a plain surface, see {@link #isAvailable()}. On the desktop it shows the placeholder of NativeView.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
@Reachable(condition = Object.class, resources = "map-view.css")
public class MapView extends NativeView {

    /**
     * The look of the map. SATELLITE is the imagery configuration in MapKit, and STANDARD is the normal type in Google
     * Maps.
     */
    public enum MapType {
        STANDARD, SATELLITE, HYBRID,
        /** The terrain map of Google Maps. iOS has no terrain map and shows STANDARD instead */
        TERRAIN
    }

    /** Creates a map at zoom level 2, centered on latitude 0 and longitude 0 */
    public MapView() {
        var self = new MapView[1];
        ObjectHandle upcalls = MAPS.create(self);
        var map = NativeViewHandle.of(create0(upcalls, MobileTheme.isDark() ? 1 : 0));
        if (map.getId() == 0) {
            MAPS.destroy(upcalls);
        }
        map.setAppearanceHandler(appearance -> setDark(map, appearance == MobilePlatform.Appearance.DARK));
        super(MobileFx.createPeer(map));
        self[0] = this;
        setNativeAccessibility(true);
        accessibleTextProperty().addListener(observable -> setDescription());
        widthProperty().addListener(observable -> cornerProjection = null);
        heightProperty().addListener(observable -> cornerProjection = null);
        mapPadding.addListener(observable -> cornerProjection = null);
        moveCamera(WORLD);
    }

    /**
     * Whether the platform can draw maps. This is always true on iOS and always false on the desktop. Android needs an
     * API key in the manifest and Play services.
     */
    public static boolean isAvailable() {
        return available0() != 0;
    }

    /**
     * Moves the map to the camera without an animation. getCamera() returns the new camera right away. Once the map has
     * moved, it returns the camera that the map shows, which includes the limits of the zoom range and cameraBounds.
     * Does nothing if the map is closed.
     */
    public void moveCamera(MapCamera camera) {
        setCamera(Objects.requireNonNull(camera, "camera"), 0);
    }

    /**
     * Animates the map to the camera. The duration only applies on Android, because MapKit chooses the duration on iOS.
     * getCamera() returns the new camera right away. Once the animation has stopped, it returns the camera that the map
     * shows. Does nothing if the map is closed.
     */
    public void animateCamera(MapCamera camera, Duration duration) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(duration, "duration");
        setCamera(camera, (int) Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(duration.toMillis()))));
    }

    public final MapCamera getCamera() {
        return camera.get();
    }

    /**
     * The camera of the map. Moves and animations set the new camera right away. Afterwards, the property has the
     * camera that the map shows, and it changes on every frame while the user moves the map.
     */
    public final ReadOnlyObjectProperty<MapCamera> cameraProperty() {
        return camera.getReadOnlyProperty();
    }

    public final EventHandler<? super MapCameraEvent> getOnCameraMoveStarted() {
        return onCameraMoveStarted.get();
    }

    public final void setOnCameraMoveStarted(EventHandler<? super MapCameraEvent> value) {
        onCameraMoveStarted.set(value);
    }

    /** Called when the camera starts to move, either by a gesture of the user or by the app */
    public final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraMoveStartedProperty() {
        return onCameraMoveStarted;
    }

    public final EventHandler<? super MapCameraEvent> getOnCameraMove() {
        return onCameraMove.get();
    }

    public final void setOnCameraMove(EventHandler<? super MapCameraEvent> value) {
        onCameraMove.set(value);
    }

    /** Called on every frame while the camera moves */
    public final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraMoveProperty() {
        return onCameraMove;
    }

    public final EventHandler<? super MapCameraEvent> getOnCameraIdle() {
        return onCameraIdle.get();
    }

    public final void setOnCameraIdle(EventHandler<? super MapCameraEvent> value) {
        onCameraIdle.set(value);
    }

    /** Called once the camera has stopped */
    public final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraIdleProperty() {
        return onCameraIdle;
    }

    public final EventHandler<? super MapEvent> getOnMapClicked() {
        return onMapClicked.get();
    }

    public final void setOnMapClicked(EventHandler<? super MapEvent> value) {
        onMapClicked.set(value);
    }

    /** Called when the user taps the map */
    public final ObjectProperty<EventHandler<? super MapEvent>> onMapClickedProperty() {
        return onMapClicked;
    }

    public final EventHandler<? super MapEvent> getOnMapLongPressed() {
        return onMapLongPressed.get();
    }

    public final void setOnMapLongPressed(EventHandler<? super MapEvent> value) {
        onMapLongPressed.set(value);
    }

    /**
     * Called once when the user long-presses the map. On Android this includes long presses on markers that are not
     * draggable, which is the behavior of Google Maps.
     */
    public final ObjectProperty<EventHandler<? super MapEvent>> onMapLongPressedProperty() {
        return onMapLongPressed;
    }

    public final MapType getMapType() {
        return mapType.get();
    }

    public final void setMapType(MapType value) {
        mapType.set(value);
    }

    /** The look of the map, STANDARD by default */
    public final ObjectProperty<MapType> mapTypeProperty() {
        return mapType;
    }

    public final boolean isShowsUserLocation() {
        return showsUserLocation.get();
    }

    public final void setShowsUserLocation(boolean value) {
        showsUserLocation.set(value);
    }

    /**
     * Whether the map shows a dot at the location of the user, false by default. This needs the location permission.
     */
    public final BooleanProperty showsUserLocationProperty() {
        return showsUserLocation;
    }

    public final Insets getMapPadding() {
        return mapPadding.get();
    }

    public final void setMapPadding(Insets value) {
        mapPadding.set(value);
    }

    /**
     * The insets [scene px] that keep the logo, the attribution, and the controls of the map away from the edges of the
     * view, empty by default. The camera target is at the center of the remaining area. Once set, the insets replace
     * the safe area of the map on iOS.
     */
    public final ObjectProperty<Insets> mapPaddingProperty() {
        return mapPadding;
    }

    public final boolean isShowsCompass() {
        return showsCompass.get();
    }

    public final void setShowsCompass(boolean value) {
        showsCompass.set(value);
    }

    /** Whether the map has a compass, true by default. Both platforms only show it once the map is rotated. */
    public final BooleanProperty showsCompassProperty() {
        return showsCompass;
    }

    public final boolean isShowsBuildings() {
        return showsBuildings.get();
    }

    public final void setShowsBuildings(boolean value) {
        showsBuildings.set(value);
    }

    /** Whether the map shows the shapes of buildings, true by default */
    public final BooleanProperty showsBuildingsProperty() {
        return showsBuildings;
    }

    public final boolean isShowsTraffic() {
        return showsTraffic.get();
    }

    public final void setShowsTraffic(boolean value) {
        showsTraffic.set(value);
    }

    /** Whether the map shows the traffic on the roads, false by default */
    public final BooleanProperty showsTrafficProperty() {
        return showsTraffic;
    }

    public final boolean isShowsPointsOfInterest() {
        return showsPointsOfInterest.get();
    }

    public final void setShowsPointsOfInterest(boolean value) {
        showsPointsOfInterest.set(value);
    }

    /** Whether the map shows shops, restaurants, and other places of interest, true by default */
    public final BooleanProperty showsPointsOfInterestProperty() {
        return showsPointsOfInterest;
    }

    public final boolean isScrollGesturesEnabled() {
        return scrollGesturesEnabled.get();
    }

    public final void setScrollGesturesEnabled(boolean value) {
        scrollGesturesEnabled.set(value);
    }

    /** Whether the user can drag the map, true by default */
    public final BooleanProperty scrollGesturesEnabledProperty() {
        return scrollGesturesEnabled;
    }

    public final boolean isZoomGesturesEnabled() {
        return zoomGesturesEnabled.get();
    }

    public final void setZoomGesturesEnabled(boolean value) {
        zoomGesturesEnabled.set(value);
    }

    /** Whether the user can zoom the map with a pinch or a double tap, true by default */
    public final BooleanProperty zoomGesturesEnabledProperty() {
        return zoomGesturesEnabled;
    }

    public final boolean isRotateGesturesEnabled() {
        return rotateGesturesEnabled.get();
    }

    public final void setRotateGesturesEnabled(boolean value) {
        rotateGesturesEnabled.set(value);
    }

    /** Whether the user can rotate the map by twisting two fingers, true by default */
    public final BooleanProperty rotateGesturesEnabledProperty() {
        return rotateGesturesEnabled;
    }

    public final boolean isTiltGesturesEnabled() {
        return tiltGesturesEnabled.get();
    }

    public final void setTiltGesturesEnabled(boolean value) {
        tiltGesturesEnabled.set(value);
    }

    /** Whether the user can tilt the map with a two-finger drag, true by default */
    public final BooleanProperty tiltGesturesEnabledProperty() {
        return tiltGesturesEnabled;
    }

    public final double getMinZoom() {
        return minZoom.get();
    }

    public final void setMinZoom(double value) {
        minZoom.set(value);
    }

    /**
     * The smallest zoom level of the camera. The default is NaN, which uses the limit of the platform. The value is
     * approximate on iOS, because MapKit limits the distance of the camera, and the distance is converted at the
     * current latitude and view size.
     */
    public final DoubleProperty minZoomProperty() {
        return minZoom;
    }

    public final double getMaxZoom() {
        return maxZoom.get();
    }

    public final void setMaxZoom(double value) {
        maxZoom.set(value);
    }

    /**
     * The largest zoom level of the camera. The default is NaN, which uses the limit of the platform. The value is
     * approximate on iOS, see {@link #minZoomProperty()}.
     */
    public final DoubleProperty maxZoomProperty() {
        return maxZoom;
    }

    public final LatLngBounds getCameraBounds() {
        return cameraBounds.get();
    }

    public final void setCameraBounds(LatLngBounds value) {
        cameraBounds.set(value);
    }

    /** The area that the camera target can't leave. The default is null for no limit. */
    public final ObjectProperty<LatLngBounds> cameraBoundsProperty() {
        return cameraBounds;
    }

    // Starts the next move of the sequence and sets the property right away. A duration of 0 [ms] moves without an
    // animation.
    private void setCamera(MapCamera camera, int durationMs) {
        if (isClosed()) {
            return;
        }
        sequence++;
        cornerProjection = null;
        animating = durationMs > 0;
        this.camera.set(camera);
        int id = getNativeId();
        if (id != 0) {
            LatLng target = camera.getTarget();
            moveCamera0(id, target.getLatitude(), target.getLongitude(), camera.getZoom(), camera.getBearing(),
                    camera.getTilt(), durationMs, sequence);
        }
    }

    // Receives the camera and the corners after the last move that the platform applied. They are only kept if no newer
    // move was sent. During an animation the camera only updates once the animation stops or the user takes over. Fires
    // the event of the type: 0 move started, 1 move, 2 idle, and no event for 3, a move applied. Does nothing once
    // closed.
    void handleCameraChanged(int type, double latitude, double longitude, double zoom, double bearing, double tilt,
            boolean gesture, long sequence, double[] corners) {
        if (isClosed()) {
            return;
        }
        var reported = new MapCamera(new LatLng(latitude, longitude), zoom, bearing, tilt);
        if (sequence >= this.sequence) {
            cornerProjection = corners == null ? null : MapProjection.ofCorners(corners);
            if (animating && (type == 2 || type == 0 && gesture)) {
                animating = false;
            }
            if (!animating) {
                camera.set(reported);
                reported = getCamera();
            }
        }
        if (type == 3) {
            return;
        }
        EventType<MapCameraEvent> eventType = switch (type) {
            case 0 -> MapCameraEvent.CAMERA_MOVE_STARTED;
            case 1 -> MapCameraEvent.CAMERA_MOVE;
            default -> MapCameraEvent.CAMERA_IDLE;
        };
        fireEvent(new MapCameraEvent(this, eventType, reported, gesture && type == 0));
    }

    private final CameraEventQueue cameraEventQueue = new CameraEventQueue(this::handleCameraChanged); // from the native map
    private final UnsentWrites unsentWrites = new UnsentWrites(this, new UnsentWrites.Sender() {
        @Override
        public boolean hasView() {
            return getNativeId() != 0;
        }

        @Override
        public void sendMarker(MapMarker marker, int property) {
            if (property != MARKER_COORDINATE || marker.getCoordinate() != null) {
                MapView.this.sendMarker(marker, property);
            }
        }

        @Override
        public void sendShape(MapShape shape, boolean geometry, boolean style) {
            if (geometry && !(shape instanceof MapCircle circle && circle.getCenter() == null)) {
                sendShapeGeometry(shape);
            }
            if (style) {
                sendShapeStyle(shape);
            }
        }
    });

    // the last move sent
    long getMoveSequence() {
        return sequence;
    }

    // A tap or long press from the platform: 0 clicked, 1 long pressed. Does nothing once the map is closed
    void handleMapPressed(int type, double latitude, double longitude) {
        if (isClosed()) {
            return;
        }
        EventType<MapEvent> eventType = type == 1 ? MapEvent.MAP_LONG_PRESSED : MapEvent.MAP_CLICKED;
        fireEvent(new MapEvent(this, eventType, new LatLng(latitude, longitude)));
    }

    // sets the accessible text of the node as the description of the map
    private void setDescription() {
        if (getNativeId() != 0) {
            try (var text = MobileNatives.toCString(getAccessibleText() == null ? "" : getAccessibleText())) {
                setDescription0(getNativeId(), text.get());
            }
        }
    }

    private void setZoomRange() {
        if (getNativeId() != 0) {
            setZoomRange0(getNativeId(), getMinZoom(), getMaxZoom());
        }
    }

    // one of the options of setOption0, true or false
    private BooleanProperty createOptionProperty(String name, int option, boolean initialValue) {
        return new SimpleBooleanProperty(this, name, initialValue) {
            @Override
            protected void invalidated() {
                if (getNativeId() != 0) {
                    setOption0(getNativeId(), option, get() ? 1 : 0);
                }
            }
        };
    }

    private static void setDark(NativeViewHandle map, boolean dark) {
        int id = map.getId();
        if (id != 0) {
            setDark0(id, dark ? 1 : 0);
        }
    }

    private final ReadOnlyObjectWrapper<MapCamera> camera = new ReadOnlyObjectWrapper<>(this, "camera", WORLD);
    private long sequence;
    private boolean animating; // the last move animates and has not stopped
    private MapProjection cornerProjection;
    private final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraMoveStarted =
            new SimpleObjectProperty<>(this, "onCameraMoveStarted") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapCameraEvent.CAMERA_MOVE_STARTED, get());
                }
            };
    private final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraMove =
            new SimpleObjectProperty<>(this, "onCameraMove") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapCameraEvent.CAMERA_MOVE, get());
                }
            };
    private final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraIdle =
            new SimpleObjectProperty<>(this, "onCameraIdle") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapCameraEvent.CAMERA_IDLE, get());
                }
            };
    private final ObjectProperty<EventHandler<? super MapEvent>> onMapClicked =
            new SimpleObjectProperty<>(this, "onMapClicked") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapEvent.MAP_CLICKED, get());
                }
            };
    private final ObjectProperty<EventHandler<? super MapEvent>> onMapLongPressed =
            new SimpleObjectProperty<>(this, "onMapLongPressed") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapEvent.MAP_LONG_PRESSED, get());
                }
            };
    private final ObjectProperty<MapType> mapType = new SimpleObjectProperty<>(this, "mapType", MapType.STANDARD) {
        @Override
        protected void invalidated() {
            MapType type = get() == null ? MapType.STANDARD : get();
            if (getNativeId() != 0) {
                setType0(getNativeId(), type.ordinal());
            }
        }
    };
    private final BooleanProperty showsUserLocation = new SimpleBooleanProperty(this, "showsUserLocation") {
        @Override
        protected void invalidated() {
            if (getNativeId() != 0) {
                showUserLocation0(getNativeId(), get() ? 1 : 0);
            }
        }
    };
    private final ObjectProperty<Insets> mapPadding = new SimpleObjectProperty<>(this, "mapPadding", Insets.EMPTY) {
        @Override
        protected void invalidated() {
            Insets insets = get() == null ? Insets.EMPTY : get();
            if (getNativeId() != 0) {
                setPadding0(getNativeId(), insets.getTop(), insets.getRight(), insets.getBottom(), insets.getLeft());
            }
        }
    };
    private final BooleanProperty showsCompass = createOptionProperty("showsCompass", COMPASS, true);
    private final BooleanProperty showsBuildings = createOptionProperty("showsBuildings", BUILDINGS, true);
    private final BooleanProperty showsTraffic = createOptionProperty("showsTraffic", TRAFFIC, false);
    private final BooleanProperty showsPointsOfInterest = createOptionProperty("showsPointsOfInterest", POINTS_OF_INTEREST, true);
    private final BooleanProperty scrollGesturesEnabled = createOptionProperty("scrollGesturesEnabled", SCROLL_GESTURES, true);
    private final BooleanProperty zoomGesturesEnabled = createOptionProperty("zoomGesturesEnabled", ZOOM_GESTURES, true);
    private final BooleanProperty rotateGesturesEnabled = createOptionProperty("rotateGesturesEnabled", ROTATE_GESTURES, true);
    private final BooleanProperty tiltGesturesEnabled = createOptionProperty("tiltGesturesEnabled", TILT_GESTURES, true);
    private final DoubleProperty minZoom = new SimpleDoubleProperty(this, "minZoom", Double.NaN) {
        @Override
        protected void invalidated() {
            setZoomRange();
        }
    };
    private final DoubleProperty maxZoom = new SimpleDoubleProperty(this, "maxZoom", Double.NaN) {
        @Override
        protected void invalidated() {
            setZoomRange();
        }
    };
    private final ObjectProperty<LatLngBounds> cameraBounds = new SimpleObjectProperty<>(this, "cameraBounds") {
        @Override
        protected void invalidated() {
            LatLngBounds bounds = get();
            if (getNativeId() == 0) {
                return;
            }
            if (bounds == null) {
                setCameraBounds0(getNativeId(), Double.NaN, Double.NaN, Double.NaN, Double.NaN);
            } else {
                setCameraBounds0(getNativeId(), bounds.getSouthwest().getLatitude(),
                        bounds.getSouthwest().getLongitude(), bounds.getNortheast().getLatitude(),
                        bounds.getNortheast().getLongitude());
            }
        }
    };

    // the options of setOption0
    private static final int COMPASS = 0;
    private static final int BUILDINGS = 1;
    private static final int TRAFFIC = 2;
    private static final int POINTS_OF_INTEREST = 3;
    private static final int SCROLL_GESTURES = 4;
    private static final int ZOOM_GESTURES = 5;
    private static final int ROTATE_GESTURES = 6;
    private static final int TILT_GESTURES = 7;

    // Google's zoom 2 over 0, 0
    private static final MapCamera WORLD = new MapCamera(new LatLng(0, 0), 2, 0, 0);
    // A one-element holder per map, because create0 needs the handle before the constructor can call super
    private static final NativeHandles<MapView[]> MAPS = new NativeHandles<>("map view");

    // ================== QUERIES ==================

    /**
     * Returns the point [local px] that shows the coordinate, which is exact on a flat map. Returns null if no point
     * shows the coordinate or if the map has no size yet.
     */
    public final Point2D toLocal(LatLng coordinate) {
        Objects.requireNonNull(coordinate, "coordinate");
        MapProjection projection = getProjection();
        return projection == null ? null : projection.toLocal(coordinate.getLatitude(), coordinate.getLongitude());
    }

    /** Returns the coordinate at the point [local px], or null if the point shows no map or the map has no size yet */
    public final LatLng toCoordinate(Point2D point) {
        Objects.requireNonNull(point, "point");
        MapProjection projection = getProjection();
        return projection == null ? null : projection.fromLocal(point.getX(), point.getY());
    }

    /**
     * Returns the corners of the area inside mapPadding, or null if a corner shows no map or the map has no size yet
     */
    public final VisibleRegion getVisibleRegion() {
        MapProjection projection = getProjection();
        if (projection == null) {
            return null;
        }
        Insets padding = getMapPaddingOrEmpty();
        double left = padding.getLeft();
        double right = getWidth() - padding.getRight();
        double top = padding.getTop();
        double bottom = getHeight() - padding.getBottom();
        LatLng nearLeft = projection.fromLocal(left, bottom);
        LatLng nearRight = projection.fromLocal(right, bottom);
        LatLng farLeft = projection.fromLocal(left, top);
        LatLng farRight = projection.fromLocal(right, top);
        return nearLeft == null || nearRight == null || farLeft == null || farRight == null ? null
                : new VisibleRegion(nearLeft, nearRight, farLeft, farRight);
    }

    /**
     * Asks the native map for the corners of the area inside mapPadding. The result is also exact on a tilted map.
     * <p>
     * The future completes on the FX thread. It fails with an IllegalStateException right away if the map is closed or
     * on the desktop, and later if the map has no answer or gets closed first.
     */
    public final CompletableFuture<VisibleRegion> queryVisibleRegion() {
        return query(MapView::toVisibleRegion, (id, request) -> visibleRegion0(id, request));
    }

    /**
     * Asks the native map for the point [local px] of the view that shows the coordinate. The result is also exact on a
     * tilted map. The future completes and fails like in {@link #queryVisibleRegion()}.
     */
    public final CompletableFuture<Point2D> queryPoint(LatLng coordinate) {
        Objects.requireNonNull(coordinate, "coordinate");
        return query(MapView::toPoint, (id, request) -> toLocal0(id, request, coordinate.getLatitude(),
                coordinate.getLongitude()));
    }

    /**
     * Asks the native map for the coordinate at the point [local px]. The result is also exact on a tilted map. The
     * future completes and fails like in {@link #queryVisibleRegion()}. It also fails if the point shows no map, such
     * as the sky of a tilted map on iOS.
     */
    public final CompletableFuture<LatLng> queryCoordinate(Point2D point) {
        Objects.requireNonNull(point, "point");
        return query(MapView::toLatLng, (id, request) -> fromLocal0(id, request, point.getX(), point.getY()));
    }

    /**
     * Returns an image of the map in device pixels. The future completes and fails like in
     * {@link #queryVisibleRegion()}.
     * <p>
     * On iOS the image does not include the markers and shapes, because MapKit does not draw them in snapshots. On
     * Android the snapshot waits until all tiles have loaded. Without a connection or while the user keeps moving the
     * map, it stays pending until the map gets closed.
     */
    public final CompletableFuture<Image> snapshot() {
        unsentWrites.flush();
        return query(Image.class::cast, (id, request) -> snapshot0(id, request));
    }

    // The projection of the corners, or of the camera without tilt if there are no corners. Null before the map has a
    // size.
    private MapProjection getProjection() {
        if (!(getWidth() > 0 && getHeight() > 0)) {
            return null;
        }
        return cornerProjection != null ? cornerProjection
                : MapProjection.of(getCamera(), getWidth(), getHeight(), getMapPaddingOrEmpty());
    }

    private Insets getMapPaddingOrEmpty() {
        return getMapPadding() == null ? Insets.EMPTY : getMapPadding();
    }

    /** Closes the map like {@link NativeView#close()} and fails all pending queries */
    @Override
    public void close() {
        super.close();
        var pending = new ArrayList<>(queries.values());
        queries.clear();
        pending.forEach(query -> query.accept(new IllegalStateException("the map is closed")));
    }

    // Sends a request and returns a future for the answer of the platform. Fails right away without a map.
    private <T> CompletableFuture<T> query(Function<Object, T> value, QuerySender send) {
        int id = getNativeId();
        if (id == 0) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException(isClosed() ? "the map is closed" : "no map on the desktop"));
        }
        var future = new CompletableFuture<T>();
        send.send(id, registerQuery(future, value));
        return future;
    }

    // Registers the future and returns the request id. The answer completes the future with the converted value.
    <T> long registerQuery(CompletableFuture<T> future, Function<Object, T> value) {
        long request = ++lastQuery;
        queries.put(request, answer -> {
            if (answer instanceof Throwable error) {
                future.completeExceptionally(error);
            } else {
                future.complete(value.apply(answer));
            }
        });
        return request;
    }

    // Receives the answer to a request, which is numbers, an image, or null for no answer. Does nothing once closed.
    void completeQuery(long request, Object answer) {
        Consumer<Object> query = queries.remove(request);
        if (query != null) {
            query.accept(answer == null ? new IllegalStateException("the map has no answer") : answer);
        }
    }

    // near left, near right, far left, and far right as latitude and longitude [deg]
    static VisibleRegion toVisibleRegion(Object answer) {
        double[] corners = (double[]) answer;
        return new VisibleRegion(new LatLng(corners[0], corners[1]), new LatLng(corners[2], corners[3]),
                new LatLng(corners[4], corners[5]), new LatLng(corners[6], corners[7]));
    }

    // x and y [local px]
    static Point2D toPoint(Object answer) {
        double[] point = (double[]) answer;
        return new Point2D(point[0], point[1]);
    }

    // latitude and longitude [deg]
    static LatLng toLatLng(Object answer) {
        double[] coordinate = (double[]) answer;
        return new LatLng(coordinate[0], coordinate[1]);
    }

    // Android sends ARGB ints as bytes, and iOS sends premultiplied BGRA
    private static Image createImage(byte[] pixels, int width, int height) {
        var image = new WritableImage(width, height);
        PixelFormat<ByteBuffer> format = MobilePlatform.isIos()
                ? PixelFormat.getByteBgraPreInstance() : PixelFormat.getByteBgraInstance();
        image.getPixelWriter().setPixels(0, 0, width, height, format, pixels, 0, width * 4);
        return image;
    }

    private interface QuerySender {
        void send(int id, long request);
    }

    private final Map<Long, Consumer<Object>> queries = new HashMap<>(); // by request, on the FX thread
    private long lastQuery;

    // ================== MARKERS ==================

    /**
     * The markers on the map in drawing order, starting with the lowest. A marker can only be on one map at a time, so
     * adding a marker that is already on a map throws an IllegalArgumentException. Closing the map removes the native
     * markers, but the list stays the same.
     */
    public final ObservableList<MapMarker> getMarkers() {
        return markers;
    }

    public final MapMarker getSelectedMarker() {
        return selectedMarker.get();
    }

    public final void setSelectedMarker(MapMarker value) {
        selectedMarker.set(value);
    }

    /**
     * The marker with the open info window (Android) or callout (iOS), or null for none. The property also changes when
     * the user taps a marker. Apps can set it to null to close the window, for example when the user navigates back.
     * <p>
     * A marker that is not on this map throws an IllegalArgumentException. If the marker comes from a binding, the
     * property also gets unbound and keeps the last marker, similar to the clip of a Node. A one-way binding throws as
     * soon as the user taps a marker, so use bindBidirectional instead.
     */
    public final ObjectProperty<MapMarker> selectedMarkerProperty() {
        return selectedMarker;
    }

    public final EventHandler<? super MapMarkerEvent> getOnMarkerClicked() {
        return onMarkerClicked.get();
    }

    public final void setOnMarkerClicked(EventHandler<? super MapMarkerEvent> value) {
        onMarkerClicked.set(value);
    }

    /** Called when the user taps a marker */
    public final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerClickedProperty() {
        return onMarkerClicked;
    }

    public final EventHandler<? super MapMarkerEvent> getOnMarkerDragStarted() {
        return onMarkerDragStarted.get();
    }

    public final void setOnMarkerDragStarted(EventHandler<? super MapMarkerEvent> value) {
        onMarkerDragStarted.set(value);
    }

    /** Called when the user picks up a draggable marker */
    public final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDragStartedProperty() {
        return onMarkerDragStarted;
    }

    public final EventHandler<? super MapMarkerEvent> getOnMarkerDrag() {
        return onMarkerDrag.get();
    }

    public final void setOnMarkerDrag(EventHandler<? super MapMarkerEvent> value) {
        onMarkerDrag.set(value);
    }

    /** Called on every frame while the user drags a marker */
    public final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDragProperty() {
        return onMarkerDrag;
    }

    public final EventHandler<? super MapMarkerEvent> getOnMarkerDragEnded() {
        return onMarkerDragEnded.get();
    }

    public final void setOnMarkerDragEnded(EventHandler<? super MapMarkerEvent> value) {
        onMarkerDragEnded.set(value);
    }

    /** Called when the user drops a dragged marker */
    public final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDragEndedProperty() {
        return onMarkerDragEnded;
    }

    // Receives the marker events of the platform: 0 clicked, 1 drag started, 2 drag, 3 drag ended, and 4 deselected.
    // The drag events come with the new coordinate, and 4 does not fire an event. Does nothing once closed or for a
    // marker that left the map.
    void handleMarkerEvent(int type, int markerId, double latitude, double longitude) {
        MapMarker marker = markersById.get(markerId);
        if (isClosed() || marker == null) {
            return;
        }
        if (type == 0) {
            selectFromPlatform(marker);
        } else if (type == 4) {
            if (getSelectedMarker() == marker) {
                selectFromPlatform(null);
            }
            return;
        } else {
            dragged = marker;
            try {
                marker.setCoordinate(new LatLng(latitude, longitude));
            } finally {
                dragged = null;
            }
        }
        EventType<MapMarkerEvent> eventType = switch (type) {
            case 0 -> MapMarkerEvent.MARKER_CLICKED;
            case 1 -> MapMarkerEvent.MARKER_DRAG_STARTED;
            case 2 -> MapMarkerEvent.MARKER_DRAG;
            default -> MapMarkerEvent.MARKER_DRAG_ENDED;
        };
        fireEvent(new MapMarkerEvent(this, eventType, marker));
    }

    // A property of a marker on the map changed, MARKER_COORDINATE to MARKER_SNIPPET
    void handleMarkerChanged(MapMarker marker, int property) {
        Icon old = marker.nativeIcon;
        if (property == MARKER_ICON) {
            marker.nativeIcon = acquireIcon(marker);
        }
        if (getNativeId() != 0 && marker != dragged) {
            if (property == MARKER_ICON) {
                unsentWrites.flush();
                sendMarker(marker, property);
            } else {
                unsentWrites.addMarkerChange(marker, property);
            }
        }
        if (property == MARKER_ICON) {
            releaseIcon(old);
        }
    }

    private void addMarker(int index, MapMarker marker) {
        marker.map = this;
        marker.id = ++lastMarkerId;
        marker.nativeIcon = acquireIcon(marker);
        markersById.put(marker.id, marker);
        if (getNativeId() != 0) {
            LatLng coordinate = marker.getCoordinate();
            addMarker0(getNativeId(), marker.id, coordinate.getLatitude(), coordinate.getLongitude(), index);
            if (!MapMarker.BOTTOM_CENTER.equals(marker.getAnchor())) {
                sendMarker(marker, MARKER_ANCHOR);
            }
            if (marker.isDraggable()) {
                sendMarker(marker, MARKER_DRAGGABLE);
            }
            if (!marker.isVisible()) {
                sendMarker(marker, MARKER_VISIBLE);
            }
            if (marker.nativeIcon != null) {
                sendMarker(marker, MARKER_ICON);
            }
            if (marker.getTitle() != null) {
                sendMarker(marker, MARKER_TITLE);
            }
            if (marker.getSnippet() != null) {
                sendMarker(marker, MARKER_SNIPPET);
            }
        }
    }

    private void requireOffMap(MapMarker marker) {
        Objects.requireNonNull(marker, "marker");
        Objects.requireNonNull(marker.getCoordinate(), "coordinate");
        if (marker.map != null) {
            throw new IllegalArgumentException(marker.map == this ? "the marker is on this map already"
                    : "the marker is on another map");
        }
    }

    private void selectFromPlatform(MapMarker marker) {
        selecting = true;
        try {
            setSelectedMarker(marker);
        } finally {
            selecting = false;
        }
    }

    private void removeMarker(MapMarker marker) {
        if (getSelectedMarker() == marker) {
            if (selectedMarkerProperty().isBound()) {
                selectedMarkerProperty().unbind();
            }
            selectFromPlatform(null);
        }
        markersById.remove(marker.id);
        if (getNativeId() != 0) {
            removeMarker0(getNativeId(), marker.id);
        }
        releaseIcon(marker.nativeIcon);
        marker.nativeIcon = null;
        marker.unsent = 0;
        marker.map = null;
        marker.id = 0;
    }

    // sends the value of the property to the native marker
    private void sendMarker(MapMarker marker, int property) {
        int id = getNativeId();
        switch (property) {
            case MARKER_COORDINATE -> {
                LatLng coordinate = marker.getCoordinate();
                setMarker0(id, marker.id, property, coordinate.getLatitude(), coordinate.getLongitude());
            }
            case MARKER_ANCHOR -> {
                Point2D anchor = marker.getAnchor() == null ? MapMarker.BOTTOM_CENTER : marker.getAnchor();
                setMarker0(id, marker.id, property, anchor.getX(), anchor.getY());
            }
            case MARKER_DRAGGABLE -> setMarker0(id, marker.id, property, marker.isDraggable() ? 1 : 0, 0);
            case MARKER_VISIBLE -> setMarker0(id, marker.id, property, marker.isVisible() ? 1 : 0, 0);
            case MARKER_ICON -> setMarker0(id, marker.id, property,
                    marker.nativeIcon == null ? 0 : marker.nativeIcon.id, 0);
            default -> {
                String text = property == MARKER_TITLE ? marker.getTitle() : marker.getSnippet();
                try (var chars = MobileNatives.toCString(text)) {
                    setMarkerText0(id, marker.id, property, chars.get());
                }
            }
        }
    }

    // Returns the icon for the image and the scale of the marker and counts one more user. The pixels are only sent to
    // the platform once. Null if there is no image or if it has not loaded yet.
    private Icon acquireIcon(MapMarker marker) {
        Image image = marker.getIcon();
        PixelReader reader = image == null ? null : image.getPixelReader();
        int width = image == null ? 0 : (int) image.getWidth();
        int height = image == null ? 0 : (int) image.getHeight();
        if (reader == null || width == 0 || height == 0) {
            return null;
        }
        var key = new IconKey(image, marker.getIconScale() > 0 ? marker.getIconScale() : 1);
        Icon icon = icons.get(key);
        if (icon == null) {
            icon = new Icon(key, ++lastIconId);
            icons.put(key, icon);
            if (getNativeId() != 0) {
                int[] argb = new int[width * height];
                reader.getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), argb, 0, width);
                try (PinnedObject pinned = PinnedObject.create(argb)) {
                    addIcon0(getNativeId(), icon.id, pinned.addressOfArrayElement(0), width, height, key.scale());
                }
            }
        }
        icon.users++;
        return icon;
    }

    // Counts one user less. The platform drops the icon once no marker uses it.
    private void releaseIcon(Icon icon) {
        if (icon != null && --icon.users == 0) {
            icons.remove(icon.key);
            if (getNativeId() != 0) {
                removeIcon0(getNativeId(), icon.id);
            }
        }
    }

    // An image and its pixels per scene px. Images are compared by instance, since Image has no equals.
    record IconKey(Image image, double scale) {
    }

    // An image at a scale that the platform keeps as an icon while markers use it. The id is only valid on this map.
    static final class Icon {

        Icon(IconKey key, int id) {
            this.key = key;
            this.id = id;
        }

        final IconKey key;
        final int id;
        int users;

    }

    // a list that applies every add, remove, and replacement of a marker to the native map at the same index
    private final class Markers extends ModifiableObservableListBase<MapMarker> {

        @Override
        public MapMarker get(int index) {
            return list.get(index);
        }

        @Override
        public int size() {
            return list.size();
        }

        @Override
        protected void doAdd(int index, MapMarker marker) {
            requireOffMap(marker);
            list.add(index, marker);
            addMarker(index, marker);
        }

        @Override
        protected MapMarker doSet(int index, MapMarker marker) {
            MapMarker old = list.get(index);
            if (marker != old) {
                requireOffMap(marker);
                removeMarker(old);
                list.set(index, marker);
                addMarker(index, marker);
            }
            return old;
        }

        @Override
        protected MapMarker doRemove(int index) {
            MapMarker marker = list.remove(index);
            removeMarker(marker);
            return marker;
        }

        private final List<MapMarker> list = new ArrayList<>();

    }

    private final Markers markers = new Markers();
    private final Map<Integer, MapMarker> markersById = new HashMap<>();
    private final Map<IconKey, Icon> icons = new HashMap<>();
    private int lastMarkerId;
    private int lastIconId;
    private MapMarker dragged; // set while its coordinate follows the drag, because the native marker is already there
    private boolean selecting; // set while the selection comes from the platform, so it does not get sent back
    private final ObjectProperty<MapMarker> selectedMarker = new SimpleObjectProperty<>(this, "selectedMarker") {
        // Similar to the clip of a Node: a marker that is not on this map unbinds, restores the last value, and throws
        @Override
        protected void invalidated() {
            MapMarker marker = get();
            if (marker != null && marker.map != MapView.this) {
                if (isBound()) {
                    unbind();
                }
                set(accepted);
                throw new IllegalArgumentException(marker.map == null ? "the marker is on no map"
                        : "the marker is on another map");
            }
            if (marker == accepted) {
                return;
            }
            accepted = marker;
            if (getNativeId() != 0 && !selecting) {
                unsentWrites.flush();
                selectMarker0(getNativeId(), marker == null ? 0 : marker.id);
            }
        }

        private MapMarker accepted;
    };
    private final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerClicked =
            new SimpleObjectProperty<>(this, "onMarkerClicked") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapMarkerEvent.MARKER_CLICKED, get());
                }
            };
    private final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDragStarted =
            new SimpleObjectProperty<>(this, "onMarkerDragStarted") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapMarkerEvent.MARKER_DRAG_STARTED, get());
                }
            };
    private final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDrag =
            new SimpleObjectProperty<>(this, "onMarkerDrag") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapMarkerEvent.MARKER_DRAG, get());
                }
            };
    private final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDragEnded =
            new SimpleObjectProperty<>(this, "onMarkerDragEnded") {
                @Override
                protected void invalidated() {
                    setEventHandler(MapMarkerEvent.MARKER_DRAG_ENDED, get());
                }
            };

    // The marker properties of setMarker0. TITLE and SNIPPET are for setMarkerText0.
    static final int MARKER_COORDINATE = 0;
    static final int MARKER_ANCHOR = 1;
    static final int MARKER_DRAGGABLE = 2;
    static final int MARKER_VISIBLE = 3;
    static final int MARKER_ICON = 4;
    static final int MARKER_TITLE = 5;
    static final int MARKER_SNIPPET = 6;

    // ================== SHAPES ==================

    /**
     * The shapes on the map in drawing order, starting with the lowest. A shape can only be on one map at a time, so
     * adding a shape that is already on a map throws an IllegalArgumentException. Closing the map removes the native
     * shapes, but the list stays the same.
     */
    public final ObservableList<MapShape> getShapes() {
        return shapes;
    }

    /** The default styles of the shapes, which use the primary color of the theme */
    @Override
    public String getUserAgentStylesheet() {
        return STYLESHEET;
    }

    // The points or the style of a shape on the map changed. Only the changed part is sent, but always as a whole.
    void handleShapeChanged(MapShape shape, boolean geometry) {
        if (getNativeId() != 0) {
            unsentWrites.addShapeChange(shape, geometry);
        }
    }

    private void addShape(int index, MapShape shape) {
        shape.map = this;
        shape.id = ++lastShapeId;
        getChildren().add(shape.styleNode);
        if (getNativeId() != 0) {
            addShape0(getNativeId(), shape.id, shape.kind, index);
            sendShapeGeometry(shape);
            sendShapeStyle(shape);
        }
    }

    private void requireOffMap(MapShape shape) {
        Objects.requireNonNull(shape, "shape");
        if (shape instanceof MapCircle circle) {
            Objects.requireNonNull(circle.getCenter(), "center");
        }
        if (shape.map != null) {
            throw new IllegalArgumentException(shape.map == this ? "the shape is on this map already"
                    : "the shape is on another map");
        }
    }

    private void removeShape(MapShape shape) {
        if (getNativeId() != 0) {
            removeShape0(getNativeId(), shape.id);
        }
        getChildren().remove(shape.styleNode);
        shape.unsent = 0;
        shape.map = null;
        shape.id = 0;
    }

    // the center and radius of a circle, or the points of all rings in a row
    private void sendShapeGeometry(MapShape shape) {
        if (shape instanceof MapCircle circle) {
            LatLng center = circle.getCenter();
            setCircle0(getNativeId(), shape.id, center.getLatitude(), center.getLongitude(), clampSize(circle.getRadius()));
            return;
        }
        List<List<LatLng>> rings = new ArrayList<>();
        if (shape instanceof MapPolygon polygon) {
            rings.add(polygon.getPoints());
            rings.addAll(polygon.getHoles());
        } else {
            rings.add(((MapPolyline) shape).getPoints());
        }
        int[] ringSizes = new int[rings.size()];
        for (int r = 0; r < ringSizes.length; r++) {
            ringSizes[r] = rings.get(r).size();
        }
        double[] latLon = new double[Math.max(1, 2 * rings.stream().mapToInt(List::size).sum())]; // never empty to pin
        int i = 0;
        for (List<LatLng> ring : rings) {
            for (LatLng point : ring) {
                latLon[i++] = point.getLatitude();
                latLon[i++] = point.getLongitude();
            }
        }
        try (PinnedObject pinnedLatLon = PinnedObject.create(latLon);
             PinnedObject pinnedSizes = PinnedObject.create(ringSizes)) {
            setShapePoints0(getNativeId(), shape.id, pinnedLatLon.addressOfArrayElement(0),
                    pinnedSizes.addressOfArrayElement(0), ringSizes.length);
        }
    }

    private void sendShapeStyle(MapShape shape) {
        Color fill = shape instanceof MapPolygon polygon ? polygon.getFill()
                : shape instanceof MapCircle circle ? circle.getFill() : null;
        setShapeStyle0(getNativeId(), shape.id, toArgb(shape.getStroke()), clampSize(shape.getStrokeWidth()), toArgb(fill));
    }

    // a negative or non-finite size is sent as 0
    static double clampSize(double value) {
        return Double.isFinite(value) && value > 0 ? value : 0;
    }

    // 0xAARRGGBB, 0 for none
    private static int toArgb(Color color) {
        if (color == null) {
            return 0;
        }
        return (int) Math.round(color.getOpacity() * 255) << 24 | (int) Math.round(color.getRed() * 255) << 16
                | (int) Math.round(color.getGreen() * 255) << 8 | (int) Math.round(color.getBlue() * 255);
    }

    // a list that applies every add, remove, and replacement of a shape to the native map at the same index
    private final class Shapes extends ModifiableObservableListBase<MapShape> {

        @Override
        public MapShape get(int index) {
            return list.get(index);
        }

        @Override
        public int size() {
            return list.size();
        }

        @Override
        protected void doAdd(int index, MapShape shape) {
            requireOffMap(shape);
            list.add(index, shape);
            addShape(index, shape);
        }

        @Override
        protected MapShape doSet(int index, MapShape shape) {
            MapShape old = list.get(index);
            if (shape != old) {
                requireOffMap(shape);
                removeShape(old);
                list.set(index, shape);
                addShape(index, shape);
            }
            return old;
        }

        @Override
        protected MapShape doRemove(int index) {
            MapShape shape = list.remove(index);
            removeShape(shape);
            return shape;
        }

        private final List<MapShape> list = new ArrayList<>();

    }

    private static final String STYLESHEET = MapView.class.getResource("map-view.css").toExternalForm();
    private final Shapes shapes = new Shapes();
    private int lastShapeId;

    // the kinds of addShape0
    static final int SHAPE_POLYLINE = 0;
    static final int SHAPE_POLYGON = 1;
    static final int SHAPE_CIRCLE = 2;

    // ================== UPCALLS ==================

    // Called on the main thread of the OS, which is the FX thread on iOS
    private static void runOnFx(ObjectHandle handle, Consumer<MapView> event) {
        MapView[] map = MAPS.get(handle);
        FxThread.runOnFx(() -> event.accept(map[0]));
    }

    // Types: 0 move started, 1 move, 2 idle, 3 a move applied. The gesture is 1 if the user started the move with a
    // gesture, and the sequence is the last applied move. The corners are copied before this returns, and a count of 0
    // means none.
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onCamera(IsolateThread thread, ObjectHandle handle, int type, double latitude, double longitude,
            double zoom, double bearing, double tilt, int gesture, long sequence, CDoublePointer corners, int count) {
        MapView map = MAPS.get(handle)[0];
        if (map == null) {
            return;
        }
        CameraEventQueue queue = map.cameraEventQueue;
        synchronized (queue) {
            queue.post(type, latitude, longitude, zoom, bearing, tilt, gesture != 0, sequence, count);
            for (int i = 0; i < count; i++) {
                queue.setCorner(i, corners.read(i));
            }
        }
        queue.send();
    }

    // 0 clicked, 1 long pressed, at the point of the map under the finger
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPress(IsolateThread thread, ObjectHandle handle, int type, double latitude, double longitude) {
        runOnFx(handle, map -> map.handleMapPressed(type, latitude, longitude));
    }

    // the last step of the native close
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onUnregister(IsolateThread thread, ObjectHandle handle) {
        MAPS.destroy(handle);
    }

    // The numbers that answer a query. They are copied before this returns, and a count of 0 means no answer.
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onQuery(IsolateThread thread, ObjectHandle handle, long request, CDoublePointer values, int count) {
        double[] answer = count == 0 ? null : new double[count];
        for (int i = 0; i < count; i++) {
            answer[i] = values.read(i);
        }
        runOnFx(handle, map -> map.completeQuery(request, answer));
    }

    // The pixels of a snapshot as ARGB ints on Android and premultiplied BGRA on iOS. They are copied before this
    // returns, and null means no answer.
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onSnapshot(IsolateThread thread, ObjectHandle handle, long request, CCharPointer pixels, int width,
            int height) {
        byte[] copy = pixels.isNull() ? null : new byte[width * height * 4];
        if (copy != null) {
            CTypeConversion.asByteBuffer(pixels, copy.length).get(copy);
        }
        runOnFx(handle, map -> map.completeQuery(request, copy == null ? null : createImage(copy, width, height)));
    }

    // markers: 0 clicked, 1 drag started, 2 drag, 3 drag ended, 4 deselected, at the coordinate of the marker
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onMarker(IsolateThread thread, ObjectHandle handle, int type, int marker, double latitude,
            double longitude) {
        runOnFx(handle, map -> map.handleMarkerEvent(type, marker, latitude, longitude));
    }

    // ================== NATIVE SECTION ==================

    // 1 when the platform draws maps, 0 on the desktop
    private static int available0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // Returns the id of a new map that passes the handle to its upcalls, 0 on the desktop. The map is dark for 1.
    private static int create0(ObjectHandle handle, int dark) {
        MobileNatives.requireLinked();
        return 0;
    }

    // Moves the camera of the map, animated for a duration above 0 [ms]. The sequence identifies the move.
    private static void moveCamera0(int id, double latitude, double longitude, double zoom, double bearing,
            double tilt, int durationMs, long sequence) {
        MobileNatives.requireLinked();
    }

    // 0 standard, 1 satellite, 2 hybrid, 3 terrain
    private static void setType0(int id, int type) {
        MobileNatives.requireLinked();
    }

    // dark for 1, else light
    private static void setDark0(int id, int dark) {
        MobileNatives.requireLinked();
    }

    // the dot for 1, none for 0
    private static void showUserLocation0(int id, int shown) {
        MobileNatives.requireLinked();
    }

    // the padding [dp] of the Google map on Android, the layoutMargins [pt] of the MapKit view on iOS
    private static void setPadding0(int id, double top, double right, double bottom, double left) {
        MobileNatives.requireLinked();
    }

    // one of COMPASS to TILT_GESTURES on for 1, off for 0
    private static void setOption0(int id, int option, int on) {
        MobileNatives.requireLinked();
    }

    // the zoom range of the camera, NaN for the limit of the platform
    private static void setZoomRange0(int id, double min, double max) {
        MobileNatives.requireLinked();
    }

    // the area [deg] that the target of the camera stays in, NaN for anywhere
    private static void setCameraBounds0(int id, double south, double west, double north, double east) {
        MobileNatives.requireLinked();
    }

    // the description of the map for screen readers, empty for none
    private static void setDescription0(int id, CCharPointer text) {
        MobileNatives.requireLinked();
    }

    // answers the request with the corners of the map in the view
    private static void visibleRegion0(int id, long request) {
        MobileNatives.requireLinked();
    }

    // answers the request with the point [local px] of the coordinate [deg] in the view
    private static void toLocal0(int id, long request, double latitude, double longitude) {
        MobileNatives.requireLinked();
    }

    // answers the request with the coordinate [deg] at the point [local px] in the view
    private static void fromLocal0(int id, long request, double x, double y) {
        MobileNatives.requireLinked();
    }

    // answers the request with the pixels of the map
    private static void snapshot0(int id, long request) {
        MobileNatives.requireLinked();
    }

    // markers: adds a marker with the default settings of the platform at the coordinate. The index is the position in
    // the markers of the map, and 0 is the lowest.
    private static void addMarker0(int id, int marker, double latitude, double longitude, int index) {
        MobileNatives.requireLinked();
    }

    private static void removeMarker0(int id, int marker) {
        MobileNatives.requireLinked();
    }

    private static void selectMarker0(int id, int marker) {
        MobileNatives.requireLinked();
    }

    // MARKER_COORDINATE [deg] and MARKER_ANCHOR use a and b. MARKER_DRAGGABLE and MARKER_VISIBLE are 1 or 0 in a.
    // MARKER_ICON is the id of the icon in a, or 0 for the default pin.
    private static void setMarker0(int id, int marker, int property, double a, double b) {
        MobileNatives.requireLinked();
    }

    // MARKER_TITLE or MARKER_SNIPPET, null for none
    private static void setMarkerText0(int id, int marker, int property, CCharPointer text) {
        MobileNatives.requireLinked();
    }

    // Adds an icon from rows of non-premultiplied ARGB pixels, which are copied before this returns. The scale is the
    // number of pixels per scene px.
    private static void addIcon0(int id, int icon, CIntPointer argb, int width, int height, double scale) {
        MobileNatives.requireLinked();
    }

    private static void removeIcon0(int id, int icon) {
        MobileNatives.requireLinked();
    }

    // shapes: adds a shape of the kind with the default settings of the platform. The index is the position in the
    // shapes of the map, and 0 is the lowest.
    private static void addShape0(int id, int shape, int kind, int index) {
        MobileNatives.requireLinked();
    }

    private static void removeShape0(int id, int shape) {
        MobileNatives.requireLinked();
    }

    // Latitude and longitude pairs [deg] of all rings in a row, with ringSizes[r] points in ring r. A polyline has one
    // ring. A polygon has the outline first and then the holes.
    private static void setShapePoints0(int id, int shape, CDoublePointer latLon, CIntPointer ringSizes, int rings) {
        MobileNatives.requireLinked();
    }

    private static void setCircle0(int id, int shape, double latitude, double longitude, double radius) {
        MobileNatives.requireLinked();
    }

    // colors as 0xAARRGGBB, alpha 0 for none, and the fill of a polyline is 0
    private static void setShapeStyle0(int id, int shape, int stroke, double strokeWidth, int fill) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobilefx_maps.c and ios/mobilefx_maps.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(MapView.class)
final class MapViewSubstitutions {

    @Substitute
    @CFunction("mobilefx_maps_available")
    private static native int available0();

    @Substitute
    private static int create0(ObjectHandle handle, int dark) {
        return MapUpcalls.create(handle, dark);
    }

    @Substitute
    @CFunction("mobilefx_maps_move_camera")
    private static native void moveCamera0(int id, double latitude, double longitude, double zoom, double bearing,
            double tilt, int durationMs, long sequence);

    @Substitute
    @CFunction("mobilefx_maps_set_type")
    private static native void setType0(int id, int type);

    @Substitute
    @CFunction("mobilefx_maps_set_dark")
    private static native void setDark0(int id, int dark);

    @Substitute
    @CFunction("mobilefx_maps_show_user_location")
    private static native void showUserLocation0(int id, int shown);

    @Substitute
    @CFunction("mobilefx_maps_set_padding")
    private static native void setPadding0(int id, double top, double right, double bottom, double left);

    @Substitute
    @CFunction("mobilefx_maps_set_option")
    private static native void setOption0(int id, int option, int on);

    @Substitute
    @CFunction("mobilefx_maps_set_zoom_range")
    private static native void setZoomRange0(int id, double min, double max);

    @Substitute
    @CFunction("mobilefx_maps_set_camera_bounds")
    private static native void setCameraBounds0(int id, double south, double west, double north, double east);

    @Substitute
    @CFunction("mobilefx_maps_set_description")
    private static native void setDescription0(int id, CCharPointer text);

    @Substitute
    @CFunction("mobilefx_maps_visible_region")
    private static native void visibleRegion0(int id, long request);

    @Substitute
    @CFunction("mobilefx_maps_to_local")
    private static native void toLocal0(int id, long request, double latitude, double longitude);

    @Substitute
    @CFunction("mobilefx_maps_from_local")
    private static native void fromLocal0(int id, long request, double x, double y);

    @Substitute
    @CFunction("mobilefx_maps_snapshot")
    private static native void snapshot0(int id, long request);

    // markers
    @Substitute
    @CFunction("mobilefx_maps_add_marker")
    private static native void addMarker0(int id, int marker, double latitude, double longitude, int index);

    @Substitute
    @CFunction("mobilefx_maps_remove_marker")
    private static native void removeMarker0(int id, int marker);

    @Substitute
    @CFunction("mobilefx_maps_select_marker")
    private static native void selectMarker0(int id, int marker);

    @Substitute
    @CFunction("mobilefx_maps_set_marker")
    private static native void setMarker0(int id, int marker, int property, double a, double b);

    @Substitute
    @CFunction("mobilefx_maps_set_marker_text")
    private static native void setMarkerText0(int id, int marker, int property, CCharPointer text);

    @Substitute
    @CFunction("mobilefx_maps_add_icon")
    private static native void addIcon0(int id, int icon, CIntPointer argb, int width, int height, double scale);

    @Substitute
    @CFunction("mobilefx_maps_remove_icon")
    private static native void removeIcon0(int id, int icon);

    // shapes
    @Substitute
    @CFunction("mobilefx_maps_add_shape")
    private static native void addShape0(int id, int shape, int kind, int index);

    @Substitute
    @CFunction("mobilefx_maps_remove_shape")
    private static native void removeShape0(int id, int shape);

    @Substitute
    @CFunction("mobilefx_maps_set_shape_points")
    private static native void setShapePoints0(int id, int shape, CDoublePointer latLon, CIntPointer ringSizes,
            int rings);

    @Substitute
    @CFunction("mobilefx_maps_set_circle")
    private static native void setCircle0(int id, int shape, double latitude, double longitude, double radius);

    @Substitute
    @CFunction("mobilefx_maps_set_shape_style")
    private static native void setShapeStyle0(int id, int shape, int stroke, double strokeWidth, int fill);

}
