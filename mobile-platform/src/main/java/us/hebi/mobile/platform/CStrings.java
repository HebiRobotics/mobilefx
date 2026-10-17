package us.hebi.mobile.platform;

import org.graalvm.nativeimage.ImageInfo;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CCharPointerPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerHolder;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerPointerHolder;

import java.nio.charset.StandardCharsets;

/**
 * Strings for the C functions of the services, which a JVM has none of
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class CStrings {

    /**
     * @return CTypeConversion.toCString in an image. On a JVM a holder of null, which the services'
     * plain Java methods take without reading it
     */
    public static CCharPointerHolder toCString(CharSequence string) {
        return ImageInfo.inImageCode() ? CTypeConversion.toCString(string) : JVM_HOLDER;
    }

    /**
     * @return CTypeConversion.toCStrings in an image, on a JVM a holder of null as toCString's
     */
    public static CCharPointerPointerHolder toCStrings(CharSequence[] strings) {
        return ImageInfo.inImageCode() ? CTypeConversion.toCStrings(strings) : JVM_POINTER_HOLDER;
    }

    /** A C function that writes a UTF-8 string into chars and returns its length, 0 for none */
    public interface CharsWriter {

        int write(CCharPointer chars, int capacity);

    }

    /**
     * @return what the writer wrote into a buffer of capacity bytes, null for none and on a JVM
     */
    public static String toJavaString(int capacity, CharsWriter writer) {
        if (!ImageInfo.inImageCode()) {
            return null;
        }
        byte[] chars = new byte[capacity];
        int length;
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            length = writer.write(pinned.addressOfArrayElement(0), chars.length);
        }
        return length == 0 ? null : new String(chars, 0, length, StandardCharsets.UTF_8);
    }

    private static final CCharPointerHolder JVM_HOLDER = new CCharPointerHolder() {
        @Override
        public CCharPointer get() {
            return null;
        }

        @Override
        public void close() {
        }
    };

    private static final CCharPointerPointerHolder JVM_POINTER_HOLDER = new CCharPointerPointerHolder() {
        @Override
        public CCharPointerPointer get() {
            return null;
        }

        @Override
        public void close() {
        }
    };

    private CStrings() {
    }

}
