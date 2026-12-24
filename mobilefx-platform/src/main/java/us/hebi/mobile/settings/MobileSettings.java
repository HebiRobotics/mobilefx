package us.hebi.mobile.settings;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Settings as NSUserDefaults on iOS and SharedPreferences on Android: small typed values that
 * outlive the process, from any thread. A put shows in the next get at once. The system writes it to
 * disk soon after, and flush writes it now. On the desktop a properties file in MobilePlatform's support
 * directory.
 * <p>
 * A get of a key that holds another type returns the default. Ints and longs are one integer type,
 * and getInt returns the default for a value outside an int's range. Android has no double, so on Android a
 * double is kept as its decimal text. getString reads that as well, and getDouble reads it from any key. On iOS
 * the gets see NSUserDefaults' search list, the global domain's AppleLanguages for example, while getKeys
 * lists only the app's own keys. Android's file is the app's default one, named after the package plus
 * "_preferences".
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public final class MobileSettings {

    public static String getString(String key, String defaultValue) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            return getDesktop().getString(key, defaultValue);
        }
        byte[] value;
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            value = MobileNatives.toJavaBytes(256, (chars, capacity) -> getString0(keyChars.get(), chars, capacity));
        }
        return value == null ? defaultValue : new String(value, StandardCharsets.UTF_8);
    }

    public static boolean getBoolean(String key, boolean defaultValue) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            return getDesktop().getBoolean(key, defaultValue);
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            return kind0(keyChars.get()) == BOOLEAN ? getBoolean0(keyChars.get()) != 0 : defaultValue;
        }
    }

    /**
     * @return the default also for an integer outside an int's range
     */
    public static int getInt(String key, int defaultValue) {
        long value = getLong(key, Long.MIN_VALUE);
        return value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE ? (int) value : defaultValue;
    }

    public static long getLong(String key, long defaultValue) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            return getDesktop().getLong(key, defaultValue);
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            return kind0(keyChars.get()) == LONG ? getLong0(keyChars.get()) : defaultValue;
        }
    }

    /**
     * @return also a string that parses as a double, which is how Android keeps one
     */
    public static double getDouble(String key, double defaultValue) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            return getDesktop().getDouble(key, defaultValue);
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            int kind = kind0(keyChars.get());
            if (kind == DOUBLE) {
                return getDouble0(keyChars.get());
            }
            if (kind != STRING) {
                return defaultValue;
            }
        }
        return parseDouble(getString(key, null), defaultValue);
    }

    public static void putString(String key, String value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        if (isDesktop()) {
            getDesktop().put(key, value);
            return;
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key);
             CTypeConversion.CCharPointerHolder valueChars = MobileNatives.toCString(value)) {
            putString0(keyChars.get(), valueChars.get());
        }
    }

    public static void putBoolean(String key, boolean value) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            getDesktop().put(key, value);
            return;
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            putBoolean0(keyChars.get(), value ? 1 : 0);
        }
    }

    public static void putInt(String key, int value) {
        putLong(key, value);
    }

    public static void putLong(String key, long value) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            getDesktop().put(key, value);
            return;
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            putLong0(keyChars.get(), value);
        }
    }

    public static void putDouble(String key, double value) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            getDesktop().put(key, value);
            return;
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            putDouble0(keyChars.get(), value);
        }
    }

    /**
     * @return whether the key holds a value of any type
     */
    public static boolean contains(String key) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            return getDesktop().contains(key);
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            return kind0(keyChars.get()) != NONE;
        }
    }

    public static void remove(String key) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            getDesktop().remove(key);
            return;
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            remove0(keyChars.get());
        }
    }

    /**
     * Removes all of the app's settings
     */
    public static void clear() {
        if (isDesktop()) {
            getDesktop().clear();
            return;
        }
        clear0();
    }

    /**
     * Writes the settings to disk before it returns, for a process that may end right after
     */
    public static void flush() {
        if (isDesktop()) {
            getDesktop().flush();
            return;
        }
        flush0();
    }

    /**
     * @return the keys of the app's settings, a copy
     */
    public static Set<String> getKeys() {
        if (isDesktop()) {
            return getDesktop().getKeys();
        }
        byte[] keys = MobileNatives.toJavaBytes(1024, MobileSettings::keys0);
        Set<String> result = new LinkedHashSet<>();
        int start = 0;
        for (int i = 0; keys != null && i < keys.length; i++) {
            if (keys[i] == 0) {
                result.add(new String(keys, start, i - start, StandardCharsets.UTF_8));
                start = i + 1;
            }
        }
        return Collections.unmodifiableSet(result);
    }

    static double parseDouble(String text, double defaultValue) {
        if (text == null) {
            return defaultValue;
        }
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static boolean isDesktop() {
        return !MobilePlatform.isAndroid() && !MobilePlatform.isIos();
    }

    private static synchronized DesktopSettings getDesktop() {
        if (desktop == null) {
            desktop = new DesktopSettings(MobilePlatform.getSupportDirectory().resolve(DESKTOP_FILE));
        }
        return desktop;
    }

    private MobileSettings() {
    }

    static final String DESKTOP_FILE = "mobile-settings.properties";
    static DesktopSettings desktop; // set by the first desktop call, or by a test before it

    // ================== NATIVE SECTION ==================

    // the values of kind0, as returned by the hosts' kind functions
    private static final int NONE = 0;
    private static final int STRING = 1;
    private static final int BOOLEAN = 2;
    private static final int LONG = 3;
    private static final int DOUBLE = 4;

    private static int kind0(CCharPointer key) {
        MobileNatives.requireLinked();
        return NONE;
    }

    // The UTF-8 length, -1 if the key holds no string
    private static int getString0(CCharPointer key, CCharPointer chars, int capacity) {
        MobileNatives.requireLinked();
        return -1;
    }

    private static int getBoolean0(CCharPointer key) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static long getLong0(CCharPointer key) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static double getDouble0(CCharPointer key) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void putString0(CCharPointer key, CCharPointer value) {
        MobileNatives.requireLinked();
    }

    private static void putBoolean0(CCharPointer key, int value) {
        MobileNatives.requireLinked();
    }

    private static void putLong0(CCharPointer key, long value) {
        MobileNatives.requireLinked();
    }

    private static void putDouble0(CCharPointer key, double value) {
        MobileNatives.requireLinked();
    }

    private static void remove0(CCharPointer key) {
        MobileNatives.requireLinked();
    }

    private static void clear0() {
        MobileNatives.requireLinked();
    }

    private static void flush0() {
        MobileNatives.requireLinked();
    }

    // The keys in UTF-8, each ended by a 0, and their whole length
    private static int keys0(CCharPointer chars, int capacity) {
        MobileNatives.requireLinked();
        return -1;
    }

}

