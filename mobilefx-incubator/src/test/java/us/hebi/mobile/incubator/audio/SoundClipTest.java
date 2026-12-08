package us.hebi.mobile.incubator.audio;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform.AppState;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the settings and the lifecycle of a clip with a fake player. Two tests play a wav and an mp3 through the
 * desktop's AudioClip
 *
 * @author Florian Enner
 * @since 9 Dec 2026
 */
public class SoundClipTest {

    @Test
    public void aPlayPassesTheClipsSettings() throws IOException {
        withFake(fake -> {
            try (SoundClip clip = SoundClip.load(SOURCE)) {
                clip.play();
                clip.setVolume(0.25);
                clip.setBalance(-0.5);
                clip.setRate(2);
                clip.setPan(0.5);
                clip.setPriority(3);
                clip.setCycleCount(4);
                clip.play();
                clip.play(0.5);
                clip.play(0.1, 0.2, 0.3, 0.4, 5);
            }
            assertEquals(List.of(
                    "play 1.0 0.0 1.0 0.0 1 0",
                    "play 0.25 -0.5 2.0 0.5 4 3",
                    "play 0.5 -0.5 2.0 0.5 4 3",
                    "play 0.1 0.2 0.3 0.4 4 5",
                    "stop"), fake.calls);
        });
    }

    @Test
    public void valuesOutOfRangeArriveClamped() throws IOException {
        withFake(fake -> {
            try (SoundClip clip = SoundClip.load(SOURCE)) {
                clip.setVolume(2);
                assertEquals(2, clip.getVolume());
                clip.play();
                clip.play(-1, -2, 0.01, 3, -7);
                clip.play(0.5, 2, 100, -3, 0);
                clip.setCycleCount(SoundClip.INDEFINITE);
                clip.play();
                clip.setCycleCount(0);
                clip.play();
                clip.setCycleCount(-5);
                clip.play();
            }
            assertEquals(List.of(
                    "play 1.0 0.0 1.0 0.0 1 0",
                    "play 0.0 -1.0 0.125 1.0 1 -7",
                    "play 0.5 1.0 8.0 -1.0 1 0",
                    "play 1.0 0.0 1.0 0.0 -1 0",
                    "play 1.0 0.0 1.0 0.0 1 0",
                    "play 1.0 0.0 1.0 0.0 1 0",
                    "stop"), fake.calls);
        });
    }

    @Test
    public void eachPlayIsANewCallAndStopAndIsPlayingReachThePlayer() throws IOException {
        withFake(fake -> {
            try (SoundClip clip = SoundClip.load(SOURCE)) {
                assertFalse(clip.isPlaying());
                clip.play();
                clip.play();
                assertTrue(clip.isPlaying());
                clip.stop();
                assertFalse(clip.isPlaying());
            }
            assertEquals(List.of("play 1.0 0.0 1.0 0.0 1 0", "play 1.0 0.0 1.0 0.0 1 0", "stop", "stop"), fake.calls);
        });
    }

    @Test
    public void theBackgroundStopsEveryOpenClip() throws IOException {
        withFake(fake -> {
            try (SoundClip first = SoundClip.load(SOURCE); SoundClip second = SoundClip.load(SOURCE)) {
                SoundClip closed = SoundClip.load(SOURCE);
                closed.close();
                first.play();
                second.play();
                fake.calls.clear();

                SoundClip.appState(AppState.INACTIVE);
                SoundClip.appState(AppState.ACTIVE);
                assertEquals(List.of(), fake.calls);
                assertTrue(first.isPlaying());

                SoundClip.appState(AppState.BACKGROUND);
                assertEquals(List.of("stop", "stop"), fake.calls);
                assertFalse(first.isPlaying());
                assertFalse(second.isPlaying());
            }
        });
    }

    @Test
    public void aClosedClipNoLongerReachesThePlayer() throws IOException {
        withFake(fake -> {
            SoundClip clip = SoundClip.load(SOURCE);
            clip.play();
            clip.close();
            clip.close();
            clip.play();
            clip.play(1);
            clip.stop();
            assertFalse(clip.isPlaying());
            assertEquals(List.of("play 1.0 0.0 1.0 0.0 1 0", "stop"), fake.calls);
        });
    }

    @Test
    public void aLoadPassesOnTheIOException() {
        DesktopSoundClip.Players players = DesktopSoundClip.players;
        IOException failure = new IOException("no such sound");
        DesktopSoundClip.players = source -> {
            throw failure;
        };
        try {
            assertSame(failure, assertThrows(IOException.class, () -> SoundClip.load(SOURCE)));
            ExecutionException e = assertThrows(ExecutionException.class, () -> SoundClip.loadAsync(SOURCE).get(10, TimeUnit.SECONDS));
            assertSame(failure, e.getCause());
        } finally {
            DesktopSoundClip.players = players;
        }
    }

    @Test
    public void aLoadAsyncCompletesWithTheClip() throws IOException {
        withFake(fake -> {
            try (SoundClip clip = SoundClip.loadAsync(SOURCE).get(10, TimeUnit.SECONDS)) {
                clip.play();
            } catch (InterruptedException | ExecutionException | java.util.concurrent.TimeoutException e) {
                throw new AssertionError(e);
            }
            assertEquals(List.of("play 1.0 0.0 1.0 0.0 1 0", "stop"), fake.calls);
        });
    }

    // AudioClip keeps the file open until it is garbage collected, so the file is written to target
    @Test
    public void theDesktopPlaysAWav() throws IOException {
        Path wav = Files.createDirectories(Path.of("target", "sound-clip-test")).resolve("tone.wav");
        Files.write(wav, tone(44_100, 0.1, 440));
        playSilently(wav.toUri().toURL());
    }

