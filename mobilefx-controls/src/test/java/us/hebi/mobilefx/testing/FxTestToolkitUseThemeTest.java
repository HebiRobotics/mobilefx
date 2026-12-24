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
 * Sets the stylesheet of the platform and the appearance, and removes them again
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
@Tag("theme-install")
public class FxTestToolkitUseThemeTest {

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void setsTheStylesheetAndTheAppearance() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.DARK);
        assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), FxTestToolkit.runAndWait(Application::getUserAgentStylesheet));
        assertEquals("android-dark", FxTestToolkit.runAndWait(MobileTheme::getName));
    }

    // an earlier test class removed the stylesheet, and the platform stays the same
    @FxTest
    public void putsTheStylesheetBackOnTheSamePlatform() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.DARK);
        FxTestToolkit.runAndWait(() -> Application.setUserAgentStylesheet(null));
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), FxTestToolkit.runAndWait(Application::getUserAgentStylesheet));
        assertEquals("ios-light", FxTestToolkit.runAndWait(MobileTheme::getName));
    }

    @FxTest
    public void keepsTheSystemTextSize() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        var label = new Label("label");
        FxTestToolkit.showScene(() -> new Scene(new StackPane(label)), 300, 300);
        FxTestToolkit.waitForEvents();
        double base = FxTestToolkit.runAndWait(() -> label.getFont().getSize());
        var host = FxTestToolkit.runAndWait(() -> FakeHost.install());
        try {
            FxTestToolkit.runAndWait(() -> host.setFontScale(2));
            FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
            FxTestToolkit.waitForEvents();
            assertTrue(FxTestToolkit.runAndWait(() -> label.getFont().getSize()) > base, "larger than " + base);
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    @FxTest
    public void resetTakesTheSceneOffAndTheThemeBack() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.DARK);
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane()), 300, 300);
        MobileTheme.setAnimations(MobileTheme.Animations.OFF);
        MobileTheme.setAccent(Color.ORANGE);
        FxTestToolkit.resetTheme();
        assertNull(scene.getWindow());
        assertEquals(MobileOs.getDefaultPlatform(), MobileTheme.getPlatform());
        assertEquals(MobileTheme.Appearance.SYSTEM, MobileTheme.getAppearance());
        assertEquals(MobileTheme.Animations.SYSTEM, MobileTheme.getAnimations());
        assertNull(MobileTheme.getAccent());
        assertNull(Application.getUserAgentStylesheet());
    }

}
