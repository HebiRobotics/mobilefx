package us.hebi.mobilefx.media;

import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.media.MediaPlayer.Status;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The status follows the native's state, cycles count every end, and the player keeps to the FX thread
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaPlayerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createPlayer() {
        media = new Media("https://example.com/clip.mp4");
        // a made up player id: the natives do nothing on the JVM, so the player follows the events handed in
        player = FxTester.runAndWait(() -> new MediaPlayer(media, 1000));
    }

    @Test
    public void statusTable() {
        assertEquals(Status.UNKNOWN, MediaPlayer.status(false, false, false, 1, Status.READY), "not ready");
        assertEquals(Status.READY, MediaPlayer.status(false, false, true, 0, Status.READY));
        assertEquals(Status.PLAYING, MediaPlayer.status(false, false, true, 1, Status.STOPPED));
        assertEquals(Status.STALLED, MediaPlayer.status(false, false, true, 2, Status.PAUSED));
        assertEquals(Status.STOPPED, MediaPlayer.status(false, false, true, 0, Status.STOPPED));
        assertEquals(Status.HALTED, MediaPlayer.status(false, true, false, 1, Status.READY));
        assertEquals(Status.DISPOSED, MediaPlayer.status(true, true, true, 1, Status.READY));
    }

    @Test
    public void statusFollowsTheNative() {
        FxTester.runAndWait(() -> {
            var statuses = new ArrayList<Status>();
            player.statusProperty().addListener((obs, old, status) -> statuses.add(status));
            player.ready(10_000);
            assertEquals(Duration.seconds(10), media.getDuration());
            player.play();
            assertEquals(Status.READY, player.getStatus(), "play changes no status by itself");
            player.stateChanged(2);
            player.stateChanged(1);
            player.pause();
            assertEquals(Status.PLAYING, player.getStatus(), "until the native rests");
            player.stateChanged(0);
            player.stop();
            assertEquals(List.of(Status.READY, Status.STALLED, Status.PLAYING, Status.PAUSED, Status.STOPPED), statuses);
        });
    }

    @Test
    public void systemPauseShowsAsPaused() {
        FxTester.runAndWait(() -> {
            var paused = new int[1];
            player.setOnPaused(() -> paused[0]++);
            player.ready(10_000);
            player.play();
            player.stateChanged(1);
            player.stateChanged(0);
            assertEquals(Status.PAUSED, player.getStatus());
            assertEquals(1, paused[0]);
        });
    }

    @Test
    public void stopSeeksToTheStart() {
        FxTester.runAndWait(() -> {
            player.ready(10_000);
            player.timeChanged(4_000);
            player.stop();
            assertEquals(Status.STOPPED, player.getStatus());
            assertEquals(Duration.ZERO, player.getCurrentTime());
        });
    }

    @Test
    public void endAndReplay() {
        FxTester.runAndWait(() -> {
            var ends = new int[1];
            player.setOnEndOfMedia(() -> ends[0]++);
            player.ready(10_000);
            player.play();
            player.stateChanged(1);
            player.timeChanged(10_000);
            player.ended();
            player.stateChanged(0);
            assertEquals(Status.PAUSED, player.getStatus(), "JavaFX stays PLAYING");
            assertEquals(1, player.getCurrentCount());
            assertEquals(1, ends[0]);
            player.play();
            assertEquals(Duration.ZERO, player.getCurrentTime(), "starts over");
            assertEquals(0, player.getCurrentCount());
        });
    }

    @Test
    public void loopsWhileMoreThanOneCycleRemains() {
        assertFalse(MediaPlayer.loops(1, 0));
        assertTrue(MediaPlayer.loops(3, 0));
        assertTrue(MediaPlayer.loops(3, 1));
        assertFalse(MediaPlayer.loops(3, 2), "off at the start of the last cycle");
        assertTrue(MediaPlayer.loops(MediaPlayer.INDEFINITE, 100));
        assertFalse(MediaPlayer.loops(0, 0), "counts as 1");
        assertFalse(MediaPlayer.loops(-5, 0), "counts as 1");
    }

    @Test
    public void threeCyclesEndOnce() {
        FxTester.runAndWait(() -> {
            player.setCycleCount(3);
            player.ready(10_000);
            assertEquals(Duration.seconds(30), player.getTotalDuration());
            player.play();
            player.stateChanged(1);
            player.ended();
            player.ended();
            player.timeChanged(4_000);
            player.play();
            assertEquals(Duration.seconds(4), player.getCurrentTime(), "still in the last cycle");
            player.ended();
            player.stateChanged(0);
            assertEquals(3, player.getCurrentCount());
            assertEquals(Status.PAUSED, player.getStatus());
            player.play();
            assertEquals(Duration.ZERO, player.getCurrentTime());
            assertEquals(0, player.getCurrentCount());

            player.setCycleCount(MediaPlayer.INDEFINITE);
            assertEquals(Duration.INDEFINITE, player.getTotalDuration());
        });
    }

    @Test
    public void seekClamps() {
        FxTester.runAndWait(() -> {
            player.ready(10_000);
            player.seek(Duration.seconds(4));
            assertEquals(Duration.seconds(4), player.getCurrentTime(), "at once");
            player.seek(Duration.seconds(20));
            assertEquals(Duration.seconds(10), player.getCurrentTime());
            player.seek(Duration.seconds(-1));
            assertEquals(Duration.ZERO, player.getCurrentTime());
            player.seek(null);
            player.seek(Duration.UNKNOWN);
            assertEquals(Duration.ZERO, player.getCurrentTime());
        });
    }

    @Test
    public void liveDoesNotSeek() {
        FxTester.runAndWait(() -> {
            player.ready(-2);
            assertEquals(Duration.INDEFINITE, media.getDuration());
            assertEquals(Duration.INDEFINITE, player.getTotalDuration());
            player.seek(Duration.seconds(4));
            assertEquals(Duration.ZERO, player.getCurrentTime());
        });
    }

    @Test
    public void nativeVolumeAndRate() {
        assertEquals(0.5, MediaPlayer.nativeVolume(0.5, false));
        assertEquals(0, MediaPlayer.nativeVolume(0.5, true), "mute");
        assertEquals(1, MediaPlayer.nativeVolume(2, false));
        assertEquals(0, MediaPlayer.nativeVolume(-1, false));
        assertEquals(0, MediaPlayer.nativeVolume(Double.NaN, false));
        assertTrue(MediaPlayer.sendsRate(0.5));
        assertFalse(MediaPlayer.sendsRate(0));
        assertFalse(MediaPlayer.sendsRate(Double.NaN));
    }

    @Test
    public void errorHalts() {
        FxTester.runAndWait(() -> {
            var errors = new int[1];
            player.setOnError(() -> errors[0]++);
            player.ready(10_000);
            player.failed(3, "unreadable");
            assertEquals(Status.HALTED, player.getStatus());
            assertEquals(MediaException.Type.MEDIA_CORRUPTED, player.getError().getType());
            assertSame(player.getError(), media.getError());
            player.failed(4, "again");
            player.play();
            player.stateChanged(1);
            assertEquals(Status.HALTED, player.getStatus());
            assertEquals("unreadable", player.getError().getMessage());
            assertEquals(1, errors[0]);
            assertEquals(MediaException.Type.UNKNOWN, MediaException.type(99));
        });
    }

    @Test
    public void throwingHandlerIsReported() {
        FxTester.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("handler");
                player.setOnEndOfMedia(() -> {
                    throw failure;
                });
                player.ready(10_000);
                MediaPlayer.onPlayerEnd(null, player.getId());
                assertEquals(List.of(failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    @Test
    public void eventsAfterDisposeDoNothing() {
        FxTester.runAndWait(() -> {
            player.ready(10_000);
            player.dispose();
            assertEquals(Status.DISPOSED, player.getStatus());
            player.stateChanged(1);
            player.timeChanged(5_000);
            player.failed(1, "gone");
            player.ended();
            player.play();
            player.seek(Duration.seconds(2));
            player.close();
            assertEquals(Status.DISPOSED, player.getStatus());
            assertEquals(Duration.ZERO, player.getCurrentTime());
            assertNull(player.getError());
            assertEquals(0, player.getCurrentCount());
        });
    }

    @Test
    public void wrongThreadThrows() {
        assertThrows(IllegalStateException.class, () -> player.play());
        assertThrows(IllegalStateException.class, () -> player.setVolume(0.5));
        assertThrows(IllegalStateException.class, () -> new MediaPlayer(media));
    }

    @Test
    public void desktopHalts() {
        var desktop = FxTester.runAndWait(() -> {
            var created = new MediaPlayer(new Media("file:/clip.mp4"));
            created.setOnError(() -> errors++);
            return created;
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertEquals(Status.HALTED, desktop.getStatus());
            assertEquals(MediaException.Type.OPERATION_UNSUPPORTED, desktop.getError().getType());
            assertEquals(1, errors);
        });
    }

    private Media media;
    private MediaPlayer player;
    private int errors;

}
