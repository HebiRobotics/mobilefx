package us.hebi.mobilefx.sampler.apps.video;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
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
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.sampler.apps.gallery.GalleryPage;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The video of the Photos & Video demo on the desktop, which has no media player: the play button on the gallery's
 * video in the viewer opens it, the player halts into the empty state under the controls, a new source gets a new player, and leaving closes the player
 * and the view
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
    public void theGallerysVideoOpensThePage() throws Exception {
        var shell = FxTester.runAndWait(() -> new Shell(new GalleryPage()));
        showScene(shell);
        FxTester.runAndWait(() -> tap(shell.lookup(".gallery-play").getParent()));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> tap(root.lookup(".gallery-viewer-play")));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertInstanceOf(VideoPage.class, shell.getCurrentPage()));
    }

    @Test
    public void aHaltedPlayerShowsTheEmptyState() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertSame(page.getView().getMediaPlayer(), page.getPlayer());
            assertTrue(page.getPlayer().getSource().endsWith("clip.mp4"));
            assertNotNull(page.getPlayer().getError());
            assertTrue(page.getFailed().isVisible());
            assertFalse(page.getBuffering().isVisible(), "a halted player does not buffer");
            assertEquals("no media player on the desktop", page.getFailed().getText());
            assertNotNull(page.getPlay().getParent(), "the controls in place");
            assertSame(page.getPlay().getParent(), page.getPosition().getParent());
            assertSame(page.getPlay().getParent(), page.getTime().getParent());
            assertTrue(page.getPlay().isDisabled(), "nothing to play");
            assertEquals("0:00 / 0:00", page.getTime().getText());
            page.getPlay().fire();
            assertFalse(page.getPlayer().isPlaying());
        });
    }

    @Test
    public void anotherSourceClosesTheOldPlayer() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var old = page.getPlayer();
            page.getTopAppBar().getOverflowItems().stream().filter(item -> "HLS stream".equals(item.getText()))
                    .findFirst().orElseThrow().fire();
            assertTrue(old.isClosed());
            assertNotSame(old, page.getPlayer());
            assertSame(page.getPlayer(), page.getView().getMediaPlayer());
            assertTrue(page.getPlayer().getSource().endsWith(".m3u8"));
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertTrue(page.getFailed().isVisible(), "the new player halted as well"));
    }

    // back closes them, as its shell leaving the scene does
    @Test
    public void leavingClosesThePlayerAndTheView() throws Exception {
        var shell = FxTester.runAndWait(() -> new Shell(new Page("Gallery")));
        showScene(shell);
        var page = FxTester.runAndWait(() -> new VideoPage());
        FxTester.runAndWait(() -> shell.push(page));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertSame(page, shell.getCurrentPage());
            assertFalse(page.getPlayer().isClosed());
            assertFalse(page.getView().isClosed());
            shell.back();
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(page.getPlayer().isClosed());
            assertTrue(page.getView().isClosed(), "the view closed");
        });

        var shown = show();
        FxTester.runAndWait(() -> {
            assertFalse(shown.getView().isClosed());
            root.getScene().setRoot(new Region());
            assertTrue(shown.getPlayer().isClosed(), "the shell left the scene");
            assertTrue(shown.getView().isClosed());
        });
    }

    // on a phone, after the player halted
    private static VideoPage show() throws Exception {
        var shell = FxTester.runAndWait(() -> new Shell(new VideoPage()));
        showScene(shell);
        return (VideoPage) FxTester.runAndWait(shell::getCurrentPage);
    }

    private static void showScene(Shell shell) throws Exception {
        root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, 393, 852);
        FxTester.waitForEvents();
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

    private static MobileRoot root;

}
