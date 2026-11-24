package us.hebi.mobilefx.media;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.media.MediaView.Fit;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The view takes the media's pref size and shows a player in one view at a time
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void cropKeepsTheRatioForThePrefSize() {
        FxTester.runAndWait(() -> {
            var player = new MediaPlayer("file:/clip.mp4", 1005);
            var view = new MediaView(player);
            player.videoSize(1920, 1080);
            view.setFit(Fit.CROP);
            assertEquals(Orientation.HORIZONTAL, view.getContentBias());
            assertEquals(168.75, view.prefHeight(300));
            view.setFit(Fit.STRETCH);
            assertNull(view.getContentBias());
            assertEquals(1080, view.prefHeight(300));
        });
    }

    @Test
    public void prefSizeIsTheMedia() throws Exception {
        var player = FxTester.runAndWait(() -> new MediaPlayer("file:/clip.mp4", 1001));
        var view = FxTester.runAndWait(() -> new MediaView(player));
        var scene = FxTester.showScene(() -> new Scene(new StackPane(view), 300, 400), 300, 400);
        FxTester.runAndWait(() -> {
            FxTester.layoutPulse(scene);
            assertTrue(view.getStyleClass().containsAll(List.of("native-view", "media-view")));
            assertFalse(view.isInteractive(), "taps go to the nodes over it");
            assertFalse(view.isNativeAccessibility(), "one element with the accessibleText");
            assertEquals(300, view.getWidth(), "the whole area");
            assertNull(view.getContentBias());

            player.videoSize(1920, 1080);
            FxTester.layoutPulse(scene);
            assertEquals(400, view.getHeight(), "the native letterboxes");
            assertEquals(Orientation.HORIZONTAL, view.getContentBias());
            assertEquals(1920, view.prefWidth(-1));
            assertEquals(168.75, view.prefHeight(300));
        });
    }

    @Test
    public void bindingMovesThePlayer() {
        FxTester.runAndWait(() -> {
            var player = new MediaPlayer("file:/clip.mp4", 1002);
            var first = new MediaView(player);
            var second = new MediaView();
            second.setMediaPlayer(player);
            assertNull(first.getMediaPlayer());
            assertSame(player, second.getMediaPlayer());
            first.setMediaPlayer(player);
            assertNull(second.getMediaPlayer());
            first.setMediaPlayer(null);
            second.setMediaPlayer(player);
            assertSame(player, second.getMediaPlayer());
        });
    }

    @Test
    public void movingThePlayerUnbindsTheOtherView() {
        FxTester.runAndWait(() -> {
            var player = new MediaPlayer("file:/clip.mp4", 1006);
            var first = new MediaView();
            first.mediaPlayerProperty().bind(new SimpleObjectProperty<>(player));
            var second = new MediaView(player);
            assertFalse(first.mediaPlayerProperty().isBound());
            assertNull(first.getMediaPlayer());
            assertSame(player, second.getMediaPlayer());
        });
    }

    @Test
    public void nativeControlsAreOffByDefault() {
        FxTester.runAndWait(() -> {
            var view = new MediaView();
            assertFalse(view.isNativeControls());
            view.setNativeControls(true);
            assertTrue(view.isNativeControls());
            assertFalse(view.isInteractive(), "taps stay with the nodes over it");
        });
    }

    @Test
    public void fullscreenFollowsThePlatform() {
        FxTester.runAndWait(() -> {
            var view = new MediaView();
            assertFalse(view.isFullscreen());
            assertFalse(view.fullscreenProperty() instanceof BooleanProperty, "read-only");
            view.enterFullscreen();
            assertFalse(view.isFullscreen(), "nothing on the desktop");

            var changes = new int[1];
            view.fullscreenProperty().addListener((obs, was, is) -> changes[0]++);
            view.fullscreenChanged(true);
            view.fullscreenChanged(true);
            assertTrue(view.isFullscreen());
            assertEquals(1, changes[0]);
            view.fullscreenChanged(false);
            assertFalse(view.isFullscreen());

            view.fullscreenChanged(true);
            view.close();
            assertFalse(view.isFullscreen(), "false again after close");
            view.fullscreenChanged(true);
            assertFalse(view.isFullscreen(), "nothing once closed");
        });
    }

    @Test
    public void wrongThreadThrows() {
        assertThrows(IllegalStateException.class, MediaView::new);
    }

    @Test
    public void closeOnce() {
        FxTester.runAndWait(() -> {
            var player = new MediaPlayer("file:/clip.mp4", 1003);
            var view = new MediaView(player);
            assertFalse(view.isClosed());
            view.close();
            assertTrue(view.isClosed());
            assertEquals(0, view.getNativeId());
            view.close();
            assertTrue(view.isClosed());
            assertFalse(player.isClosed(), "not the player");
            view.setMediaPlayer(null);
        });
    }

    @Test
    public void closeUnbindsThePlayer() {
        FxTester.runAndWait(() -> {
            var player = new MediaPlayer("file:/clip.mp4", 1004);
            var view = new MediaView(player);
            view.close();
            assertNull(view.getMediaPlayer());
            assertNull(player.view);
        });
    }

}
