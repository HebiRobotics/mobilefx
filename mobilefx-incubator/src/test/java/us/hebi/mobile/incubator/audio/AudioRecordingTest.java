package us.hebi.mobile.incubator.audio;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import us.hebi.mobile.incubator.audio.AudioRecording.Encoding;
import us.hebi.mobile.incubator.audio.MobileAudio.FormatListener;
import us.hebi.mobile.platform.MobileServiceException;

import javax.sound.sampled.LineUnavailableException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Recordings of the desktop capture from a fake line, and the WAV writer
 *
 * @author Florian Enner
 * @since 3 Dec 2026
 */
public class AudioRecordingTest {

    @Test
    public void aWavFileHasItsSizesAndLittleEndianSamples() throws IOException {
        Path file = dir.resolve("stereo.wav");
        WavSink sink = new WavSink(file, new AudioFormat(44_100, 2));
        sink.write(ShortBuffer.wrap(new short[]{1, -2, 3, -4, 0x1234, 5}));
        sink.finish();

        ByteBuffer wav = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(44 + 12, wav.limit());
        assertEquals("RIFF", ascii(wav, 0));
        assertEquals(36 + 12, wav.getInt(4));
        assertEquals("WAVEfmt ", ascii(wav, 8) + ascii(wav, 12));
        assertEquals(16, wav.getInt(16));
        assertEquals(1, wav.getShort(20));
        assertEquals(2, wav.getShort(22));
        assertEquals(44_100, wav.getInt(24));
        assertEquals(44_100 * 4, wav.getInt(28));
        assertEquals(4, wav.getShort(32));
        assertEquals(16, wav.getShort(34));
        assertEquals("data", ascii(wav, 36));
        assertEquals(12, wav.getInt(40));
        assertEquals(-2, wav.getShort(46));
        assertEquals(0x1234, wav.getShort(52));
    }

