package us.hebi.mobile.incubator.audio;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerHolder;
import us.hebi.mobile.platform.MobilePlatform;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;

/**
 * A short sound effect, like JavaFX's AudioClip. Each play starts a new voice, so a sound can overlap itself.
 * The sound is kept in memory as a whole. There is no pause, seek, position, duration, or end callback. Longer
 * audio is played by us.hebi.mobilefx.media.MediaPlayer in mobilefx-host.
 * <p>
 * All voices stop when the app goes to the background. On the phones all clips share 16 voices. When all voices
 * are in use, a new play stops the voice with the lowest priority. If several have that priority, it stops the
 * oldest one. All methods can be called from any thread.
 * <p>
 * Android: the rate is limited to 0.5..2. SoundPool keeps at most 1 MB of decoded audio per sound, about 5.6 s at
 * 44.1 kHz stereo, and drops the rest. Pan works like balance.
 * <p>
 * iOS: the rate is limited to 0.25..4. Balance works like pan. The sounds are silenced by the silent switch and mix
 * with audio from other apps (the Ambient session category), unless the audio session already has another category.
 * <p>
 * Desktop: the sounds play through JavaFX's AudioClip, which needs javafx-media on the class path.
 *
 * @author Florian Enner
 * @since 9 Dec 2026
 */
public final class SoundClip implements AutoCloseable {

    /** A cycle count that plays until stop */
    public static final int INDEFINITE = -1;

    /**
     * Loads the sound and returns when it is ready to play.
     *
     * @throws IOException if the source cannot be opened or decoded
     */
    public static SoundClip load(URL source) throws IOException {
        Objects.requireNonNull(source, "source");
        addAppStateListenerOnce();
        SoundClip clip = new SoundClip(load0(source));
        open.add(clip);
        return clip;
    }

    /**
     * Loads the sound on another thread.
     *
     * @return the clip, or the IOException thrown by load
     */
    public static CompletableFuture<SoundClip> loadAsync(URL source) {
        Objects.requireNonNull(source, "source");
        CompletableFuture<SoundClip> loaded = new CompletableFuture<>();
        ForkJoinPool.commonPool().execute(() -> {
            try {
                loaded.complete(load(source));
            } catch (IOException | RuntimeException | Error e) {
                loaded.completeExceptionally(e);
            }
        });
        return loaded;
    }

    /** Starts a new voice with the settings of the clip and returns immediately */
    public void play() {
        play(volume);
    }

    /** Starts a new voice with this volume and the other settings of the clip */
    public void play(double volume) {
        play(volume, balance, rate, pan, priority);
    }

    /** Starts a new voice with these values and the cycle count of the clip. Values outside the range are clamped. */
    public synchronized void play(double volume, double balance, double rate, double pan, int priority) {
        if (closed) {
            return;
        }
        int cycles = cycleCount == INDEFINITE ? INDEFINITE : Math.max(1, cycleCount);
        play0(sound, clamp(volume, 0, 1), clamp(balance, -1, 1), clamp(rate, 0.125, 8), clamp(pan, -1, 1), cycles, priority);
    }

    /** Stops all voices of this clip */
    public synchronized void stop() {
        if (!closed) {
            stop0(sound);
        }
    }

    /**
     * @return whether a voice of this clip is playing, false after close
     */
    public synchronized boolean isPlaying() {
        return !closed && isPlaying0(sound) != 0;
    }

    /** Stops all voices and frees the sound. Further calls do nothing. */
    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            open.remove(this);
            close0(sound);
        }
    }

    public double getVolume() {
        return volume;
    }

    /** 0..1, default 1 */
    public void setVolume(double volume) {
        this.volume = volume;
    }

    public double getBalance() {
        return balance;
    }

    /** -1 (left)..1 (right), default 0 */
    public void setBalance(double balance) {
        this.balance = balance;
    }

    public double getRate() {
        return rate;
    }

    /** 0.125..8, default 1. A higher rate plays faster and at a higher pitch. */
    public void setRate(double rate) {
        this.rate = rate;
    }

    public double getPan() {
        return pan;
    }

    /** -1 (left)..1 (right), default 0 */
    public void setPan(double pan) {
        this.pan = pan;
    }

    public int getPriority() {
        return priority;
    }

    /** Default 0. When all voices are in use, voices with a higher priority keep playing. */
    public void setPriority(int priority) {
        this.priority = priority;
    }

    public int getCycleCount() {
        return cycleCount;
    }

    /** Default 1. INDEFINITE loops until stop, and values below 1 play once. */
    public void setCycleCount(int cycleCount) {
        this.cycleCount = cycleCount;
    }

    // Called on the thread of the platform. Stops all open clips when the app goes to the background
    static void onAppState(MobilePlatform.AppState state) {
        if (state == MobilePlatform.AppState.BACKGROUND) {
            open.forEach(SoundClip::stop);
        }
    }

    private static void addAppStateListenerOnce() {
        synchronized (open) {
            if (!listening) {
                MobilePlatform.addAppStateListener(SoundClip::onAppState, Runnable::run);
                listening = true;
            }
        }
    }

    // SoundPool only has a left and a right volume, so pan works like a second balance
    static double computeLeftGain(double volume, double balance, double pan) {
        return volume * (1 - Math.max(0, balance)) * (1 - Math.max(0, pan));
    }

    static double computeRightGain(double volume, double balance, double pan) {
        return volume * (1 + Math.min(0, balance)) * (1 + Math.min(0, pan));
    }

    // AVAudioEngine only has a pan, so balance is added to it
    static double computePan(double balance, double pan) {
        return clamp(pan + balance, -1, 1);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private SoundClip(long sound) {
        this.sound = sound;
    }

    private static final Set<SoundClip> open = ConcurrentHashMap.newKeySet();
    private static boolean listening;
    private final long sound;
    private boolean closed;
    private volatile double volume = 1;
    private volatile double balance;
    private volatile double rate = 1;
    private volatile double pan;
    private volatile int priority;
    private volatile int cycleCount = 1;

    // ================== NATIVE SECTION ==================
    // The plain Java methods are for the desktop

    // Returns a handle of the loaded sound. IOException if the source cannot be opened or decoded
    private static long load0(URL source) throws IOException {
        return DesktopSoundClip.load(source);
    }

    // The values are already clamped to the ranges of AudioClip. cycleCount is INDEFINITE or at least 1
    private static void play0(long sound, double volume, double balance, double rate, double pan, int cycleCount, int priority) {
        DesktopSoundClip.play(sound, volume, balance, rate, pan, cycleCount, priority);
    }

    private static void stop0(long sound) {
        DesktopSoundClip.stop(sound);
    }

    private static int isPlaying0(long sound) {
        return DesktopSoundClip.isPlaying(sound) ? 1 : 0;
    }

    private static void close0(long sound) {
        DesktopSoundClip.close(sound);
    }

}

