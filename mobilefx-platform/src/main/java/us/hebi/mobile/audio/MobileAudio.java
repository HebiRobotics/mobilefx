package us.hebi.mobile.audio;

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
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.internal.Listeners;

import java.nio.Buffer;
import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;
import java.nio.ShortBuffer;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.LockSupport;

/**
 * The microphone as 16-bit PCM: AAudio on Android, AVAudioEngine on iOS, a TargetDataLine of
 * javax.sound on the desktop. The system's audio thread writes into a native ring without touching
 * the image, and the app drains it with read from a thread of its own, as MobileSensors' samples.
 * The module brings Android's RECORD_AUDIO permission and the microphone's usage description of iOS.
 * <p>
 * Foreground only: Android gives silence in the background and under its microphone switch, without
 * an error. On iOS the app's audio session has the microphone's category, mode and rate only while a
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
     * @return whether there is a microphone to start. Says nothing about the permission
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Whether the microphone may be started, from any thread. BLOCKED on iOS once the user denied
     * it, as iOS asks only once. GRANTED on the desktop, whose system may still ask at the start
     */
    public static PermissionStatus checkPermission() {
        return (MobilePlatform.isIos() ? IOS_MICROPHONE : ANDROID_MICROPHONE).check();
    }

    /**
     * Asks the user for the microphone. The system shows its question only the first time.
     *
     * @return GRANTED, otherwise what checkPermission() answers after the question. Completed
     * already where nobody is asked and on the desktop, otherwise on the host's main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return (MobilePlatform.isIos() ? IOS_MICROPHONE : ANDROID_MICROPHONE).request();
    }

    /**
     * Starts the capture, or starts it again in another format, and empties the ring. iOS gives a
     * mono microphone's samples to both channels of stereo. When the system ends the capture, as
     * with a headset plugged in or out or another route, the next read starts it again in the same
     * format, and the listeners hear when its rate changed or it could not start. An interruption
     * such as a call on iOS usually ends the capture, as the call still holds the microphone at that
     * read, and the app starts it again later.
     *
     * @return the format of the samples, whose rate is the one the system gave, null when no
     * microphone, no permission or another app's capture let it start. Never asks for the permission
     */
    public static AudioFormat start(AudioFormat format) {
        Objects.requireNonNull(format, "format");
        synchronized (LOCK) {
            stop();
            if (MobilePlatform.isMobile() && checkPermission() != PermissionStatus.GRANTED) {
                return null;
            }
            requested = format;
            started = open(format);
            return started;
        }
    }

    /**
     * Stops the capture, does nothing when it is not running. Frames not read are gone
     */
    public static void stop() {
        synchronized (LOCK) {
            if (started != null) {
                stop0();
                started = null;
            }
            requested = null;
        }
    }

    /**
     * @return the format of the running capture, null while stopped
     */
    public static AudioFormat getFormat() {
        return started;
    }

    /**
     * @param listener called with the format when the system changed it, from the read that noticed
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 reading thread
     */
    public static void addListener(FormatListener listener, Executor executor) {
        listeners.add(listener, executor);
    }

    public static void removeListener(FormatListener listener) {
        listeners.remove(listener);
    }

    /**
     * Waits up to the timeout for frames and reads what the ring has, up to the buffer's room, from
     * one thread of the app at a time. The buffer is a direct one in the platform's byte order or one
     * with an array, and its position moves past the frames' samples. Returns 0 at once while stopped.
     *
     * @param timeoutNanos [ns] 0 reads what is there
     * @return the number of frames, 0 when none came before the timeout
     */
    public static int read(ShortBuffer into, long timeoutNanos) {
        if (timeoutNanos < 0) {
            throw new IllegalArgumentException("timeout " + timeoutNanos + " ns");
        }
        if (into.isReadOnly()) {
            throw new ReadOnlyBufferException();
        }
        if (into.isDirect() ? into.order() != ByteOrder.nativeOrder() : !into.hasArray()) {
            throw new IllegalArgumentException("a direct buffer in the platform's byte order or one with an array");
        }
        long start = System.nanoTime();
        while (true) {
            int frames;
            synchronized (LOCK) {
                if (started == null) {
                    return 0;
                }
                if (interrupted0() != 0) {
                    reopen();
                    if (started == null) {
                        return 0;
                    }
                }
                frames = readFrames(into, into.remaining() / started.getChannels());
                into.position(into.position() + frames * started.getChannels());
                if (frames > 0) {
                    readNanos = readNanos0();
                }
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
     * as reads came too seldom. Always 0 on the desktop, whose line does not tell
     */
    public static long getDroppedFrames() {
        synchronized (LOCK) {
            return started == null ? 0 : droppedFrames0();
        }
    }

    // With LOCK: the format the system gave, null when it did not start
    private static AudioFormat open(AudioFormat format) {
        int sampleRate = start0(format.getSampleRate(), format.getChannels(), format.getProcessing().ordinal());
        return sampleRate > 0 ? new AudioFormat(sampleRate, format.getChannels(), format.getProcessing()) : null;
    }

    // With LOCK: the capture again after the system ended it, its listeners told when the format changed
    private static void reopen() {
        AudioFormat before = started;
        stop0();
        AudioFormat now = open(requested);
        started = now;
        if (!Objects.equals(before, now)) {
            listeners.deliver(listener -> listener.onFormat(now));
        }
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

    private MobileAudio() {
    }

    private static final Object LOCK = new Object();
    private static final long POLL_NANOS = 1_000_000;
    private static final MobilePermission ANDROID_MICROPHONE = MobilePermission.android("android.permission.RECORD_AUDIO");
    private static final MobilePermission IOS_MICROPHONE = MobilePermission.of(() -> permission0(), request -> request0(request));
    private static final Listeners<FormatListener> listeners = new Listeners<>();
    private static AudioFormat requested;
    private static volatile AudioFormat started;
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
        MobileNatives.missing();
        return 0;
    }

    private static long readNanos0() {
        return DesktopAudioLine.readNanos();
    }

    private static long droppedFrames0() {
        return 0;
    }

    // Whether the system ended the capture since the start
    private static int interrupted0() {
        return 0;
    }

    // The memory of a direct buffer, freed with the buffer
    private static long address0(ShortBuffer direct) {
        MobileNatives.missing();
        return 0;
    }

    // iOS only: the ordinal of PermissionStatus
    private static int permission0() {
        MobileNatives.missing();
        return PermissionStatus.GRANTED.ordinal();
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows
    private static int request0(long request) {
        MobileNatives.missing();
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
    @CFunction("mobile_audio_interrupted")
    private static native int interrupted0();

    @Substitute
    private static long address0(ShortBuffer direct) {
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
    @CFunction("mobile_audio_request")
    private static native int request0(long request);

}
