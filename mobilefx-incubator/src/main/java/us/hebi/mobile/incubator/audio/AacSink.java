package us.hebi.mobile.incubator.audio;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerHolder;
import org.graalvm.nativeimage.c.type.VoidPointer;
import org.graalvm.word.WordFactory;
import us.hebi.mobile.platform.MobileNatives;

import java.io.IOException;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Set;

/**
 * AAC-LC in an MPEG-4 file from the system's encoder: NDK MediaCodec and MediaMuxer on Android, an ExtAudioFile
 * on iOS. Only on the phones. The frames come from a direct buffer
 *
 * @author Florian Enner
 * @since 3 Dec 2026
 */
final class AacSink implements AudioSink {

    /**
     * @return whether AAC-LC supports the rate, as far as both systems' encoders accept it
     */
    static boolean isSupportedRate(int sampleRate) {
        return RATES.contains(sampleRate);
    }

    /**
     * @return [bit/s] 64 kbit/s per channel, two bits per sample below 32 kHz
     */
    static int getBitRate(AudioFormat format) {
        return format.getChannels() * Math.min(64_000, 2 * format.getSampleRate());
    }

    AacSink(Path file, AudioFormat format) throws IOException {
        channels = format.getChannels();
        try (CCharPointerHolder path = CTypeConversion.toCString(file.toString());
             PinnedObject pinned = PinnedObject.create(error)) {
            encoder = open0(path.get(), format.getSampleRate(), channels, getBitRate(format),
                    pinned.addressOfArrayElement(0), error.length).rawValue();
        }
        if (encoder == 0) {
            throw new IOException(readErrorText());
        }
    }

    @Override
    public void write(ShortBuffer frames) throws IOException {
        int count = frames.remaining() / channels;
        VoidPointer samples = WordFactory.pointer(MobileAudio.address0(frames) + (long) frames.position() * Short.BYTES);
        int result;
        try (PinnedObject pinned = PinnedObject.create(error)) {
            result = write0(WordFactory.pointer(encoder), samples, count, pinned.addressOfArrayElement(0), error.length);
        }
        if (result != 0) {
            throw new IOException(readErrorText());
        }
        frames.position(frames.position() + count * channels);
    }

    @Override
    public void finish() throws IOException {
        if (encoder == 0) {
            return;
        }
        int result;
        try (PinnedObject pinned = PinnedObject.create(error)) {
            result = finish0(WordFactory.pointer(encoder), pinned.addressOfArrayElement(0), error.length);
        }
        encoder = 0;
        if (result != 0) {
            throw new IOException(readErrorText());
        }
    }

    private String readErrorText() {
        int length = 0;
        while (length < error.length && error[length] != 0) {
            length++;
        }
        return new String(error, 0, length, StandardCharsets.UTF_8);
    }

    private static final Set<Integer> RATES = Set.of(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000);
    private final int channels;
    // The system's text of the last failure, as a C string
    private final byte[] error = new byte[256];
    private long encoder;

    // ================== NATIVE SECTION ==================
    // The plain Java methods are the desktop's, which has no encoder

    // A new or replaced file, null with the system's text in error when it did not open
    private static VoidPointer open0(CCharPointer path, int sampleRate, int channels, int bitRate, CCharPointer error, int errorSize) {
        MobileNatives.requireLinked();
        return WordFactory.nullPointer();
    }

    // 0, or -1 with the system's text in error
    private static int write0(VoidPointer encoder, VoidPointer samples, int frames, CCharPointer error, int errorSize) {
        MobileNatives.requireLinked();
        return -1;
    }

    // Completes the file and frees the encoder, also after a failed write: 0, or -1 with the system's text in error
    private static int finish0(VoidPointer encoder, CCharPointer error, int errorSize) {
        MobileNatives.requireLinked();
        return -1;
    }

}

// see META-INF/mobile/native/android/mobile_audio_record.c and ios/mobile_audio_record.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(AacSink.class)
final class AacSinkSubstitutions {

    @Substitute
    @CFunction("mobile_audio_aac_open")
    private static native VoidPointer open0(CCharPointer path, int sampleRate, int channels, int bitRate, CCharPointer error, int errorSize);

    @Substitute
    @CFunction("mobile_audio_aac_write")
    private static native int write0(VoidPointer encoder, VoidPointer samples, int frames, CCharPointer error, int errorSize);

    @Substitute
    @CFunction("mobile_audio_aac_finish")
    private static native int finish0(VoidPointer encoder, CCharPointer error, int errorSize);

}
