package us.hebi.mobile.incubator.audio;

import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Path;
import java.util.concurrent.locks.LockSupport;

/**
 * A file of the running capture, from MobileAudio.record, while the app's reads go on. A thread of its own
 * takes the frames about every 20 ms and writes them. The recording ends with close, MobileAudio's stop or
 * start, or when the system restarted the capture at another rate or could not restart it. The file is
 * then complete up to that point. After a restart at the same rate it continues in the same file, without
 * the gap.
 *
 * @author Florian Enner
 * @since 3 Dec 2026
 */
public final class AudioRecording implements AutoCloseable {

    /** How the file holds the frames */
    public enum Encoding {
        /** 16-bit PCM in a RIFF WAVE file, lossless */
        WAV,
        /** AAC-LC in an MPEG-4 file (.m4a). UNAVAILABLE on the desktop */
        AAC
    }

    AudioRecording(Path file, AudioFormat format, Encoding encoding, AudioSink sink) {
        this.file = file;
        this.format = format;
        this.encoding = encoding;
        this.sink = sink;
        thread = new Thread(this::run, "mobile-audio-record");
        thread.setDaemon(true);
    }

    public Path getFile() {
        return file;
    }

    /**
     * @return the format of the capture when the recording started, which is the file's
     */
    public AudioFormat getFormat() {
        return format;
    }

    public Encoding getEncoding() {
        return encoding;
    }

    /**
     * @return false once the recording ended, by close or by the system
     */
    public boolean isRecording() {
        return recording;
    }

    /**
     * Leaves out the frames from now on until resume. Both take effect within about 20 ms, when the
     * recording's thread next takes frames. The capture and the app's reads go on
     */
    public void pause() {
        // with MobileAudio's lock, so a take leaves out all or none of the frames it read
        synchronized (MobileAudio.LOCK) {
            paused = true;
        }
    }

    public void resume() {
        synchronized (MobileAudio.LOCK) {
            paused = false;
        }
    }

    public boolean isPaused() {
        return paused;
    }

    /**
     * @return [ns] of the frames written, pauses and gaps not counted. 0 for a recording without
     * frames, whose file is a WAV without samples or an empty file of 0 bytes for AAC on Android
     */
    public long getDurationNanos() {
        long written = frames;
        int rate = format.getSampleRate();
        return written / rate * 1_000_000_000L + written % rate * 1_000_000_000L / rate;
    }

    /**
     * @return the frames the recording's ring had no room for, since its thread came too seldom or
     * stalled across a restart
     */
    public long getDroppedFrames() {
        return dropped;
    }

    /**
     * Ends the recording and returns once the file is complete. Does nothing the second time.
     * Called on the recording's own thread, such as from a format listener run on that thread, it
     * returns before the file is complete and does not report a failure
     *
     * @throws MobileServiceException FAILED when writing or completing the file failed, as with a full disk
     */
    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        MobileAudio.end(this);
        if (Thread.currentThread() == thread) {
            return;
        }
        boolean interrupted = false;
        while (thread.isAlive()) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        MobileAudio.releaseRecording(this);
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        if (failure != null) {
            throw new MobileServiceException(Reason.FAILED, file + ": " + failure.getMessage(), failure);
        }
    }

    void start() {
        thread.start();
    }

    // With MobileAudio's lock: the recording took its last frames
    void markEnded() {
        recording = false;
    }

    // With MobileAudio's lock: frames the file ring had no room for
    void setDroppedFrames(long frames) {
        dropped = frames + lost;
    }

    // With MobileAudio's lock: frames of the file ring that its kept ones had no room for
    void addLostFrames(long frames) {
        lost += frames;
    }

    // The recording's thread: takes frames until the recording ended, then completes the file
    private void run() {
        try {
            boolean more;
            do {
                taken.clear();
                more = MobileAudio.take(this, taken);
                taken.flip();
                int count = taken.remaining() / format.getChannels();
                if (count > 0) {
                    sink.write(taken);
                    frames += count;
                }
                if (more) {
                    LockSupport.parkNanos(TAKE_NANOS);
                }
            } while (more);
        } catch (IOException | RuntimeException e) {
            failure = e;
            MobileAudio.end(this);
        } finally {
            try {
                sink.finish();
            } catch (IOException | RuntimeException e) {
                if (failure == null) {
                    failure = e;
                }
            }
            if (closed) {
                MobileAudio.releaseRecording(this);
            }
        }
    }

    private static ShortBuffer createDirectBuffer() {
        return ByteBuffer.allocateDirect(RING_SAMPLES * Short.BYTES).order(ByteOrder.nativeOrder()).asShortBuffer();
    }

    // Samples, as in the rings
    static final int RING_SAMPLES = 65536;
    private static final long TAKE_NANOS = 20_000_000;
    private final Path file;
    private final AudioFormat format;
    private final Encoding encoding;
    private final AudioSink sink;
    private final Thread thread;
    private final ShortBuffer taken = createDirectBuffer();
    // Frames the file ring held when the capture stopped, for the thread to take first
    final ShortBuffer kept = createDirectBuffer();
    private volatile boolean recording = true;
    private volatile boolean paused;
    private volatile long frames;
    private volatile long dropped;
    private long lost;
    private volatile Exception failure;
    private volatile boolean closed;

}
