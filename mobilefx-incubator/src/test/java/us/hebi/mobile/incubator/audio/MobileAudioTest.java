package us.hebi.mobile.incubator.audio;

import org.junit.jupiter.api.Test;

import javax.sound.sampled.TargetDataLine;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;
import java.nio.ShortBuffer;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The checks of a read and the draining of the desktop line, without a microphone
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobileAudioTest {

    @Test
    public void aFormatHasWhatTheNativesHave() {
        assertEquals("48000 Hz, mono, 16-bit PCM, RAW", new AudioFormat(48_000, 1).toString());
        assertNotEquals(new AudioFormat(48_000, 1), new AudioFormat(48_000, 1, AudioFormat.Processing.VOICE));
        assertEquals(new AudioFormat(44_100, 2), new AudioFormat(44_100, 2));
        assertThrows(IllegalArgumentException.class, () -> new AudioFormat(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new AudioFormat(48_000, 3));
    }

    @Test
    public void aReadWhileStoppedReturnsAtOnce() {
        ShortBuffer buffer = ShortBuffer.allocate(16);
        long start = System.nanoTime();
        assertEquals(-1, MobileAudio.read(buffer, 5, TimeUnit.SECONDS));
        assertTrue(System.nanoTime() - start < 1_000_000_000L);
        assertEquals(0, buffer.position());
        assertNull(MobileAudio.getFormat());
        assertEquals(0, MobileAudio.getDroppedFrames());
        assertEquals(0, MobileAudio.getReadNanos());
        MobileAudio.stop();
    }

    @Test
    public void aReadNeedsABufferTheNativesCanWrite() {
        assertThrows(IllegalArgumentException.class, () -> MobileAudio.read(ShortBuffer.allocate(4), -1, TimeUnit.MILLISECONDS));
        assertThrows(ReadOnlyBufferException.class, () -> MobileAudio.read(ShortBuffer.allocate(4).asReadOnlyBuffer(), 0, TimeUnit.MILLISECONDS));
        ByteOrder other = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
        assertThrows(IllegalArgumentException.class, () -> MobileAudio.read(ByteBuffer.allocateDirect(8).order(other).asShortBuffer(), 0, TimeUnit.MILLISECONDS));
        assertThrows(IllegalArgumentException.class, () -> MobileAudio.read(ByteBuffer.allocate(8).asShortBuffer(), 0, TimeUnit.MILLISECONDS));
        assertEquals(-1, MobileAudio.read(ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).asShortBuffer(), 0, TimeUnit.MILLISECONDS));
    }

    @Test
    public void theDesktopLineGivesWholeFramesAtThePosition() {
        // 3 stereo frames and half of one more queued
        ByteBuffer queued = ByteBuffer.allocate(14).order(ByteOrder.nativeOrder());
        for (short sample = 1; sample <= 7; sample++) {
            queued.putShort(sample);
        }
        TargetDataLine line = line(queued.array());
        ShortBuffer into = ShortBuffer.allocate(8);
        into.position(1);

        assertEquals(2, DesktopAudioLine.read(line, new byte[64], into, 2, 2));
        assertEquals(1, into.position());
        assertArrayEquals(new short[]{0, 1, 2, 3, 4, 0, 0, 0}, into.array());
        assertEquals(1, DesktopAudioLine.read(line, new byte[64], into, 3, 2));
        assertEquals(5, into.get(1));
        assertEquals(0, DesktopAudioLine.read(line, new byte[64], into, 3, 2));
    }

    @Test
    public void aRecordingTakesTheFramesOfTheLineAndReadGetsACopy() {
        FakeLine fake = new FakeLine(48_000);
        DesktopAudioLine.LineFactory lines = DesktopAudioLine.lines;
        DesktopAudioLine.lines = fake.lines();
        try {
            assertEquals(48_000, DesktopAudioLine.start(48_000, 1));
            DesktopAudioLine.recordBegin();
            fake.queue((short) 1, (short) 2, (short) 3);
            ShortBuffer read = ShortBuffer.allocate(8);
            assertEquals(0, DesktopAudioLine.read(read, 8, 1));

            ShortBuffer recorded = ShortBuffer.allocate(8);
            assertEquals(3, DesktopAudioLine.recordRead(recorded, 8, 1));
            assertArrayEquals(new short[]{1, 2, 3, 0, 0, 0, 0, 0}, recorded.array());
            assertEquals(2, DesktopAudioLine.read(read, 2, 1));
            read.position(2);
            assertEquals(1, DesktopAudioLine.read(read, 8, 1));
            assertArrayEquals(new short[]{1, 2, 3, 0, 0, 0, 0, 0}, read.array());

            // the copy first, then the line again
            fake.queue((short) 4);
            assertEquals(1, DesktopAudioLine.recordRead(recorded.clear(), 8, 1));
            DesktopAudioLine.recordEnd();
            fake.queue((short) 5, (short) 6);
            read.clear();
            assertEquals(1, DesktopAudioLine.read(read, 8, 1));
            read.position(1);
            assertEquals(2, DesktopAudioLine.read(read, 8, 1));
            assertArrayEquals(new short[]{4, 5, 6, 0, 0, 0, 0, 0}, read.array());
        } finally {
            DesktopAudioLine.recordEnd();
            DesktopAudioLine.stop();
            DesktopAudioLine.lines = lines;
        }
    }

    // A line whose bytes are queued already
    private static TargetDataLine line(byte[] queued) {
        int[] next = {0};
        return (TargetDataLine) Proxy.newProxyInstance(MobileAudioTest.class.getClassLoader(), new Class<?>[]{TargetDataLine.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "available" -> queued.length - next[0];
                    case "read" -> {
                        byte[] bytes = (byte[]) args[0];
                        int length = (int) args[2];
                        System.arraycopy(queued, next[0], bytes, (int) args[1], length);
                        next[0] += length;
                        yield length;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

}
