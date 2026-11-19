package us.hebi.mobilefx.sampler.apps.maps;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Pos;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.location.MobileLocation;
import us.hebi.mobile.location.MobileLocation.LocationListener;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.LookMenu;
import us.hebi.mobilefx.sampler.SamplerPages;

import java.util.List;
import java.util.Locale;

/**
 * The platform's map at the office under the system bars with JavaFX cards floating over it (maps.css): a search with
 * the look's palette at the top that suggests three places and moves the map to the one picked, and at the bottom end a
 * menu of the map's types above a my location button. The platform's dot shows right away when the location is
 * allowed, and the button asks for it the first time and moves the map to the next fix. The menu's switch keeps the
 * map out of the system bars instead
 */
@Reachable(resources = "maps.css")
public final class MapsPage extends Page {

    MapsPage() {
        super("Native Maps");
        map.setAccessibleText("Map of Pittsburgh");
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
        HBox.setHgrow(search, Priority.ALWAYS);
        var field = new HBox(4, back, search, look, settings);
        field.setAlignment(Pos.CENTER_LEFT);
        var searchCard = new Card(Card.Kind.ELEVATED, field);
        searchCard.getStyleClass().add("maps-search");

        var standard = type("Standard", NativeMap.STANDARD);
        var satellite = type("Satellite", NativeMap.SATELLITE);
        var hybrid = type("Hybrid", NativeMap.HYBRID);
        new ToggleGroup().getToggles().addAll(standard, satellite, hybrid);
        standard.setSelected(true);
        types.getItems().addAll(standard, satellite, hybrid, new SeparatorMenuItem(), underBars);
        types.getStyleClass().add(Styles.BUTTON_ICON);
        types.setAccessibleText("Map options");
        var bottom = new VBox(12, button(types), button(myLocation));
        bottom.setAlignment(Pos.BOTTOM_RIGHT);
        // touches beside the cards go to the map
        bottom.setPickOnBounds(false);
        var overlay = new BorderPane(null, searchCard, null, bottom, null);
        overlay.getStyleClass().add("maps-overlay");
        overlay.setPickOnBounds(false);
        // the map under the system bars, the cards and the map's logo out of them
        safeAreaProperty().addListener((obs, old, insets) -> {
            StackPane.setMargin(overlay, insets);
            NativeMap.setPadding(handle, insets);
        });

        content.getStyleClass().add("maps");
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(map, overlay);
        // the map follows the app's light or dark while the page shows and closes with the page, which the sampler
        // makes anew for each visit
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                MobileTheme.darkProperty().removeListener(dark);
                stopLocating();
                handle.close();
            } else if (old == null) {
                MobileTheme.darkProperty().addListener(dark);
                dark.invalidated(null);
                if (MobileLocation.checkPermission() == PermissionStatus.GRANTED) {
                    NativeMap.showUserLocation(handle);
                }
            }
        });
        setContent(content);
        setTopAppBarVisible(false);
        setTabBarVisible(false);
        setExtendsUnderSystemBars(true);
        underBars.selectedProperty().bindBidirectional(extendsUnderSystemBarsProperty());
    }

    NativeView getMap() {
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
        NativeMap.center(handle, place.latitude(), place.longitude());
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
                NativeMap.showUserLocation(handle);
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

    private RadioMenuItem type(String name, int type) {
        var item = new RadioMenuItem(name);
        item.setOnAction(event -> {
            NativeMap.setType(handle, type);
            item.setSelected(true);
        });
        return item;
    }

    // a small round card around the button
    private static Card button(Region button) {
        var card = new Card(Card.Kind.ELEVATED, button);
        card.getStyleClass().add("maps-button");
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return card;
    }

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
            new Place("HEBI Robotics", NativeMap.LATITUDE, NativeMap.LONGITUDE),
            new Place("Point State Park", 40.4415, -80.0086),
            new Place("Carnegie Science Center", 40.4455, -80.0182));

    private final VBox suggestions = new VBox();

    private final StackPane content = new StackPane();
    private final NativeViewHandle handle = NativeMap.create(MobileTheme.isDark());
    private final InvalidationListener dark = obs -> NativeMap.setDark(handle, MobileTheme.isDark());
    private final NativeView map = MobileFx.nativeView(handle);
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
            NativeMap.center(handle, fix.getLatitude(), fix.getLongitude());
        }
    };

}
