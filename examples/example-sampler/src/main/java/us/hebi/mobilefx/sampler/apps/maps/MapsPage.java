package us.hebi.mobilefx.sampler.apps.maps;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.host.MobileFx;

/**
 * The platform's map under the system bars with JavaFX cards floating over it (maps.css): a search at the top, the
 * place at the bottom with Save, which tells in a snackbar, and above it a button that moves the map back to the place
 */
@Reachable(resources = "maps.css")
final class MapsPage extends Page {

    MapsPage() {
        super("Maps");
        map.setAccessibleText("Map of Pittsburgh");
        search.setPromptText("Search Maps");
        search.getEditor().setOnAction(event -> Snackbar.show(search, "Search is not part of this demo"));
        HBox.setHgrow(search, Priority.ALWAYS);
        var field = new HBox(4, back, search);
        field.setAlignment(Pos.CENTER_LEFT);
        var searchCard = new Card(Card.Kind.ELEVATED, field);
        searchCard.getStyleClass().add("maps-search");

        var address = TextRole.SUBHEADLINE.label("Pittsburgh, Pennsylvania");
        address.getStyleClass().add(Styles.TEXT_MUTED);
        var text = new VBox(2, TextRole.HEADLINE.label(PLACE_NAME), address);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        save.getStyleClass().add(Styles.ACCENT);
        save.textProperty().bind(Bindings.when(saved).then("Saved").otherwise("Save"));
        save.setOnAction(event -> {
            saved.set(!saved.get());
            if (saved.get()) {
                new Snackbar("Saved " + PLACE_NAME).action("Undo", () -> saved.set(false)).show(save);
            }
        });
        var row = new HBox(12, text, save);
        row.setAlignment(Pos.CENTER_LEFT);
        placeCard = new Card(Card.Kind.ELEVATED, row);
        placeCard.getStyleClass().add("maps-place");

        var recenterCard = new Card(Card.Kind.ELEVATED, recenter);
        recenterCard.getStyleClass().add("maps-button");
        recenterCard.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        var bottom = new VBox(12, recenterCard, placeCard);
        bottom.setAlignment(Pos.BOTTOM_RIGHT);
        // touches between the cards go to the map
        bottom.setPickOnBounds(false);
        var overlay = new BorderPane(null, searchCard, null, bottom, null);
        overlay.getStyleClass().add("maps-overlay");
        overlay.setPickOnBounds(false);
        // the map under the system bars, the cards out of them
        safeAreaProperty().addListener((obs, old, insets) -> StackPane.setMargin(overlay, insets));

        content.getStyleClass().add("maps");
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(map, overlay);
        // the map closes with the page, which the sampler makes anew for each visit
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                handle.close();
            }
        });
        setContent(content);
        setTopAppBarVisible(false);
        setTabBarVisible(false);
        setExtendsUnderSystemBars(true);
    }

    NativeView getMap() {
        return map;
    }

    SearchBar getSearch() {
        return search;
    }

    Card getPlaceCard() {
        return placeCard;
    }

    Button getSave() {
        return save;
    }

    IconButton getRecenter() {
        return recenter;
    }

    // Material's location_on, SF Symbols' mappin
    static final Icon PLACE = Icon.ofPath("place", "Place", "M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0 1 13 0c0 4.8-6.5 11-6.5 11z"
            + "M12 12.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z");
    // Material's my_location, a ring with four ticks around its center
    private static final Icon RECENTER = Icon.ofPath("recenter", "Re-center", "M12 19a7 7 0 1 1 0-14 7 7 0 0 1 0 14z"
            + "M12 2v3M12 19v3M2 12h3M19 12h3M12 13.5a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    private static final String STYLESHEET = MapsPage.class.getResource("maps.css").toExternalForm();
    private static final String PLACE_NAME = "HEBI Robotics";

    private final StackPane content = new StackPane();
    private final NativeViewHandle handle = NativeMap.create();
    private final NativeView map = MobileFx.nativeView(handle);
    private final IconButton back = new IconButton(Icons.ARROW_BACK, button -> MobileRoot.of(button).back());
    private final SearchBar search = new SearchBar();
    private final Card placeCard;
    private final Button save = new Button();
    private final BooleanProperty saved = new SimpleBooleanProperty();
    private final IconButton recenter = new IconButton(RECENTER, () -> NativeMap.center(handle));

}