    @Test
    public void aWavFileHasItsSizesAgainAfterEverySecond() throws IOException {
        Path file = dir.resolve("seconds.wav");
        WavSink sink = new WavSink(file, new AudioFormat(4, 1));
        assertEquals(0, dataBytes(file));
        sink.write(ShortBuffer.wrap(new short[3]));
        assertEquals(0, dataBytes(file));
        sink.write(ShortBuffer.wrap(new short[2]));
        assertEquals(10, dataBytes(file));
        assertEquals(36 + 10, ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN).getInt(4));
        sink.write(ShortBuffer.wrap(new short[3]));
        assertEquals(10, dataBytes(file));
        sink.finish();
        assertEquals(16, dataBytes(file));
    }

    @Test
    public void aacHasTheRatesOfBothEncodersAndTwoBitsPerSampleAtMost() {
        assertEquals(64_000, AacSink.getBitRate(new AudioFormat(48_000, 1)));
        assertEquals(128_000, AacSink.getBitRate(new AudioFormat(44_100, 2)));
        assertEquals(32_000, AacSink.getBitRate(new AudioFormat(16_000, 1)));
        assertTrue(AacSink.isSupportedRate(16_000));
        assertFalse(AacSink.isSupportedRate(96_000));
        assertFalse(AacSink.isSupportedRate(7_350));
    }

    @Test
    public void aRecordingHasTheFramesReadGetsTooAndNoneWhilePaused() throws IOException {
        start(48_000);
        Path file = dir.resolve("paused.wav");
        AudioRecording recording = record(file);
        assertTrue(recording.isRecording());
        assertEquals(new AudioFormat(48_000, 1), recording.getFormat());

        line.queue((short) 1, (short) 2, (short) 3);
        await(() -> recording.getDurationNanos() == 3 * 1_000_000_000L / 48_000);
        ShortBuffer read = ShortBuffer.allocate(8);
        assertEquals(3, readWithoutReadTime(read));
        assertArrayEquals(new short[]{1, 2, 3, 0, 0, 0, 0, 0}, read.array());

        recording.pause();
        assertTrue(recording.isPaused());
        line.queue((short) 4, (short) 5);
        await(() -> line.queuedBytes() == 0);
        recording.resume();
        line.queue((short) 6);
        await(() -> recording.getDurationNanos() == 4 * 1_000_000_000L / 48_000);
        assertEquals(3, readWithoutReadTime(read.clear()));

        recording.close();
        assertFalse(recording.isRecording());
        assertArrayEquals(new short[]{1, 2, 3, 6}, samples(file));
        assertEquals(0, recording.getDroppedFrames());
    }

    @Test
    public void aResumeWhileTheThreadTakesFramesLeavesOutTheFramesOfThePause() throws IOException {
        start(48_000);
        Path file = dir.resolve("resumed.wav");
        AudioRecording recording = record(file);
        line.queue((short) 1);
        await(() -> recording.getDurationNanos() > 0);

        recording.pause();
        // resumes after the recording has read the line, but before it checks the pause
        line.afterNextRead(() -> {
            Thread resuming = new Thread(recording::resume);
            resuming.start();
            await(() -> !resuming.isAlive() || resuming.getState() == Thread.State.BLOCKED);
        });
        line.queue((short) 2, (short) 3);
        await(() -> !recording.isPaused());
        line.queue((short) 4);
        await(() -> line.queuedBytes() == 0);
        recording.close();
        assertArrayEquals(new short[]{1, 4}, samples(file));
    }

    @Test
    public void closeCompletesTheFileOnceAndLetsTheNextOneStart() throws IOException {
        Path file = dir.resolve("closed.wav");
        assertThrows(IllegalStateException.class, () -> MobileAudio.record(file, Encoding.WAV));
        start(16_000);
        AudioRecording recording = record(file);
        assertThrows(IllegalStateException.class, () -> MobileAudio.record(dir.resolve("other.wav"), Encoding.WAV));
        line.queue((short) 7, (short) 8);
        recording.close();
        recording.close();
        assertFalse(recording.isRecording());
        assertArrayEquals(new short[]{7, 8}, samples(file));
        assertEquals(2 * 1_000_000_000L / 16_000, recording.getDurationNanos());

        MobileServiceException aac = assertThrows(MobileServiceException.class, () -> MobileAudio.record(file, Encoding.AAC));
        assertEquals(MobileServiceException.Reason.UNAVAILABLE, aac.getReason());
        MobileServiceException folder = assertThrows(MobileServiceException.class, () -> MobileAudio.record(dir, Encoding.WAV));
        assertEquals(MobileServiceException.Reason.FAILED, folder.getReason());
        MobileAudio.record(file, Encoding.WAV).close();
        assertArrayEquals(new short[0], samples(file));
    }

    @Test
    public void aStopEndsTheRecording() throws IOException {
        start(48_000);
        Path file = dir.resolve("stopped.wav");
        AudioRecording recording = record(file);
        line.queue((short) 1, (short) 2);
        await(() -> line.queuedBytes() == 0);
        MobileAudio.stop();
        assertFalse(recording.isRecording());
        recording.close();
        assertArrayEquals(new short[]{1, 2}, samples(file));
    }

    @Test
    public void aRestartAtTheSameRateGoesOnAndAnotherRateEndsTheRecording() throws IOException {
        start(48_000);
        Path file = dir.resolve("restarted.wav");
        AudioRecording recording = record(file);
        line.queue((short) 1, (short) 2);
        await(() -> line.queuedBytes() == 0);

        restart(48_000);
        assertTrue(recording.isRecording());
        line.queue((short) 3);
        await(() -> recording.getDurationNanos() == 3 * 1_000_000_000L / 48_000);

        line.queue((short) 4);
        await(() -> line.queuedBytes() == 0);
        FakeLine before = line;
        restart(44_100);
        assertFalse(recording.isRecording());
        assertEquals(44_100, MobileAudio.getFormat().getSampleRate());
        before.queue((short) 5);
        line.queue((short) 6);
        recording.close();
        assertArrayEquals(new short[]{1, 2, 3, 4}, samples(file));
    }

    @Test
    public void aListenerOnTheReadingThreadMayCloseTheRecording() throws IOException {
        start(48_000);
        Path file = dir.resolve("read.wav");
        AudioRecording recording = record(file);
        line.queue((short) 1);
        await(() -> recording.getDurationNanos() > 0);
        List<AudioFormat> heard = new CopyOnWriteArrayList<>();
        FormatListener closing = format -> {
            heard.add(format);
            recording.close();
        };
        MobileAudio.addFormatListener(closing, Runnable::run);
        try {
            simulateDisconnect(44_100);
            while (heard.isEmpty()) {
                MobileAudio.read(ShortBuffer.allocate(8), 1, TimeUnit.MILLISECONDS);
            }
            assertEquals(List.of(new AudioFormat(44_100, 1)), heard);
            await(() -> canOpenAnotherRecording(dir.resolve("next.wav")));
            assertArrayEquals(new short[]{1}, samples(file));
        } finally {
            MobileAudio.removeFormatListener(closing);
        }
    }

    @Test
    public void aListenerOnTheRecordingsThreadMayCloseIt() throws IOException {
        start(48_000);
        Path file = dir.resolve("recorded.wav");
        AudioRecording recording = record(file);
        line.queue((short) 1, (short) 2);
        await(() -> recording.getDurationNanos() > 0);
        List<Thread> heard = new CopyOnWriteArrayList<>();
        FormatListener closing = format -> {
            heard.add(Thread.currentThread());
            recording.close();
        };
        MobileAudio.addFormatListener(closing, Runnable::run);
        try {
            simulateDisconnect(44_100);
            await(() -> !heard.isEmpty());
            assertEquals("mobile-audio-record", heard.get(0).getName());
            await(() -> canOpenAnotherRecording(dir.resolve("next.wav")));
            assertFalse(recording.isRecording());
            assertArrayEquals(new short[]{1, 2}, samples(file));
        } finally {
            MobileAudio.removeFormatListener(closing);
        }
    }

    @Test
    public void aReadAfterTheStopReturnsMinusOne() {
        start(48_000);
        MobileAudio.stop();
        assertEquals(-1, MobileAudio.read(ShortBuffer.allocate(8), 0, TimeUnit.MILLISECONDS));
    }

    @Test
    public void aReadAfterAFailedRestartReturnsMinusOneAndTheListenersHearNull() {
        start(48_000);
        List<AudioFormat> heard = new CopyOnWriteArrayList<>();
        FormatListener listener = heard::add;
        MobileAudio.addFormatListener(listener, Runnable::run);
        try {
            DesktopAudioLine.lines = format -> {
                throw new LineUnavailableException("gone");
            };
            DesktopAudioLine.interrupted = true;
            assertEquals(-1, MobileAudio.read(ShortBuffer.allocate(8), 1, TimeUnit.SECONDS));
            assertEquals(Collections.singletonList(null), heard);
            assertNull(MobileAudio.getFormat());
            assertEquals(-1, MobileAudio.read(ShortBuffer.allocate(8), 0, TimeUnit.MILLISECONDS));
        } finally {
            MobileAudio.removeFormatListener(listener);
        }
    }

    @BeforeEach
    void fakeLines() {
        lines = DesktopAudioLine.lines;
    }

    @AfterEach
    void stopCapture() {
        MobileAudio.stop();
        if (open != null) {
            open.close();
        }
        DesktopAudioLine.lines = lines;
        DesktopAudioLine.interrupted = false;
    }

    // Starts a recording that is also closed after a failed test, so the next ones can start
    private AudioRecording record(Path file) {
        open = MobileAudio.record(file, Encoding.WAV);
        return open;
    }

    private void start(int sampleRate) {
        line = new FakeLine(sampleRate);
        DesktopAudioLine.lines = line.lines();
        assertEquals(sampleRate, MobileAudio.start(new AudioFormat(48_000, 1)).getSampleRate());
    }

    // Reopens on a new line with that rate, like after a disconnect
    private void restart(int sampleRate) {
        line = new FakeLine(sampleRate);
        DesktopAudioLine.lines = line.lines();
        synchronized (MobileAudio.LOCK) {
            MobileAudio.restartCapture();
        }
    }

    // Reads like MobileAudio.read, but without setting the read time, which would stay for the other tests
    private static int readWithoutReadTime(ShortBuffer into) {
        synchronized (MobileAudio.LOCK) {
            return DesktopAudioLine.read(into, into.remaining(), 1);
        }
    }

    // Like after a disconnect that the next read or take notices, on a new line with that rate
    private void simulateDisconnect(int sampleRate) {
        line = new FakeLine(sampleRate);
        DesktopAudioLine.lines = line.lines();
        DesktopAudioLine.interrupted = true;
    }

    // Whether another recording opens, once the last one was closed
    private static boolean canOpenAnotherRecording(Path file) {
        try {
            MobileAudio.record(file, Encoding.WAV).close();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    private static void await(BooleanSupplier condition) {
        while (!condition.getAsBoolean()) {
            LockSupport.parkNanos(1_000_000);
        }
    }

    private static short[] samples(Path wav) throws IOException {
        ByteBuffer bytes = ByteBuffer.wrap(Files.readAllBytes(wav)).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(bytes.limit() - 44, bytes.getInt(40));
        short[] samples = new short[bytes.getInt(40) / Short.BYTES];
        bytes.position(44).asShortBuffer().get(samples);
        return samples;
    }

    private static int dataBytes(Path wav) throws IOException {
        return ByteBuffer.wrap(Files.readAllBytes(wav)).order(ByteOrder.LITTLE_ENDIAN).getInt(40);
    }

    private static String ascii(ByteBuffer bytes, int index) {
        return new String(bytes.array(), index, 4, StandardCharsets.US_ASCII);
    }

    @TempDir
    Path dir;
    private DesktopAudioLine.LineFactory lines;
    private FakeLine line;
    private AudioRecording open;

}
