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
 * Records the running capture into a file, see MobileAudio.record. The app can keep reading the capture at the same
 * time, since a separate thread takes the frames about every 20 ms and writes them.
 * <p>
 * The recording ends when the app closes it, or calls stop or start of MobileAudio. It also ends if the system
 * restarted the capture at another rate, or if the capture could not start again. The file is then complete up to that
 * point. If the capture restarts at the same rate, the recording continues in the same file, and the gap is left out.
 *
 * @author Florian Enner
 * @since 3 Dec 2026
 */
public final class AudioRecording implements AutoCloseable {

    /** The file format of the recording */
    public enum Encoding {
        /** 16-bit PCM in a RIFF WAVE file, lossless */
        WAV,
        /** AAC-LC in an MPEG-4 file (.m4a). UNAVAILABLE on the desktop. */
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
     * @return the format of the file, which is the format of the capture when the recording started
     */
    public AudioFormat getFormat() {
        return format;
    }

    public Encoding getEncoding() {
        return encoding;
    }

    /**
     * @return false once the recording ended for any reason, such as close, the end of the capture, or a failed write
     */
    public boolean isRecording() {
        return recording;
    }

    /**
     * Leaves out all frames until resume is called. Both calls take effect within about 20 ms, when the thread of the
     * recording takes the next frames. The capture continues, and the app can keep reading.
     */
    public void pause() {
        // with the lock of MobileAudio, so that take leaves out all or none of the frames it read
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
     * @return [ns] the duration of the written frames, without pauses and gaps. 0 for a recording without frames. The
     * file is then a WAV without samples, or an empty file of 0 bytes for AAC on Android
     */
    public long getDurationNanos() {
        long written = frames;
        int rate = format.getSampleRate();
        return written / rate * 1_000_000_000L + written % rate * 1_000_000_000L / rate;
    }

    /**
     * @return the number of frames that are missing in the file because the ring of the recording was full. This
     * happens if the thread of the recording is too slow, or if it is stalled across a restart
     */
    public long getDroppedFrames() {
        return dropped;
    }

    /**
     * Ends the recording and returns once the file is complete. Further calls do nothing.
     * <p>
     * A format listener may run on the thread of the recording. If it calls this method there, the method returns
     * before the file is complete and does not report a failure.
     *
     * @throws MobileServiceException FAILED if writing or completing the file failed, e.g., because the disk is full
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

    // With the lock of MobileAudio, after the last frames were taken
    void markEnded() {
        recording = false;
    }

    // With the lock of MobileAudio: the frames that did not fit into the file ring
    void setDroppedFrames(long frames) {
        dropped = frames + lost;
    }

    // With the lock of MobileAudio: the frames of the file ring that did not fit into the kept frames
    void addLostFrames(long frames) {
        lost += frames;
    }

    // The thread of the recording. Takes frames until the recording ended, and then completes the file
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

    // Number of samples, the same as in the rings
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