// see META-INF/mobile/native/android/mobile_settings.c and ios/mobile_settings.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileSettings.class)
final class MobileSettingsSubstitutions {

    @Substitute
    @CFunction("mobile_settings_kind")
    private static native int kind0(CCharPointer key);

    @Substitute
    @CFunction("mobile_settings_get_string")
    private static native int getString0(CCharPointer key, CCharPointer chars, int capacity);

    @Substitute
    @CFunction("mobile_settings_get_boolean")
    private static native int getBoolean0(CCharPointer key);

    @Substitute
    @CFunction("mobile_settings_get_long")
    private static native long getLong0(CCharPointer key);

    @Substitute
    @CFunction("mobile_settings_get_double")
    private static native double getDouble0(CCharPointer key);

    @Substitute
    @CFunction("mobile_settings_put_string")
    private static native void putString0(CCharPointer key, CCharPointer value);

    @Substitute
    @CFunction("mobile_settings_put_boolean")
    private static native void putBoolean0(CCharPointer key, int value);

    @Substitute
    @CFunction("mobile_settings_put_long")
    private static native void putLong0(CCharPointer key, long value);

    @Substitute
    @CFunction("mobile_settings_put_double")
    private static native void putDouble0(CCharPointer key, double value);

    @Substitute
    @CFunction("mobile_settings_remove")
    private static native void remove0(CCharPointer key);

    @Substitute
    @CFunction("mobile_settings_clear")
    private static native void clear0();

    @Substitute
    @CFunction("mobile_settings_flush")
    private static native void flush0();

    @Substitute
    @CFunction("mobile_settings_keys")
    private static native int keys0(CCharPointer chars, int capacity);

}
