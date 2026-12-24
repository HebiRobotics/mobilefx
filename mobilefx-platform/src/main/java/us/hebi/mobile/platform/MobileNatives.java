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
 * Helpers for the native code of apps and modules: a check for the plain Java stubs, and conversions of strings and
 * bytes
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public final class MobileNatives {

    /**
     * Must be the first line in the plain Java stub of a native method. Throws in the image of a phone, where the
     * native method should have been linked instead.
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
     * @return CTypeConversion.toCString in an image. On a JVM the holder contains null. The plain Java methods of the
     * services accept it without reading it.
     */
    public static CCharPointerHolder toCString(CharSequence string) {
        return isInImage() ? CTypeConversion.toCString(string) : JVM_HOLDER;
    }

    /**
     * @return CTypeConversion.toCStrings in an image. On a JVM the holder contains null, see toCString.
     */
    public static CCharPointerPointerHolder toCStrings(CharSequence[] strings) {
        return isInImage() ? CTypeConversion.toCStrings(strings) : JVM_POINTER_HOLDER;
    }

    /** A C function that writes a UTF-8 string into chars and returns its length, 0 for none */
    public interface CharsWriter {

        int write(CCharPointer chars, int capacity);

    }

    /**
     * @return the string that the writer wrote into a buffer of capacity bytes, or null for none and on a JVM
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

    /**
     * A C function that copies up to capacity bytes into bytes. It returns how many it has in total, or -1 for none.
     */
    public interface BytesWriter {

        int write(CCharPointer bytes, int capacity);

    }

    /**
     * @return the bytes from the writer, or null for none and on a JVM. The first buffer has capacity bytes. If the
     * writer returns a larger length, it is called again with a buffer of that length.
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
