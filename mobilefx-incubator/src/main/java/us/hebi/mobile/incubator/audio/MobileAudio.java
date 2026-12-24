package us.hebi.mobile.incubator.audio;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.VoidPointer;
import org.graalvm.word.WordFactory;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.internal.Listeners;

import java.io.IOException;
import java.nio.Buffer;
import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;
import java.nio.ShortBuffer;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/**
 * Captures the microphone as 16-bit PCM. The captured samples go into a ring buffer that the app empties with read,
 * which is meant to be called on a separate thread. A running capture can also be recorded to a file.
 * <p>
 * The capture uses AAudio on Android, AVAudioEngine on iOS, and a TargetDataLine of javax.sound on the desktop. On the
 * phones the audio thread of the system writes into a native ring without running any Java code. The module adds the
 * RECORD_AUDIO permission on Android and the usage description of the microphone on iOS.
 * <p>
 * The capture only works in the foreground. Android delivers silence without an error while the app is in the
 * background, or while the system switch for the microphone is off. On iOS the capture changes the category, mode, and
 * rate of the audio session, and restores the settings of the app when it stops.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileAudio {

    public interface FormatListener {

        /**
         * @param format the new format of the capture, null if the system ended the capture and it could not start again
         */
        void onFormat(AudioFormat format);

    }

    /**
     * @return whether there is a microphone to start, regardless of the permission. On Android this only checks for the
     * audio API (AAudio), so it is also true on a device without a microphone
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Whether the app may use the microphone. Can be called from any thread. On iOS this is BLOCKED once the user denied
     * it, since iOS asks only once. On the desktop it is always GRANTED, but the system may still ask when the capture
     * starts.
     */
    public static PermissionStatus checkPermission() {
        return (MobilePlatform.isIos() ? IOS_MICROPHONE : ANDROID_MICROPHONE).check();
    }

    /**
     * Asks the user for the microphone. The system no longer asks once the permission is granted or blocked.
     *
     * @return GRANTED, or the result of checkPermission() after the user answered. The future may already be completed,
     * e.g., if the permission is granted or on the desktop. Otherwise it completes on the main thread of the host
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return (MobilePlatform.isIos() ? IOS_MICROPHONE : ANDROID_MICROPHONE).request();
    }

    /**
     * Starts the capture and empties the ring. If a capture is already running, it is stopped and started again in the
     * new format, which also ends a recording. On iOS a mono microphone provides the same samples for both channels of
     * stereo.
     * <p>
     * The system may end the capture, e.g., when a headset is plugged in or out, or when the audio route changes. The
     * next read or a running recording then starts it again in the same format. The listeners are called if the rate
     * changed or if the capture could not start.
     * <p>
     * An interruption on iOS, such as a call, usually ends the capture, since the call still uses the microphone
     * at the next read. The app then has to start the capture again later.
     *
     * @return the format of the samples with the actual rate of the system. Null if there is no microphone or no
     * permission, or if the capture of another app prevents the start. This never asks for the permission
     */
    public static AudioFormat start(AudioFormat format) {
        Objects.requireNonNull(format, "format");
        synchronized (LOCK) {
            stop();
            if (MobilePlatform.isMobile() && !checkPermission().isGranted()) {
                return null;
            }
            requested = format;
            started = startCapture(format);
            return started;
        }
    }

    /**
     * Stops the capture. Does nothing if it is not running. Frames that have not been read are lost.
     * <p>
     * This also ends a recording. On the phones the file contains all frames captured until now. On the desktop up to
     * about 20 ms at the end can be missing, because the file only contains the frames that the recording thread has
     * already taken.
     */
    public static void stop() {
        synchronized (LOCK) {
            if (started != null) {
                stop0();
                endRecording();
                started = null;
            }
            requested = null;
        }
    }

    /**
     * Records the running capture into a file in the same format. The app can keep reading at the same time. Only one
     * recording can be open at a time.
     * <p>
     * If the system restarts the capture at the same rate, the recording continues in the same file, and the gap is left
     * out. The recording ends if the rate changes, if the restart fails, or if the app calls stop or start.
     *
     * @param file replaced if it exists
     * @return the recording. The app has to close it, even if the system already ended it
     * @throws IllegalStateException  if no capture is running, if the capture changed while the file was being opened,
     *                                or if another recording is open. A recording that was ended by the system counts as
     *                                open until the app closes it
     * @throws MobileServiceException UNAVAILABLE for AAC on the desktop or at a rate that AAC does not support, FAILED
     *                                if the file or the encoder could not be opened
     */
    public static AudioRecording record(Path file, AudioRecording.Encoding encoding) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(encoding, "encoding");
        AudioFormat format;
        synchronized (LOCK) {
            format = getRecordableFormat();
        }
        // an encoder takes tens of ms to open, and reads need not wait for it
        AudioSink sink = openSink(file, format, encoding);
        synchronized (LOCK) {
            try {
                if (!format.equals(getRecordableFormat())) {
                    throw new IllegalStateException("the capture changed to " + started + " while " + file + " opened");
                }
                AudioRecording opened = new AudioRecording(file, format, encoding, sink);
                recordBegin0();
                recording = opened;
                try {
                    opened.start();
                } catch (RuntimeException | Error e) {
                    recordEnd0();
                    recording = null;
                    throw e;
                }
                return opened;
            } catch (RuntimeException | Error e) {
                try {
                    sink.finish();
                } catch (IOException | RuntimeException ignored) {
                    // the first failure is the one to report
                }
                throw e;
            }
        }
    }

    /**
     * @return the format of the running capture, null while stopped
     */
    public static AudioFormat getFormat() {
        return started;
    }

    /**
     * @param listener called with the format when the system changed it. This happens on the reading thread or on the
     *                 thread of the recording, whichever noticed first. The listener may call MobileAudio, since the
     *                 internal lock is not held
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 thread that noticed
     */
    public static void addFormatListener(FormatListener listener, Executor executor) {
        listeners.add(listener, executor);
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeFormatListener(FormatListener listener) {
        listeners.remove(listener);
    }

    /**
     * Waits for frames and reads as many as fit into the buffer. The position of the buffer moves past the samples.
     * Returns immediately if no capture is running. Only one thread may read at a time.
     * <p>
     * The buffer has to be a direct buffer in the byte order of the platform, or a buffer with an array.
     *
     * @param timeout 0 reads what is there
     * @return the number of frames. 0 if there were none before the timeout. -1 if no capture is running, also after the
     * system ended it and it could not start again
     */
    public static int read(ShortBuffer into, long timeout, TimeUnit unit) {
        if (timeout < 0) {
            throw new IllegalArgumentException("timeout " + timeout + " " + unit);
        }
        long timeoutNanos = unit.toNanos(timeout);
        if (into.isReadOnly()) {
            throw new ReadOnlyBufferException();
        }
        if (into.isDirect() ? into.order() != ByteOrder.nativeOrder() : !into.hasArray()) {
            throw new IllegalArgumentException("a direct buffer in the platform's byte order or one with an array");
        }
        long start = System.nanoTime();
        while (true) {
            int frames = 0;
            boolean changed = false;
            AudioFormat now;
            synchronized (LOCK) {
                if (started == null) {
                    return -1;
                }
                if (interrupted0() != 0) {
                    changed = restartCapture();
                }
                now = started;
                if (now != null) {
                    frames = readFrames(into, into.remaining() / now.getChannels());
                    into.position(into.position() + frames * now.getChannels());
                    if (frames > 0) {
                        readNanos = readNanos0();
                    }
                }
            }
            if (changed) {
                notifyFormatListeners(now);
            }
            if (now == null) {
                return -1;
            }
            long left = timeoutNanos - (System.nanoTime() - start);
            if (frames > 0 || left <= 0) {
                return frames;
            }
            LockSupport.parkNanos(Math.min(left, POLL_NANOS));
        }
    }

    /**
     * @return [ns] the capture time of the first frame of the last read that returned frames, on the clock of
     * MobilePlatform.clockNanos(). Accurate to about 10 ms (one buffer of the system) if no frames were dropped
     */
    public static long getReadNanos() {
        return readNanos;
    }

    /**
     * @return the number of frames that were lost because the ring was full, since the app did not read often enough.
     * The count starts at 0 whenever the capture starts, also after a restart by the system. Always 0 on the desktop,
     * because the line does not report lost frames
     */
    public static long getDroppedFrames() {
        synchronized (LOCK) {
            return started == null ? 0 : droppedFrames0();
        }
    }

    // With LOCK: the format of the running capture. Fails if another recording is open
    private static AudioFormat getRecordableFormat() {
        if (started == null) {
            throw new IllegalStateException("no capture running");
        }
        if (recording != null) {
            throw new IllegalStateException("another recording is open: " + recording.getFile());
        }
        return started;
    }

    // Opens the file of a recording, on the thread that called record
    private static AudioSink openSink(Path file, AudioFormat format, AudioRecording.Encoding encoding) {
        if (encoding == AudioRecording.Encoding.AAC && !MobilePlatform.isMobile()) {
            throw new MobileServiceException(Reason.UNAVAILABLE, "the desktop has no AAC encoder");
        }
        if (encoding == AudioRecording.Encoding.AAC && !AacSink.isSupportedRate(format.getSampleRate())) {
            throw new MobileServiceException(Reason.UNAVAILABLE, "AAC has no rate of " + format.getSampleRate() + " Hz");
        }
        try {
            return encoding == AudioRecording.Encoding.AAC ? new AacSink(file, format) : new WavSink(file, format);
        } catch (IOException e) {
            throw new MobileServiceException(Reason.FAILED, file + ": " + e.getMessage(), e);
        }
    }

    // Called on the thread of the recording. Reads frames into the buffer, and returns false if these were the last ones
    static boolean take(AudioRecording taking, ShortBuffer into) {
        boolean changed = false;
        AudioFormat now = null;
        boolean more;
        synchronized (LOCK) {
            if (taking == recording && taking.isRecording() && interrupted0() != 0) {
                changed = restartCapture();
                now = started;
            }
            taking.kept.flip();
            into.put(taking.kept);
            taking.kept.clear();
            more = taking.isRecording();
            if (more) {
                int channels = taking.getFormat().getChannels();
                int frames = readRecorded(into, into.remaining() / channels, channels);
                into.position(into.position() + frames * channels);
                taking.setDroppedFrames(recordDropped0());
            }
            if (taking.isPaused()) {
                into.clear().limit(0);
            }
        }
        if (changed) {
            notifyFormatListeners(now);
        }
        return more;
    }

    // Called by close or after a failed write. The recording ends with all frames captured until now
    static void end(AudioRecording ending) {
        synchronized (LOCK) {
            if (ending == recording) {
                endRecording();
            }
        }
    }

    // Called once a recording is closed and its thread is done, so that another recording may start
    static void releaseRecording(AudioRecording closing) {
        synchronized (LOCK) {
            if (closing == recording) {
                recording = null;
            }
        }
    }

    // With LOCK: moves the contents of the file ring into the kept frames, and then ends the recording
    private static void endRecording() {
        if (recording != null && recording.isRecording()) {
            recordEnd0();
            keepRecorded();
            recording.markEnded();
        }
    }

    // With LOCK, after the audio thread stopped or no longer fills the file ring. Moves the contents of the file ring
    // into the kept frames of the recording, before a start empties the ring. If the thread of the recording is stalled
    // across several restarts, the frames that do not fit are dropped
    private static void keepRecorded() {
        if (recording != null && recording.isRecording()) {
            ShortBuffer kept = recording.kept;
            int channels = recording.getFormat().getChannels();
            int frames = readRecorded(kept, kept.remaining() / channels, channels);
            kept.position(kept.position() + frames * channels);
            recording.addLostFrames(recordSkip0());
            recording.setDroppedFrames(recordDropped0());
        }
    }

    // With LOCK: the format the system gave, null when it did not start
    private static AudioFormat startCapture(AudioFormat format) {
        int sampleRate = start0(format.getSampleRate(), format.getChannels(), format.getProcessing().ordinal());
        return sampleRate > 0 ? new AudioFormat(sampleRate, format.getChannels(), format.getProcessing()) : null;
    }

    // With LOCK: starts the capture again after the system ended it. Returns true if the format changed, and the caller
    // then notifies the listeners outside of LOCK. A recording continues in the same format and ends in another
    static boolean restartCapture() {
        AudioFormat before = started;
        stop0();
        keepRecorded();
        AudioFormat now = startCapture(requested);
        started = now;
        if (recording != null && recording.isRecording() && !recording.getFormat().equals(now)) {
            recordEnd0();
            recording.markEnded();
        }
        return !Objects.equals(before, now);
    }

    // Without LOCK, so a listener may call into MobileAudio and close a recording
    private static void notifyFormatListeners(AudioFormat now) {
        listeners.deliver(listener -> listener.onFormat(now));
    }

    // With LOCK: reads up to this number of frames into the buffer, without moving the position
    private static int readFrames(ShortBuffer into, int frames) {
        if (frames == 0) {
            return 0;
        }
        if (!MobilePlatform.isMobile()) {
            return DesktopAudioLine.read(into, frames, started.getChannels());
        }
        if (into.isDirect()) {
            return read0(WordFactory.pointer(address0(into) + (long) into.position() * Short.BYTES), frames);
        }
        try (PinnedObject pinned = PinnedObject.create(into.array())) {
            return read0(pinned.addressOfArrayElement(into.arrayOffset() + into.position()), frames);
        }
    }

    // With LOCK: reads up to this number of frames from the file ring into a direct buffer, without moving the position
    private static int readRecorded(ShortBuffer into, int frames, int channels) {
        if (frames == 0) {
            return 0;
        }
        if (!MobilePlatform.isMobile()) {
            return DesktopAudioLine.recordRead(into, frames, channels);
        }
        return recordRead0(WordFactory.pointer(address0(into) + (long) into.position() * Short.BYTES), frames);
    }

    private MobileAudio() {
    }

    static final Object LOCK = new Object();
    private static final long POLL_NANOS = 1_000_000;
    private static final MobilePermission ANDROID_MICROPHONE = MobilePermission.ofAndroid("android.permission.RECORD_AUDIO");
    private static final MobilePermission IOS_MICROPHONE = MobilePermission.of(() -> permission0(), request -> request0(request));
    private static final Listeners<FormatListener> listeners = new Listeners<>();
    private static AudioFormat requested;
    private static volatile AudioFormat started;
    private static AudioRecording recording;
    private static volatile long readNanos;

    // ================== NATIVE SECTION ==================
    // The plain Java methods are for the desktop

    private static int isAvailable0() {
        return DesktopAudioLine.isAvailable() ? 1 : 0;
    }

    // The actual sample rate, 0 when it did not start. processing is the ordinal of AudioFormat.Processing
    private static int start0(int sampleRate, int channels, int processing) {
        return DesktopAudioLine.start(sampleRate, channels);
    }

    private static void stop0() {
        DesktopAudioLine.stop();
    }

    // Copies up to frames out of the ring and returns their number
    private static int read0(VoidPointer samples, int frames) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static long readNanos0() {
        return DesktopAudioLine.getReadNanos();
    }

    private static long droppedFrames0() {
        return 0;
    }

    // Whether the system ended the capture since the start
    private static int interrupted0() {
        return DesktopAudioLine.interrupted ? 1 : 0;
    }

    // Empties the file ring. The audio thread then fills it in addition to the stream ring
    private static void recordBegin0() {
        DesktopAudioLine.recordBegin();
    }

    // The audio thread no longer fills the file ring, which keeps its frames until the next start
    private static void recordEnd0() {
        DesktopAudioLine.recordEnd();
    }

    // Copies up to frames out of the file ring and returns their number
    private static int recordRead0(VoidPointer samples, int frames) {
        MobileNatives.requireLinked();
        return 0;
    }

    // The frames the file ring had no room for since recordBegin0. Always 0 on the desktop
    private static long recordDropped0() {
        return 0;
    }

    // Empties the file ring and returns the frames it held. Always 0 on the desktop, whose line keeps them for read
    private static long recordSkip0() {
        return 0;
    }

    // The memory of a direct buffer, freed with the buffer
    static long address0(ShortBuffer direct) {
        MobileNatives.requireLinked();
        return 0;
    }

    // iOS only: the ordinal of PermissionStatus
    private static int permission0() {
        MobileNatives.requireLinked();
        return PermissionStatus.GRANTED.ordinal();
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows
    private static int request0(long request) {
        MobileNatives.requireLinked();
        return 1;
    }

}

// see META-INF/mobile/native/common/mobile_audio_ring.c, android/mobile_audio.c and ios/mobile_audio.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileAudio.class)
final class MobileAudioSubstitutions {

    @Substitute
    @CFunction("mobile_audio_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_audio_start")
    private static native int start0(int sampleRate, int channels, int processing);

    @Substitute
    @CFunction("mobile_audio_stop")
    private static native void stop0();

    @Substitute
    @CFunction("mobile_audio_read")
    private static native int read0(VoidPointer samples, int frames);

    @Substitute
    @CFunction("mobile_audio_read_nanos")
    private static native long readNanos0();

    @Substitute
    @CFunction("mobile_audio_dropped_frames")
    private static native long droppedFrames0();

    @Substitute
    @CFunction("mobile_audio_is_interrupted")
    private static native int interrupted0();

    @Substitute
    @CFunction("mobile_audio_record_begin")
    private static native void recordBegin0();

    @Substitute
    @CFunction("mobile_audio_record_end")
    private static native void recordEnd0();

    @Substitute
    @CFunction("mobile_audio_record_read")
    private static native int recordRead0(VoidPointer samples, int frames);

    @Substitute
    @CFunction("mobile_audio_record_dropped")
    private static native long recordDropped0();

    @Substitute
    @CFunction("mobile_audio_record_discard")
    private static native long recordSkip0();

    @Substitute
    static long address0(ShortBuffer direct) {
        return ((Target_java_nio_Buffer_Audio) (Object) direct).address;
    }

}

// The JDK keeps the address of a direct buffer private. MobileSensors reads it the same way
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(Buffer.class)
final class Target_java_nio_Buffer_Audio {

    @Alias
    long address;

}

// see META-INF/mobile/native/ios/mobile_audio.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileAudio.class)
final class MobileAudioIos {

    @Substitute
    @CFunction("mobile_audio_permission")
    private static native int permission0();

    @Substitute
    @CFunction("mobile_audio_request_permission")
    private static native int request0(long request);

}
