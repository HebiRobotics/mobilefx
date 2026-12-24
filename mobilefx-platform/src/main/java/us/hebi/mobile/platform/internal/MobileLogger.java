package us.hebi.mobile.platform.internal;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.VoidPointer;
import us.hebi.mobile.platform.MobileNatives;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.ResourceBundle;

/**
 * Writes to logcat on Android and to os_log on iOS. The name of the logger is the tag in logcat and the category in
 * os_log. See MobileLoggerFinder.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class MobileLogger implements System.Logger {

    MobileLogger(String name) {
        this.name = name;
        try (CTypeConversion.CCharPointerHolder chars = MobileNatives.toCString(name)) {
            log = open0(chars.get());
        }
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public boolean isLoggable(Level level) {
        return level != Level.OFF && enabled0(log, level.ordinal()) != 0;
    }

    @Override
    public void log(Level level, ResourceBundle bundle, String msg, Throwable thrown) {
        if (!isLoggable(level)) {
            return;
        }
        String text = localize(bundle, msg);
        if (thrown != null) {
            StringWriter trace = new StringWriter();
            thrown.printStackTrace(new PrintWriter(trace));
            text += "\n" + trace.toString().stripTrailing();
        }
        write(level, text);
    }

    @Override
    public void log(Level level, ResourceBundle bundle, String format, Object... params) {
        if (!isLoggable(level)) {
            return;
        }
        String pattern = localize(bundle, format);
        write(level, params == null || params.length == 0 ? pattern : MessageFormat.format(pattern, params));
    }

    private static String localize(ResourceBundle bundle, String key) {
        return bundle != null && key != null && bundle.containsKey(key) ? bundle.getString(key) : String.valueOf(key);
    }

    private void write(Level level, String text) {
        byte[] chars = text.getBytes(StandardCharsets.UTF_8);
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            int start = 0;
            do {
                int end = findPieceEnd(chars, start, PIECE_BYTES);
                write0(log, level.ordinal(), pinned.addressOfArrayElement(start), end - start);
                start = end < chars.length && chars[end] == '\n' ? end + 1 : end;
            } while (start < chars.length);
        }
    }

    // The end of the piece that begins at start. This is the last line break within capacity bytes, or without one the
    // start of the character that would be split.
    static int findPieceEnd(byte[] chars, int start, int capacity) {
        if (chars.length - start <= capacity) {
            return chars.length;
        }
        int end = start + capacity;
        for (int i = end; i > start; i--) {
            if (chars[i] == '\n') {
                return i;
            }
        }
        while ((chars[end] & 0xC0) == 0x80) {
            end--;
        }
        return end;
    }

    // os_log keeps 1024 bytes of a message and liblog 4068 with the tag, so longer texts go out in pieces
    private static final int PIECE_BYTES = 1000;

    private final String name;
    private final VoidPointer log;

    // ================== NATIVE SECTION ==================

    // The log of the OS with that name, which is never released
    private static VoidPointer open0(CCharPointer name) {
        MobileNatives.requireLinked();
        return null;
    }

    // Whether the log of the OS accepts the ordinal of System.Logger.Level, from any thread
    private static int enabled0(VoidPointer log, int level) {
        MobileNatives.requireLinked();
        return 0;
    }

    // length bytes of UTF-8 as one entry, from any thread
    private static void write0(VoidPointer log, int level, CCharPointer chars, int length) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobile_platform_log.c and ios/mobile_platform_log.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileLogger.class)
final class MobileLoggerSubstitutions {

    @Substitute
    @CFunction("mobile_platform_log_open")
    private static native VoidPointer open0(CCharPointer name);

    @Substitute
    @CFunction("mobile_platform_log_enabled")
    private static native int enabled0(VoidPointer log, int level);

    @Substitute
    @CFunction("mobile_platform_log_write")
    private static native void write0(VoidPointer log, int level, CCharPointer chars, int length);

}
