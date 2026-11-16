package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.shape.Shape;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FakeSystemBars;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's system bars: Android's handle in the safe area's bottom of an iPhone under the Android theme, centered
 * 10 pt above the screen's bottom, mouse transparent, not counted as an overlay, light on dark, gone under the iOS theme
 * and on an Android phone, both bars in the desktop's safe area under either theme with iOS's home indicator under its
 * own, and the one pill of a screen export on either phone, which leaves the bars as it found them
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class SamplerSystemBarsTest {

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
        var root = CatalogTest.startSampler(393, 852, MobileOs.IOS);
        var bars = FxTester.runAndWait(() -> bars(root));
        FxTester.runAndWait(() -> {
            assertTrue(bars.isNavigationBarVisible());
            assertFalse(bars.isStatusBarVisible(), "the iPhone's own");
            assertTrue(bars.isMouseTransparent());
            assertFalse(root.isOverlayShowing(), "drawn as the system's");
            var handle = (Shape) bars.lookup(".handle");
            assertTrue(handle.isVisible() && handle.getParent().isVisible());
            var bounds = handle.localToScene(handle.getBoundsInLocal());
            assertEquals(108, bounds.getWidth(), 0.01);
            assertEquals(393 / 2.0, bounds.getCenterX(), 0.01, "centered");
            assertEquals(852 - 10, bounds.getMaxY(), 0.01, "10 above the bottom");
            assertTrue(bounds.getMinY() >= 852 - 34, "in the bottom inset " + bounds);
            assertEquals(0, ((Color) handle.getFill()).getBrightness(), 0.01, "dark on light");
            MobileTheme.setAppearance(Appearance.DARK);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var handle = (Shape) bars.lookup(".handle");
            assertEquals(1, ((Color) handle.getFill()).getBrightness(), 0.01, "light on dark");
            MobileTheme.setAppearance(Appearance.LIGHT);
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertFalse(bars.isNavigationBarVisible(), "none under the iOS theme");
            MobileTheme.setPlatform(MobileOs.ANDROID);
            assertTrue(bars.isNavigationBarVisible(), "back with the Android theme");
        });
    }

    @Test
    public void showsNoHandleOnAnAndroidPhone() throws Exception {
        var root = CatalogTest.startSampler(393, 852, MobileOs.ANDROID);
        FxTester.runAndWait(() -> assertFalse(bars(root).isNavigationBarVisible()));
    }

    @Test
    public void showsBothBarsOnTheDesktop() throws Exception {
        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var root = CatalogTest.startSampler(393, 852, MobileOs.DESKTOP);
        var bars = FxTester.runAndWait(() -> bars(root));
        FxTester.runAndWait(() -> {
            assertTrue(bars.isStatusBarVisible() && bars.isNavigationBarVisible());
            assertInTopBand(bars, "Android theme");
            var handle = (Shape) bars.lookup(".handle");
            assertTrue(handle.isVisible() && handle.getParent().isVisible());
            var bounds = handle.localToScene(handle.getBoundsInLocal());
            assertTrue(bounds.getMinY() >= 852 - 34 && bounds.getMaxY() <= 852, "in the bottom inset " + bounds);
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(bars.isStatusBarVisible() && bars.isNavigationBarVisible(), "iOS theme");
            assertInTopBand(bars, "iOS theme");
            var indicator = bars.lookup(".home-indicator");
            assertTrue(indicator.isVisible() && indicator.getParent().isVisible());
            var bounds = indicator.localToScene(indicator.getBoundsInLocal());
            assertEquals(393 / 2.0, bounds.getCenterX(), 0.01, "centered");
            assertEquals(852 - 8, bounds.getMaxY(), 0.01, "8 above the bottom");
            MobileTheme.setPlatform(MobileOs.ANDROID);
        });
    }

    @Test
    public void exportsOnePillOnEitherPhone() throws Exception {
        Image iphone = null;
        for (var system : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var root = CatalogTest.startSampler(393, 852, system);
            var screen = FxTester.runAndWait(() -> {
                var bars = bars(root);
                boolean handle = bars.isNavigationBarVisible();
                var shot = SamplerExport.screen(root, bars, 1, Color.WHITE);
                assertEquals(handle, bars.isNavigationBarVisible(), system + " restored");
                assertFalse(bars.isStatusBarVisible(), system + " restored");
                return shot;
            });
            assertEquals(4, pillRows(screen), system.name());
            if (iphone == null) {
                iphone = screen;
                continue;
            }
            for (int y = 852 - 34; y < 852; y++) {
                for (int x = 0; x < 393; x++) {
                    assertEquals(iphone.getPixelReader().getArgb(x, y), screen.getPixelReader().getArgb(x, y), "at " + x + "," + y);
                }
            }
        }
    }

    private static FakeSystemBars bars(MobileRoot root) {
        return (FakeSystemBars) root.lookup(".fake-system-bars");
    }

    // the status bar's group, the skin's first node
    private static void assertInTopBand(FakeSystemBars bars, String what) {
        var statusBar = bars.getChildrenUnmodifiable().get(0);
        assertTrue(statusBar.isVisible(), what);
        var bounds = statusBar.localToScene(statusBar.getBoundsInLocal());
        assertTrue(bounds.getHeight() > 0 && bounds.getMinY() >= 0 && bounds.getMaxY() <= 59, what + " in the top inset " + bounds);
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
