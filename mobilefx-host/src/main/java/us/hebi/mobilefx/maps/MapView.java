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
 * The platform's map, MKMapView on iOS and Google's MapView on Android, light or dark as the scene's appearance. On
 * Android without Play services or an API key (com.google.android.geo.API_KEY in the app's manifest) it is a plain
 * surface, as isAvailable() tells.
 * Screen readers enter the map, and its owner closes it. On the desktop it shows NativeView's placeholder.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
@Reachable(condition = Object.class, resources = "map-view.css")
public class MapView extends NativeView {

    /** The map's look: MapKit's standard, imagery, and hybrid configurations, and Google's normal, satellite, and hybrid */
    public enum MapType {
        STANDARD, SATELLITE, HYBRID,
        /** Google's terrain. STANDARD on iOS, which has none */
        TERRAIN
    }

    /** A new map of the whole world, at Google's zoom 2 over 0, 0 */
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
     * Whether the platform draws maps: always on iOS, on Android with an API key in the manifest and Play services,
     * and never elsewhere
     */
    public static boolean isAvailable() {
        return available0() != 0;
    }

    /**
     * Moves the map to the camera at once. getCamera() returns it right away, then what the map shows (with the zoom
     * range and cameraBounds applied). Does nothing once closed
     */
    public void moveCamera(MapCamera camera) {
        setCamera(Objects.requireNonNull(camera, "camera"), 0);
    }

    /**
     * Animates to the camera, for the duration on Android and in MapKit's own time on iOS. getCamera() returns it
     * right away, then what the map shows once it stops. Does nothing once closed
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
     * The camera of the last move or animation at once, then the camera the map shows, read back per frame while
     * the user moves it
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

    /** Called when the camera starts to move, by the user's gesture or by the app */
    public final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraMoveStartedProperty() {
        return onCameraMoveStarted;
    }

    public final EventHandler<? super MapCameraEvent> getOnCameraMove() {
        return onCameraMove.get();
    }

    public final void setOnCameraMove(EventHandler<? super MapCameraEvent> value) {
        onCameraMove.set(value);
    }

    /** Called per frame while the camera moves */
    public final ObjectProperty<EventHandler<? super MapCameraEvent>> onCameraMoveProperty() {
        return onCameraMove;
    }

    public final EventHandler<? super MapCameraEvent> getOnCameraIdle() {
        return onCameraIdle.get();
    }

    public final void setOnCameraIdle(EventHandler<? super MapCameraEvent> value) {
        onCameraIdle.set(value);
    }

    /** Called once the camera stopped */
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
     * Called once when the user long-presses the map. On Android also over a marker that is not draggable, as
     * Google's map does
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

    /** The map's look, STANDARD by default */
    public final ObjectProperty<MapType> mapTypeProperty() {
        return mapType;
    }

    public final boolean isShowsUserLocation() {
        return showsUserLocation.get();
    }

    public final void setShowsUserLocation(boolean value) {
        showsUserLocation.set(value);
    }

    /** The user's location as the platform's dot, false by default. It shows only once the app has the permission */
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
     * The insets [scene px] that keep the map's logo, attribution, and controls off the view's edges, empty by default.
     * On iOS they replace the map's own safe area once set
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

    /** The platform's compass, true by default. Both platforms show it only once the map is rotated */
    public final BooleanProperty showsCompassProperty() {
        return showsCompass;
    }

    public final boolean isShowsBuildings() {
        return showsBuildings.get();
    }

    public final void setShowsBuildings(boolean value) {
        showsBuildings.set(value);
    }

    /** The buildings' shapes, true by default */
    public final BooleanProperty showsBuildingsProperty() {
        return showsBuildings;
    }

    public final boolean isShowsTraffic() {
        return showsTraffic.get();
    }

    public final void setShowsTraffic(boolean value) {
        showsTraffic.set(value);
    }

    /** The traffic on the roads, false by default */
    public final BooleanProperty showsTrafficProperty() {
        return showsTraffic;
    }

    public final boolean isShowsPointsOfInterest() {
        return showsPointsOfInterest.get();
    }

    public final void setShowsPointsOfInterest(boolean value) {
        showsPointsOfInterest.set(value);
    }

    /** The shops, restaurants, and other places of interest, true by default */
    public final BooleanProperty showsPointsOfInterestProperty() {
        return showsPointsOfInterest;
    }

    public final boolean isScrollGesturesEnabled() {
        return scrollGesturesEnabled.get();
    }

    public final void setScrollGesturesEnabled(boolean value) {
        scrollGesturesEnabled.set(value);
    }

    /** Whether the user's drag moves the map, true by default */
    public final BooleanProperty scrollGesturesEnabledProperty() {
        return scrollGesturesEnabled;
    }

    public final boolean isZoomGesturesEnabled() {
        return zoomGesturesEnabled.get();
    }

    public final void setZoomGesturesEnabled(boolean value) {
        zoomGesturesEnabled.set(value);
    }

    /** Whether the user's pinch and double tap zoom the map, true by default */
    public final BooleanProperty zoomGesturesEnabledProperty() {
        return zoomGesturesEnabled;
    }

    public final boolean isRotateGesturesEnabled() {
        return rotateGesturesEnabled.get();
    }

    public final void setRotateGesturesEnabled(boolean value) {
        rotateGesturesEnabled.set(value);
    }

    /** Whether the user's twist rotates the map, true by default */
    public final BooleanProperty rotateGesturesEnabledProperty() {
        return rotateGesturesEnabled;
    }

    public final boolean isTiltGesturesEnabled() {
        return tiltGesturesEnabled.get();
    }

    public final void setTiltGesturesEnabled(boolean value) {
        tiltGesturesEnabled.set(value);
    }

    /** Whether the user's two-finger drag tilts the map, true by default */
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
     * The smallest zoom level the camera takes, NaN by default for the platform's own. Approximate on iOS, which
     * limits the camera's distance as converted at the current latitude and view size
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

    /** The largest zoom level the camera takes, NaN by default for the platform's own. Approximate on iOS, as minZoom */
    public final DoubleProperty maxZoomProperty() {
        return maxZoom;
    }

    public final LatLngBounds getCameraBounds() {
        return cameraBounds.get();
    }

    public final void setCameraBounds(LatLngBounds value) {
        cameraBounds.set(value);
    }

    /** The area the camera's target stays in, null by default for anywhere */
    public final ObjectProperty<LatLngBounds> cameraBoundsProperty() {
        return cameraBounds;
    }

    // the next move of the sequence, with the property set at once. Moves for 0 [ms] and animates above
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

    // the node's accessible text as the map's own description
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
    // to a one-element holder per map, since the handle goes to create0 before the constructor's super
    private static final NativeHandles<MapView[]> MAPS = new NativeHandles<>("map view");

    // ================== QUERIES ==================

    /**
     * The point [local px] that shows the coordinate, exact on a flat map. Null where no point shows it or before the
     * map has a size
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

    /** The corners of the area inside mapPadding, null in the same cases as fromLocal */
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
     * The points of the map in the corners of the area inside mapPadding, answered by the phone and exact under tilt.
     * Completes on the FX thread. Fails with an IllegalStateException at once when closed and on the desktop, and
     * later when the map closes first or cannot answer
     */
    public final CompletableFuture<VisibleRegion> queryVisibleRegion() {
        return query(MapView::toVisibleRegion, (id, request) -> visibleRegion0(id, request));
    }

    /**
     * The point [local px] of the view that shows the coordinate, answered by the phone and exact under tilt. Completes
     * and fails as queryVisibleRegion
     */
    public final CompletableFuture<Point2D> queryPoint(LatLng coordinate) {
        Objects.requireNonNull(coordinate, "coordinate");
        return query(MapView::toPoint, (id, request) -> toLocal0(id, request, coordinate.getLatitude(),
                coordinate.getLongitude()));
    }

    /**
     * The coordinate the view shows at the point [local px], answered by the phone and exact under tilt. Completes and
     * fails as queryVisibleRegion, and also fails where the point shows no map, such as the sky of a tilted map on iOS
     */
    public final CompletableFuture<LatLng> queryCoordinate(Point2D point) {
        Objects.requireNonNull(point, "point");
        return query(MapView::toLatLng, (id, request) -> fromLocal0(id, request, point.getX(), point.getY()));
    }

    /**
     * The map as an image in device pixels. Completes and fails as queryVisibleRegion. On iOS without the markers and
     * shapes, which MapKit's snapshots do not draw. On Android it waits for the tiles, so without a connection or
     * while the user keeps moving the map it stays pending until the map closes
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

    /** Closes the map as NativeView does and fails its pending queries */
    @Override
    public void close() {
        super.close();
        var pending = new ArrayList<>(queries.values());
        queries.clear();
        pending.forEach(query -> query.accept(new IllegalStateException("the map is closed")));
    }

    // A future completed by the platform's answer to the sent request. Failed at once without a map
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
     * The markers on the map in drawing order, the first lowest. A marker is on one map at a time, so adding one that
     * is on a map throws IllegalArgumentException. Closing the map drops the platform's markers and keeps the list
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
     * The marker whose info window is open on Android and whose callout is open on iOS, also set by the user's tap,
     * null for none. A marker of no map or another map throws IllegalArgumentException. Through a binding, as with
     * Node's clip, the property is unbound and the last marker kept. Since the user's tap sets the property, a one-way
     * binding throws at the tap, and bindBidirectional works. An app closes the window on back with
     * setSelectedMarker(null)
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

    /** Called when the user picks a draggable marker up */
    public final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDragStartedProperty() {
        return onMarkerDragStarted;
    }

    public final EventHandler<? super MapMarkerEvent> getOnMarkerDrag() {
        return onMarkerDrag.get();
    }

    public final void setOnMarkerDrag(EventHandler<? super MapMarkerEvent> value) {
        onMarkerDrag.set(value);
    }

    /** Called per frame while the user drags a marker */
    public final ObjectProperty<EventHandler<? super MapMarkerEvent>> onMarkerDragProperty() {
        return onMarkerDrag;
    }

    public final EventHandler<? super MapMarkerEvent> getOnMarkerDragEnded() {
        return onMarkerDragEnded.get();
    }

    public final void setOnMarkerDragEnded(EventHandler<? super MapMarkerEvent> value) {
        onMarkerDragEnded.set(value);
    }

    /** Called when the user puts a dragged marker down */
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

    // the property's value to the platform's marker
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

    // The marker's image at its scale as an icon, counting one more marker on it. Sent to the platform once. Null for
    // no image or one not loaded yet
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

    // one marker less on the icon. The platform drops it after the last one
    private void releaseIcon(Icon icon) {
        if (icon != null && --icon.users == 0) {
            icons.remove(icon.key);
            if (getNativeId() != 0) {
                removeIcon0(getNativeId(), icon.id);
            }
        }
    }

    // an image by instance, since Image has no equals, and its pixels per scene px
    record IconKey(Image image, double scale) {
    }

    // An image at a scale as the platform's icon, with its id on this map, while markers use it
    static final class Icon {

        Icon(IconKey key, int id) {
            this.key = key;
            this.id = id;
        }

        final IconKey key;
        final int id;
        int users;

    }

    // the markers that sync their adds, removes and replacements to the platform's map, at their index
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
    private MapMarker dragged; // while it takes the drag's coordinate, which the platform's marker already has
    private boolean selecting; // while it takes the platform's selection, which is not sent back
    private final ObjectProperty<MapMarker> selectedMarker = new SimpleObjectProperty<>(this, "selectedMarker") {
        // As Node's clip: a marker of no map or another map, also through a binding, unbinds, restores, and throws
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

    // the marker properties of setMarker0, TITLE and SNIPPET of setMarkerText0
    static final int MARKER_COORDINATE = 0;
    static final int MARKER_ANCHOR = 1;
    static final int MARKER_DRAGGABLE = 2;
    static final int MARKER_VISIBLE = 3;
    static final int MARKER_ICON = 4;
    static final int MARKER_TITLE = 5;
    static final int MARKER_SNIPPET = 6;

    // ================== SHAPES ==================

    /**
     * The shapes on the map in drawing order, the first lowest. A shape is on one map at a time, so adding one that
     * is on a map throws IllegalArgumentException. Closing the map drops the platform's shapes and keeps the list
     */
    public final ObservableList<MapShape> getShapes() {
        return shapes;
    }

    /** The shapes' defaults in the theme's primary color */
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

    // the circle's center and radius, or the points of all rings in a row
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

    // the shapes that sync their adds, removes and replacements to the platform's map, at their index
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

    // 0 move started, 1 move, 2 idle, 3 a move applied. Gesture 1 for a start by the user's gesture. Sequence is the
    // last applied move. The corners are copied before the return, none for count 0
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

    // the native close's last step
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onUnregister(IsolateThread thread, ObjectHandle handle) {
        MAPS.destroy(handle);
    }

    // The numbers of the answer to a query, copied before the return, none for count 0
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onQuery(IsolateThread thread, ObjectHandle handle, long request, CDoublePointer values, int count) {
        double[] answer = count == 0 ? null : new double[count];
        for (int i = 0; i < count; i++) {
            answer[i] = values.read(i);
        }
        runOnFx(handle, map -> map.completeQuery(request, answer));
    }

    // The pixels of a snapshot, copied before the return, none for null: Android's ARGB ints, iOS's premultiplied BGRA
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

    // markers: 0 clicked, 1 drag started, 2 drag, 3 drag ended, 4 deselected, at the marker's coordinate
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

    // the id of a new map that passes the handle to its upcalls, dark for 1. 0 on the desktop
    private static int create0(ObjectHandle handle, int dark) {
        MobileNatives.requireLinked();
        return 0;
    }

    // moves the map's camera at once for 0 [ms], else animated, as the move of the sequence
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

    // Google's padding [dp] on Android, MapKit's layoutMargins [pt] on iOS
    private static void setPadding0(int id, double top, double right, double bottom, double left) {
        MobileNatives.requireLinked();
    }

    // one of COMPASS to TILT_GESTURES on for 1, off for 0
    private static void setOption0(int id, int option, int on) {
        MobileNatives.requireLinked();
    }

    // the zoom levels the camera stays in, NaN for the platform's own
    private static void setZoomRange0(int id, double min, double max) {
        MobileNatives.requireLinked();
    }

    // the area [deg] the camera's target stays in, NaN for anywhere
    private static void setCameraBounds0(int id, double south, double west, double north, double east) {
        MobileNatives.requireLinked();
    }

    // the map's description for screen readers, empty for none
    private static void setDescription0(int id, CCharPointer text) {
        MobileNatives.requireLinked();
    }

    // answers the request with the corners of the map in the view
    private static void visibleRegion0(int id, long request) {
        MobileNatives.requireLinked();
    }

    // answers the request with the view's point [local px] of the coordinate [deg]
    private static void toLocal0(int id, long request, double latitude, double longitude) {
        MobileNatives.requireLinked();
    }

    // answers the request with the coordinate [deg] at the view's point [local px]
    private static void fromLocal0(int id, long request, double x, double y) {
        MobileNatives.requireLinked();
    }

    // answers the request with the map's pixels
    private static void snapshot0(int id, long request) {
        MobileNatives.requireLinked();
    }

    // markers: a new marker with the id at the coordinate and the index of the map's markers, the first lowest, with
    // the platform's defaults
    private static void addMarker0(int id, int marker, double latitude, double longitude, int index) {
        MobileNatives.requireLinked();
    }

    private static void removeMarker0(int id, int marker) {
        MobileNatives.requireLinked();
    }

    private static void selectMarker0(int id, int marker) {
        MobileNatives.requireLinked();
    }

    // MARKER_COORDINATE [deg] and MARKER_ANCHOR in a and b. MARKER_DRAGGABLE and MARKER_VISIBLE 1 or 0 in a, and
    // MARKER_ICON the icon's id in a, 0 for the platform's pin
    private static void setMarker0(int id, int marker, int property, double a, double b) {
        MobileNatives.requireLinked();
    }

    // MARKER_TITLE or MARKER_SNIPPET, null for none
    private static void setMarkerText0(int id, int marker, int property, CCharPointer text) {
        MobileNatives.requireLinked();
    }

    // an icon with the id from the pixels as ints of non-premultiplied ARGB, row by row, copied before it returns. At
    // scale pixels per scene px
    private static void addIcon0(int id, int icon, CIntPointer argb, int width, int height, double scale) {
        MobileNatives.requireLinked();
    }

    private static void removeIcon0(int id, int icon) {
        MobileNatives.requireLinked();
    }

    // shapes: a new shape with the id and kind at the index of the map's shapes, the first lowest, with the
    // platform's defaults
    private static void addShape0(int id, int shape, int kind, int index) {
        MobileNatives.requireLinked();
    }

    private static void removeShape0(int id, int shape) {
        MobileNatives.requireLinked();
    }

    // latitude, longitude pairs [deg] of all rings in a row, with ringSizes[r] points in ring r. A polyline has one
    // ring, a polygon its outline and then its holes
    private static void setShapePoints0(int id, int shape, CDoublePointer latLon, CIntPointer ringSizes, int rings) {
        MobileNatives.requireLinked();
    }

    private static void setCircle0(int id, int shape, double latitude, double longitude, double radius) {
        MobileNatives.requireLinked();
    }

    // colors as 0xAARRGGBB, alpha 0 for none, a polyline's fill 0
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
