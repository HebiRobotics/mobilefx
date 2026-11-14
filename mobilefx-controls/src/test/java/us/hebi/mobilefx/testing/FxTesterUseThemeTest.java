package us.hebi.mobilefx.testing;

import javafx.application.Application;
import javafx.application.ColorScheme;
import org.junit.jupiter.api.AfterAll;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sets the platform's stylesheet and the appearance
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FxTesterUseThemeTest {

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @FxTest
    public void setsTheStylesheetAndTheAppearance() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.DARK);
        assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), FxTester.runAndWait(Application::getUserAgentStylesheet));
        assertEquals("android-dark", FxTester.runAndWait(MobileTheme::getName));
    }

    // after a test class took the stylesheet off, where the platform does not change
    @FxTest
    public void putsTheStylesheetBackOnTheSamePlatform() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.DARK);
        FxTester.runAndWait(() -> Application.setUserAgentStylesheet(null));
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), FxTester.runAndWait(Application::getUserAgentStylesheet));
        assertEquals("ios-light", FxTester.runAndWait(MobileTheme::getName));
    }

}
