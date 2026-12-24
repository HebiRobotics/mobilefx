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
 * The microphone as 16-bit PCM: AAudio on Android, AVAudioEngine on iOS, and a TargetDataLine of
 * javax.sound on the desktop. The system's audio thread writes into a native ring without touching
 * the image, and the app drains it with read from a thread of its own, as with MobileSensors' samples.
 * The module adds Android's RECORD_AUDIO permission and the microphone's usage description of iOS.
 * <p>
 * Foreground only: Android delivers silence in the background and under its microphone switch, without
 * an error. On iOS the app's audio session has the microphone's category, mode, and rate only while a
 * capture runs, and gets the app's own back at the stop.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileAudio {

    public interface FormatListener {

        /**
         * @param format the capture's new format, null when the system ended it and it could not start again
         */
        void onFormat(AudioFormat format);

    }

    /**
     * @return whether there is a microphone to start, regardless of the permission
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Whether the microphone may be started, from any thread. BLOCKED on iOS once the user denied
     * it, since iOS asks only once. GRANTED on the desktop, whose system may still ask at the start
     */
    public static PermissionStatus checkPermission() {
        return (MobilePlatform.isIos() ? IOS_MICROPHONE : ANDROID_MICROPHONE).check();
    }

    /**
     * Asks the user for the microphone. The system shows its question only the first time.
     *
     * @return GRANTED, otherwise what checkPermission() returns after the question. Already
     * completed when the user is not asked and on the desktop, otherwise completed on the host's
     * main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return (MobilePlatform.isIos() ? IOS_MICROPHONE : ANDROID_MICROPHONE).request();
    }

    /**
     * Starts the capture, or starts it again in another format, and empties the ring. iOS puts a
     * mono microphone's samples into both channels of stereo. When the system ends the capture,
     * such as when a headset is plugged in or out or the route changes, the next read starts it
     * again in the same format. The listeners are told when the capture's rate changed or the
     * capture could not start. An interruption such as a call on iOS usually ends the capture,
     * since the call still holds the microphone at that read, and the app starts it again later.
     * Ends a recording.
     *
     * @return the format of the samples, with the rate the system gave, null when there is no
     * microphone or permission, or another app's capture prevents the start. Never asks for the permission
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
     * Stops the capture. Does nothing when it is not running. Frames not read are lost. On the phones a
     * recording ends with all frames captured until now. On the desktop the recording ends with the
     * frames that its own thread took, up to about 20 ms less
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
     * Records the running capture into a file in its format, while reads go on. After a restart by
     * the system at the same rate, the recording continues in the same file without the gap. Another
     * rate or a failed restart ends the recording, as stop and start do. One recording at a time.
     *
     * @param file replaced when it exists
     * @return the recording, which the app closes, also after the system ended it
     * @throws IllegalStateException without a running capture, while another recording is open (also
     *                               one ended by the system and not closed yet by the app), or when the
     *                               capture changed while the file opened
     * @throws MobileServiceException UNAVAILABLE for AAC on the desktop or at a rate AAC does not
     *                                support, FAILED when the file or the encoder did not open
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
     * @param listener called with the format when the system changed it, from the read or the
     *                 recording's thread, whichever noticed first, outside MobileAudio's lock
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 thread that noticed
     */
    public static void addFormatListener(FormatListener listener, Executor executor) {
        listeners.add(listener, executor);
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeFormatListener(FormatListener listener) {
        listeners.remove(listener);
    }

    /**
     * Waits up to the timeout for frames and reads what the ring has, up to the buffer's room, from
     * one thread of the app at a time. The buffer is a direct one in the platform's byte order or one
     * with an array, and its position moves past the frames' samples. Returns at once while stopped.
     *
     * @param timeout 0 reads what is there
     * @return the number of frames, 0 when none came before the timeout, -1 while no capture runs, also
     * once the system ended it and it could not start again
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
     * @return [ns] the capture time of the first frame of the last read that returned frames, on
     * MobilePlatform.clockNanos(). Exact to a system buffer, about 10 ms, while no frames were dropped
     */
    public static long getReadNanos() {
        return readNanos;
    }

    /**
     * @return the frames since the start, or the system's restart, that the ring had no room for,
     * since reads came too seldom. Always 0 on the desktop, whose line does not report them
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

    // The sink of a recording, on the caller's thread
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

    // The recording's thread: its frames into the buffer, false once it ended and these were its last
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

    // A recording's close or failed write: it ends with all frames captured until now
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

    // With LOCK: the recording ends after the contents of the file ring went into its kept frames
    private static void endRecording() {
        if (recording != null && recording.isRecording()) {
            recordEnd0();
            keepRecorded();
            recording.markEnded();
        }
    }

    // With LOCK, after the audio thread stopped or no longer fills the file ring: moves its frames into the
    // recording's kept ones before a start empties the ring. Frames that do not fit, with the thread stalled across
    // restarts, are dropped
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

    // With LOCK: up to frames into the buffer at its position without moving it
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

    // With LOCK: up to frames of the file ring into a direct buffer at its position without moving it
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
    // The plain Java methods are the desktop's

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

    // Empties the file ring and has the audio thread fill it beside the stream's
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

// The JDK keeps a direct buffer's address private, as in MobileSensors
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
