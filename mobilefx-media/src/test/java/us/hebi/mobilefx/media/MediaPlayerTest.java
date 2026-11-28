package us.hebi.mobilefx.media;

import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import us.hebi.mobilefx.host.internal.FxThread;
import us.hebi.mobilefx.testing.FxTester;

import java.io.IOException;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ready, playing and buffering follow the native, every end is reported, and the player keeps to the FX thread. It
 * takes URIs with a scheme and a checked copy of the request headers, and sources the natives cannot open are copied into the cache once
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
        // a made up player id: the natives do nothing on the JVM, so the player follows the events handed in
        player = FxTester.runAndWait(() -> new MediaPlayer("https://example.com/clip.mp4", 1000));
    }

    @Test
    public void sourceIsUriWithScheme() {
        FxTester.runAndWait(() -> {
            try (var created = new MediaPlayer("https://example.com/clip.mp4")) {
                assertEquals("https://example.com/clip.mp4", created.getSource());
            }
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(null));
            var noScheme = assertThrows(IllegalArgumentException.class, () -> new MediaPlayer("clips/clip.mp4"));
            assertTrue(noScheme.getMessage().contains("Path.toUri()"), noScheme.getMessage());
            var malformed = assertThrows(IllegalArgumentException.class, () -> new MediaPlayer("C:\\clips\\clip.mp4"));
            assertTrue(malformed.getMessage().contains("Path.toUri()"), malformed.getMessage());
        });
    }

    @Test
    public void headersAreCopied() {
        FxTester.runAndWait(() -> {
            var headers = new LinkedHashMap<String, String>();
            headers.put("Authorization", "Bearer abc");
            headers.put("X-Client", "mobilefx");
            try (var created = new MediaPlayer("https://example.com/live.m3u8", headers)) {
                headers.put("X-Late", "1");
                assertEquals(Map.of("Authorization", "Bearer abc", "X-Client", "mobilefx"), created.getHeaders());
                assertThrows(UnsupportedOperationException.class, () -> created.getHeaders().put("X-Late", "1"));
                assertEquals("Authorization: Bearer abc\nX-Client: mobilefx", MediaSources.headerLines(created.getHeaders()));
            }
            try (var created = new MediaPlayer("https://example.com/clip.mp4")) {
                assertEquals(Map.of(), created.getHeaders());
                assertEquals("", MediaSources.headerLines(created.getHeaders()));
            }
        });
    }

    @Test
    public void headersAreChecked() {
        FxTester.runAndWait(() -> {
            String source = "https://example.com/clip.mp4";
            assertThrows(NullPointerException.class, () -> new MediaPlayer(source, null));
            var nullName = new HashMap<String, String>();
            nullName.put(null, "value");
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, nullName));
            var nullValue = new HashMap<String, String>();
            nullValue.put("Name", null);
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, nullValue));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("Name", "a\r\nX-Injected: 1")));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("Na\nme", "value")));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("", "value")));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("Na: me", "value")));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("Na me", "value")));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("N\u00e4me", "value")));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("Na(me)", "value")));
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(source, Map.of("Name", "a\0b")));
            try (var token = new MediaPlayer(source, Map.of("X-a1!#$%&'*+-.^_`|~", "any value, even \"quoted\""))) {
                assertEquals(1, token.getHeaders().size());
            }
            assertThrows(IllegalArgumentException.class, () -> new MediaPlayer(null, Map.of()), "the source first");
        });
    }

    @Test
    public void metadataFollowsTheNative() {
        FxTester.runAndWait(() -> {
            assertTrue(player.getDuration().isUnknown());
            assertEquals(0, player.getVideoWidth());
            assertEquals(0, player.getVideoHeight());
            player.videoSize(1920, 1080);
            assertEquals(1920, player.getVideoWidth());
            assertEquals(1080, player.getVideoHeight());
        });
    }

    @Test
    public void stateFollowsTheNative() {
        FxTester.runAndWait(() -> {
            player.play();
            assertFalse(player.isBuffering(), "play changes nothing by itself");
            player.stateChanged(2);
            assertTrue(player.isBuffering(), "also before ready");
            assertFalse(player.isReady());
            player.ready(10_000);
            assertEquals(Duration.seconds(10), player.getDuration());
            assertTrue(player.isReady());
            player.stateChanged(1);
            assertTrue(player.isPlaying());
            assertFalse(player.isBuffering());
            player.pause();
            assertTrue(player.isPlaying(), "until the native rests");
            player.stateChanged(0);
            assertFalse(player.isPlaying());
            assertTrue(player.isReady());
        });
    }

    @Test
    public void systemPauseEndsPlaying() {
        FxTester.runAndWait(() -> {
            var changes = new ArrayList<Boolean>();
            player.playingProperty().addListener((obs, old, playing) -> changes.add(playing));
            player.ready(10_000);
            player.play();
            player.stateChanged(1);
            player.stateChanged(0);
            assertEquals(List.of(true, false), changes);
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
            assertFalse(player.isPlaying());
            assertEquals(1, ends[0]);
            player.play();
            assertEquals(Duration.ZERO, player.getCurrentTime(), "starts over");
        });
    }

    @Test
    public void loopingEndsEveryTimeAndPlaysOn() {
        FxTester.runAndWait(() -> {
            var ends = new int[1];
            player.setOnEndOfMedia(() -> ends[0]++);
            player.setLooping(true);
            player.ready(10_000);
            player.play();
            player.stateChanged(1);
            player.ended();
            player.ended();
            player.timeChanged(4_000);
            player.play();
            assertEquals(Duration.seconds(4), player.getCurrentTime(), "plays on");
            assertEquals(2, ends[0]);
            player.setLooping(false);
            player.ended();
            player.stateChanged(0);
            player.play();
            assertEquals(Duration.ZERO, player.getCurrentTime(), "starts over once it ended");
            assertEquals(3, ends[0]);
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
            assertEquals(Duration.INDEFINITE, player.getDuration());
            player.seek(Duration.seconds(4));
            assertEquals(Duration.ZERO, player.getCurrentTime());
        });
    }

    @Test
    public void mixWithOthersIsOffUntilSet() {
        FxTester.runAndWait(() -> {
            assertFalse(player.isMixWithOthers());
            player.setMixWithOthers(true);
            assertTrue(player.isMixWithOthers());
        });
    }

    @Test
    public void nativeVolumeAndRate() {
        assertEquals(0.5, MediaPlayer.nativeVolume(0.5, false));
        assertEquals(0, MediaPlayer.nativeVolume(0.5, true), "muted");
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
            player.errorProperty().addListener(obs -> errors[0]++);
            player.ready(10_000);
            player.failed(3, "unreadable");
            assertFalse(player.isReady());
            assertEquals(MediaException.Type.MEDIA_CORRUPTED, player.getError().getType());
            player.failed(4, "again");
            player.play();
            player.stateChanged(1);
            assertFalse(player.isPlaying());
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
                FxThread.onFx(player::ended);
                assertEquals(List.of(failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    @Test
    public void eventsAfterCloseDoNothing() {
        FxTester.runAndWait(() -> {
            player.ready(10_000);
            player.close();
            assertTrue(player.isClosed());
            assertFalse(player.isReady());
            player.stateChanged(1);
            player.timeChanged(5_000);
            player.failed(1, "gone");
            player.ended();
            player.play();
            player.seek(Duration.seconds(2));
            player.close();
            assertFalse(player.isPlaying());
            assertEquals(Duration.ZERO, player.getCurrentTime());
            assertNull(player.getError());
        });
    }

    @Test
    public void wrongThreadThrows() {
        assertThrows(IllegalStateException.class, () -> player.play());
        assertThrows(IllegalStateException.class, () -> player.setVolume(0.5));
        assertThrows(IllegalStateException.class, () -> new MediaPlayer("file:/clip.mp4"));
    }

    @Test
    public void desktopHalts() {
        var desktop = FxTester.runAndWait(() -> {
            var created = new MediaPlayer("file:/clip.mp4");
            created.errorProperty().addListener(obs -> errors++);
            return created;
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertEquals(MediaException.Type.OPERATION_UNSUPPORTED, desktop.getError().getType());
            assertEquals(1, errors);
        });
    }

    @Test
    public void nativesOpenFileAndHttp() {
        assertTrue(MediaSources.isNative("file:/data/clip.mp4"));
        assertTrue(MediaSources.isNative("http://example.com/live.m3u8"));
        assertTrue(MediaSources.isNative("HTTPS://example.com/clip.mp4"));
        assertFalse(MediaSources.isNative("resource:/clips/clip.mp4"));
        assertFalse(MediaSources.isNative("jar:file:/app.jar!/clips/clip.mp4"));
    }

    @Test
    public void cacheNameKeepsTheExtension() {
        String hash = Integer.toHexString("resource:/clips/intro.mp4".hashCode());
        assertEquals(hash + "-1234.mp4", MediaSources.cacheName("resource:/clips/intro.mp4", 1234, 0));
        assertTrue(MediaSources.cacheName("resource:/a.mov?v=2#t", 5, 0).endsWith("-5.mov"));
        assertTrue(MediaSources.cacheName("resource:/clips.d/intro", 5, 0).endsWith("-5"), "no extension");
        assertNotEquals(MediaSources.cacheName("resource:/a/clip.mp4", 5, 0), MediaSources.cacheName("resource:/b/clip.mp4", 5, 0));
        assertEquals(hash + "-1234-1700000000000.mp4", MediaSources.cacheName("resource:/clips/intro.mp4", 1234, 1700000000000L), "an updated jar gets a new copy");
    }

    @Test
    public void classpathSourceIsCopiedOnce(@TempDir Path dir) throws IOException {
        Path jar = dir.resolve("app.jar");
        try (var out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("clips/clip.mp4"));
            out.write(new byte[]{1, 2, 3, 4});
        }
        String source = "jar:" + jar.toUri() + "!/clips/clip.mp4";
        Path cache = dir.resolve("cache");
        // a cached JarFile stays open, which keeps Windows from deleting the temp dir
        boolean caches = URLConnection.getDefaultUseCaches("jar");
        URLConnection.setDefaultUseCaches("jar", false);
        try {
            String url = MediaSources.toUrl(source, cache);
            Path copy = Path.of(URI.create(url));
            assertTrue(url.startsWith("file:") && url.endsWith(".mp4"), url);
            assertArrayEquals(new byte[]{1, 2, 3, 4}, Files.readAllBytes(copy));

            Files.write(copy, new byte[]{9, 9, 9, 9});
            assertEquals(url, MediaSources.toUrl(source, cache));
            assertArrayEquals(new byte[]{9, 9, 9, 9}, Files.readAllBytes(copy), "reused at that length");
            assertEquals("file:/clip.mp4", MediaSources.toUrl("file:/clip.mp4", cache));
        } finally {
            URLConnection.setDefaultUseCaches("jar", caches);
        }
    }

    private MediaPlayer player;
    private int errors;

}