    @Test
    public void theDesktopPlaysAnMp3() throws IOException {
        URL mp3 = SoundClipTest.class.getResource("tone.mp3");
        assertNotNull(mp3);
        playSilently(mp3);
    }

    @Test
    public void balanceAndPanTurnIntoTwoGains() {
        assertGains(1, 1, 1, 0, 0);
        assertGains(0, 1, 1, 1, 0);
        assertGains(1, 0, 1, -1, 0);
        assertGains(0.5, 1, 1, 0, 0.5);
        assertGains(1, 0.5, 1, 0, -0.5);
        assertGains(0.25, 1, 1, 0.5, 0.5);
        assertGains(0.5, 0.5, 1, 0.5, -0.5);
        assertGains(0.5, 0.25, 0.5, -0.5, 0);
        assertGains(0, 0, 0, 0.3, -0.3);
    }

    private static void assertGains(double left, double right, double volume, double balance, double pan) {
        assertEquals(left, SoundClip.leftGain(volume, balance, pan), 1e-12, "left");
        assertEquals(right, SoundClip.rightGain(volume, balance, pan), 1e-12, "right");
    }

    @Test
    public void balanceAddsToPanWithinRange() {
        assertEquals(0, SoundClip.foldedPan(0, 0));
        assertEquals(0.75, SoundClip.foldedPan(0.5, 0.25), 1e-12);
        assertEquals(-0.25, SoundClip.foldedPan(-0.5, 0.25), 1e-12);
        assertEquals(1, SoundClip.foldedPan(0.75, 0.5));
        assertEquals(-1, SoundClip.foldedPan(-0.75, -0.5));
    }

    @Test
    public void aFileIsPlayedWhereItIs() throws IOException {
        Path dir = Files.createDirectories(Path.of("target", "sound-clip-test"));
        Path wav = dir.resolve("tone.wav");
        Files.write(wav, tone(44_100, 0.1, 440));
        Path cache = Files.createTempDirectory(dir, "cache");
        assertEquals(wav.toAbsolutePath(), SoundClipCache.toFile(wav.toUri().toURL(), cache).toAbsolutePath());
        assertFalse(Files.exists(cache.resolve("mobilefx-sounds")));
    }

    @Test
    public void aResourceIsCopiedOnceIntoTheCache() throws IOException {
        Path dir = Files.createDirectories(Path.of("target", "sound-clip-test"));
        byte[] mp3;
        try (InputStream in = SOURCE.openStream()) {
            mp3 = in.readAllBytes();
        }
        Path jar = Files.createTempFile(dir, "sounds", ".jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("sounds/tone.mp3"));
            out.write(mp3);
        }
        URL resource = new URL("jar:" + jar.toUri() + "!/sounds/tone.mp3");
        Path cache = Files.createTempDirectory(dir, "cache");

        Path file = SoundClipCache.toFile(resource, cache);
        assertEquals(cache.resolve("mobilefx-sounds"), file.getParent());
        assertTrue(file.getFileName().toString().matches("[0-9a-f]+-" + mp3.length + "(-[0-9]+)?\\.mp3"), file.getFileName().toString());
        assertArrayEquals(mp3, Files.readAllBytes(file));

        FileTime copied = FileTime.fromMillis(0);
        Files.setLastModifiedTime(file, copied);
        assertEquals(file, SoundClipCache.toFile(resource, cache));
        assertEquals(copied, Files.getLastModifiedTime(file));
    }

    private static void playSilently(URL source) throws IOException {
        try (SoundClip clip = SoundClip.load(source)) {
            clip.play(0);
            clip.stop();
        }
    }

    // Mono 16-bit PCM in a RIFF wav
    private static byte[] tone(int sampleRate, double seconds, double hz) {
        int samples = (int) Math.round(sampleRate * seconds);
        ByteBuffer wav = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes()).putInt(36 + samples * 2).put("WAVE".getBytes());
        wav.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(sampleRate).putInt(sampleRate * 2).putShort((short) 2).putShort((short) 16);
        wav.put("data".getBytes()).putInt(samples * 2);
        for (int i = 0; i < samples; i++) {
            wav.putShort((short) Math.round(0.5 * Short.MAX_VALUE * Math.sin(2 * Math.PI * hz * i / sampleRate)));
        }
        return wav.array();
    }

    private interface FakeTest {

        void run(FakePlayer fake) throws IOException;

    }

    private static void withFake(FakeTest test) throws IOException {
        FakePlayer fake = new FakePlayer();
        DesktopSoundClip.Players players = DesktopSoundClip.players;
        DesktopSoundClip.players = source -> fake;
        try {
            test.run(fake);
        } finally {
            DesktopSoundClip.players = players;
        }
    }

    // Records the calls. It counts as playing from a play until a stop
    private static final class FakePlayer implements DesktopSoundClip.Player {

        @Override
        public void play(double volume, double balance, double rate, double pan, int cycleCount, int priority) {
            calls.add("play " + volume + " " + balance + " " + rate + " " + pan + " " + cycleCount + " " + priority);
            playing = true;
        }

        @Override
        public void stop() {
            calls.add("stop");
            playing = false;
        }

        @Override
        public boolean isPlaying() {
            return playing;
        }

        final List<String> calls = new ArrayList<>();
        boolean playing;

    }

    private static final URL SOURCE = SoundClipTest.class.getResource("tone.mp3");

}
