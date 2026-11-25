package us.hebi.mobilefx.sampler.apps.maps;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.location.MobileLocation;
import us.hebi.mobile.location.MobileLocation.LocationListener;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FloatingToolbar;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.maps.LatLng;
import us.hebi.mobilefx.maps.MapCamera;
import us.hebi.mobilefx.maps.MapMarker;
import us.hebi.mobilefx.maps.MapMarkerEvent;
import us.hebi.mobilefx.maps.MapPolygon;
import us.hebi.mobilefx.maps.MapPolyline;
import us.hebi.mobilefx.maps.MapShape;
import us.hebi.mobilefx.maps.MapView;
import us.hebi.mobilefx.maps.MapView.MapType;
import us.hebi.mobilefx.maps.VisibleRegion;
import us.hebi.mobilefx.sampler.LookMenu;
import us.hebi.mobilefx.sampler.SamplerPages;

import java.util.List;
import java.util.Locale;

/**
 * The platform's map around the arrow under the system bars with a JavaFX search bar and toolbar floating over it
 * (maps.css): at the top one floating search bar with the back button in front and the look's palette and the gear
 * inside its end, which suggests three places and moves the map to the one picked, and at the bottom end zoom in and
 * out buttons above a menu of the map's types and a my location button. The
 * platform's dot shows right away when the location is allowed, and the button asks for it the first time and moves
 * the map to the next fix. The menu's switches keep the map out of the system bars instead and swap the platform's
 * compass for a JavaFX one below the search bar, which shows while the map is turned and turns it back north. The
 * places carry markers, the science center a dot of its own, an arrow points from the park to the office, and a long
 * press drops a pin to drag. The menu's
 * queries show the visible region and a snapshot of the map, and the map's events go to the log
 */
@Reachable(resources = "maps.css")
public final class MapsPage extends Page {

