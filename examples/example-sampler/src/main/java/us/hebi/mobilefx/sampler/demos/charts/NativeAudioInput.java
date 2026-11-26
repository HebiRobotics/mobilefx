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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.CompletableFuture;

/**
 * 48 kHz mono float microphone capture with native front/back buffer handoff on Android (AAudio) and iOS
 * (AVAudioEngine). The desktop captures nothing.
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

    /** Whether this platform captures audio, the phones only */
    static boolean isSupported() {
        return isNativeMobile();
    }

    /**
     * Starts 48 kHz capture and returns the actual sample rate (0 if unavailable).
     */
    static int start(int sampleRate) {
        if (!isNativeMobile()) {
            return 0;
        }
        ensureNativeBuffer();
        int rate = start0(sampleRate);
        activeRate = rate;
        if (rate <= 0) {
            freeNativeBuffer();
        }
        return rate;
    }

    /** Stops the capture, so a paused or hidden page does not use the microphone. */
    static void stop() {
        if (isNativeMobile()) {
            stop0();
            freeNativeBuffer();
        }
        activeRate = 0;
    }

    static boolean isRunning() {
        return activeRate > 0;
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
        int n = drain0(nativeDrainMem, limit);
        if (n > 0) {
            nativeDrainFloats.position(0);
            nativeDrainFloats.get(dst, 0, n);
        }
        return n;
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

    private static volatile int activeRate;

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
