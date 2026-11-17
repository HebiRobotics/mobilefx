package us.hebi.mobile.platform;

import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerHolder;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerPointerHolder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * C strings on the JVM, which the plain Java stubs take
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class MobileNativesTest {

    @Test
    public void holdersOfNullOnTheJvm() {
        try (CCharPointerHolder chars = MobileNatives.toCString("text")) {
            assertNull(chars.get());
        }
        try (CCharPointerPointerHolder chars = MobileNatives.toCStrings(new String[]{"a", "b"})) {
            assertNull(chars.get());
        }
    }

}
