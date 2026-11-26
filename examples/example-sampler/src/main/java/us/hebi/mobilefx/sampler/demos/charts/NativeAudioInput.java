package us.hebi.mobilefx.sampler.demos.charts;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.UnmanagedMemory;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.VoidPointer;
import org.graalvm.word.WordFactory;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.PermissionStatus;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.TargetDataLine;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;

/**
 * 48 kHz mono float microphone capture with native front/back buffer handoff on Android (AAudio) and iOS
 * (AVAudioEngine), and a desktop JVM fallback using {@code javax.sound.sampled} (or a 48 kHz simulated signal if no
 * microphone is available).
 * <p>
 * The audio callback on a phone writes into a C11 double buffer without touching the isolate or the GC. The FX
 * application thread calls {@link #drain(float[])} once per frame to swap and copy out the samples.
 */
final class NativeAudioInput {

    static final int TARGET_SAMPLE_RATE = 48_000;
    static final int MAX_DRAIN = 16_384;

    private NativeAudioInput() {
    }

    static PermissionStatus checkPermission() {
        return MIC_PERMISSION.check();
    }

    static CompletableFuture<PermissionStatus> requestPermission() {
        return MIC_PERMISSION.request();
    }

    /**
     * Starts 48 kHz capture and returns the actual sample rate (0 if unavailable).
     */
    static int start(int sampleRate) {
        if (isNativeMobile()) {
            ensureNativeBuffer();
            int rate = start0(sampleRate);
            activeRate = rate;
            liveHardware = rate > 0;
            if (rate <= 0) {
                freeNativeBuffer();
            }
            return rate;
        }
        return startDesktop(sampleRate);
    }

    /** Stops the capture, so a paused or hidden page does not use the microphone. */
    static void stop() {
        if (isNativeMobile()) {
            stop0();
            freeNativeBuffer();
        } else {
            stopDesktop();
        }
        activeRate = 0;
    }

    static boolean isRunning() {
        return activeRate > 0;
    }

    static int getSampleRate() {
        return activeRate > 0 ? activeRate : TARGET_SAMPLE_RATE;
    }

    static boolean isLiveHardware() {
        return liveHardware;
    }

    /**
     * Swaps the front/back buffer on the FX application thread and copies new samples into {@code dst}.
     *
     * @return number of samples written to {@code dst}
     */
    static int drain(float[] dst) {
        if (activeRate <= 0 || dst.length == 0) {
            return 0;
        }
        int limit = Math.min(dst.length, MAX_DRAIN);
        if (isNativeMobile()) {
            int n = drain0(nativeDrainMem, limit);
            if (n > 0) {
                nativeDrainFloats.position(0);
                nativeDrainFloats.get(dst, 0, n);
            }
            return n;
        }
        FloatBatch ready = desktopBuffer.swap();
        int n = Math.min(ready.count, limit);
        if (n > 0) {
            System.arraycopy(ready.samples, 0, dst, 0, n);
            ready.count = 0;
        }
        return n;
    }

    // desktop fallback: the javax.sound.sampled microphone, or a simulated 48 kHz signal without one

    private static int startDesktop(int sampleRate) {
        stopDesktop();
        int rate = sampleRate > 0 ? sampleRate : TARGET_SAMPLE_RATE;
        desktopBuffer.swap().count = 0;
        desktopRunning = true;

        TargetDataLine line = openDesktopMic(rate);
        liveHardware = line != null;
        desktopLine = line;
        activeRate = rate;

        Thread thread = new Thread(
                line != null ? () -> desktopMicLoop(line) : () -> desktopSimLoop(rate),
                "mobilefx-audio-capture");
        thread.setDaemon(true);
        desktopThread = thread;
        thread.start();
        return rate;
    }

    private static void stopDesktop() {
        desktopRunning = false;
        TargetDataLine line = desktopLine;
        desktopLine = null;
        if (line != null) {
            try {
                line.stop();
                line.close();
            } catch (Exception ignored) {
            }
        }
        Thread thread = desktopThread;
        desktopThread = null;
        if (thread != null) {
            thread.interrupt();
        }
        desktopBuffer.swap().count = 0;
    }

    private static TargetDataLine openDesktopMic(int rate) {
        try {
            var format = new AudioFormat(rate, 16, 1, true, false);
            if (!AudioSystem.isLineSupported(new javax.sound.sampled.DataLine.Info(TargetDataLine.class, format))) {
                return null;
            }
            TargetDataLine line = AudioSystem.getTargetDataLine(format);
            line.open(format, 4096);
            line.start();
            return line;
        } catch (Exception e) {
            return null;
        }
    }

