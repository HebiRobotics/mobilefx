package us.hebi.mobilefx.testing;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;

import javax.imageio.ImageIO;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Puts the look from before back when the still look closes and writes a node's screenshot to its theme's directory
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class ScreenshotsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void closeRestoresTheLookFromBefore() {
        var animations = MobileTheme.getAnimations();
        var appearance = MobileTheme.getAppearance();
        var platform = MobileTheme.getPlatform();
        var stylesheet = Application.getUserAgentStylesheet();
        try {
            FxTester.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                MobileTheme.setAppearance(Appearance.DARK);
                MobileTheme.setAnimations(Animations.FULL);
                Application.setUserAgentStylesheet(Application.STYLESHEET_MODENA);
            });
            try (var look = Screenshots.stillLook()) {
                assertEquals("true", System.getProperty("mobilefx.controls.stillProgress"));
                assertEquals(Animations.OFF, FxTester.runAndWait(MobileTheme::getAnimations));
                assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), FxTester.runAndWait(Application::getUserAgentStylesheet));
                assertEquals("ios-light", Screenshots.useTheme(MobileOs.IOS, ColorScheme.LIGHT));
                assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), FxTester.runAndWait(Application::getUserAgentStylesheet));
            }
            assertNull(System.getProperty("mobilefx.controls.stillProgress"));
            FxTester.runAndWait(() -> {
                assertEquals(Animations.FULL, MobileTheme.getAnimations());
                assertEquals(Appearance.DARK, MobileTheme.getAppearance());
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
                assertEquals(Application.STYLESHEET_MODENA, Application.getUserAgentStylesheet());
            });
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.setAnimations(animations);
                MobileTheme.setAppearance(appearance);
                MobileTheme.setPlatform(platform);
                Application.setUserAgentStylesheet(stylesheet);
            });
        }
    }

    @FxTest
    public void writesAPngOfTheNodeInItsThemeDirectory() throws Exception {
        var box = new Region();
        box.setPrefSize(120, 80);
        box.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        FxTester.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        FxTester.waitForEvents();
        Path file = Screenshots.write(box, "ios-light", "screenshots-test");
        assertEquals(Path.of("target", "snapshots", "ios-light", "screenshots-test.png"), file);
        var image = ImageIO.read(file.toFile());
        assertEquals(120, image.getWidth());
        assertEquals(80, image.getHeight());
    }

}
