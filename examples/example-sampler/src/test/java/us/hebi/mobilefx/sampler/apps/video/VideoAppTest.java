package us.hebi.mobilefx.sampler.apps.video;

import javafx.scene.AccessibleAttribute;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.media.FakeMediaPlayers;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.sampler.apps.gallery.GalleryPage;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The video of the Photos & Video demo on the desktop, which has no media player. The play button in the viewer opens
 * the page. The time follows the player again after a drag. A halted player shows the empty state under the controls. A
 * new source gets a new player, and leaving closes the player and the view.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class VideoAppTest {

    @Test
    public void theGallerysVideoOpensThePage() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell(new GalleryPage()));
        showScene(shell);
        FxTestToolkit.runAndWait(() -> SamplerTests.tap(shell.lookup(".gallery-play").getParent()));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> SamplerTests.tap(root.lookup(".gallery-viewer-play")));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertInstanceOf(VideoPage.class, shell.getCurrentPage()));
    }

    @Test
    public void theTimeFollowsThePlayerAgainAfterADrag() throws Exception {
        var page = showReady();
        FxTestToolkit.runAndWait(() -> {
            assertEquals("0:05 / 0:50", page.getTime().getText());
            var position = page.getPosition();
            position.setValueChanging(true);
            FakeMediaPlayers.time(page.getPlayer(), 6_000);
            position.setValue(20);
            position.setValueChanging(false);
            FakeMediaPlayers.time(page.getPlayer(), 21_000);
            assertEquals(21, position.getValue());
            assertEquals("0:21 / 0:50", page.getTime().getText());
        });
    }

    @Test
    public void aHaltedPlayerShowsTheEmptyState() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            assertSame(page.getView().getMediaPlayer(), page.getPlayer());
            assertTrue(page.getPlayer().getSource().endsWith("clip.mp4"));
            assertNotNull(page.getPlayer().getError());
            assertTrue(page.getFailed().isVisible());
            assertFalse(page.getBuffering().isVisible(), "a halted player does not buffer");
            assertEquals("no media player on the desktop", page.getFailed().getText());
            assertNotNull(page.getPlay().getParent(), "the controls in place");
            assertSame(page.getPlay().getParent(), page.getPosition().getParent());
            assertSame(page.getPlay().getParent(), page.getTime().getParent());
            assertSame(page.getPlay().getParent(), page.getFullscreen().getParent());
            assertTrue(page.getPlay().isDisabled(), "nothing to play");
            assertEquals("0:00 / 0:00", page.getTime().getText());
            page.getPlay().fire();
            assertFalse(page.getPlayer().isPlaying());
        });
    }

    @Test
    public void anotherSourceClosesTheOldPlayer() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var old = page.getPlayer();
            page.getTopAppBar().getOverflowItems().stream().filter(item -> "HLS stream".equals(item.getText()))
                    .findFirst().orElseThrow().fire();
            assertTrue(old.isClosed());
            assertNotSame(old, page.getPlayer());
            assertSame(page.getPlayer(), page.getView().getMediaPlayer());
            assertTrue(page.getPlayer().getSource().endsWith(".m3u8"));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertTrue(page.getFailed().isVisible(), "the new player halted as well"));
    }

    // back closes both, and so does removing the shell from the scene
    @Test
    public void leavingClosesThePlayerAndTheView() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell(new Page("Gallery")));
        showScene(shell);
        var page = FxTestToolkit.runAndWait(() -> new VideoPage());
        FxTestToolkit.runAndWait(() -> shell.push(page));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(page, shell.getCurrentPage());
            assertFalse(page.getPlayer().isClosed());
            assertFalse(page.getView().isClosed());
            shell.back();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(page.getPlayer().isClosed());
            assertTrue(page.getView().isClosed(), "the view closed");
        });

        var shown = show();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(shown.getView().isClosed());
            root.getScene().setRoot(new Region());
            assertTrue(shown.getPlayer().isClosed(), "the shell left the scene");
            assertTrue(shown.getView().isClosed());
        });
    }

    // the full screen button is the last control, but the desktop has no full screen video
    @Test
    public void theFullScreenButtonEndsTheControls() throws Exception {
        var page = showReady();
        FxTestToolkit.runAndWait(() -> {
            var controls = page.getPlay().getParent().getChildrenUnmodifiable();
            assertSame(page.getFullscreen(), controls.getLast());
            assertEquals("Full screen", page.getFullscreen().queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertFalse(page.getFullscreen().isDisabled());
            page.getFullscreen().fire();
            assertFalse(page.getView().isFullScreen());
        });
    }

    // with a ready player 5 s into the 50 s clip
    private static VideoPage showReady() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell(new VideoPage("Video", "https://example.com/clip.mp4",
                FakeMediaPlayers::create)));
        showScene(shell);
        var page = (VideoPage) FxTestToolkit.runAndWait(shell::getCurrentPage);
        FxTestToolkit.runAndWait(() -> {
            FakeMediaPlayers.reportReady(page.getPlayer(), 50_000);
            FakeMediaPlayers.time(page.getPlayer(), 5_000);
        });
        return page;
    }

    // on a phone, after the player halted
    private static VideoPage show() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell(new VideoPage()));
        showScene(shell);
        return (VideoPage) FxTestToolkit.runAndWait(shell::getCurrentPage);
    }

    private static void showScene(Shell shell) throws Exception {
        root = FxTestToolkit.runAndWait(() -> new MobileRoot(shell));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, 393, 852);
        FxTestToolkit.waitForEvents();
    }

    private static MobileRoot root;

}