    MapsPage() {
        super("Native Maps");
        map.setAccessibleText("Map of Pittsburgh");
        map.moveCamera(around(PLACES.get(1), PLACES.getFirst()));
        for (Place place : PLACES) {
            var marker = new MapMarker(new LatLng(place.latitude(), place.longitude()));
            marker.setTitle(place.name());
            map.getMarkers().add(marker);
        }
        map.getMarkers().getFirst().setSnippet("3577 Bigelow Blvd");
        map.getMarkers().getLast().setIcon(DOT);
        map.getMarkers().getLast().setAnchor(new Point2D(0.5, 0.5));
        map.getShapes().addAll(arrow(PLACES.get(1), PLACES.getFirst()));
        map.setOnMapClicked(event -> System.out.println("maps clicked " + format(event.getCoordinate())));
        map.setOnMapLongPressed(event -> {
            System.out.println("maps long pressed " + format(event.getCoordinate()));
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
        search.setResults(Page.scrollPane(suggestions));
        search.textProperty().addListener(obs -> match());
        search.getEditor().setOnAction(event -> {
            var matches = matches();
            if (matches.isEmpty()) {
                Snackbar.show(search, "Search is not part of this demo");
            } else {
                pick(matches.getFirst());
            }
        });
        match();
        search.getStyleClass().add("floating");
        search.setLeading(back);
        search.getActions().addAll(look, settings);

        var standard = type("Standard", MapType.STANDARD);
        var satellite = type("Satellite", MapType.SATELLITE);
        var hybrid = type("Hybrid", MapType.HYBRID);
        var terrain = type("Terrain", MapType.TERRAIN);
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
        // a pair of its own above the options, as Google's zoom controls
        var zoom = new FloatingToolbar(zoomIn, zoomOut);
        zoom.setOrientation(Orientation.VERTICAL);
        var bottom = new VBox(zoom, options);
        bottom.getStyleClass().add("maps-controls");
        bottom.setAlignment(Pos.BOTTOM_RIGHT);
        bottom.setFillWidth(false);
        bottom.setPickOnBounds(false);

        // turned with the map from its camera, hidden while it points north like the platforms' own
        var compassBar = new FloatingToolbar(compass);
        compassBar.setMaxHeight(Region.USE_PREF_SIZE);
        compassBar.visibleProperty().bind(ownCompass.selectedProperty().and(compass.rotateProperty().isNotEqualTo(0, 0.5)));
        BorderPane.setAlignment(compassBar, Pos.TOP_RIGHT);
        BorderPane.setMargin(compassBar, new Insets(12, 0, 0, 0));
        // the last snapshot for a moment at the bottom start, in the bottom row beside the controls
        preview.setFitWidth(120);
        preview.setPreserveRatio(true);
        preview.setVisible(false);
        BorderPane.setAlignment(preview, Pos.BOTTOM_LEFT);
        var bottomRow = new BorderPane(null, null, bottom, null, preview);
        bottomRow.setPickOnBounds(false);
        map.cameraProperty().addListener((obs, old, camera) -> compass.setRotate(Math.IEEEremainder(-camera.getBearing(), 360)));
        ownCompass.selectedProperty().addListener((obs, old, own) -> map.setShowsCompass(!own));
        var overlay = new BorderPane(null, search, compassBar, bottomRow, null);
        overlay.getStyleClass().add("maps-overlay");
        overlay.setPickOnBounds(false);
        // the map under the system bars, the bars and the map's logo out of them, its compass and camera below the
        // search bar as in Google Maps
        safeAreaProperty().addListener((obs, old, insets) -> {
            StackPane.setMargin(overlay, insets);
            padMap();
        });
        search.layoutBoundsProperty().addListener(obs -> padMap());
        search.layoutYProperty().addListener(obs -> padMap());

        content.getStyleClass().add("maps");
        content.getStylesheets().add(STYLESHEET);
        if (MobileOs.current() == MobileOs.DESKTOP) {
            var empty = new EmptyState(PLACE, "Runs on the phone",
                    "MapKit on iOS and Google Maps on Android draw the map under these JavaFX controls.");
            empty.setMouseTransparent(true);
            content.getChildren().setAll(map, empty, overlay);
        } else {
            content.getChildren().setAll(map, overlay);
        }
        // the map closes with the page, which the sampler makes anew for each visit
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                stopLocating();
                map.close();
            } else if (old == null) {
                if (MobileLocation.checkPermission() == PermissionStatus.GRANTED) {
                    map.setShowsUserLocation(true);
                }
            }
        });
        setContent(content);
        setTopAppBarVisible(false);
        setTabBarVisible(false);
        setExtendsUnderSystemBars(true);
        underBars.selectedProperty().bindBidirectional(extendsUnderSystemBarsProperty());
    }

    // back closes the selected marker's info window or callout first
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

    SearchBar getSearch() {
        return search;
    }

    VBox getSuggestions() {
        return suggestions;
    }

    IconButton getLook() {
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

    // the safe area with the search bar's bottom in the overlay on top
    private void padMap() {
        var safe = getSafeArea();
        double top = safe.getTop() + search.getLayoutY() + search.getLayoutBounds().getHeight();
        map.setMapPadding(new Insets(top, safe.getRight(), safe.getBottom(), safe.getLeft()));
    }

    private List<Place> matches() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        return PLACES.stream().filter(place -> place.name().toLowerCase(Locale.ROOT).contains(query)).toList();
    }

    private void match() {
        suggestions.getChildren().setAll(matches().stream().map(place -> {
            var row = new ListItem(place.name());
            row.setLeading(PLACE.create());
            row.setOnAction(event -> pick(place));
            return row;
        }).toList());
    }

    // closes the search and moves the map there
    private void pick(Place place) {
        search.setExpanded(false);
        search.setText("");
        map.animateCamera(camera(place.latitude(), place.longitude()), MOVE);
    }

    // asks for the location the first time, then shows the user's dot and moves the map to the next fix, a snackbar
    // instead without the location
    private void locate() {
        MobileLocation.requestPermission().thenAcceptAsync(status -> {
            if (content.getScene() == null || locating) {
                return;
            }
            MobileLocation.addListener(located, Platform::runLater);
            if (status == PermissionStatus.GRANTED && MobileLocation.start()) {
                locating = true;
                map.setShowsUserLocation(true);
            } else {
                MobileLocation.removeListener(located);
                if (MobileLocation.isEnabled()) {
                    new Snackbar("Location is not allowed").action("Settings", MobilePlatform::openAppSettings).show(myLocation);
                } else {
                    Snackbar.show(myLocation, "Location is off");
                }
            }
        }, Platform::runLater);
    }

    // one fix per tap, none while the page is gone
    private void stopLocating() {
        if (locating) {
            locating = false;
            MobileLocation.removeListener(located);
            MobileLocation.stop();
        }
    }

    private record Place(String name, double latitude, double longitude) {
    }

    // a city block around the point [deg]
    private static MapCamera camera(double latitudeDeg, double longitudeDeg) {
        return new MapCamera(new LatLng(latitudeDeg, longitudeDeg), ZOOM, 0, 0);
    }

    // both places in the middle of a 393 pt wide phone with 15 % margins, in Web Mercator's 256 points per world at
    // zoom 0
    private static MapCamera around(Place one, Place other) {
        double latitude = (one.latitude() + other.latitude()) / 2;
        double longitude = (one.longitude() + other.longitude()) / 2;
        double span = Math.max(Math.abs(one.longitude() - other.longitude()),
                Math.abs(one.latitude() - other.latitude()) / Math.cos(Math.toRadians(latitude)));
        double zoom = Math.log(0.7 * 393 * 360 / (256 * span)) / Math.log(2);
        return new MapCamera(new LatLng(latitude, longitude), zoom, 0, 0);
    }

    // the map's camera a zoom level closer or farther
    private void zoom(double levels) {
        var camera = map.getCamera();
        map.animateCamera(camera.withZoom(camera.getZoom() + levels), MOVE);
    }

    // back to north and flat
    private void north() {
        var camera = map.getCamera();
        map.animateCamera(camera.withBearing(0).withTilt(0), MOVE);
    }

    // the four corners in a snackbar, and the office and the center there and back in the log, synced and queried
    private void showVisibleRegion() {
        VisibleRegion synced = map.getVisibleRegion();
        map.queryVisibleRegion().whenComplete((region, error) -> {
            if (error != null) {
                Snackbar.show(map, error.getMessage());
                return;
            }
            String corners = format(region);
            System.out.println("maps visible region " + format(synced) + " queried " + corners);
            Snackbar.show(map, corners);
        });
        var office = new LatLng(LATITUDE, LONGITUDE);
        Point2D point = map.toLocal(office);
        map.queryLocal(office).thenAccept(queried ->
                System.out.println("maps office at " + format(point) + " queried " + format(queried)));
        var center = new Point2D(map.getWidth() / 2, map.getHeight() / 2);
        LatLng coordinate = map.fromLocal(center);
        map.queryCoordinate(center).thenAccept(queried -> System.out.println("maps center " + format(center) + " at "
                + format(coordinate) + " queried " + format(queried)));
    }

    // the map's image for a moment at the bottom start
    private void showSnapshot() {
        map.snapshot().whenComplete((image, error) -> {
            if (error != null) {
                Snackbar.show(map, error.getMessage());
                return;
            }
            System.out.println("maps snapshot " + (int) image.getWidth() + "x" + (int) image.getHeight());
            preview.setImage(image);
            preview.setVisible(true);
            var hide = new PauseTransition(Duration.seconds(3));
            hide.setOnFinished(event -> preview.setVisible(false));
            hide.play();
        });
    }

    private static void log(String what, MapMarkerEvent event) {
        System.out.println("maps marker " + what + " " + event.getMarker().getTitle() + " "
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

    // a line from one place to the other with a head of HEAD meters at its end, drawn by the map
    private static List<MapShape> arrow(Place from, Place to) {
        var line = new MapPolyline();
        var end = new LatLng(to.latitude(), to.longitude());
        line.getPoints().addAll(new LatLng(from.latitude(), from.longitude()), end);
        // the end's meters east and north per degree, which a few kilometers keep flat
        double north = 111_320;
        double east = north * Math.cos(Math.toRadians(to.latitude()));
        double angle = Math.atan2((to.latitude() - from.latitude()) * north,
                (to.longitude() - from.longitude()) * east);
        var head = new MapPolygon();
        head.getStyleClass().add("maps-arrow-head");
        head.getPoints().add(end);
        for (double side : new double[]{-1, 1}) {
            double back = angle + Math.PI + side * Math.PI / 7;
            head.getPoints().add(new LatLng(to.latitude() + HEAD * Math.sin(back) / north,
                    to.longitude() + HEAD * Math.cos(back) / east));
        }
        return List.of(line, head);
    }

    // a round dot with a white rim [px]
    private static Image dot(int size, Color color) {
        var image = new WritableImage(size, size);
        double radius = size / 2.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double distance = Math.hypot(x + 0.5 - radius, y + 0.5 - radius);
                image.getPixelWriter().setColor(x, y, distance < radius - 3 ? color
                        : distance < radius ? Color.WHITE : Color.TRANSPARENT);
            }
        }
        return image;
    }

    private RadioMenuItem type(String name, MapType type) {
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
    // Google's zoom level of 600 m across a 393 pt wide phone at the office's latitude, as MapKit showed it before
    private static final double ZOOM = 16.25;
    private static final Duration MOVE = Duration.millis(500);
    // the arrow head's sides [m]
    private static final double HEAD = 120;

    // Material's location_on, SF Symbols' mappin
    public static final Icon PLACE = Icon.ofPath("place", "Place", "M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0 1 13 0c0 4.8-6.5 11-6.5 11z"
            + "M12 12.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z");
    // Material's my_location, a ring with four ticks around its center
    private static final Icon MY_LOCATION = Icon.ofPath("my_location", "My location", "M12 19a7 7 0 1 1 0-14 7 7 0 0 1 0 14z"
            + "M12 2v3M12 19v3M2 12h3M19 12h3M12 13.5a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    // after Material's layers, two stacked sheets
    private static final Icon LAYERS = Icon.ofPath("layers", "Map options", "M12 3l9 6-9 6-9-6zM3 14l9 6 9-6");
    // Material's add and remove, SF Symbols' plus and minus
    private static final Icon ZOOM_IN = Icon.ofPath("zoom_in", "Zoom in", "M12 5v14M5 12h14");
    private static final Icon ZOOM_OUT = Icon.ofPath("zoom_out", "Zoom out", "M5 12h14");
    // a compass needle, its north half closed
    private static final Icon COMPASS = Icon.ofPath("compass", "Compass", "M12 3l4 9H8zM9.5 12L12 20l2.5-8");
    // HEBI's Field Orange
    private static final Image DOT = dot(24, Color.web("#E96E38"));
    private static final String STYLESHEET = MapsPage.class.getResource("maps.css").toExternalForm();
    private static final List<Place> PLACES = List.of(
            new Place("HEBI Robotics", LATITUDE, LONGITUDE),
            new Place("Point State Park", 40.4415, -80.0086),
            new Place("Carnegie Science Center", 40.4455, -80.0182));

    private final VBox suggestions = new VBox();

    private final StackPane content = new StackPane();
    private final MapView map = new MapView();
    private final IconButton back = new IconButton(Icons.ARROW_BACK, button -> MobileRoot.of(button).back());
    private final SearchBar search = new SearchBar();
    private final IconButton look = LookMenu.create();
    private final IconButton settings = new IconButton(Icons.SETTINGS, SamplerPages::showInfo);
    private final IconButton myLocation = new IconButton(MY_LOCATION, this::locate);
    private final MenuButton types = new MenuButton(null, LAYERS.create());
    private final CheckMenuItem underBars = new CheckMenuItem("Map under system bars");
    private final IconButton zoomIn = new IconButton(ZOOM_IN, () -> zoom(1));
    private final IconButton zoomOut = new IconButton(ZOOM_OUT, () -> zoom(-1));
    private final CheckMenuItem ownCompass = new CheckMenuItem("Own compass");
    private final IconButton compass = new IconButton(COMPASS, this::north);
    private final MenuItem visibleRegion = new MenuItem("Visible region");
    private final MenuItem snapshot = new MenuItem("Snapshot");
    private final ImageView preview = new ImageView();
    private boolean locating;
    private final LocationListener located = fix -> {
        if (locating) {
            stopLocating();
            map.animateCamera(camera(fix.getLatitude(), fix.getLongitude()), MOVE);
        }
    };

}
