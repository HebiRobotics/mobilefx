package us.hebi.mobilefx.media;

import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.media.MediaView.Fit;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The view places its native view at the media's fit rectangle and shows a player in one view at a time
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
    public void fitKeepsTheRatio() {
        assertEquals(new Rectangle2D(0, 115.625, 300, 168.75), MediaView.fit(300, 400, 1920, 1080, Fit.FIT));
        assertEquals(new Rectangle2D(75, 0, 150, 400), MediaView.fit(300, 400, 300, 800, Fit.FIT), "pillarbox");
        assertEquals(new Rectangle2D(0, 0, 300, 400), MediaView.fit(300, 400, 0, 0, Fit.FIT), "unknown");
    }

    @Test
    public void cropAndStretchTakeTheWholeArea() {
        assertEquals(new Rectangle2D(0, 0, 300, 400), MediaView.fit(300, 400, 1920, 1080, Fit.CROP), "the native crops");
        assertEquals(new Rectangle2D(0, 0, 300, 400), MediaView.fit(300, 400, 1920, 1080, Fit.STRETCH));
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
    public void nativeViewAtTheFit() throws Exception {
        var player = FxTester.runAndWait(() -> new MediaPlayer("file:/clip.mp4", 1001));
        var view = FxTester.runAndWait(() -> new MediaView(player));
        var scene = FxTester.showScene(() -> new Scene(new StackPane(view), 300, 400), 300, 400);
        FxTester.runAndWait(() -> {
            FxTester.layoutPulse(scene);
            assertTrue(view.getStyleClass().contains("media-view"));
            var child = assertInstanceOf(NativeView.class, view.getChildrenUnmodifiable().getFirst());
            assertFalse(child.isInteractive(), "taps go to the nodes over it");
            assertEquals(300, child.getWidth(), "the whole area while unknown");
            assertEquals(400, child.getHeight());
            assertNull(view.getContentBias());

            player.videoSize(1920, 1080);
            FxTester.layoutPulse(scene);
            assertEquals(115.625, child.getLayoutY());
            assertEquals(168.75, child.getHeight());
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
            assertTrue(view.getChildrenUnmodifiable().isEmpty());
            view.close();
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

    @Test
    public void accessibleTextReachesTheNativeView() {
        FxTester.runAndWait(() -> {
            var view = new MediaView();
            view.setAccessibleText("clip");
            var child = assertInstanceOf(NativeView.class, view.getChildrenUnmodifiable().getFirst());
            assertEquals("clip", child.getAccessibleText());
        });
    }

}
