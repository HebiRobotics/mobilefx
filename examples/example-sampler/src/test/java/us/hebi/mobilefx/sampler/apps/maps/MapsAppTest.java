package us.hebi.mobilefx.sampler.apps.maps;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Maps demo: the map fills the page under the system bars, the search with the look's palette, the map type menu
 * and the my location button float over it out of them, a touch beside the cards goes to the map, and the menu checks
 * the type picked last. Its switch keeps the map inside the safe area. Without a location, as on the desktop, the my
 * location button says so in a snackbar
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class MapsAppTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void mapUnderTheSystemBarsAndTheCardsOverItOutOfThem() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            Region content = page.getContent();
            assertEquals(new BoundingBox(0, 0, WIDTH, HEIGHT), inScene(content));
            assertSame(page.getMap(), content.getChildrenUnmodifiable().getFirst(), "the map below the cards");
            assertEquals(new BoundingBox(0, 0, WIDTH, HEIGHT), inScene(page.getMap()));
            assertTrue(page.getMap().getStyleClass().contains("native-view"));

            var overlay = content.lookup(".maps-overlay");
            assertEquals(new BoundingBox(0, 59, WIDTH, HEIGHT - 59 - 34), inScene(overlay));
            var search = inScene(page.getSearch().getParent().getParent());
            var myLocation = inScene(page.getMyLocation().getParent());
            assertEquals(59 + 16, search.getMinY(), 1e-9, "the search below the status bar");
            assertEquals(HEIGHT - 34 - 16, myLocation.getMaxY(), 1e-9, "the my location button above the home indicator");
            assertEquals(WIDTH - 16, myLocation.getMaxX(), 1e-9, "at the end");
            // both in one floating toolbar, the map types above the my location button
            assertSame(page.getMyLocation().getParent(), page.getTypes().getParent(), "in one toolbar");
            var types = inScene(page.getTypes());
            assertTrue(types.getMaxY() <= inScene(page.getMyLocation()).getMinY(), "the map types above the my location button: " + types);
            assertEquals(inScene(page.getMyLocation()).getCenterX(), types.getCenterX(), 1e-9, "in one column");
            for (Bounds card : new Bounds[]{search, types, myLocation}) {
                assertTrue(inScene(page.getMap()).contains(card), "over the map: " + card);
            }
        });
    }

    @Test
    public void theSwitchKeepsTheMapOutOfTheSystemBars() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.useTheme(platform, ColorScheme.LIGHT);
                var page = show(SAFE_AREA);
                var underBars = page.getUnderBars();
                assertTrue(FxTester.runAndWait(underBars::isSelected), platform + " on at first");
                assertTrue(FxTester.runAndWait(() -> page.getTypes().getItems().contains(underBars)), "in the map's menu");
                assertEquals("Map under system bars", underBars.getText());

                FxTester.runAndWait(() -> underBars.setSelected(false));
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> {
                    var inside = new BoundingBox(0, 59, WIDTH, HEIGHT - 59 - 34);
                    assertEquals(inside, inScene(page.getMap()), platform + " inside the safe area");
                    assertEquals(inside, inScene(page.getContent().lookup(".maps-overlay")), platform + " the cards with it");
                });

                FxTester.runAndWait(() -> underBars.setSelected(true));
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> assertEquals(new BoundingBox(0, 0, WIDTH, HEIGHT), inScene(page.getMap()),
                        platform + " under the system bars again"));
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void touchesBetweenTheCardsGoToTheMap() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            var picked = Touch.tap(page.getMap().getScene(), WIDTH / 2, HEIGHT / 2);
            assertTrue(isIn(picked, page.getMap()), "the map, not " + picked);
            var search = inScene(page.getSearch());
            assertTrue(isIn(Touch.tap(page.getMap().getScene(), search.getCenterX(), search.getCenterY()), page.getSearch()));
            page.getSearch().setExpanded(false);
        });
    }

    @Test
    public void thePaletteSitsInTheSearchCard() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            var look = page.getLook();
            assertTrue(look.getStyleClass().contains("look-menu"), "the sampler's look menu");
            assertTrue(isIn(look, page.getSearch().getParent().getParent()), "in the search card");
            var search = inScene(page.getSearch());
            assertTrue(inScene(look).getMinX() >= search.getMaxX(), "after the field: " + inScene(look));
            assertFalse(look.getItems().isEmpty());
        });
    }

    // the intro's gear at the top right, the end of the search card (phones nvd5)
    @Test
    public void theGearEndsTheSearchCard() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            var gear = page.getSettings();
            assertEquals(Icons.SETTINGS, gear.getIcon());
            var card = page.getSearch().getParent().getParent();
            assertTrue(isIn(gear, card), "in the search card");
            var at = inScene(gear);
            assertTrue(at.getMinX() >= inScene(page.getLook()).getMaxX(), "after the palette: " + at);
            assertTrue(at.getMaxX() <= WIDTH - 16 && at.getMaxX() >= inScene(card).getMaxX() - 16, "at the card's end: " + at);
            assertTrue(at.getMinY() >= 59 && at.getMaxY() <= inScene(card).getMaxY(), "at the top: " + at);
        });
    }

    @Test
    public void theSearchSuggestsThreePlacesAndPickingOneClosesIt() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        try {
            var page = show(SAFE_AREA);
            FxTester.runAndWait(() -> {
                var search = page.getSearch();
                var results = page.getSuggestions();
                assertEquals(List.of("HEBI Robotics", "Point State Park", "Carnegie Science Center"), titles(results));
                search.setExpanded(true);
                search.setText("park");
                assertEquals(List.of("Point State Park"), titles(results));
                ((ListItem) results.getChildren().getFirst()).getOnAction().handle(new ActionEvent());
                assertFalse(search.isExpanded(), "closed by the pick");
                assertEquals("", search.getText());
                assertEquals(3, titles(results).size(), "all places again");
            });
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void theTypeMenuChecksThePickedType() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            var items = page.getTypes().getItems().stream().filter(RadioMenuItem.class::isInstance).toList();
            assertEquals(List.of("Standard", "Satellite", "Hybrid"), items.stream().map(MenuItem::getText).toList());
            assertEquals(List.of("Standard"), checked(items), "standard at first");
            items.get(1).fire();
            assertEquals(List.of("Satellite"), checked(items));
            items.get(2).fire();
            assertEquals(List.of("Hybrid"), checked(items));
            items.get(2).fire();
            assertEquals(List.of("Hybrid"), checked(items), "still checked when picked again");
        });
    }

    @Test
    public void myLocationWithoutALocationShowsASnackbar() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> page.getMyLocation().fire());
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertEquals("Location is off",
                ((Snackbar) root.getScene().getRoot().lookup(".snackbar")).getMessage()));
    }

    @Test
    public void eachPageClosesItsOwnMapWhenItLeaves() throws Exception {
        var first = show(SAFE_AREA);
        var second = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            var firstMap = handle(first);
            var secondMap = handle(second);
            assertNotSame(firstMap, secondMap);
            assertFalse(secondMap.isClosed());
            root.getScene().setRoot(new Region());
            assertTrue(secondMap.isClosed(), "closed with its page");
            assertFalse(firstMap.isClosed(), "the other page's map is its own");
        });
    }

    @Test
    public void snapshotInEveryTheme() throws Exception {
        var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"));
        snapshots.setScale(1);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (ColorScheme scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTester.useTheme(platform, scheme);
                    show(SAFE_AREA);
                    String name = "maps-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTester.runAndWait(() -> snapshots.write(name, root.getScene().getRoot()));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // on a phone with the safe area
    private static MapsPage show(Insets safeArea) throws Exception {
        var shell = FxTester.runAndWait(MapsApp::create);
        FxTester.runAndWait(() -> shell.setSafeArea(safeArea));
        root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, WIDTH, HEIGHT);
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (MapsPage) shell.getCurrentPage());
    }

    private static NativeViewHandle handle(MapsPage page) {
        return (NativeViewHandle) page.getMap().getProperties().get(NativeViewHandle.class);
    }

    private static List<String> titles(VBox results) {
        return results.getChildren().stream().map(row -> ((ListItem) row).getTitle()).toList();
    }

    private static List<String> checked(List<MenuItem> items) {
        return items.stream().filter(item -> ((RadioMenuItem) item).isSelected()).map(MenuItem::getText).toList();
    }

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static boolean isIn(Node node, Node ancestor) {
        for (; node != null; node = node.getParent()) {
            if (node == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static MobileRoot root;
    private static final double WIDTH = 393;
    private static final double HEIGHT = 852;
    // the iPhone 14 Pro's in portrait
    private static final Insets SAFE_AREA = new Insets(59, 0, 34, 0);

}
