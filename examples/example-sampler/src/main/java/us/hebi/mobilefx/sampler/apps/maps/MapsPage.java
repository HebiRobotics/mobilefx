package us.hebi.mobilefx.sampler.apps.maps;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Transform;
import javafx.stage.Window;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.location.MobileLocation;
import us.hebi.mobile.location.MobileLocation.LocationListener;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FloatingToolbar;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.maps.LatLng;
import us.hebi.mobilefx.maps.MapCamera;
import us.hebi.mobilefx.maps.MapCircle;
import us.hebi.mobilefx.maps.MapMarker;
import us.hebi.mobilefx.maps.MapMarkerEvent;
import us.hebi.mobilefx.maps.MapView;
import us.hebi.mobilefx.maps.MapView.MapType;
import us.hebi.mobilefx.maps.VisibleRegion;
import us.hebi.mobilefx.sampler.AppearanceButton;
import us.hebi.mobilefx.sampler.Sampler;
import us.hebi.mobilefx.sampler.DemoButtons;

import java.util.List;
import java.util.Locale;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The native map of the platform around the office, with a floating JavaFX search bar and toolbars above it (maps.css).
 * The map covers the area under the system bars.
 * <ul>
 * <li>The search bar is at the top. It contains the back button at the start, and the appearance and settings buttons
 * at the end. It suggests places, and picking one moves the map there.
 * <li>The controls are at the bottom end: zoom in and zoom out, a menu with the map types, and a my location button.
 * The location dot of the platform shows right away if the location is already allowed. The button asks for the
 * permission the first time and moves the map to the next fix.
 * <li>The menu can keep the map out of the system bars. It can also replace the compass of the platform with a JavaFX
 * compass below the search bar. This compass only shows while the map is turned, and a tap turns the map back north.
 * <li>The menu can also show the visible region and a snapshot of the map. The events of the map go to the log.
 * <li>The office has a pin and a circle around it, with HEBI's mark and name below the circle. A long press drops a pin
 * that can be dragged.
 * </ul>
 */
