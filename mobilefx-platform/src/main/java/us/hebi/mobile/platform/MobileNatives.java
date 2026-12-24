package us.hebi.mobile.platform;

import org.graalvm.nativeimage.ImageInfo;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CCharPointerPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerHolder;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerPointerHolder;
import org.graalvm.word.PointerBase;
import org.graalvm.word.WordFactory;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * What an app's own natives need: the stub's first line and C strings
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public final class MobileNatives {

    /**
     * First line of a native's plain-Java stub. Throws on a phone, since its image should have linked the native
     */
    public static void requireLinked() {
        if (isInImage()) {
            throw new IllegalStateException("native not linked");
        }
    }

    // True in an image on a phone, where a C string can be made
    private static boolean isInImage() {
        return MobilePlatform.isAndroid() || MobilePlatform.isIos();
    }

    /**
     * @return CTypeConversion.toCString in an image. On a JVM a holder of null, which the services'
     * plain Java methods accept without reading it
     */
    public static CCharPointerHolder toCString(CharSequence string) {
        return isInImage() ? CTypeConversion.toCString(string) : JVM_HOLDER;
    }

    /**
     * @return CTypeConversion.toCStrings in an image, on a JVM a holder of null as in toCString
     */
    public static CCharPointerPointerHolder toCStrings(CharSequence[] strings) {
        return isInImage() ? CTypeConversion.toCStrings(strings) : JVM_POINTER_HOLDER;
    }

    /** A C function that writes a UTF-8 string into chars and returns its length, 0 for none */
    public interface CharsWriter {

        int write(CCharPointer chars, int capacity);

    }

    /**
     * @return what the writer wrote into a buffer of capacity bytes, null for none and on a JVM
     */
    public static String toJavaString(int capacity, CharsWriter writer) {
        if (!isInImage()) {
            return null;
        }
        byte[] chars = new byte[capacity];
        int length;
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            length = writer.write(pinned.addressOfArrayElement(0), chars.length);
        }
        return length == 0 ? null : new String(chars, 0, length, StandardCharsets.UTF_8);
    }

    /** A C function that copies up to capacity bytes into bytes and returns how many it has, -1 for none */
    public interface BytesWriter {

        int write(CCharPointer bytes, int capacity);

    }

    /**
     * @return what the writer wrote into a buffer of capacity bytes. When it returned a larger length,
     * it writes again into a buffer of that length. Null for none and on a JVM
     */
    public static byte[] toJavaBytes(int capacity, BytesWriter writer) {
        if (!isInImage()) {
            return null;
        }
        byte[] bytes = new byte[capacity];
        while (true) {
            int length;
            try (PinnedObject pinned = PinnedObject.create(bytes)) {
                length = writer.write(pinned.addressOfArrayElement(0), bytes.length);
            }
            if (length < 0) {
                return null;
            }
            if (length <= bytes.length) {
                return Arrays.copyOf(bytes, length);
            }
            bytes = new byte[length];
        }
    }

    // On HotSpot, Word is not a CCharPointer, so the holders' get() returns null
    private static <T extends PointerBase> T getNullPointer() {
        return ImageInfo.inImageCode() ? WordFactory.nullPointer() : null;
    }

    private static final CCharPointerHolder JVM_HOLDER = new CCharPointerHolder() {
        @Override
        public CCharPointer get() {
            return getNullPointer();
        }

        @Override
        public void close() {
        }
    };

    private static final CCharPointerPointerHolder JVM_POINTER_HOLDER = new CCharPointerPointerHolder() {
        @Override
        public CCharPointerPointer get() {
            return getNullPointer();
        }

        @Override
        public void close() {
        }
    };

    private MobileNatives() {
    }

}
