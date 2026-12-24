package us.hebi.mobile.securestorage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Stores tokens and other small secrets. All methods can be called from any thread.
 * <ul>
 * <li>iOS: the values are in the Keychain, as generic passwords of the service "mobile-secure-storage". They can be
 * read after the first unlock since the phone started. They are never synced or restored onto another device, and they
 * may still exist after the app was uninstalled.</li>
 * <li>Android: the values are in the private SharedPreferences file "mobile-secure-storage", encrypted with AES-GCM.
 * The key has the same name in the AndroidKeyStore. It never leaves the Keystore and is not part of a backup. A value
 * that was restored onto another phone can therefore not be read, and the first get removes it.</li>
 * <li>Desktop: the values are not encrypted, and the first use logs a warning. They are in the file
 * mobile-secure-storage.properties in the support directory of MobilePlatform, so anyone who can read the files of the
 * user can read them. Without mobile.app.name the support directory is the working directory, so keep the file out of
 * version control.</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public final class MobileSecureStorage {

    /**
     * @return the value decoded as UTF-8, or null if there is none
     */
    public static String getString(String key) {
        byte[] value = getBytes(key);
        return value == null ? null : new String(value, StandardCharsets.UTF_8);
    }

    /**
     * @return a copy of the value, null if there is none
     */
    public static byte[] getBytes(String key) {
        Objects.requireNonNull(key, "key");
        if (isDesktop()) {
            return getDesktop().get(key);
        }
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key)) {
            return MobileNatives.toJavaBytes(1024, (bytes, capacity) -> get0(keyChars.get(), bytes, capacity));
        }
    }

    /**
     * Stores the value as UTF-8
     *
     * @throws MobileServiceException with the reason FAILED if the system could not store the value
     */
    public static void putString(String key, String value) {
        Objects.requireNonNull(value, "value");
        putBytes(key, value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Stores a copy of the value
     *
     * @throws MobileServiceException with the reason FAILED if the system could not store the value
     */
    public static void putBytes(String key, byte[] value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        if (isDesktop()) {
            getDesktop().put(key, value);
            return;
        }
        int kept;
        try (CTypeConversion.CCharPointerHolder keyChars = MobileNatives.toCString(key);
             PinnedObject pinned = PinnedObject.create(value)) {
            kept = put0(keyChars.get(), pinned.addressOfArrayElement(0), value.length);
        }
        if (kept == 0) {
            throw new MobileServiceException(MobileServiceException.Reason.FAILED, "secure storage did not keep " + key);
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
     * Removes all values of the app
     */
    public static void clear() {
        if (isDesktop()) {
            getDesktop().clear();
            return;
        }
        clear0();
    }

    /**
     * @return a copy of the keys of all values
     */
    public static Set<String> getKeys() {
        if (isDesktop()) {
            return getDesktop().getKeys();
        }
        byte[] keys = MobileNatives.toJavaBytes(1024, MobileSecureStorage::keys0);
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

    private static boolean isDesktop() {
        return !MobilePlatform.isAndroid() && !MobilePlatform.isIos();
    }

    private static synchronized DesktopSecureStorage getDesktop() {
        if (desktop == null) {
            Path file = MobilePlatform.getSupportDirectory().resolve(DESKTOP_FILE);
            System.getLogger("mobile-secure-storage").log(System.Logger.Level.WARNING,
                    "not secure on this platform, the values are in a plain file: " + file.toAbsolutePath());
            desktop = new DesktopSecureStorage(file);
        }
        return desktop;
    }

    private MobileSecureStorage() {
    }

    static final String DESKTOP_FILE = "mobile-secure-storage.properties";
    static DesktopSecureStorage desktop; // set by the first desktop call, or by a test before it

    // ================== NATIVE SECTION ==================

    // The length of the value, -1 if there is none
    private static int get0(CCharPointer key, CCharPointer bytes, int capacity) {
        MobileNatives.requireLinked();
        return -1;
    }

    // 1 if the value was kept
    private static int put0(CCharPointer key, CCharPointer bytes, int length) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void remove0(CCharPointer key) {
        MobileNatives.requireLinked();
    }

    private static void clear0() {
        MobileNatives.requireLinked();
    }

    // The keys in UTF-8, each ended by a 0, and their whole length
    private static int keys0(CCharPointer chars, int capacity) {
        MobileNatives.requireLinked();
        return -1;
    }

}

// see META-INF/mobile/native/android/mobile_secure_storage.c and ios/mobile_secure_storage.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileSecureStorage.class)
final class MobileSecureStorageSubstitutions {

    @Substitute
    @CFunction("mobile_secure_storage_get")
    private static native int get0(CCharPointer key, CCharPointer bytes, int capacity);

    @Substitute
    @CFunction("mobile_secure_storage_put")
    private static native int put0(CCharPointer key, CCharPointer bytes, int length);

    @Substitute
    @CFunction("mobile_secure_storage_remove")
    private static native void remove0(CCharPointer key);

    @Substitute
    @CFunction("mobile_secure_storage_clear")
    private static native void clear0();

    @Substitute
    @CFunction("mobile_secure_storage_keys")
    private static native int keys0(CCharPointer chars, int capacity);

}
