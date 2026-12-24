package us.hebi.mobile.incubator.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * A TargetDataLine of javax.sound for DesktopAudioLine.lines, which returns the frames that a test queued
 *
 * @author Florian Enner
 * @since 3 Dec 2026
 */
final class FakeLine {

    /**
     * @param sampleRate [Hz] the rate the line says it has, whatever was asked
     */
    FakeLine(int sampleRate) {
        this.sampleRate = sampleRate;
    }

    /**
     * Queues samples of interleaved frames for the reads of the line
     */
    synchronized void queue(short... samples) {
        ByteBuffer bytes = ByteBuffer.allocate(samples.length * Short.BYTES).order(ByteOrder.nativeOrder());
        for (short sample : samples) {
            bytes.putShort(sample);
        }
        queued.writeBytes(bytes.array());
    }

    synchronized int queuedBytes() {
        return queued.size() - next;
    }

    /**
     * Runs the action once after the next read of the line, on the reading thread
     */
    synchronized void afterNextRead(Runnable action) {
        afterRead = action;
    }

    /**
     * @return the opener for DesktopAudioLine, which returns this line
     */
    DesktopAudioLine.LineFactory lines() {
        return format -> (TargetDataLine) Proxy.newProxyInstance(FakeLine.class.getClassLoader(), new Class<?>[]{TargetDataLine.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "open", "start", "close" -> null;
                    case "getBufferSize" -> 4096;
                    case "getFormat" -> new AudioFormat(sampleRate, 16, format.getChannels(), true, format.isBigEndian());
                    case "available" -> queuedBytes();
                    case "read" -> {
                        int count = read((byte[]) args[0], (int) args[1], (int) args[2]);
                        takeAfterRead().run();
                        yield count;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private synchronized int read(byte[] into, int offset, int length) {
        int count = Math.min(length, queuedBytes());
        System.arraycopy(queued.toByteArray(), next, into, offset, count);
        next += count;
        return count;
    }

    private synchronized Runnable takeAfterRead() {
        Runnable action = afterRead;
        afterRead = () -> {
        };
        return action;
    }

    private final int sampleRate;
    private final ByteArrayOutputStream queued = new ByteArrayOutputStream();
    private int next;
    private Runnable afterRead = () -> {
    };

}
