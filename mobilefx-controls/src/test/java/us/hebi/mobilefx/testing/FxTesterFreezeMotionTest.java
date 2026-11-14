package us.hebi.mobilefx.testing;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Freezes the motion while open and puts the animations and the still progress property from before back on close
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FxTesterFreezeMotionTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void closeRestoresTheAnimationsAndClearsTheProperty() {
        var animations = FxTester.runAndWait(MobileTheme::getAnimations);
        try {
            FxTester.runAndWait(() -> MobileTheme.setAnimations(Animations.FULL));
            System.clearProperty(STILL_PROGRESS);
            try (var frozen = FxTester.freezeMotion()) {
                assertEquals("true", System.getProperty(STILL_PROGRESS));
                assertEquals(Animations.OFF, FxTester.runAndWait(MobileTheme::getAnimations));
            }
            assertNull(System.getProperty(STILL_PROGRESS));
            assertEquals(Animations.FULL, FxTester.runAndWait(MobileTheme::getAnimations));
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setAnimations(animations));
        }
    }

    @Test
    public void closeRestoresAPropertyThatWasSetBefore() {
        System.setProperty(STILL_PROGRESS, "false");
        try (var frozen = FxTester.freezeMotion()) {
            assertEquals("true", System.getProperty(STILL_PROGRESS));
        } finally {
            var restored = System.getProperty(STILL_PROGRESS);
            System.clearProperty(STILL_PROGRESS);
            assertEquals("false", restored);
        }
    }

    private static final String STILL_PROGRESS = "mobilefx.controls.stillProgress";

}
