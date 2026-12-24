package us.hebi.mobilefx.sampler.apps.maps;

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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.maps.LatLng;
import us.hebi.mobilefx.maps.MapCamera;
import us.hebi.mobilefx.maps.MapCircle;
import us.hebi.mobilefx.maps.MapMarker;
import us.hebi.mobilefx.maps.MapView.MapType;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Maps demo. The map fills the page under the system bars. The search bar, the map type menu, and the my location
 * button float over it inside the safe area, and a touch next to them goes to the map. The search bar has the back
 * glyph of the platform, the palette of the look menu, and the gear. The menu checks the type that was picked last. Its
 * switches keep the map inside the safe area and replace the compass of the platform with one from the page. The zoom
 * buttons change the zoom by one level. The desktop has no location and no map, so the my location button and the
 * queries in the menu say so in a snackbar. Each place has a marker, and a circle goes around the office with a label
 * below it.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class MapsPageTest {

    @Test
    public void mapUnderTheSystemBarsAndTheToolbarsOverItOutOfThem() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            Region content = page.getContent();
            assertEquals(new BoundingBox(0, 0, WIDTH, HEIGHT), Nodes.getSceneBounds(content));
            assertSame(page.getMap(), content.getChildrenUnmodifiable().getFirst(), "the map below the toolbars");
            assertEquals(new BoundingBox(0, 0, WIDTH, HEIGHT), Nodes.getSceneBounds(page.getMap()));
            assertTrue(page.getMap().getStyleClass().contains("native-view"));

            var overlay = content.lookup(".maps-overlay");
            assertEquals(new BoundingBox(0, 59, WIDTH, HEIGHT - 59 - 34), Nodes.getSceneBounds(overlay));
            var search = Nodes.getSceneBounds(page.getSearch());
            var myLocation = Nodes.getSceneBounds(page.getMyLocation().getParent());
            assertEquals(59 + 16, search.getMinY(), 1e-9, "the search below the status bar");
            assertEquals(HEIGHT - 34 - 16, myLocation.getMaxY(), 1e-9, "the my location button above the home indicator");
            assertEquals(WIDTH - 16, myLocation.getMaxX(), 1e-9, "at the end");
            // both in one floating toolbar, the map types above the my location button
            assertSame(page.getMyLocation().getParent(), page.getTypes().getParent(), "in one toolbar");
            var types = Nodes.getSceneBounds(page.getTypes());
            assertTrue(types.getMaxY() <= Nodes.getSceneBounds(page.getMyLocation()).getMinY(), "the map types above the my location button: " + types);
            assertEquals(Nodes.getSceneBounds(page.getMyLocation()).getCenterX(), types.getCenterX(), 1e-9, "in one column");
            for (Bounds bar : new Bounds[]{search, types, myLocation}) {
                assertTrue(Nodes.getSceneBounds(page.getMap()).contains(bar), "over the map: " + bar);
            }
            // keeps the compass and the camera of the platform below the search bar, and its logo above the home
            // indicator
            assertEquals(new Insets(search.getMaxY(), 0, 34, 0), page.getMap().getMapPadding());
            var preview = Nodes.getSceneBounds(page.getPreview());
            assertEquals(16, preview.getMinX(), 1e-9, "the snapshot at the start");
            assertEquals(myLocation.getMaxY(), preview.getMaxY(), 1e-9, "at the bottom with the controls");
        });
    }

    @Test
    public void theSwitchKeepsTheMapOutOfTheSystemBars() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                var page = show(SAFE_AREA);
                var underBars = page.getUnderBars();
                assertTrue(FxTestToolkit.runAndWait(underBars::isSelected), platform + " on at first");
                assertTrue(FxTestToolkit.runAndWait(() -> page.getTypes().getItems().contains(underBars)), "in the map's menu");
                assertEquals("Map under system bars", underBars.getText());

                FxTestToolkit.runAndWait(() -> underBars.setSelected(false));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var inside = new BoundingBox(0, 59, WIDTH, HEIGHT - 59 - 34);
                    assertEquals(inside, Nodes.getSceneBounds(page.getMap()), platform + " inside the safe area");
                    assertEquals(inside, Nodes.getSceneBounds(page.getContent().lookup(".maps-overlay")), platform + " the toolbars with it");
                });

                FxTestToolkit.runAndWait(() -> underBars.setSelected(true));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> assertEquals(new BoundingBox(0, 0, WIDTH, HEIGHT), Nodes.getSceneBounds(page.getMap()),
                        platform + " under the system bars again"));
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void theBackButtonShowsThePlatformsGlyph() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                var page = show(SAFE_AREA);
                FxTestToolkit.runAndWait(() -> {
                    var glyphs = page.getSearch().lookupAll(".back-arrow .icon").stream().filter(Node::isVisible)
                            .map(icon -> icon.getStyleClass().contains("icon-back") ? "chevron" : "arrow").toList();
                    assertEquals(List.of(platform.isIos() ? "chevron" : "arrow"), glyphs, platform.name());
                });
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void touchesBetweenTheToolbarsGoToTheMap() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var picked = FakeTouch.tap(page.getMap().getScene(), WIDTH / 2, HEIGHT / 2);
            assertTrue(isIn(picked, page.getMap()), "the map, not " + picked);
            var search = Nodes.getSceneBounds(page.getSearch());
            assertTrue(isIn(FakeTouch.tap(page.getMap().getScene(), search.getCenterX(), search.getCenterY()), page.getSearch()));
            page.getSearch().setExpanded(false);
        });
    }

    @Test
    public void thePaletteSitsInTheSearchBar() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var look = page.getAppearanceButton();
            assertTrue(look.getStyleClass().contains("look-menu"), "the sampler's look menu");
            assertTrue(isIn(look, page.getSearch()), "in the search bar");
            var editor = Nodes.getSceneBounds(page.getSearch().getEditor());
            assertTrue(Nodes.getSceneBounds(look).getMinX() >= editor.getMaxX(), "after the field: " + Nodes.getSceneBounds(look));
        });
    }

    // the gear that opens the intro is at the top right, which is the end of the search bar on the phones
    @Test
    public void theGearEndsTheSearchBar() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var gear = page.getSettings();
            assertEquals(Icons.SETTINGS, gear.getIcon());
            var bar = page.getSearch();
            assertTrue(isIn(gear, bar), "in the search bar");
            var at = Nodes.getSceneBounds(gear);
            assertTrue(at.getMinX() >= Nodes.getSceneBounds(page.getAppearanceButton()).getMaxX(), "after the palette: " + at);
            assertTrue(at.getMaxX() <= WIDTH - 16 && at.getMaxX() >= Nodes.getSceneBounds(bar).getMaxX() - 16, "at the bar's end: " + at);
            assertTrue(at.getMinY() >= 59 && at.getMaxY() <= Nodes.getSceneBounds(bar).getMaxY(), "at the top: " + at);
        });
    }

    @Test
    public void theSearchSuggestsThePlacesAndPickingOneClosesIt() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        try {
            var page = show(SAFE_AREA);
            FxTestToolkit.runAndWait(() -> {
                var search = page.getSearch();
                var results = page.getSuggestions();
                assertEquals(List.of("HEBI Robotics"), titles(results));
                search.setExpanded(true);
                search.setText("park");
                assertEquals(List.of(), titles(results));
                search.setText("robo");
                assertEquals(List.of("HEBI Robotics"), titles(results));
                ((ListItem) results.getChildren().getFirst()).getOnAction().handle(new ActionEvent());
                assertFalse(search.isExpanded(), "closed by the pick");
                assertEquals("", search.getText());
                assertEquals(1, titles(results).size(), "all places again");
            });
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void theTypeMenuChecksThePickedType() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var items = page.getTypes().getItems().stream().filter(RadioMenuItem.class::isInstance).toList();
            assertEquals(List.of("Standard", "Satellite", "Hybrid", "Terrain"), items.stream().map(MenuItem::getText).toList());
            assertEquals(List.of("Standard"), checked(items), "standard at first");
            items.get(1).fire();
            assertEquals(List.of("Satellite"), checked(items));
            items.get(2).fire();
            assertEquals(List.of("Hybrid"), checked(items));
            items.get(2).fire();
            assertEquals(List.of("Hybrid"), checked(items), "still checked when picked again");
            items.get(3).fire();
            assertEquals(List.of("Terrain"), checked(items));
            assertEquals(MapType.TERRAIN, page.getMap().getMapType());
        });
    }

    // the map on the desktop applies each camera at once
    @Test
    public void theZoomButtonsMoveTheCameraALevel() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var map = page.getMap();
            double zoom = map.getCamera().getZoom();
            assertEquals("Zoom in", page.getZoomIn().getIcon().getText());
            page.getZoomIn().fire();
            assertEquals(zoom + 1, map.getCamera().getZoom(), 1e-9);
            page.getZoomOut().fire();
            page.getZoomOut().fire();
            assertEquals(zoom - 1, map.getCamera().getZoom(), 1e-9);
        });
    }

    @Test
    public void theOwnCompassReplacesThePlatformsWhileTheMapIsTurned() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var map = page.getMap();
            var own = page.getOwnCompass();
            var compass = page.getCompass();
            assertTrue(page.getTypes().getItems().contains(own), "in the map's menu");
            assertFalse(own.isSelected(), "off at first");
            assertTrue(map.isShowsCompass());

            own.setSelected(true);
            assertFalse(map.isShowsCompass(), "the platform's hidden");
            assertFalse(isShown(compass), "hidden while the map points north");
            var camera = map.getCamera();
            map.moveCamera(new MapCamera(camera.getTarget(), camera.getZoom(), 90, 30));
            assertTrue(isShown(compass), "shown while turned");
            assertEquals(-90, compass.getRotate(), 1e-9);
            compass.fire();
            assertEquals(0, map.getCamera().getBearing());
            assertEquals(0, map.getCamera().getTilt());
            assertFalse(isShown(compass), "hidden again");

            own.setSelected(false);
            assertTrue(map.isShowsCompass(), "the platform's back");
        });
    }

    @Test
    public void myLocationWithoutALocationShowsASnackbar() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> page.getMyLocation().fire());
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals("Location is off",
                ((Snackbar) root.getScene().getRoot().lookup(".snackbar")).getMessage()));
    }

    @Test
    public void eachPlaceHasAMarker() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var markers = page.getMap().getMarkers();
            assertSame(page.getLabel(), markers.getFirst(), "the label under the pins");
            var places = markers.subList(1, markers.size());
            assertEquals(List.of("HEBI Robotics"), places.stream().map(MapMarker::getTitle).toList());
            assertEquals("3577 Bigelow Blvd", places.getFirst().getSnippet());
            assertNull(places.getFirst().getIcon(), "the platform's pin");
        });
    }

    @Test
    public void aCircleGoesAroundTheOfficeWithTheLabelBelowIt() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var shapes = page.getMap().getShapes();
            assertEquals(List.of(MapCircle.class), shapes.stream().map(Object::getClass).toList(), "only the circle");
            var circle = (MapCircle) shapes.getFirst();
            assertTrue(circle.getStyleClass().contains("maps-office"));
            var office = page.getMap().getMarkers().get(1).getCoordinate();
            assertEquals(office, circle.getCenter());
            assertEquals(150, circle.getRadius());

            var label = page.getLabel();
            assertEquals(office.getLongitude(), label.getCoordinate().getLongitude(), "below the office");
            assertEquals(150, (office.getLatitude() - label.getCoordinate().getLatitude()) * 111_320, 1,
                    "on the circle's south edge");
            assertNull(label.getTitle(), "no callout");
            assertNotNull(label.getIcon());
            assertEquals(root.getScene().getWindow().getOutputScaleX(), label.getIconScale(), "the window's pixels");
            var anchor = label.getAnchor();
            assertEquals(0.5, anchor.getX(), "centered");
            assertEquals(0, anchor.getY(), "at its top, on the circle's edge");
        });
    }

    @Test
    public void theLabelStaysBelowTheCircleOnATurnedMap() throws Exception {
        var page = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var map = page.getMap();
            var office = map.getMarkers().get(1).getCoordinate();
            var camera = map.getCamera();
            map.moveCamera(new MapCamera(camera.getTarget(), camera.getZoom(), 90, 0));
            var label = page.getLabel().getCoordinate();
            assertEquals(office.getLatitude(), label.getLatitude(), 1e-9, "beside the office");
            double west = (office.getLongitude() - label.getLongitude()) * 111_320 * Math.cos(Math.toRadians(office.getLatitude()));
            assertEquals(150, west, 1, "on the circle's west edge, the bottom with east up");

            map.moveCamera(new MapCamera(camera.getTarget(), camera.getZoom(), 0, 0));
            assertEquals(office.getLongitude(), page.getLabel().getCoordinate().getLongitude(), 1e-9, "south again");
        });
    }

    // the desktop has no map to ask
    @Test
    public void theQueriesWithoutAMapShowASnackbar() throws Exception {
        for (boolean region : new boolean[]{true, false}) {
            var page = show(SAFE_AREA);
            FxTestToolkit.runAndWait(() -> {
                var item = region ? page.getVisibleRegion() : page.getSnapshot();
                assertTrue(page.getTypes().getItems().contains(item), "in the map's menu");
                item.fire();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> assertEquals("no map on the desktop",
                    ((Snackbar) root.getScene().getRoot().lookup(".snackbar")).getMessage()));
        }
    }

    @Test
    public void eachPageClosesItsOwnMapWhenItLeaves() throws Exception {
        var first = show(SAFE_AREA);
        var second = show(SAFE_AREA);
        FxTestToolkit.runAndWait(() -> {
            var firstMap = first.getMap();
            var secondMap = second.getMap();
            assertNotSame(firstMap, secondMap);
            assertFalse(secondMap.isClosed());
            root.getScene().setRoot(new Region());
            assertTrue(secondMap.isClosed(), "closed with its page");
            assertFalse(firstMap.isClosed(), "the other page's map is its own");
        });
    }

    @Test
    public void snapshotInEveryTheme() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"))) {
            snapshots.setScale(1);
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (ColorScheme scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    show(SAFE_AREA);
                    String name = "maps-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTestToolkit.runAndWait(() -> snapshots.write(name, root.getScene().getRoot()));
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // on a phone with the safe area
    private static MapsPage show(Insets safeArea) throws Exception {
        var shell = FxTestToolkit.runAndWait(MapsPage::create);
        FxTestToolkit.runAndWait(() -> shell.setSafeArea(safeArea));
        root = FxTestToolkit.runAndWait(() -> new MobileRoot(shell));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, WIDTH, HEIGHT);
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> (MapsPage) shell.getCurrentPage());
    }

    private static List<String> titles(VBox results) {
        return results.getChildren().stream().map(row -> ((ListItem) row).getTitle()).toList();
    }

    private static List<String> checked(List<MenuItem> items) {
        return items.stream().filter(item -> ((RadioMenuItem) item).isSelected()).map(MenuItem::getText).toList();
    }

    private static boolean isShown(Node node) {
        for (; node != null; node = node.getParent()) {
            if (!node.isVisible()) {
                return false;
            }
        }
        return true;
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
    // the safe area of the iPhone 14 Pro in portrait
    private static final Insets SAFE_AREA = new Insets(59, 0, 34, 0);

}
