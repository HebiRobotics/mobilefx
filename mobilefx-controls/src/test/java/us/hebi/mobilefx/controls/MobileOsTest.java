package us.hebi.mobilefx.controls;

import us.hebi.mobilefx.testing.FxTest;


import static org.junit.jupiter.api.Assertions.*;

/**
 * The desktop simulates Android unless told otherwise, and a phone always reports itself
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MobileOsTest {

    @FxTest
    public void desktopSimulatesAPhone() {
        withProperties(null, null, () -> {
            assertEquals(MobileOs.DESKTOP, MobileOs.current());
            assertEquals(MobileOs.ANDROID, MobileOs.getDefaultPlatform());
        });
        withProperties(null, "ios", () -> assertEquals(MobileOs.IOS, MobileOs.getDefaultPlatform()));
        withProperties("android", "ios", () -> assertEquals(MobileOs.ANDROID, MobileOs.getDefaultPlatform(), "only the desktop is overridable"));
        withProperties("ios", null, () -> assertEquals(MobileOs.IOS, MobileOs.current()));
    }

    private static void withProperties(String javafxPlatform, String override, Runnable check) {
        String previousPlatform = System.getProperty("javafx.platform");
        String previousOverride = System.getProperty(MobileOs.STYLE_PROPERTY);
        set("javafx.platform", javafxPlatform);
        set(MobileOs.STYLE_PROPERTY, override);
        try {
            check.run();
        } finally {
            set("javafx.platform", previousPlatform);
            set(MobileOs.STYLE_PROPERTY, previousOverride);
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
