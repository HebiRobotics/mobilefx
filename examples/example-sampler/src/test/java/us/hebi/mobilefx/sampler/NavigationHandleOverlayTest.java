package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's handle in the safe area's bottom of an iPhone under the Android theme: centered 10 pt above the screen's
 * bottom, mouse transparent, light on dark, gone under the iOS theme and on an Android phone, and the one pill of a
 * screen export while it shows
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class NavigationHandleOverlayTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> {
            host = FakeHost.install();
            host.setSafeArea(new Insets(59, 0, 34, 0));
        });
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            host.close();
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void showsTheHandleOnAnIphoneUnderTheAndroidTheme() throws Exception {
        var root = CatalogTest.startSampler(393, 852);
        var overlay = FxTester.runAndWait(() -> new NavigationHandleOverlay(root, MobileOs.IOS));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertEquals(1, root.lookupAll("." + NavigationHandleOverlay.STYLE_CLASS).size(), "the desktop's own stays hidden");
            assertTrue(overlay.isVisible() && overlay.isMouseTransparent());
            var pill = root.lookup("." + NavigationHandleOverlay.STYLE_CLASS).lookup("Rectangle");
            var bounds = pill.localToScene(pill.getBoundsInLocal());
            assertEquals(108, bounds.getWidth(), 0.01);
            assertEquals(393 / 2.0, bounds.getCenterX(), 0.01, "centered");
            assertEquals(852 - 10, bounds.getMaxY(), 0.01, "10 above the bottom");
            assertTrue(bounds.getMinY() >= 852 - 34, "in the bottom inset " + bounds);
            assertEquals(0, ((Color) ((Rectangle) pill).getFill()).getBrightness(), 0.01, "dark on light");
            MobileTheme.setAppearance(Appearance.DARK);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var pill = (Rectangle) root.lookup("." + NavigationHandleOverlay.STYLE_CLASS).lookup("Rectangle");
            assertEquals(1, ((Color) pill.getFill()).getBrightness(), 0.01, "light on dark");
            MobileTheme.setAppearance(Appearance.LIGHT);
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertFalse(NavigationHandleOverlay.isShowing(root), "none under the iOS theme");
            MobileTheme.setPlatform(MobileOs.ANDROID);
            assertTrue(NavigationHandleOverlay.isShowing(root), "back with the Android theme");
            root.hideOverlay(overlay);
            new NavigationHandleOverlay(root, MobileOs.ANDROID);
            assertFalse(NavigationHandleOverlay.isShowing(root), "none on an Android phone");
        });
    }

    @Test
    public void exportsOnePillWhileTheHandleShows() throws Exception {
        var root = CatalogTest.startSampler(393, 852);
        var overlay = FxTester.runAndWait(() -> new NavigationHandleOverlay(root, MobileOs.IOS));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var safeArea = new Insets(59, 0, 34, 0);
            var shown = SamplerExport.screen(root, safeArea, ColorScheme.LIGHT, 1, Color.WHITE);
            assertEquals(4, pillRows(shown), "the overlay's");
            root.hideOverlay(overlay);
            var drawn = SamplerExport.screen(root, safeArea, ColorScheme.LIGHT, 1, Color.WHITE);
            assertEquals(4, pillRows(drawn), "the drawn one");
            for (int y = 852 - 34; y < 852; y++) {
                for (int x = 0; x < 393; x++) {
                    assertEquals(drawn.getPixelReader().getArgb(x, y), shown.getPixelReader().getArgb(x, y), "at " + x + "," + y);
                }
            }
        });
    }

    // the bottom band's rows whose middle differs from their side
    private static int pillRows(Image screen) {
        int rows = 0;
        for (int y = 852 - 34; y < 852; y++) {
            if (screen.getPixelReader().getArgb(393 / 2, y) != screen.getPixelReader().getArgb(20, y)) {
                rows++;
            }
        }
        return rows;
    }

    private static FakeHost host;

}
