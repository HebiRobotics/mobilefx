package us.hebi.mobilefx.media;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.media.MediaView.ContentMode;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pref size of the view is the size of the media, and a player shows in one view at a time
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void cropKeepsTheRatioForThePrefSize() {
        var player = new MediaPlayer("file:/clip.mp4", 1005);
        var view = new MediaView(player);
        player.handleVideoSizeChanged(1920, 1080);
        view.setContentMode(ContentMode.CROP);
        assertEquals(Orientation.HORIZONTAL, view.getContentBias());
        assertEquals(168.75, view.prefHeight(300));
        view.setContentMode(ContentMode.STRETCH);
        assertNull(view.getContentBias());
        assertEquals(1080, view.prefHeight(300));
    }

    @Test
    public void prefSizeIsTheMedia() throws Exception {
        var player = FxTestToolkit.runAndWait(() -> new MediaPlayer("file:/clip.mp4", 1001));
        var view = FxTestToolkit.runAndWait(() -> new MediaView(player));
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(view), 300, 400), 300, 400);
        FxTestToolkit.runAndWait(() -> {
            FxTestToolkit.runLayoutPulse(scene);
            assertTrue(view.getStyleClass().containsAll(List.of("native-view", "media-view")));
            assertFalse(view.isInteractive(), "taps go to the nodes over it");
            assertFalse(view.isNativeAccessibility(), "one element with the accessibleText");
            assertEquals(300, view.getWidth(), "the whole area");
            assertNull(view.getContentBias());

            player.handleVideoSizeChanged(1920, 1080);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(400, view.getHeight(), "the native letterboxes");
            assertEquals(Orientation.HORIZONTAL, view.getContentBias());
            assertEquals(1920, view.prefWidth(-1));
            assertEquals(168.75, view.prefHeight(300));
        });
    }

    @FxTest
    public void bindingMovesThePlayer() {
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
    }

    @FxTest
    public void movingThePlayerUnbindsTheOtherView() {
        var player = new MediaPlayer("file:/clip.mp4", 1006);
        var first = new MediaView();
        first.mediaPlayerProperty().bind(new SimpleObjectProperty<>(player));
        var second = new MediaView(player);
        assertFalse(first.mediaPlayerProperty().isBound());
        assertNull(first.getMediaPlayer());
        assertSame(player, second.getMediaPlayer());
    }

    @FxTest
    public void nativeControlsAreOffByDefault() {
        var view = new MediaView();
        assertFalse(view.isNativeControls());
        view.setNativeControls(true);
        assertTrue(view.isNativeControls());
        assertFalse(view.isInteractive(), "taps stay with the nodes over it");
    }

    @FxTest
    public void fullscreenFollowsThePlatform() {
        var view = new MediaView();
        assertFalse(view.isFullScreen());
        assertFalse(view.fullScreenProperty() instanceof BooleanProperty, "read-only");
        view.enterFullScreen();
        assertFalse(view.isFullScreen(), "nothing on the desktop");

        var changes = new int[1];
        view.fullScreenProperty().addListener((obs, was, is) -> changes[0]++);
        view.handleFullScreenChanged(true);
        view.handleFullScreenChanged(true);
        assertTrue(view.isFullScreen());
        assertEquals(1, changes[0]);
        view.handleFullScreenChanged(false);
        assertFalse(view.isFullScreen());

        view.handleFullScreenChanged(true);
        view.close();
        assertFalse(view.isFullScreen(), "false again after close");
        view.handleFullScreenChanged(true);
        assertFalse(view.isFullScreen(), "nothing once closed");
    }

    @Test
    public void wrongThreadThrows() {
        assertThrows(IllegalStateException.class, MediaView::new);
    }

    @FxTest
    public void closeOnce() {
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
    }

    @FxTest
    public void closeUnbindsThePlayer() {
        var player = new MediaPlayer("file:/clip.mp4", 1004);
        var view = new MediaView(player);
        view.close();
        assertNull(view.getMediaPlayer());
        assertNull(player.view);
    }

}