    private static void desktopMicLoop(TargetDataLine line) {
        byte[] raw = new byte[1024]; // 512 mono 16-bit samples
        while (desktopRunning && !Thread.currentThread().isInterrupted()) {
            int bytes = line.read(raw, 0, raw.length);
            if (bytes <= 0 || !desktopRunning) {
                break;
            }
            int frames = bytes / 2;
            long crit = desktopBuffer.enter();
            try {
                FloatBatch active = desktopBuffer.active();
                int room = MAX_DRAIN - active.count;
                int n = Math.min(frames, room);
                float[] dst = active.samples;
                int offset = active.count;
                for (int i = 0; i < n; i++) {
                    int lo = raw[2 * i] & 0xFF;
                    int hi = raw[2 * i + 1];
                    short pcm = (short) ((hi << 8) | lo);
                    dst[offset + i] = pcm / 32768.0f;
                }
                active.count = offset + n;
            } finally {
                desktopBuffer.exit(crit);
            }
        }
    }

    private static void desktopSimLoop(int rate) {
        long sampleIndex = 0;
        long lastNanos = System.nanoTime();
        while (desktopRunning && !Thread.currentThread().isInterrupted()) {
            LockSupport.parkNanos(5_000_000L);
            if (!desktopRunning) {
                break;
            }
            long now = System.nanoTime();
            double dt = Math.min((now - lastNanos) * 1e-9, 0.05);
            lastNanos = now;
            int n = Math.max(1, Math.min(MAX_DRAIN, (int) Math.round(rate * dt)));

            long crit = desktopBuffer.enter();
            try {
                FloatBatch active = desktopBuffer.active();
                int room = MAX_DRAIN - active.count;
                int count = Math.min(n, room);
                float[] dst = active.samples;
                int offset = active.count;
                for (int i = 0; i < count; i++) {
                    double t = (sampleIndex++) / (double) rate;
                    double env = 0.45 + 0.45 * Math.sin(2.0 * Math.PI * 1.4 * t);
                    double wave = 0.55 * Math.sin(2.0 * Math.PI * 220.0 * t)
                            + 0.25 * Math.sin(2.0 * Math.PI * 440.0 * t + 0.4)
                            + 0.15 * Math.sin(2.0 * Math.PI * 880.0 * t);
                    dst[offset + i] = (float) (env * wave);
                }
                active.count = offset + count;
            } finally {
                desktopBuffer.exit(crit);
            }
        }
    }

    private static void ensureNativeBuffer() {
        if (nativeDrainFloats == null) {
            nativeDrainMem = UnmanagedMemory.malloc(MAX_DRAIN * Float.BYTES);
            ByteBuffer bb = CTypeConversion.asByteBuffer(nativeDrainMem, MAX_DRAIN * Float.BYTES)
                    .order(ByteOrder.nativeOrder());
            nativeDrainFloats = bb.asFloatBuffer();
        }
    }

    private static void freeNativeBuffer() {
        if (nativeDrainFloats != null) {
            nativeDrainFloats = null;
            UnmanagedMemory.free(nativeDrainMem);
            nativeDrainMem = WordFactory.nullPointer();
        }
    }

    private static final class FloatBatch {
        final float[] samples = new float[MAX_DRAIN];
        int count;
    }

    // substituted on Android and iOS

    private static boolean isNativeMobile() {
        return false;
    }

    private static int start0(int sampleRate) {
        return 0;
    }

    private static void stop0() {
    }

    private static int drain0(VoidPointer dst, int maxSamples) {
        return 0;
    }

    private static int iosPermissionStatus0() {
        return PermissionStatus.GRANTED.ordinal();
    }

    private static int iosRequestPermission0(long request) {
        return 1;
    }

    private static final MobilePermission MIC_PERMISSION = createPermission();

    private static MobilePermission createPermission() {
        if (isIos()) {
            return MobilePermission.of(NativeAudioInput::iosPermissionStatus0, NativeAudioInput::iosRequestPermission0);
        }
        return MobilePermission.android("android.permission.RECORD_AUDIO");
    }

    private static boolean isIos() {
        return false;
    }

    private static final PhasedBuffer<FloatBatch> desktopBuffer = new PhasedBuffer<>(FloatBatch::new);
    private static volatile boolean desktopRunning;
    private static volatile Thread desktopThread;
    private static volatile TargetDataLine desktopLine;
    private static volatile int activeRate;
    private static volatile boolean liveHardware;

    private static VoidPointer nativeDrainMem;
    private static FloatBuffer nativeDrainFloats;

}

@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(NativeAudioInput.class)
final class NativeAudioInputSubstitutions {

    @Substitute
    private static boolean isNativeMobile() {
        return true;
    }

    @Substitute
    @CFunction("sampler_audio_start")
    private static native int start0(int sampleRate);

    @Substitute
    @CFunction("sampler_audio_stop")
    private static native void stop0();

    @Substitute
    @CFunction("sampler_audio_drain")
    private static native int drain0(VoidPointer dst, int maxSamples);

}

@Platforms(Platform.IOS.class)
@TargetClass(NativeAudioInput.class)
final class NativeAudioInputIos {

    @Substitute
    private static boolean isIos() {
        return true;
    }

    @Substitute
    @CFunction("sampler_audio_permission_status")
    private static native int iosPermissionStatus0();

    @Substitute
    @CFunction("sampler_audio_request_permission")
    private static native int iosRequestPermission0(long request);

}