@Reachable(resources = "maps.css")
public final class MapsPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Native Maps", PLACE, new MapsPage());
        return shell;
    }

    MapsPage() {
        super("Native Maps");
        map.setAccessibleText("Map of Pittsburgh");
        map.moveCamera(createCamera(LATITUDE, LONGITUDE));
        for (Place place : PLACES) {
            var marker = new MapMarker(new LatLng(place.latitude(), place.longitude()));
            marker.setTitle(place.name());
            map.getMarkers().add(marker);
        }
        map.getMarkers().getFirst().setSnippet("3577 Bigelow Blvd");
        // below the pins, because the map draws its markers in order with the first one at the bottom
        label.setAnchor(new Point2D(0.5, 0));
        showLabel();
        outputScale.addListener((obs, old, scale) -> showLabel());
        map.getMarkers().addFirst(label);
        var office = new LatLng(LATITUDE, LONGITUDE);
        var circle = new MapCircle(office, RADIUS);
        circle.getStyleClass().add("maps-office");
        map.getShapes().add(circle);
        map.setOnMapClicked(event -> Sampler.log("maps clicked " + format(event.getCoordinate())));
        map.setOnMapLongPressed(event -> {
            Sampler.log("maps long pressed " + format(event.getCoordinate()));
            var pin = new MapMarker(event.getCoordinate());
            pin.setTitle("Dropped pin");
            pin.setDraggable(true);
            map.getMarkers().add(pin);
        });
        map.setOnMarkerClicked(event -> log("clicked", event));
        map.setOnMarkerDragStarted(event -> log("drag started", event));
        map.setOnMarkerDrag(event -> log("drag", event));
        map.setOnMarkerDragEnded(event -> {
            log("drag ended", event);
            Snackbar.show(map, event.getMarker().getTitle() + " at " + format(event.getMarker().getCoordinate()));
        });
        search.setPromptText("Search Maps");
        search.setResults(Page.createScrollPane(suggestions));
        search.textProperty().addListener(obs -> showMatches());
        search.getEditor().setOnAction(event -> {
            var matches = findMatches();
            if (matches.isEmpty()) {
                Snackbar.show(search, "Search is not part of this demo");
            } else {
                pick(matches.getFirst());
            }
        });
        showMatches();
        search.getStyleClass().add("floating");
        back.getChildren().add(Icons.createBackArrow());
        back.setAccessibleText(Icons.BACK.getText());
        back.setOnAction(event -> MobileRoot.of(back).back());
        search.setLeading(back);
        search.getActions().addAll(look, settings);

        var standard = createTypeItem("Standard", MapType.STANDARD);
        var satellite = createTypeItem("Satellite", MapType.SATELLITE);
        var hybrid = createTypeItem("Hybrid", MapType.HYBRID);
        var terrain = createTypeItem("Terrain", MapType.TERRAIN);
        new ToggleGroup().getToggles().addAll(standard, satellite, hybrid, terrain);
        standard.setSelected(true);
        types.getItems().addAll(standard, satellite, hybrid, terrain, new SeparatorMenuItem(), underBars, ownCompass,
                new SeparatorMenuItem(), visibleRegion, snapshot);
        visibleRegion.setOnAction(event -> showVisibleRegion());
        snapshot.setOnAction(event -> showSnapshot());
        types.getStyleClass().add(Styles.BUTTON_ICON);
        types.setAccessibleText("Map options");
        var options = new FloatingToolbar(types, myLocation);
        options.setOrientation(Orientation.VERTICAL);
        // a pair above the options, like the zoom controls in Google Maps
        var zoom = new FloatingToolbar(zoomIn, zoomOut);
        zoom.setOrientation(Orientation.VERTICAL);
        var bottom = new VBox(zoom, options);
        bottom.getStyleClass().add("maps-controls");
        bottom.setAlignment(Pos.BOTTOM_RIGHT);
        bottom.setFillWidth(false);
        bottom.setPickOnBounds(false);

        // Turns with the camera of the map. It is hidden while the map points north, like the compass of the platform.
        var compassBar = new FloatingToolbar(compass);
        compassBar.setMaxHeight(Region.USE_PREF_SIZE);
        compassBar.visibleProperty().bind(ownCompass.selectedProperty().and(compass.rotateProperty().isNotEqualTo(0, 0.5)));
        BorderPane.setAlignment(compassBar, Pos.TOP_RIGHT);
        BorderPane.setMargin(compassBar, new Insets(12, 0, 0, 0));
        // shows the last snapshot for a moment at the bottom start, in the same row as the controls
        preview.setFitWidth(120);
        preview.setPreserveRatio(true);
        preview.setVisible(false);
        BorderPane.setAlignment(preview, Pos.BOTTOM_LEFT);
        var bottomRow = new BorderPane(null, null, bottom, null, preview);
        bottomRow.setPickOnBounds(false);
        map.cameraProperty().addListener((obs, old, camera) -> {
            compass.setRotate(Math.IEEEremainder(-camera.getBearing(), 360));
            if (old == null || old.getBearing() != camera.getBearing()) {
                label.setCoordinate(computeLabelPosition(camera.getBearing()));
            }
        });
        ownCompass.selectedProperty().addListener((obs, old, own) -> map.setShowsCompass(!own));
        var overlay = new BorderPane(null, search, compassBar, bottomRow, null);
        overlay.getStyleClass().add("maps-overlay");
        overlay.setPickOnBounds(false);
        // The map covers the area under the system bars. The JavaFX controls and the logo of the map stay out of it.
        // The compass and the camera of the map stay below the search bar, like in Google Maps.
        safeAreaProperty().addListener((obs, old, insets) -> {
            StackPane.setMargin(overlay, insets);
            padMap();
        });
        search.layoutBoundsProperty().addListener(obs -> padMap());
        search.layoutYProperty().addListener(obs -> padMap());

        content.getStyleClass().add("maps");
        content.getStylesheets().add(STYLESHEET);
        if (!MapView.isAvailable()) {
            var empty = new EmptyState(PLACE, "Runs on the phone",
                    "The map comes from MapKit on iOS and from Google Maps on Android, which needs an API key.");
            empty.setMouseTransparent(true);
            content.getChildren().setAll(map, empty, overlay);
        } else {
            content.getChildren().setAll(map, overlay);
        }
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null && old == null && MobileLocation.checkPermission().isGranted()) {
                map.setShowsUserLocation(true);
            }
        });
        setContent(content);
        setTopAppBarVisible(false);
        setTabBarVisible(false);
        setExtendsUnderSystemBars(true);
        underBars.selectedProperty().bindBidirectional(extendsUnderSystemBarsProperty());
    }

    @Override
    public void onRemoved() {
        stopLocating();
        map.close();
    }

    // navigating back first closes the info window or callout of the selected marker
    @Override
    public boolean onBack() {
        if (map.getSelectedMarker() != null) {
            map.setSelectedMarker(null);
            return true;
        }
        return false;
    }

    MapView getMap() {
        return map;
    }

    MapMarker getLabel() {
        return label;
    }

    SearchBar getSearch() {
        return search;
    }

    VBox getSuggestions() {
        return suggestions;
    }

    IconButton getAppearanceButton() {
        return look;
    }

    IconButton getSettings() {
        return settings;
    }

    IconButton getMyLocation() {
        return myLocation;
    }

    MenuButton getTypes() {
        return types;
    }

    CheckMenuItem getUnderBars() {
        return underBars;
    }

    IconButton getZoomIn() {
        return zoomIn;
    }

    IconButton getZoomOut() {
        return zoomOut;
    }

    CheckMenuItem getOwnCompass() {
        return ownCompass;
    }

    IconButton getCompass() {
        return compass;
    }

    MenuItem getVisibleRegion() {
        return visibleRegion;
    }

    MenuItem getSnapshot() {
        return snapshot;
    }

    ImageView getPreview() {
        return preview;
    }

    // pads the map by the safe area, and at the top also by the search bar
    private void padMap() {
        var safe = getSafeArea();
        double top = safe.getTop() + search.getLayoutY() + search.getLayoutBounds().getHeight();
        map.setMapPadding(new Insets(top, safe.getRight(), safe.getBottom(), safe.getLeft()));
    }

    private List<Place> findMatches() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        return PLACES.stream().filter(place -> place.name().toLowerCase(Locale.ROOT).contains(query)).toList();
    }

    private void showMatches() {
        suggestions.getChildren().setAll(findMatches().stream().map(place -> {
            var row = new ListItem(place.name());
            row.setLeading(PLACE.create());
            row.setOnAction(event -> pick(place));
            return row;
        }).toList());
    }

    // closes the search and moves the map to the place
    private void pick(Place place) {
        search.setExpanded(false);
        search.setText("");
        map.animateCamera(createCamera(place.latitude(), place.longitude()), MOVE);
    }

    // Shows the dot of the user and moves the map to the next fix. This asks for the permission the first time. Without
    // access to the location, it only shows a snackbar.
    private void locate() {
        MobileLocation.requestPermission().thenAcceptAsync(status -> {
            if (content.getScene() == null || locating) {
                return;
            }
            MobileLocation.addLocationListener(located, Platform::runLater);
            if (status.isGranted() && MobileLocation.start()) {
                locating = true;
                map.setShowsUserLocation(true);
            } else {
                MobileLocation.removeLocationListener(located);
                if (MobileLocation.isEnabled()) {
                    new Snackbar("Location is not allowed").setAction("Settings", MobilePlatform::openAppSettings).show(myLocation);
                } else {
                    Snackbar.show(myLocation, "Location is off");
                }
            }
        }, Platform::runLater);
    }

    // stops after one fix per tap, and also when the page is removed
    private void stopLocating() {
        if (locating) {
            locating = false;
            MobileLocation.removeLocationListener(located);
            MobileLocation.stop();
        }
    }

    private record Place(String name, double latitude, double longitude) {
    }

    // a camera that shows about a city block around the point [deg]
    private static MapCamera createCamera(double latitudeDeg, double longitudeDeg) {
        return new MapCamera(new LatLng(latitudeDeg, longitudeDeg), ZOOM, 0, 0);
    }

    // moves the camera closer by this many zoom levels, or farther away if negative
    private void zoom(double levels) {
        var camera = map.getCamera();
        map.animateCamera(camera.withZoom(camera.getZoom() + levels), MOVE);
    }

    // points the map north again without a tilt
    private void pointNorth() {
        var camera = map.getCamera();
        map.animateCamera(camera.withBearing(0).withTilt(0), MOVE);
    }

    // Shows the four corners in a snackbar. The log also gets the position of the office and the coordinate at the
    // center, each from the synced state and from a query.
    private void showVisibleRegion() {
        VisibleRegion synced = map.getVisibleRegion();
        map.queryVisibleRegion().whenComplete((region, error) -> {
            if (error != null) {
                Snackbar.show(map, error.getMessage());
                return;
            }
            String corners = format(region);
            Sampler.log("maps visible region " + format(synced) + " queried " + corners);
            Snackbar.show(map, corners);
        });
        var office = new LatLng(LATITUDE, LONGITUDE);
        Point2D point = map.toLocal(office);
        map.queryPoint(office).thenAccept(queried ->
                Sampler.log("maps office at " + format(point) + " queried " + format(queried)));
        var center = new Point2D(map.getWidth() / 2, map.getHeight() / 2);
        LatLng coordinate = map.toCoordinate(center);
        map.queryCoordinate(center).thenAccept(queried -> Sampler.log("maps center " + format(center) + " at "
                + format(coordinate) + " queried " + format(queried)));
    }

    // shows an image of the map for a moment at the bottom start
    private void showSnapshot() {
        map.snapshot().whenComplete((image, error) -> {
            if (error != null) {
                Snackbar.show(map, error.getMessage());
                return;
            }
            Sampler.log("maps snapshot " + (int) image.getWidth() + "x" + (int) image.getHeight());
            preview.setImage(image);
            preview.setVisible(true);
            var hide = new PauseTransition(Duration.seconds(3));
            hide.setOnFinished(event -> preview.setVisible(false));
            hide.play();
        });
    }

    private static void log(String what, MapMarkerEvent event) {
        Sampler.log("maps marker " + what + " " + event.getMarker().getTitle() + " "
                + format(event.getMarker().getCoordinate()));
    }

    private static String format(VisibleRegion region) {
        return region == null ? "none" : "near " + format(region.getNearLeft()) + " " + format(region.getNearRight())
                + ", far " + format(region.getFarLeft()) + " " + format(region.getFarRight());
    }

    private static String format(LatLng coordinate) {
        return coordinate == null ? "none"
                : String.format(Locale.ROOT, "%.4f,%.4f", coordinate.getLatitude(), coordinate.getLongitude());
    }

    private static String format(Point2D point) {
        return point == null ? "none" : String.format(Locale.ROOT, "%.1f,%.1f", point.getX(), point.getY());
    }

    // The lowest point of the office circle on the screen, for a map turned to the bearing [deg]. This is south when
    // north is up.
    private static LatLng computeLabelPosition(double bearing) {
        double angle = Math.toRadians(bearing + 180);
        return new LatLng(LATITUDE + RADIUS * Math.cos(angle) / METERS_PER_DEGREE,
                LONGITUDE + RADIUS * Math.sin(angle) / (METERS_PER_DEGREE * Math.cos(Math.toRadians(LATITUDE))));
    }

    // renders the label at the output scale of the window
    private void showLabel() {
        double scale = outputScale.getValue().doubleValue();
        if (label.getIcon() == null || scale != label.getIconScale()) {
            // removed from the map while both change, because the map would otherwise show the old image at
            // the new scale
            boolean shown = map.getMarkers().remove(label);
            label.setIconScale(scale);
            label.setIcon(createLabelImage(LABEL_GAP, scale));
            if (shown) {
                map.getMarkers().addFirst(label);
            }
        }
    }

    // HEBI's mark from the brand guide with the name beside it. The text is white with a dark halo, like the place
    // labels of the map. top is the empty space [pt] above the label, and scale is in pixels per pt.
    private static Image createLabelImage(double top, double scale) {
        var mark = new Group(new Rectangle(150, 150, FIELD_ORANGE));
        for (double[] letter : LETTERS) {
            var shape = new Polygon(letter);
            shape.setFill(Color.WHITE);
            mark.getChildren().add(shape);
        }
        mark.getTransforms().add(new Scale(LABEL_MARK / 150, LABEL_MARK / 150));
        var halo = new Text(LABEL_MARK + 6, LABEL_MARK / 2, "HEBI Robotics");
        var name = new Text(halo.getX(), halo.getY(), halo.getText());
        for (Text text : new Text[]{halo, name}) {
            text.setFont(Font.font(15));
            text.setTextOrigin(VPos.CENTER);
        }
        // a stroked copy below the text, because an outside stroke leaves specks in the holes of the letters
        halo.setFill(HALO);
        halo.setStroke(HALO);
        halo.setStrokeWidth(3);
        halo.setStrokeLineJoin(StrokeLineJoin.ROUND);
        name.setFill(Color.WHITE);
        var group = new Group(mark, halo, name);
        var space = new Rectangle(0, -top, group.getLayoutBounds().getMaxX(), top);
        space.setFill(Color.TRANSPARENT);
        group.getChildren().add(space);
        var parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scale, scale));
        return group.snapshot(parameters, null);
    }

    // x and y of points on an arc, in 12 steps between two angles [deg]. Larger angles are further clockwise.
    private static DoubleStream createArc(double x, double y, double radius, double from, double to) {
        return IntStream.rangeClosed(0, 12).mapToDouble(i -> Math.toRadians(from + (to - from) * i / 12))
                .flatMap(angle -> DoubleStream.of(x + radius * Math.cos(angle), y + radius * Math.sin(angle)));
    }

    private RadioMenuItem createTypeItem(String name, MapType type) {
        var item = new RadioMenuItem(name);
        item.setOnAction(event -> {
            map.setMapType(type);
            item.setSelected(true);
        });
        return item;
    }

    // HEBI's office at 3577 Bigelow Blvd, Pittsburgh (Census geocoder) [deg]
    private static final double LATITUDE = 40.4589;
    private static final double LONGITUDE = -79.9584;
    // the zoom level in Google Maps that shows 600 m across a 393 pt wide phone at the latitude of the office
    private static final double ZOOM = 16.25;
    private static final Duration MOVE = Duration.millis(500);
    // [m] the radius of the circle around the office
    private static final double RADIUS = 150;
    // [pt] the size of the mark in the label
    private static final double LABEL_MARK = 22;
    // [pt] the gap between the circle and the label
    private static final double LABEL_GAP = 4;
    // [m] per degree of latitude
    private static final double METERS_PER_DEGREE = 111_320;
    // The letters of the mark in units of the brand guide, with H and E in the top row, and B and I below. All letters
    // have two pieces except for the B. Its bowls and holes are half circles around two centers, and the outer ones
    // meet at the waist.
    private static final double[] B = Stream.of(DoubleStream.of(27, 81), createArc(55, 94.5, 13.5, -90, 41.8),
            createArc(55, 112.5, 13.5, -41.8, 90), DoubleStream.of(27, 126, 27, 117), createArc(55, 112.5, 4.5, 90, -90),
            DoubleStream.of(43, 108, 43, 99), createArc(55, 94.5, 4.5, 90, -90), DoubleStream.of(37, 90, 37, 108, 27, 108))
            .flatMapToDouble(points -> points).toArray();
    private static final List<double[]> LETTERS = List.of(
            new double[]{27, 24, 37, 24, 37, 69, 27, 69},
            new double[]{42, 41, 57, 41, 57, 24, 67, 24, 67, 69, 57, 69, 57, 51, 42, 51},
            new double[]{83, 24, 123, 24, 123, 34, 83, 34},
            new double[]{83, 42, 123, 42, 123, 51, 93, 51, 93, 59, 123, 59, 123, 69, 83, 69},
            B,
            new double[]{83, 81, 123, 81, 123, 91, 83, 91},
            new double[]{98, 97, 108, 97, 108, 116, 123, 116, 123, 126, 83, 126, 83, 116, 98, 116});

    // Material's location_on, SF Symbols' mappin
    public static final Icon PLACE = Icon.ofPath("place", "Place", "M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0 1 13 0c0 4.8-6.5 11-6.5 11z"
            + "M12 12.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z");
    // Material's my_location, a ring with four ticks around its center
    private static final Icon MY_LOCATION = Icon.ofPath("my_location", "My location", "M12 19a7 7 0 1 1 0-14 7 7 0 0 1 0 14z"
            + "M12 2v3M12 19v3M2 12h3M19 12h3M12 13.5a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    // two stacked sheets, similar to Material's layers
    private static final Icon LAYERS = Icon.ofPath("layers", "Map options", "M12 3l9 6-9 6-9-6zM3 14l9 6 9-6");
    // Material's add and remove, SF Symbols' plus and minus
    private static final Icon ZOOM_IN = Icon.ofPath("zoom_in", "Zoom in", "M12 5v14M5 12h14");
    private static final Icon ZOOM_OUT = Icon.ofPath("zoom_out", "Zoom out", "M5 12h14");
    // a compass needle with a closed north half
    private static final Icon COMPASS = Icon.ofPath("compass", "Compass", "M12 3l4 9H8zM9.5 12L12 20l2.5-8");
    // HEBI's Field Orange
    private static final Color FIELD_ORANGE = Color.web("#E96E38");
    // the halo of the white label text, which can be read on light, dark, and satellite maps
    private static final Color HALO = Color.rgb(0, 0, 0, 0.7);
    private static final String STYLESHEET = MapsPage.class.getResource("maps.css").toExternalForm();
    private static final List<Place> PLACES = List.of(
            new Place("HEBI Robotics", LATITUDE, LONGITUDE));

    private final VBox suggestions = new VBox();

    private final StackPane content = new StackPane();
    // the output scale of the window, or 3 while the page is not in one
    private final ObservableValue<Number> outputScale = content.sceneProperty().flatMap(Scene::windowProperty)
            .flatMap(Window::outputScaleXProperty).orElse(3);
    private final MapView map = new MapView();
    // At the bottom edge of the circle, so it follows the circle at every zoom. Without a title, a tap shows no
    // callout.
    private final MapMarker label = new MapMarker(computeLabelPosition(0));
    private final IconButton back = new IconButton();
    private final SearchBar search = new SearchBar();
    private final IconButton look = AppearanceButton.create();
    private final IconButton settings = new IconButton(Icons.SETTINGS, DemoButtons::showInfo);
    private final IconButton myLocation = new IconButton(MY_LOCATION, this::locate);
    private final MenuButton types = new MenuButton(null, LAYERS.create());
    private final CheckMenuItem underBars = new CheckMenuItem("Map under system bars");
    private final IconButton zoomIn = new IconButton(ZOOM_IN, () -> zoom(1));
    private final IconButton zoomOut = new IconButton(ZOOM_OUT, () -> zoom(-1));
    private final CheckMenuItem ownCompass = new CheckMenuItem("JavaFX compass");
    private final IconButton compass = new IconButton(COMPASS, this::pointNorth);
    private final MenuItem visibleRegion = new MenuItem("Visible region");
    private final MenuItem snapshot = new MenuItem("Snapshot");
    private final ImageView preview = new ImageView();
    private boolean locating;
    private final LocationListener located = fix -> {
        if (locating) {
            stopLocating();
            map.animateCamera(createCamera(fix.getLatitude(), fix.getLongitude()), MOVE);
        }
    };

}
