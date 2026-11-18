package us.hebi.mobilefx.sampler.apps.maps;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.NativeViewHandle;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Maps demo: the map fills the page under the system bars, the search and the place cards float over it out of
 * them, a touch between the cards goes to the map, and Save shows its snackbar over the map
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
            var place = inScene(page.getPlaceCard());
            var recenter = inScene(page.getRecenter());
            assertEquals(59 + 16, search.getMinY(), 1e-9, "the search below the status bar");
            assertEquals(HEIGHT - 34 - 16, place.getMaxY(), 1e-9, "the place above the home indicator");
            assertTrue(recenter.getMaxY() <= place.getMinY(), "the re-center button above the place: " + recenter);
            assertEquals(place.getMaxX(), inScene(page.getRecenter().getParent()).getMaxX(), 1e-9, "at the place's end");
            for (Bounds card : new Bounds[]{search, place, recenter}) {
                assertTrue(inScene(page.getMap()).contains(card), "over the map: " + card);
            }
        });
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
    public void saveShowsItsSnackbarOverTheMap() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            assertEquals("Save", page.getSave().getText());
            page.getSave().fire();
            assertEquals("Saved", page.getSave().getText());
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var snackbar = (Snackbar) root.lookup(".snackbar");
            assertNotNull(snackbar, "the snackbar");
            assertEquals("Saved HEBI Robotics", snackbar.getMessage());
            var bar = inScene(snackbar.lookup(".bar"));
            assertTrue(inScene(page.getMap()).contains(bar), "over the map: " + bar);
            var picked = Touch.tap(root.getScene(), bar.getMinX() + 4, bar.getCenterY());
            assertTrue(isIn(picked, snackbar), "the snackbar on top, not " + picked);

            snackbar.getOnAction().handle(new ActionEvent());
            assertEquals("Save", page.getSave().getText(), "undone");
        });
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
