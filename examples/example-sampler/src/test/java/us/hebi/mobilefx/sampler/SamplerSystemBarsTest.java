package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.shape.Shape;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.controls.SystemBarsPreview.NavigationMode;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The system bars that the sampler draws.
 * <ul>
 * <li>iPhone with the Android theme: the 3-button navigation of Android in a bottom inset of 48, or in a right inset of
 * at least 48 in landscape. It does not count as an overlay, and its keys are light in dark mode. The back key pops the
 * page like back on Android. The bar is gone with the iOS theme.
 * <li>Android phone: no navigation bar
 * <li>Desktop: the status bar and the handle in the safe area, or the home indicator instead of the handle in the iOS
 * theme
 * <li>Screen export: the same single pill on both phones
 * </ul>
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class SamplerSystemBarsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> host = FakeHost.install());
    }

    // the safe area of the iPhone, where the sampler raises the bottom to 48 with the Android theme
    @BeforeEach
    public void reportSafeArea() {
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemSafeArea(SAFE_AREA));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemSafeArea(null);
            host.close();
        });
        FxTestToolkit.resetTheme();
    }

    @Test
    public void showsThreeButtonsOnAnIphoneUnderTheAndroidTheme() throws Exception {
        var root = CatalogPageTest.startSampler(393, 852, MobileOs.IOS);
        var bars = FxTestToolkit.runAndWait(() -> bars(root));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(bars.isNavigationBarVisible());
            assertEquals(NavigationMode.THREE_BUTTON, bars.getNavigationMode());
            assertFalse(bars.isStatusBarVisible(), "the iPhone's own");
            assertFalse(root.isOverlayShowing(), "drawn as the system's");
            assertEquals(new Insets(59, 0, 48, 0), Shell.findSafeArea(root), "Android's bar height");
            assertFalse(bars.lookup(".handle").isVisible());
            var home = bars.lookup(".home");
            assertTrue(home.isVisible() && home.getParent().isVisible());
            var bounds = home.localToScene(home.getBoundsInLocal());
            assertEquals(393 / 2.0, bounds.getCenterX(), 0.01, "centered");
            assertEquals(852 - 48, bounds.getMinY(), 0.01, "in the bottom inset " + bounds);
            assertEquals(852, bounds.getMaxY(), 0.01, "in the bottom inset " + bounds);
            assertEquals(0, ((Color) ((Shape) bars.lookup(".key-icon")).getFill()).getBrightness(), 0.01, "dark on light");
            MobileTheme.setAppearance(Appearance.DARK);
            // past the fade into the scheme
            FxTestToolkit.waitForIdle();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(Color.WHITE, ((Shape) bars.lookup(".key-icon")).getFill(), "light on dark");
            MobileTheme.setAppearance(Appearance.LIGHT);
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(bars.isNavigationBarVisible(), "none under the iOS theme");
            assertEquals(new Insets(59, 0, 34, 0), Shell.findSafeArea(root), "the iPhone's own");
            MobileTheme.setPlatform(MobileOs.ANDROID);
            assertTrue(bars.isNavigationBarVisible(), "back with the Android theme");
            assertEquals(NavigationMode.THREE_BUTTON, bars.getNavigationMode());
            assertEquals(new Insets(59, 0, 48, 0), Shell.findSafeArea(root));
        });
    }

    @Test
    public void showsThreeButtonsDownTheRightOfALandscapeIphone() throws Exception {
        FxTestToolkit.runAndWait(() -> SAFE_AREA.set(new Insets(0, 59, 21, 59)));
        try {
            var root = CatalogPageTest.startSampler(852, 393, MobileOs.IOS);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(new Insets(0, 59, 0, 59), Shell.findSafeArea(root), "the iPhone's side on the right");
                var home = bars(root).lookup(".home");
                assertTrue(home.isVisible() && home.getParent().isVisible());
                var bounds = home.localToScene(home.getBoundsInLocal());
                assertEquals(852 - 59, bounds.getMinX(), 0.01, "in the right inset " + bounds);
                assertEquals(393 / 2.0, bounds.getCenterY(), 0.01, "centered " + bounds);
            });
        } finally {
            FxTestToolkit.runAndWait(() -> SAFE_AREA.set(new Insets(59, 0, 34, 0)));
        }
    }

    @Test
    public void theBackKeyPopsThePage() throws Exception {
        var root = CatalogPageTest.startSampler(393, 852, MobileOs.IOS);
        var split = CatalogPageTest.components(root);
        var shell = FxTestToolkit.runAndWait(() -> (Shell) root.getContent());
        CatalogPageTest.open(split, "Buttons");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(split.getDetail(), shell.getCurrentPage(), "pushed");
            Node back = bars(root).lookup(".back");
            var bounds = back.localToScene(back.getBoundsInLocal());
            assertSame(back, FakeTouch.tap(root.getScene(), bounds.getCenterX(), bounds.getCenterY()));
            assertSame(split, shell.getCurrentPage(), "back at the catalog");
        });
    }

    @Test
    public void showsNoHandleOnAnAndroidPhone() throws Exception {
        var root = CatalogPageTest.startSampler(393, 852, MobileOs.ANDROID);
        FxTestToolkit.runAndWait(() -> assertFalse(bars(root).isNavigationBarVisible()));
    }

    @Test
    public void showsBothBarsOnTheDesktop() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var root = CatalogPageTest.startSampler(393, 852, MobileOs.DESKTOP);
        var bars = FxTestToolkit.runAndWait(() -> bars(root));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(bars.isStatusBarVisible() && bars.isNavigationBarVisible());
            assertEquals(NavigationMode.GESTURE, bars.getNavigationMode());
            assertInTopBand(bars, "Android theme");
            var handle = (Shape) bars.lookup(".handle");
            assertTrue(handle.isVisible() && handle.getParent().isVisible());
            var bounds = handle.localToScene(handle.getBoundsInLocal());
            assertTrue(bounds.getMinY() >= 852 - 34 && bounds.getMaxY() <= 852, "in the bottom inset " + bounds);
            MobileTheme.setPlatform(MobileOs.IOS);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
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
            reportSafeArea();
            var root = CatalogPageTest.startSampler(393, 852, system);
            // as an export runs
            FxTestToolkit.runAndWait(() -> bars(root).setNavigationMode(NavigationMode.GESTURE));
            FxTestToolkit.waitForEvents();
            var screen = FxTestToolkit.runAndWait(() -> {
                var bars = bars(root);
                assertEquals(new Insets(59, 0, 34, 0), Shell.findSafeArea(root), system + " the phone's own");
                boolean handle = bars.isNavigationBarVisible();
                SamplerExport.setBarsVisible(bars, true);
                var shot = root.snapshot(null, null);
                bars.setStatusBarVisible(false);
                bars.setNavigationBarVisible(handle);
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

    private static SystemBarsPreview bars(MobileRoot root) {
        return (SystemBarsPreview) root.lookup(".system-bars-preview");
    }

    // the group of the status bar is the first node of the skin
    private static void assertInTopBand(SystemBarsPreview bars, String what) {
        var statusBar = bars.getChildrenUnmodifiable().get(0);
        assertTrue(statusBar.isVisible(), what);
        var bounds = statusBar.localToScene(statusBar.getBoundsInLocal());
        assertTrue(bounds.getHeight() > 0 && bounds.getMinY() >= 0 && bounds.getMaxY() <= 59, what + " in the top inset " + bounds);
    }

    // the rows of the bottom band where the middle differs from the side
    private static int pillRows(Image screen) {
        int rows = 0;
        for (int y = 852 - 34; y < 852; y++) {
            if (screen.getPixelReader().getArgb(393 / 2, y) != screen.getPixelReader().getArgb(20, y)) {
                rows++;
            }
        }
        return rows;
    }

    private static final SimpleObjectProperty<Insets> SAFE_AREA = new SimpleObjectProperty<>(new Insets(59, 0, 34, 0));

    private static FakeHost host;

}
