package us.hebi.mobile.incubator.audio;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import us.hebi.mobile.platform.MobilePlatform;

import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/**
 * The microphone of MobileAudio on the desktop, a TargetDataLine of javax.sound. All calls except isAvailable
 * need the lock of MobileAudio.
 * <p>
 * While a recording runs, only recordRead reads from the line. It also keeps a copy of the frames, and read returns the
 * frames of that copy. This matches the phones, where the audio thread fills two rings.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
final class DesktopAudioLine {

    static boolean isAvailable() {
        try {
            return AudioSystem.isLineSupported(new Line.Info(TargetDataLine.class));
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * @return [Hz] the sample rate of the line, 0 if no line could be opened
     */
    static int start(int sampleRate, int channels) {
        stop();
        interrupted = false;
        var format = new javax.sound.sampled.AudioFormat(sampleRate, 16, channels, true, ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);
        try {
            TargetDataLine opened = lines.get(format);
            opened.open(format);
            opened.start();
            line = opened;
            bytes = new byte[opened.getBufferSize()];
            return Math.round(opened.getFormat().getSampleRate());
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            System.getLogger("mobile-audio").log(System.Logger.Level.WARNING, "the desktop has no line of " + format, e);
            return 0;
        }
    }

    // Frames not read are lost. A recording stays on for the next start
    static void stop() {
        if (line != null) {
            line.close();
            line = null;
            bytes = null;
        }
        if (teed != null) {
            teed.clear();
        }
    }

    static int read(ShortBuffer into, int frames, int channels) {
        if (teed != null && teed.position() > 0) {
            teed.flip();
            int count = Math.min(frames, teed.remaining() / channels);
            into.put(into.position(), teed, teed.position(), count * channels);
            teed.position(teed.position() + count * channels);
            teed.compact();
            readNanos = teedNanos;
            teedNanos += Math.round(count * 1E9 / line.getFormat().getSampleRate());
            return count;
        }
        if (recording) {
            return 0;
        }
        long nanos = getQueuedNanos(channels);
        int read = read(line, bytes, into, frames, channels);
        if (read > 0) {
            readNanos = nanos;
        }
        return read;
    }

    // Starts a recording. From now on only recordRead reads the line
    static void recordBegin() {
        recording = true;
        if (teed == null) {
            teed = ShortBuffer.allocate(TEED_SAMPLES);
        }
    }

    // read uses the line again once it returned all frames of the copy
    static void recordEnd() {
        recording = false;
    }

    // Reads the line for the recording and copies the frames for read, as far as the copy has room
    static int recordRead(ShortBuffer into, int frames, int channels) {
        if (line == null) {
            return 0;
        }
        long nanos = getQueuedNanos(channels);
        int read = read(line, bytes, into, frames, channels);
        if (read > 0) {
            if (teed.position() == 0) {
                teedNanos = nanos;
            }
            int fit = Math.min(read, teed.remaining() / channels);
            teed.put(into.slice(into.position(), fit * channels));
        }
        return read;
    }

    // The capture time of the oldest frame that is queued in the line
    private static long getQueuedNanos(int channels) {
        int queued = line.available() / (channels * Short.BYTES);
        return MobilePlatform.clockNanos() - Math.round(queued * 1E9 / line.getFormat().getSampleRate());
    }

    // The capture time of the first frame of the last read that returned frames, as far as the queue shows
    static long getReadNanos() {
        return readNanos;
    }

    // Reads the available whole frames of the line, up to this number, without moving the position of the buffer
    static int read(TargetDataLine line, byte[] bytes, ShortBuffer into, int frames, int channels) {
        int frameBytes = channels * Short.BYTES;
        int count = Math.min(frames, Math.min(line.available(), bytes.length) / frameBytes);
        if (count == 0) {
            return 0;
        }
        int read = line.read(bytes, 0, count * frameBytes) / frameBytes;
        into.put(into.position(), ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer(), 0, read * channels);
        return read;
    }

    private DesktopAudioLine() {
    }

    // The lines of AudioSystem. Tests use a fake
    interface LineFactory {

        TargetDataLine get(javax.sound.sampled.AudioFormat format) throws LineUnavailableException;

    }

    static LineFactory lines = AudioSystem::getTargetDataLine;

    // Never set by the line of the desktop, which does not report when it ends. Tests set it to trigger a restart
    static volatile boolean interrupted;

    // Number of samples, the same as in the rings of the phones
    private static final int TEED_SAMPLES = 65536;
    private static TargetDataLine line;
    private static byte[] bytes;
    private static long readNanos;
    private static boolean recording;
    private static ShortBuffer teed;
    private static long teedNanos;

}

// The phones read the native rings, see MobileAudio.readFrames and readRecorded
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(DesktopAudioLine.class)
final class DesktopAudioLinePhones {

    @Substitute
    static int read(ShortBuffer into, int frames, int channels) {
        return 0;
    }

    @Substitute
    static int recordRead(ShortBuffer into, int frames, int channels) {
        return 0;
    }

}
