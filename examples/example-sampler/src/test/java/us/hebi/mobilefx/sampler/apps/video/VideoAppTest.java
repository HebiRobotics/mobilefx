package us.hebi.mobilefx.sampler.apps.video;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.media.MediaPlayer;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Native Video demo on the desktop, which has no media player: the player halts into the empty state under the
 * controls, a new source gets a new player, and leaving disposes the player and closes the view
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class VideoAppTest {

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
    public void aHaltedPlayerShowsTheEmptyState() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertSame(page.getView().getMediaPlayer(), page.getPlayer());
            assertTrue(page.getPlayer().getMedia().getSource().endsWith("clip.mp4"));
            assertEquals(MediaPlayer.Status.HALTED, page.getPlayer().getStatus());
            assertTrue(page.getFailed().isVisible());
            assertEquals("no media player on the desktop", page.getFailed().getText());
            assertNotNull(page.getPlay().getParent(), "the controls in place");
            assertSame(page.getPlay().getParent(), page.getPosition().getParent());
            assertSame(page.getPlay().getParent(), page.getTime().getParent());
            assertTrue(page.getPlay().isDisabled(), "nothing to play");
            assertEquals("0:00 / 0:00", page.getTime().getText());
            page.getPlay().fire();
            assertEquals(MediaPlayer.Status.HALTED, page.getPlayer().getStatus());
        });
    }

    @Test
    public void anotherSourceDisposesTheOldPlayer() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var old = page.getPlayer();
            page.getTopAppBar().getOverflowItems().stream().filter(item -> "HLS stream".equals(item.getText()))
                    .findFirst().orElseThrow().fire();
            assertEquals(MediaPlayer.Status.DISPOSED, old.getStatus());
            assertNotSame(old, page.getPlayer());
            assertSame(page.getPlayer(), page.getView().getMediaPlayer());
            assertTrue(page.getPlayer().getMedia().getSource().endsWith(".m3u8"));
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertTrue(page.getFailed().isVisible(), "the new player halted as well"));
    }

    @Test
    public void leavingDisposesThePlayerAndClosesTheView() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertFalse(page.getView().getChildrenUnmodifiable().isEmpty());
            root.getScene().setRoot(new Region());
            assertEquals(MediaPlayer.Status.DISPOSED, page.getPlayer().getStatus());
            assertTrue(page.getView().getChildrenUnmodifiable().isEmpty(), "the view closed");
        });
    }

    // on a phone, after the player halted
    private static VideoPage show() throws Exception {
        var shell = FxTester.runAndWait(VideoApp::create);
        root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, 393, 852);
        FxTester.waitForEvents();
        return (VideoPage) FxTester.runAndWait(shell::getCurrentPage);
    }

    private static MobileRoot root;

}
