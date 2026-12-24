package us.hebi.mobilefx.sampler.apps.gallery;

import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.sampler.apps.gallery.Albums.Album;
import us.hebi.mobilefx.sampler.apps.video.VideoPage;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Photos & Video demo. Every picture exists, and the grid shows the albums or all pictures and videos. A tap on a
 * thumbnail opens the viewer at that picture. The viewer pages through the pictures and videos of the same grid and
 * shows their captions. The poster of a video has a play button that opens the VideoPage, and back returns to the
 * poster.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class GalleryAppTest {

    @Test
    public void everyPictureAndThumbnailExists() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            assertEquals(15, Albums.getPhotos().size());
            for (var photo : Albums.getPhotos()) {
                assertFalse(photo.getThumbnail().isError(), photo.getCaption());
                assertTrue(photo.getThumbnail().getWidth() > 0, photo.getCaption());
            }
        });
    }

    @Test
    public void theGridShowsTheAlbumsOrAllPictures() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var children = page.getSections().getChildren();
            assertEquals(List.of("Robots", "Field", "Actuators", "Videos"), children.stream()
                    .filter(Label.class::isInstance).map(header -> ((Label) header).getText()).toList());
            assertEquals(List.of(6, 5, 3, 1), children.stream()
                    .filter(SquareGrid.class::isInstance).map(grid -> ((SquareGrid) grid).getChildren().size()).toList());
            page.getAll().setSelected(true);
            assertEquals(1, children.size(), "one flat grid");
            assertEquals(15, ((SquareGrid) children.getFirst()).getChildren().size());
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> SamplerTests.tap(thumbnail(page, 1, 2)));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var viewer = page.getViewer();
            assertTrue(viewer.isShowing());
            assertEquals(2, viewer.getSelectedIndex());
            Album album = Albums.getAll().get(1);
            assertEquals(album.photos().stream().map(Albums.Photo::getFullImage).toList(), viewer.getImages(), "its album");
            assertEquals("R8 under water", caption(viewer));
            assertEquals("3 of 5", ((Label) viewer.lookup(".top-bar .label")).getText());
            assertNull(viewer.lookup(".gallery-viewer-play"), "no play button on a picture");
        });
    }

    // All includes the video, and the viewer shows it as its poster
    @Test
    public void theViewerInAllHasTheVideos() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> page.getAll().setSelected(true));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> SamplerTests.tap(((SquareGrid) page.getSections().getChildren().getFirst()).getChildren().get(14)));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var viewer = page.getViewer();
            assertEquals(15, viewer.getImages().size(), "the pictures and the video");
            assertEquals(14, viewer.getSelectedIndex());
            assertEquals("From actuator to robot", caption(viewer));
            assertSame(Albums.getPhotos().get(14).getThumbnail(), viewer.getImages().get(14), "its poster");
            assertTrue(viewer.lookup(".gallery-viewer-play").isVisible());
        });
    }

    @Test
    public void theVideoPlaysFromItsPosterAndBackReturnsToIt() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> SamplerTests.tap(thumbnail(page, 3, 0)));
        FxTestToolkit.waitForEvents();
        var shell = FxTestToolkit.runAndWait(page::getShell);
        FxTestToolkit.runAndWait(() -> {
            var play = page.getViewer().lookup(".gallery-viewer-play");
            var viewer = play.getParent().getLayoutBounds();
            var bounds = play.getBoundsInParent();
            assertEquals(viewer.getCenterX(), bounds.getCenterX(), 0.51, "over the poster's middle");
            assertEquals(viewer.getCenterY(), bounds.getCenterY(), 0.51);
            SamplerTests.tap(play);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertInstanceOf(VideoPage.class, shell.getCurrentPage());
            assertFalse(page.getViewer().isShowing(), "closed by the push");
            shell.back();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(page, shell.getCurrentPage());
            var viewer = page.getViewer();
            assertTrue(viewer.isShowing(), "back on the poster");
            assertEquals(0, viewer.getSelectedIndex());
            assertEquals("From actuator to robot", caption(viewer));
            assertTrue(viewer.lookup(".gallery-viewer-play").isVisible());
        });
    }

    @Test
    public void pagingChangesThePictureAndItsCaption() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> SamplerTests.tap(thumbnail(page, 0, 0)));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> page.getViewer().setSelectedIndex(1));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(1, page.getViewer().getSelectedIndex());
            assertEquals("Maggie", caption(page.getViewer()));
            assertEquals("2 of 6", ((Label) page.getViewer().lookup(".top-bar .label")).getText());
            page.getViewer().setSelectedIndex(0);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals("Tready", caption(page.getViewer())));
    }

    // pictures of the grid and the viewer in the four themes, to look at
    @Test
    public void writesSnapshots() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"))) {
            snapshots.setScale(1);
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                    FxTestToolkit.useTheme(platform, scheme);
                    String name = platform.name().toLowerCase(Locale.ROOT) + "-" + scheme.name().toLowerCase(Locale.ROOT);
                    var page = show();
                    var root = FxTestToolkit.runAndWait(() -> page.getSections().getScene().getRoot());
                    FxTestToolkit.runAndWait(() -> snapshots.write("gallery-" + name, root));
                    FxTestToolkit.runAndWait(() -> SamplerTests.tap(thumbnail(page, 1, 0)));
                    var image = FxTestToolkit.runAndWait(() -> page.getViewer().getImages().get(0));
                    FxTestToolkit.waitFor(() -> image.getProgress() >= 1);
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> snapshots.write("gallery-viewer-" + name, root));
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static GalleryPage show() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell(new GalleryPage()));
        FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> (GalleryPage) shell.getCurrentPage());
    }

    // the thumbnail of a picture of an album in the sectioned grid
    private static Node thumbnail(GalleryPage page, int album, int index) {
        var grids = page.getSections().getChildren().stream().filter(SquareGrid.class::isInstance).toList();
        return ((SquareGrid) grids.get(album)).getChildren().get(index);
    }

    private static String caption(Node viewer) {
        return ((Label) viewer.lookup(".caption")).getText();
    }

}
