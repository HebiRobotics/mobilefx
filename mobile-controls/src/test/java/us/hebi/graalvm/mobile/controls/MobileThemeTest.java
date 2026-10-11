package us.hebi.graalvm.mobile.controls;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The appearance as the scene's colour scheme and the platform as the application's stylesheet,
 * both switched live on a showing scene
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MobileThemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(MobileTheme::install);
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            MobileTheme.setSystemDark(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setSystemReducedMotion(null);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void appearanceSwitchesLive() throws Exception {
        var label = new Label("plain");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxPlatform.waitForEvents();
        assertEquals(FxPlatform.runAndWait(() -> Platform.getPreferences().getColorScheme()),
                FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()), "SYSTEM leaves it to the platform");

        FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
        FxPlatform.waitForEvents();
        assertEquals(ColorScheme.DARK, FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) > 0.5, "light text in dark");

        FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT));
        FxPlatform.waitForEvents();
        assertTrue(brightness(label) < 0.5, "dark text in light");

        // the phones, where glass has no preferences
        var systemDark = new SimpleBooleanProperty(true);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemDark(systemDark);
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
        });
        FxPlatform.waitForEvents();
        assertEquals(ColorScheme.DARK, FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()));
        FxPlatform.runAndWait(() -> systemDark.set(false));
        FxPlatform.waitForEvents();
        assertEquals(ColorScheme.LIGHT, FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) < 0.5);
        FxPlatform.runAndWait(() -> MobileTheme.setSystemDark(null));
    }

    @Test
    public void animationsBecomeReducedMotion() throws Exception {
        var label = new Label("plain");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxPlatform.waitForEvents();
        assertEquals(FxPlatform.runAndWait(() -> Platform.getPreferences().isReducedMotion()),
                FxPlatform.runAndWait(() -> scene.getPreferences().isReducedMotion()), "SYSTEM leaves it to the platform");

        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        FxPlatform.waitForEvents();
        assertTrue(FxPlatform.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertFalse(FxPlatform.runAndWait(() -> Motion.isOn(label)));

        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.ON));
        FxPlatform.waitForEvents();
        assertTrue(FxPlatform.runAndWait(() -> Motion.isOn(label)));

        // the phones, where glass has no preferences
        var systemReduced = new SimpleBooleanProperty(true);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemReducedMotion(systemReduced);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
        });
        FxPlatform.waitForEvents();
        assertFalse(FxPlatform.runAndWait(() -> Motion.isOn(label)));
        FxPlatform.runAndWait(() -> systemReduced.set(false));
        FxPlatform.waitForEvents();
        assertTrue(FxPlatform.runAndWait(() -> Motion.isOn(label)));
        FxPlatform.runAndWait(() -> MobileTheme.setSystemReducedMotion(null));
    }

    @Test
    public void platformSwapsTheStylesheet() throws Exception {
        var button = new Button("plain");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(button)), 300, 200);
        FxPlatform.waitForEvents();
        assertTrue(Application.getUserAgentStylesheet().endsWith("/ios.css"), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        double iosHeight = FxPlatform.runAndWait(() -> button.getHeight());

        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxPlatform.waitForEvents();
        assertTrue(Application.getUserAgentStylesheet().endsWith("/android.css"), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("android")));
        assertFalse(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        assertEquals(44, iosHeight, 0.5, "iOS touch target");
        assertEquals(48, FxPlatform.runAndWait(() -> button.getHeight()), 0.5, "Android touch target");

        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        assertThrows(IllegalArgumentException.class, () -> MobileTheme.setPlatform(MobileOs.DESKTOP));
    }

    private static double brightness(Labeled labeled) {
        return FxPlatform.runAndWait(() -> ((Color) labeled.getTextFill()).getBrightness());
    }

}
