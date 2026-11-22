package us.hebi.mobilefx.sampler.apps.maps;

import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.location.MobileLocation;
import us.hebi.mobile.location.MobileLocation.LocationListener;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.FloatingToolbar;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.maps.LatLng;
import us.hebi.mobilefx.maps.MapCamera;
import us.hebi.mobilefx.maps.MapView;
import us.hebi.mobilefx.maps.MapView.MapType;
import us.hebi.mobilefx.sampler.LookMenu;
import us.hebi.mobilefx.sampler.SamplerPages;

import java.util.List;
import java.util.Locale;

/**
 * The platform's map at the office under the system bars with a JavaFX search bar and toolbar floating over it
 * (maps.css): at the top one floating search bar with the back button in front and the look's palette and the gear
 * inside its end, which suggests three places and moves the map to the one picked, and at the bottom end a menu of the
 * map's types above a my location button. The
 * platform's dot shows right away when the location is allowed, and the button asks for it the first time and moves
 * the map to the next fix. The menu's switch keeps the map out of the system bars instead
 */
@Reachable(resources = "maps.css")
public final class MapsPage extends Page {

    MapsPage() {
        super("Native Maps");
        map.setAccessibleText("Map of Pittsburgh");
        map.moveCamera(camera(LATITUDE, LONGITUDE));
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
        new ToggleGroup().getToggles().addAll(standard, satellite, hybrid);
        standard.setSelected(true);
        types.getItems().addAll(standard, satellite, hybrid, new SeparatorMenuItem(), underBars);
        types.getStyleClass().add(Styles.BUTTON_ICON);
        types.setAccessibleText("Map options");
        var bottom = new FloatingToolbar(types, myLocation);
        bottom.setOrientation(Orientation.VERTICAL);
        BorderPane.setAlignment(bottom, Pos.BOTTOM_RIGHT);
        var overlay = new BorderPane(null, search, null, bottom, null);
        overlay.getStyleClass().add("maps-overlay");
        overlay.setPickOnBounds(false);
        // the map under the system bars, the bars and the map's logo out of them
        safeAreaProperty().addListener((obs, old, insets) -> {
            StackPane.setMargin(overlay, insets);
            map.setMapPadding(insets);
        });

        content.getStyleClass().add("maps");
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(map, overlay);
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

    MapView getMap() {
        return map;
    }

    SearchBar getSearch() {
        return search;
    }

    VBox getSuggestions() {
        return suggestions;
    }

    MenuButton getLook() {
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

    // Material's location_on, SF Symbols' mappin
    public static final Icon PLACE = Icon.ofPath("place", "Place", "M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0 1 13 0c0 4.8-6.5 11-6.5 11z"
            + "M12 12.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z");
    // Material's my_location, a ring with four ticks around its center
    private static final Icon MY_LOCATION = Icon.ofPath("my_location", "My location", "M12 19a7 7 0 1 1 0-14 7 7 0 0 1 0 14z"
            + "M12 2v3M12 19v3M2 12h3M19 12h3M12 13.5a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    // after Material's layers, two stacked sheets
    private static final Icon LAYERS = Icon.ofPath("layers", "Map options", "M12 3l9 6-9 6-9-6zM3 14l9 6 9-6");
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
    private final MenuButton look = LookMenu.create();
    private final IconButton settings = new IconButton(Icons.SETTINGS, SamplerPages::showInfo);
    private final IconButton myLocation = new IconButton(MY_LOCATION, this::locate);
    private final MenuButton types = new MenuButton(null, LAYERS.create());
    private final CheckMenuItem underBars = new CheckMenuItem("Map under system bars");
    private boolean locating;
    private final LocationListener located = fix -> {
        if (locating) {
            stopLocating();
            map.animateCamera(camera(fix.getLatitude(), fix.getLongitude()), MOVE);
        }
    };

}
