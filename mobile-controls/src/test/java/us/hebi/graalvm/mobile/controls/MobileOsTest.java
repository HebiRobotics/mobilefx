package us.hebi.graalvm.mobile.controls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The desktop plays iOS unless told otherwise, a phone is always itself
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MobileOsTest {

    @Test
    public void desktopPlaysAPhone() {
        withProperties(null, null, () -> {
            assertEquals(MobileOs.DESKTOP, MobileOs.current());
            assertEquals(MobileOs.IOS, MobileOs.family());
        });
        withProperties(null, "android", () -> assertEquals(MobileOs.ANDROID, MobileOs.family()));
        withProperties("android", "ios", () -> assertEquals(MobileOs.ANDROID, MobileOs.family(), "only the desktop is overridable"));
        withProperties("ios", null, () -> assertEquals(MobileOs.IOS, MobileOs.current()));
    }

    private static void withProperties(String javafxPlatform, String override, Runnable check) {
        String previousPlatform = System.getProperty("javafx.platform");
        String previousOverride = System.getProperty(MobileOs.PLATFORM_PROPERTY);
        set("javafx.platform", javafxPlatform);
        set(MobileOs.PLATFORM_PROPERTY, override);
        try {
            check.run();
        } finally {
            set("javafx.platform", previousPlatform);
            set(MobileOs.PLATFORM_PROPERTY, previousOverride);
        }
    }

    private static void set(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

}
