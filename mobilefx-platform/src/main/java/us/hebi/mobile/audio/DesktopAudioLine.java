package us.hebi.mobile.audio;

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
 * MobileAudio's microphone on the desktop, a TargetDataLine of javax.sound. Called with MobileAudio's lock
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
     * @return [Hz] the line's sample rate, 0 when none opened
     */
    static int start(int sampleRate, int channels) {
        stop();
        var format = new javax.sound.sampled.AudioFormat(sampleRate, 16, channels, true, ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);
        try {
            TargetDataLine opened = AudioSystem.getTargetDataLine(format);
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

    static void stop() {
        if (line != null) {
            line.close();
            line = null;
            bytes = null;
        }
    }

    static int read(ShortBuffer into, int frames, int channels) {
        int queued = line.available() / (channels * Short.BYTES);
        long nanos = MobilePlatform.clockNanos() - Math.round(queued * 1E9 / line.getFormat().getSampleRate());
        int read = read(line, bytes, into, frames, channels);
        if (read > 0) {
            readNanos = nanos;
        }
        return read;
    }

    // The capture time of the first frame of the last read that returned frames, as far as the queue tells
    static long readNanos() {
        return readNanos;
    }

    // The whole frames the line has, up to frames, at the buffer's position without moving it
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

    private static TargetDataLine line;
    private static byte[] bytes;
    private static long readNanos;

}

// The phones read the native ring, see MobileAudio.readFrames
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(DesktopAudioLine.class)
final class DesktopAudioLinePhones {

    @Substitute
    static int read(ShortBuffer into, int frames, int channels) {
        return 0;
    }

}
