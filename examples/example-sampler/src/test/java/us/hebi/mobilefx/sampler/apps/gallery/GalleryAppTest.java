package us.hebi.mobilefx.sampler.apps.gallery;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.apps.gallery.Albums.Album;
import us.hebi.mobilefx.sampler.apps.video.VideoPage;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Photos & Video demo: every picture is there, the grid shows the albums or all pictures and videos, and a tapped
 * thumbnail opens the viewer at its picture among its grid's pictures and videos, which pages on with its caption. A
 * video's poster has a play button that opens the VideoPage, back from which returns to the poster.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class GalleryAppTest {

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
    public void everyPictureAndThumbnailExists() throws Exception {
        FxTester.runAndWait(() -> {
            assertEquals(15, Albums.photos().size());
            for (var photo : Albums.photos()) {
                assertFalse(photo.thumbnail().isError(), photo.caption());
                assertTrue(photo.thumbnail().getWidth() > 0, photo.caption());
            }
        });
    }

    @Test
    public void theGridShowsTheAlbumsOrAllPictures() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var children = page.getSections().getChildren();
            assertEquals(List.of("Robots", "Field", "Actuators", "Videos"), children.stream()
                    .filter(Label.class::isInstance).map(header -> ((Label) header).getText()).toList());
            assertEquals(List.of(6, 5, 3, 1), children.stream()
                    .filter(SquareGrid.class::isInstance).map(grid -> ((SquareGrid) grid).getChildren().size()).toList());
            page.getAll().setSelected(true);
            assertEquals(1, children.size(), "one flat grid");
            assertEquals(15, ((SquareGrid) children.getFirst()).getChildren().size());
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var grid = (SquareGrid) page.getSections().getChildren().getFirst();
            assertEquals(3, grid.getColumns(), "three columns on a phone");
            var tile = (Region) grid.getChildren().getFirst();
            assertEquals(tile.getWidth(), tile.getHeight(), "square");
            assertEquals(5 * tile.getHeight() + 4 * 2, grid.getHeight(), "five rows");
        });
    }

    @Test
    public void aThumbnailOpensTheViewerAtItsPicture() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> tap(thumbnail(page, 1, 2)));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var viewer = page.getViewer();
            assertTrue(viewer.isShowing());
            assertEquals(2, viewer.getSelectedIndex());
            Album album = Albums.all().get(1);
            assertEquals(album.photos().stream().map(Albums.Photo::full).toList(), viewer.getImages(), "its album");
            assertEquals("R8 under water", caption(viewer));
            assertEquals("3 of 5", ((Label) viewer.lookup(".top-bar .label")).getText());
            assertNull(viewer.lookup(".gallery-viewer-play"), "no play button on a picture");
        });
    }

    // the video is among the pictures in All, in the viewer too, as its poster
    @Test
    public void theViewerInAllHasTheVideos() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> page.getAll().setSelected(true));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> tap(((SquareGrid) page.getSections().getChildren().getFirst()).getChildren().get(14)));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var viewer = page.getViewer();
            assertEquals(15, viewer.getImages().size(), "the pictures and the video");
            assertEquals(14, viewer.getSelectedIndex());
            assertEquals("Allegheny River field test", caption(viewer));
            assertSame(Albums.photos().get(14).thumbnail(), viewer.getImages().get(14), "its poster");
            assertTrue(viewer.lookup(".gallery-viewer-play").isVisible());
        });
    }

    @Test
    public void theVideoPlaysFromItsPosterAndBackReturnsToIt() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> tap(thumbnail(page, 3, 0)));
        FxTester.waitForEvents();
        var shell = FxTester.runAndWait(page::getShell);
        FxTester.runAndWait(() -> {
            var play = page.getViewer().lookup(".gallery-viewer-play");
            var viewer = play.getParent().getLayoutBounds();
            var bounds = play.getBoundsInParent();
            assertEquals(viewer.getCenterX(), bounds.getCenterX(), 0.51, "over the poster's middle");
            assertEquals(viewer.getCenterY(), bounds.getCenterY(), 0.51);
            tap(play);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertInstanceOf(VideoPage.class, shell.getCurrentPage());
            assertFalse(page.getViewer().isShowing(), "closed by the push");
            shell.back();
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertSame(page, shell.getCurrentPage());
            var viewer = page.getViewer();
            assertTrue(viewer.isShowing(), "back on the poster");
            assertEquals(0, viewer.getSelectedIndex());
            assertEquals("Allegheny River field test", caption(viewer));
            assertTrue(viewer.lookup(".gallery-viewer-play").isVisible());
        });
    }

    @Test
    public void pagingChangesThePictureAndItsCaption() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> tap(thumbnail(page, 0, 0)));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> page.getViewer().setSelectedIndex(1));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertEquals(1, page.getViewer().getSelectedIndex());
            assertEquals("Maggie", caption(page.getViewer()));
            assertEquals("2 of 6", ((Label) page.getViewer().lookup(".top-bar .label")).getText());
            page.getViewer().setSelectedIndex(0);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertEquals("Tready", caption(page.getViewer())));
    }

    // the grid, and the viewer on a placeholder, in the four themes, to look at
    @Test
    public void writesSnapshots() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"))) {
            snapshots.setScale(1);
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                    FxTester.useTheme(platform, scheme);
                    String name = platform.name().toLowerCase(Locale.ROOT) + "-" + scheme.name().toLowerCase(Locale.ROOT);
                    var page = show();
                    var root = FxTester.runAndWait(() -> page.getSections().getScene().getRoot());
                    FxTester.runAndWait(() -> snapshots.write("gallery-" + name, root));
                    FxTester.runAndWait(() -> tap(thumbnail(page, 1, 0)));
                    var image = FxTester.runAndWait(() -> page.getViewer().getImages().get(0));
                    FxTester.waitFor(5, TimeUnit.SECONDS, () -> image.getProgress() >= 1);
                    FxTester.waitForEvents();
                    FxTester.runAndWait(() -> snapshots.write("gallery-viewer-" + name, root));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static GalleryPage show() throws Exception {
        var shell = FxTester.runAndWait(() -> new Shell(new GalleryPage()));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (GalleryPage) shell.getCurrentPage());
    }

    // the thumbnail of a picture of an album in the sectioned grid
    private static Node thumbnail(GalleryPage page, int album, int index) {
        var grids = page.getSections().getChildren().stream().filter(SquareGrid.class::isInstance).toList();
        return ((SquareGrid) grids.get(album)).getChildren().get(index);
    }

    private static String caption(Node viewer) {
        return ((Label) viewer.lookup(".caption")).getText();
    }

    private static void tap(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED));
    }

    // synthesized, as JavaFX makes them from touch
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                new PickResult(node, scene.getX(), scene.getY()));
    }

}
