package us.hebi.mobilefx.testing;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sets the platform's stylesheet and the appearance, and takes them off again
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
@Tag("theme-install")
public class FxTesterUseThemeTest {

    @AfterAll
    public static void reset() {
        FxTester.resetTheme();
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

    @FxTest
    public void keepsTheSystemTextSize() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        var label = new Label("label");
        FxTester.showScene(() -> new Scene(new StackPane(label)), 300, 300);
        FxTester.waitForEvents();
        double base = FxTester.runAndWait(() -> label.getFont().getSize());
        var host = FxTester.runAndWait(() -> FakeHost.install());
        try {
            FxTester.runAndWait(() -> host.setFontScale(2));
            FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
            FxTester.waitForEvents();
            assertTrue(FxTester.runAndWait(() -> label.getFont().getSize()) > base, "larger than " + base);
        } finally {
            FxTester.runAndWait(host::close);
        }
    }

    @FxTest
    public void resetTakesTheSceneOffAndTheThemeBack() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.DARK);
        var scene = FxTester.showScene(() -> new Scene(new StackPane()), 300, 300);
        MobileTheme.setAnimations(MobileTheme.Animations.OFF);
        MobileTheme.setAccent(Color.ORANGE);
        FxTester.resetTheme();
        assertNull(scene.getWindow());
        assertEquals(MobileOs.family(), MobileTheme.getPlatform());
        assertEquals(MobileTheme.Appearance.SYSTEM, MobileTheme.getAppearance());
        assertEquals(MobileTheme.Animations.SYSTEM, MobileTheme.getAnimations());
        assertNull(MobileTheme.getAccent());
        assertNull(Application.getUserAgentStylesheet());
    }

}