// see META-INF/mobile/native/android/mobile_sound_clip.c
@Platforms(Platform.ANDROID.class)
@TargetClass(SoundClip.class)
final class SoundClipAndroid {

    @Substitute
    private static long load0(URL source) throws IOException {
        Path file = SoundClipCache.toFile(source, MobilePlatform.getCacheDirectory());
        int sound;
        try (CCharPointerHolder path = CTypeConversion.toCString(file.toString())) {
            sound = SoundClipAndroidNatives.load(path.get());
        }
        if (sound == 0) {
            throw new IOException(source + " did not decode");
        }
        return sound;
    }

    @Substitute
    private static void play0(long sound, double volume, double balance, double rate, double pan, int cycleCount, int priority) {
        SoundClipAndroidNatives.play((int) sound, SoundClip.computeLeftGain(volume, balance, pan), SoundClip.computeRightGain(volume, balance, pan),
                priority, cycleCount == SoundClip.INDEFINITE ? -1 : cycleCount - 1, Math.max(0.5, Math.min(2, rate)));
    }

    @Substitute
    private static void stop0(long sound) {
        SoundClipAndroidNatives.stop((int) sound);
    }

    @Substitute
    private static int isPlaying0(long sound) {
        return SoundClipAndroidNatives.isPlaying((int) sound);
    }

    @Substitute
    private static void close0(long sound) {
        SoundClipAndroidNatives.unload((int) sound);
    }

}

// see META-INF/mobile/native/android/mobile_sound_clip.c
@Platforms(Platform.ANDROID.class)
final class SoundClipAndroidNatives {

    // Returns 0 if the sound could not be decoded
    @CFunction("mobile_sound_clip_load")
    static native int load(CCharPointer path);

    // A loop of -1 plays until stop. rate is 0.5..2
    @CFunction("mobile_sound_clip_play")
    static native void play(int sound, double left, double right, int priority, int loop, double rate);

    @CFunction("mobile_sound_clip_stop")
    static native void stop(int sound);

    @CFunction("mobile_sound_clip_is_playing")
    static native int isPlaying(int sound);

    @CFunction("mobile_sound_clip_unload")
    static native void unload(int sound);

    private SoundClipAndroidNatives() {
    }

}

// see META-INF/mobile/native/ios/mobile_sound_clip.m
@Platforms(Platform.IOS.class)
@TargetClass(SoundClip.class)
final class SoundClipIos {

    @Substitute
    private static long load0(URL source) throws IOException {
        Path file = SoundClipCache.toFile(source, MobilePlatform.getCacheDirectory());
        int sound;
        try (CCharPointerHolder path = CTypeConversion.toCString(file.toString())) {
            sound = SoundClipIosNatives.load(path.get());
        }
        if (sound == 0) {
            throw new IOException(source + " did not decode");
        }
        return sound;
    }

    @Substitute
    private static void play0(long sound, double volume, double balance, double rate, double pan, int cycleCount, int priority) {
        SoundClipIosNatives.play((int) sound, volume, SoundClip.computePan(balance, pan), Math.max(0.25, Math.min(4, rate)),
                cycleCount == SoundClip.INDEFINITE ? -1 : cycleCount - 1, priority);
    }

    @Substitute
    private static void stop0(long sound) {
        SoundClipIosNatives.stop((int) sound);
    }

    @Substitute
    private static int isPlaying0(long sound) {
        return SoundClipIosNatives.isPlaying((int) sound);
    }

    @Substitute
    private static void close0(long sound) {
        SoundClipIosNatives.unload((int) sound);
    }

}

// see META-INF/mobile/native/ios/mobile_sound_clip.m
@Platforms(Platform.IOS.class)
final class SoundClipIosNatives {

    // Returns 0 if the sound could not be decoded
    @CFunction("mobile_sound_clip_load")
    static native int load(CCharPointer path);

    // loops of -1 plays until stop. rate is 0.25..4
    @CFunction("mobile_sound_clip_play")
    static native void play(int sound, double volume, double pan, double rate, int loops, int priority);

    @CFunction("mobile_sound_clip_stop")
    static native void stop(int sound);

    @CFunction("mobile_sound_clip_is_playing")
    static native int isPlaying(int sound);

    @CFunction("mobile_sound_clip_unload")
    static native void unload(int sound);

    private SoundClipIosNatives() {
    }

}
