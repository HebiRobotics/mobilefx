package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Shape;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.SystemBarsPreview.NavigationMode;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The system bars preview on a root's system overlay: both off by default, each property showing its bar in its band, the
 * status glyphs beside the island on iOS and from the edges on Android, iOS's row inside a band lower than the
 * island's, Android's battery dimmed past its level, the handle 108 x 4 centered 10 above the bottom, iOS's home
 * indicator 5 high, 0.3574 of the short side wide and centered 8 above the bottom, black on light and white on dark, faded
 * into a new scheme as the controls unless motion is off, the system's safe area until its own is set, the bars
 * MobileRoot.showSystemBarsPreview shows on each system with the iPhone's band for the keys until hidden, nothing in a
 * band under a pixel, 3-button navigation's keys as AOSP lays them out in Android's skin only, also down the wider
 * side band without a bottom one, on AOSP's contrast scrim for the scheme across the bar, and no focus and no touch but on the keys, of which back fires onBack, and each key's
 * press ripple growing along the key and fading out also with motion off
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class SystemBarsPreviewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void drawsNothingByDefault() {
        for (var platform : PLATFORMS) {
            var bars = bars(platform, ColorScheme.LIGHT, 393, 852, new Insets(59, 0, 34, 0));
            assertFalse(bars.isStatusBarVisible(), platform.name());
            assertFalse(bars.isNavigationBarVisible(), platform.name());
            assertEquals(List.of(), visibleShapes(bars), platform.name());
        }
    }

    @FxTest
    public void showsEachBarInItsBand() {
        var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, new Insets(26, 0, 24, 0));
        assertInstanceOf(MaterialSystemBarsPreviewSkin.class, bars.getSkin());
        bars.setStatusBarVisible(true);
        layOut(bars);
        assertEquals(10, visibleShapes(bars).size(), "clock, signal, Wi-Fi and battery");
        assertInside(bars, 0, 26);
        bars.setStatusBarVisible(false);
        bars.setNavigationBarVisible(true);
        layOut(bars);
        assertEquals(List.of(bars.lookup(".handle")), visibleShapes(bars));
        assertInside(bars, 852 - 24, 852);

        bars = bars(MobileOs.IOS, ColorScheme.LIGHT, 393, 852, new Insets(59, 0, 34, 0));
        assertInstanceOf(CupertinoSystemBarsPreviewSkin.class, bars.getSkin());
        bars.setStatusBarVisible(true);
        layOut(bars);
        assertEquals(15, visibleShapes(bars).size(), "clock, signal, Wi-Fi and battery");
        assertInside(bars, 0, 59);
        bars.setStatusBarVisible(false);
        bars.setNavigationBarVisible(true);
        layOut(bars);
        assertEquals(List.of(bars.lookup(".home-indicator")), visibleShapes(bars));
        assertInside(bars, 852 - 34, 852);
    }

    @FxTest
    public void placesTheStatusGlyphs() {
        var ios = bars(MobileOs.IOS, ColorScheme.LIGHT, 393, 852, new Insets(59, 0, 34, 0));
        ios.setStatusBarVisible(true);
        layOut(ios);
        double island = 126;
        var clock = bounds(ios.lookupAll(".fill").stream().filter(node -> scene(node).getMaxX() < 393 / 2.0).toList());
        var icons = bounds(ios.lookupAll(".fill").stream().filter(node -> scene(node).getMinX() > 393 / 2.0).toList());
        assertTrue(clock.getMaxX() < (393 - island) / 2, "the clock left of the island " + clock);
        assertTrue(icons.getMinX() > (393 + island) / 2, "the icons right of it " + icons);
        assertEquals(28.67, icons.getCenterY(), 1, "about the battery's middle");

        var android = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, new Insets(26, 0, 24, 0));
        android.setStatusBarVisible(true);
        layOut(android);
        var glyphs = bounds(visibleShapes(android));
        assertEquals(34, glyphs.getMinX(), 0.5, "the clock's inset");
        assertEquals(393 - 35, glyphs.getMaxX(), 0.5, "the battery's");
        assertEquals(13, glyphs.getCenterY(), 0.5, "centered in the band");
    }

    @FxTest
    public void movesTheIosRowIntoALowBand() {
        var bars = bars(MobileOs.IOS, ColorScheme.LIGHT, 360, 800, new Insets(26, 0, 0, 0));
        bars.setStatusBarVisible(true);
        layOut(bars);
        assertEquals(15, visibleShapes(bars).size());
        assertInside(bars, 0, 26);
    }

    @FxTest
    public void fillsTheAndroidBatteryToItsLevelAndDimsTheRest() {
        int pill = (int) ((393 - 35 - 10.3) * 3);
        int empty = (int) ((393 - 35 - 4.3) * 3);
        int cap = (int) ((393 - 35 - 0.6) * 3);
        int y = 27 * 3;
        for (var scheme : ColorScheme.values()) {
            var bars = bars(MobileOs.ANDROID, scheme, 393, 852, new Insets(54, 0, 24, 0));
            bars.setStatusBarVisible(true);
            layOut(bars);
            var params = new SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            params.setTransform(Transform.scale(3, 3));
            params.setViewport(new Rectangle2D(0, 0, 393 * 3, 54 * 3));
            var pixels = bars.snapshot(params, null).getPixelReader();
            var color = scheme == ColorScheme.DARK ? Color.WHITE : Color.BLACK;
            assertEquals(color, pixels.getColor(pill, y), scheme.name());
            assertEquals(0.45, pixels.getColor(empty, y).getOpacity(), 0.01, scheme.name());
            assertEquals(0.45, pixels.getColor(cap, y).getOpacity(), 0.01, scheme.name());
        }
    }

    @FxTest
    public void centersTheAndroidHandleAboveTheBandsBottom() {
        for (double band : new double[]{24, 34}) {
            var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 411, 914, new Insets(24, 0, band, 0));
            bars.setNavigationBarVisible(true);
            layOut(bars);
            var handle = scene(bars.lookup(".handle"));
            assertEquals(108, handle.getWidth(), 0.01, "at " + band);
            assertEquals(4, handle.getHeight(), 0.01, "at " + band);
            assertEquals(411 / 2.0, handle.getCenterX(), 0.01, "centered at " + band);
            assertEquals(914 - 10, handle.getMaxY(), 0.01, "10 above the bottom at " + band);
        }
    }

    @FxTest
    public void centersTheIosHomeIndicatorAboveTheBandsBottom() {
        for (var scheme : ColorScheme.values()) {
            var bars = bars(MobileOs.IOS, scheme, 393, 852, new Insets(59, 0, 34, 0));
            bars.setNavigationBarVisible(true);
            layOut(bars);
            var indicator = (Shape) bars.lookup(".home-indicator");
            var bounds = scene(indicator);
            assertEquals(140, bounds.getWidth(), 0.01);
            assertEquals(5, bounds.getHeight(), 0.01);
            assertEquals(393 / 2.0, bounds.getCenterX(), 0.01, "centered");
            assertEquals(852 - 8, bounds.getMaxY(), 0.01, "8 above the bottom");
            assertEquals(scheme == ColorScheme.DARK ? Color.WHITE : Color.BLACK, indicator.getFill(), scheme.name());
        }
        var narrow = bars(MobileOs.IOS, ColorScheme.LIGHT, 375, 812, new Insets(44, 0, 34, 0));
        narrow.setNavigationBarVisible(true);
        layOut(narrow);
        assertEquals(134, scene(narrow.lookup(".home-indicator")).getWidth(), 0.01, "on a 375 wide screen");
        var landscape = bars(MobileOs.IOS, ColorScheme.LIGHT, 852, 393, new Insets(0, 59, 21, 59));
        landscape.setNavigationBarVisible(true);
        layOut(landscape);
        var bounds = scene(landscape.lookup(".home-indicator"));
        assertEquals(140, bounds.getWidth(), 0.01, "of the short side");
        assertEquals(852 / 2.0, bounds.getCenterX(), 0.01, "centered");
        assertEquals(393 - 8, bounds.getMaxY(), 0.01, "8 above the bottom");
    }

    @FxTest
    public void drawsThreeButtonNavigationAsAosp() {
        var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 411, 914, new Insets(24, 0, 48, 0));
        bars.setNavigationBarVisible(true);
        layOut(bars);
        assertEquals(NavigationMode.GESTURE, bars.getNavigationMode(), "by default");
        assertEquals(List.of(bars.lookup(".handle")), visibleShapes(bars));
        bars.setNavigationMode(NavigationMode.THREE_BUTTON);
        layOut(bars);
        assertEquals(4, visibleShapes(bars).size(), "the scrim, back, home and recents without the handle");
        double[] centers = {411 / 4.0, 411 / 2.0, 411 * 3 / 4.0};
        String[] names = {".back", ".home", ".recents"};
        // the paths' extents in their 20 x 20 viewport
        double[][] icons = {{2.5, 1.6667, 17.5, 18.325}, {1.6667, 1.6667, 18.3334, 18.3334}, {2.5002, 2.5, 17.5002, 17.5}};
        for (int i = 0; i < 3; i++) {
            var key = scene(bars.lookup(names[i]));
            assertEquals(70, key.getWidth(), 0.01, names[i]);
            assertEquals(48, key.getHeight(), 0.01, names[i]);
            assertEquals(914, key.getMaxY(), 0.01, names[i]);
            assertEquals(centers[i], key.getCenterX(), 0.01, names[i]);
            var icon = scene(bars.lookup(names[i] + " .key-icon"));
            double x = centers[i] - 10;
            double y = 914 - 48 + 14;
            assertEquals(x + icons[i][0], icon.getMinX(), 0.01, names[i]);
            assertEquals(y + icons[i][1], icon.getMinY(), 0.01, names[i]);
            assertEquals(x + icons[i][2], icon.getMaxX(), 0.01, names[i]);
            assertEquals(y + icons[i][3], icon.getMaxY(), 0.01, names[i]);
        }
        bars.setNavigationMode(NavigationMode.GESTURE);
        layOut(bars);
        assertEquals(List.of(bars.lookup(".handle")), visibleShapes(bars), "the handle again");

        var ios = bars(MobileOs.IOS, ColorScheme.LIGHT, 393, 852, new Insets(59, 0, 48, 0));
        ios.setNavigationBarVisible(true);
        ios.setNavigationMode(NavigationMode.THREE_BUTTON);
        layOut(ios);
        assertEquals(List.of(ios.lookup(".home-indicator")), visibleShapes(ios), "iOS ignores the mode");
        assertNull(ios.lookup(".key"));
    }

    @FxTest
    public void drawsThreeButtonNavigationDownTheWiderSideAsAosp() {
        // landscape at ROTATION_90 with a cutout on the left, then at ROTATION_270 with it on the right
        for (boolean right : new boolean[]{true, false}) {
            var safeArea = right ? new Insets(26, 48, 0, 26) : new Insets(26, 26, 0, 48);
            var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 914, 411, safeArea);
            bars.setNavigationBarVisible(true);
            bars.setNavigationMode(NavigationMode.THREE_BUTTON);
            layOut(bars);
            String side = right ? "right" : "left";
            assertEquals(4, visibleShapes(bars).size(), side);
            double[] centers = {411 / 4.0, 411 / 2.0, 411 * 3 / 4.0};
            // the paths' extents in their 20 x 20 viewport
            var icons = Map.of(".back", new double[]{2.5, 1.6667, 17.5, 18.325},
                    ".home", new double[]{1.6667, 1.6667, 18.3334, 18.3334},
                    ".recents", new double[]{2.5002, 2.5, 17.5002, 17.5});
            var names = right ? new String[]{".recents", ".home", ".back"} : new String[]{".back", ".home", ".recents"};
            for (int i = 0; i < 3; i++) {
                var key = scene(bars.lookup(names[i]));
                assertEquals(48, key.getWidth(), 0.01, side + names[i]);
                assertEquals(70, key.getHeight(), 0.01, side + names[i]);
                assertEquals(right ? 914 - 48 : 0, key.getMinX(), 0.01, side + names[i]);
                assertEquals(centers[i], key.getCenterY(), 0.01, side + names[i]);
                var icon = scene(bars.lookup(names[i] + " .key-icon"));
                var extents = icons.get(names[i]);
                double x = key.getCenterX() - 10;
                double y = key.getCenterY() - 10;
                assertEquals(x + extents[0], icon.getMinX(), 0.01, "upright and centered " + side + names[i]);
                assertEquals(y + extents[1], icon.getMinY(), 0.01, "upright and centered " + side + names[i]);
                assertEquals(x + extents[2], icon.getMaxX(), 0.01, "upright and centered " + side + names[i]);
                assertEquals(y + extents[3], icon.getMaxY(), 0.01, "upright and centered " + side + names[i]);
            }
            bars.setNavigationMode(NavigationMode.GESTURE);
            layOut(bars);
            assertEquals(List.of(), visibleShapes(bars), "no handle down the " + side);
        }
    }

    @FxTest
    public void drawsTheContrastScrimAcrossTheThreeButtonBar() {
        for (var scheme : ColorScheme.values()) {
            // portrait, then landscape at ROTATION_90
            var bands = List.of(new Insets(24, 0, 48, 0), new Insets(26, 48, 0, 26));
            var bounds = List.of(new BoundingBox(0, 914 - 48, 411, 48), new BoundingBox(914 - 48, 0, 48, 411));
            for (int i = 0; i < bands.size(); i++) {
                boolean portrait = i == 0;
                var bars = portrait
                        ? bars(MobileOs.ANDROID, scheme, 411, 914, bands.get(i))
                        : bars(MobileOs.ANDROID, scheme, 914, 411, bands.get(i));
                bars.setNavigationBarVisible(true);
                bars.setNavigationMode(NavigationMode.THREE_BUTTON);
                layOut(bars);
                var what = scheme + (portrait ? " portrait" : " landscape");
                var scrim = bars.lookup(".scrim");
                assertNotNull(scrim, what);
                assertEquals(0, visibleShapes(bars).indexOf(scrim), "under the keys " + what);
                assertEquals(bounds.get(i), scene(scrim), what);
                var fill = ((Shape) scrim).getFill();
                assertEquals(scheme == ColorScheme.DARK ? Color.web("#1b1b1b80") : Color.web("#ffffffe6"), fill, what);
                bars.setNavigationMode(NavigationMode.GESTURE);
                layOut(bars);
                assertFalse(visibleShapes(bars).contains(scrim), "only the handle with gestures " + what);
            }
        }
    }

    @FxTest
    public void colorsTheKeysForTheScheme() {
        for (var scheme : ColorScheme.values()) {
            var bars = bars(MobileOs.ANDROID, scheme, 393, 852, new Insets(26, 0, 48, 0));
            var keys = bars.lookupAll(".key-icon");
            assertEquals(3, keys.size());
            for (var key : keys) {
                var fill = (Color) ((Shape) key).getFill();
                if (scheme == ColorScheme.DARK) {
                    assertEquals(Color.WHITE, fill, "light on dark");
                } else {
                    assertEquals(0, fill.getBrightness(), 0.01, "dark on light");
                    assertEquals(0x99 / 255.0, fill.getOpacity(), 0.01);
                }
            }
        }
    }

    @FxTest
    public void colorsTheBarsForTheScheme() {
        for (var platform : PLATFORMS) {
            for (var scheme : ColorScheme.values()) {
                var bars = bars(platform, scheme, 393, 852, new Insets(59, 0, 34, 0));
                var color = scheme == ColorScheme.DARK ? Color.WHITE : Color.BLACK;
                var what = platform + " " + scheme;
                assertFalse(bars.lookupAll(".fill").isEmpty(), what);
                for (var glyph : bars.lookupAll(".fill")) {
                    assertEquals(color, ((Shape) glyph).getFill(), what);
                }
                for (var glyph : bars.lookupAll(".stroke")) {
                    assertEquals(color, ((Shape) glyph).getStroke(), what);
                }
            }
        }
        var light = (Color) ((Shape) bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, new Insets(26, 0, 24, 0))
                .lookup(".handle")).getFill();
        assertEquals(0, light.getBrightness(), 0.01);
        assertEquals(0x99 / 255.0, light.getOpacity(), 0.01);
        var dark = (Color) ((Shape) bars(MobileOs.ANDROID, ColorScheme.DARK, 393, 852, new Insets(26, 0, 24, 0))
                .lookup(".handle")).getFill();
        assertEquals(1, dark.getBrightness(), 0.01);
        assertEquals(0, dark.getSaturation(), 0.01);
        assertEquals(0xEB / 255.0, dark.getOpacity(), 0.01);
    }

    @FxTest
    public void fadesIntoANewSchemeUnlessMotionIsOff() throws Exception {
        for (var glyph : new String[]{".handle", ".key-icon", ".scrim"}) {
            var mode = glyph.equals(".handle") ? NavigationMode.GESTURE : NavigationMode.THREE_BUTTON;
            var dark = fill(bars(MobileOs.ANDROID, ColorScheme.DARK, 411, 914, new Insets(24, 0, 48, 0)), glyph);

            var bars = shown(mode, false);
            var light = fill(bars, glyph);
            bars.getScene().getPreferences().setColorScheme(ColorScheme.DARK);
            FxTestToolkit.advance(Duration.millis(100));
            var fading = fill(bars, glyph);
            assertNotEquals(light, fading, glyph + " mid-way");
            assertNotEquals(dark, fading, glyph + " mid-way");
            FxTestToolkit.waitForIdle();
            assertEquals(dark, fill(bars, glyph), glyph + " at the end");

            var off = shown(mode, true);
            off.getScene().getPreferences().setColorScheme(ColorScheme.DARK);
            FxTestToolkit.advance(Duration.millis(16));
            assertEquals(dark, fill(off, glyph), glyph + " in the first pulse with motion off");
        }
    }

    @FxTest
    public void ripplesAPressedKeyAlsoWithMotionOff() throws Exception {
        for (boolean motionOff : new boolean[]{false, true}) {
            String what = motionOff ? " with motion off" : "";
            var bars = shown(NavigationMode.THREE_BUTTON, motionOff);
            var key = scene(bars.lookup(".home"));
            var ripple = bars.lookup(".home .key-ripple");
            assertFalse(ripple.isVisible(), "at rest" + what);
            FakeTouch.press(bars.getScene(), key.getCenterX(), key.getCenterY());
            FxTestToolkit.advance(Duration.millis(20));
            assertTrue(ripple.isVisible(), "pressed" + what);
            assertEquals(1, ripple.getOpacity(), "pressed" + what);
            var early = scene(ripple);
            assertEquals(key.getCenterX(), early.getCenterX(), 0.01, "centered" + what);
            assertEquals(48, early.getHeight(), 0.01, "as high as the key" + what);
            FxTestToolkit.advance(Duration.millis(80));
            var later = scene(ripple);
            assertTrue(later.getWidth() > early.getWidth(), "growing" + what + ": " + early + " to " + later);
            assertEquals(key.getCenterX(), later.getCenterX(), 0.01, "centered" + what);
            FxTestToolkit.advance(Duration.millis(300));
            assertEquals(70 * 1.35, scene(ripple).getWidth(), 0.01, "past 350 ms" + what);
            assertEquals(1, ripple.getOpacity(), "held" + what);
            FakeTouch.release(bars.getScene(), key.getCenterX(), key.getCenterY());
            FxTestToolkit.advance(Duration.millis(450 + 20));
            assertFalse(ripple.isVisible(), "faded out" + what);
            assertEquals(0, ripple.getOpacity(), "faded out" + what);
        }
        var bars = shown(NavigationMode.THREE_BUTTON, false);
        bars.setSafeArea(new Insets(24, 48, 0, 0));
        layOut(bars);
        var key = scene(bars.lookup(".home"));
        var ripple = bars.lookup(".home .key-ripple");
        FakeTouch.press(bars.getScene(), key.getCenterX(), key.getCenterY());
        FxTestToolkit.advance(Duration.millis(100));
        var early = scene(ripple);
        assertEquals(48, early.getWidth(), 0.01, "as wide as a vertical key");
        assertEquals(key.getCenterY(), early.getCenterY(), 0.01, "centered");
        FxTestToolkit.advance(Duration.millis(300));
        assertEquals(70 * 1.35, scene(ripple).getHeight(), 0.01, "grown down the key past 350 ms");
        assertEquals(key.getCenterY(), scene(ripple).getCenterY(), 0.01, "centered");
        FakeTouch.release(bars.getScene(), key.getCenterX(), key.getCenterY());
    }

    @FxTest
    public void followsTheSystemSafeAreaUntilItsOwnIsSet() {
        var system = new SimpleObjectProperty<>(new Insets(26, 0, 24, 0));
        SystemServices.setSystemSafeArea(system);
        try {
            var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, null);
            bars.setNavigationBarVisible(true);
            layOut(bars);
            assertEquals(852 - 10, scene(bars.lookup(".handle")).getMaxY(), 0.01);
            system.set(new Insets(26, 0, 0, 0));
            layOut(bars);
            assertEquals(List.of(), visibleShapes(bars), "no bottom band");
            bars.setSafeArea(new Insets(0, 0, 24, 0));
            layOut(bars);
            assertEquals(List.of(bars.lookup(".handle")), visibleShapes(bars), "its own");
            assertEquals(852 - 10, scene(bars.lookup(".handle")).getMaxY(), 0.01, "its own");
            system.set(new Insets(26, 0, 48, 0));
            bars.setSafeArea(Insets.EMPTY);
            layOut(bars);
            assertEquals(List.of(), visibleShapes(bars), "its own over the system's");
        } finally {
            SystemServices.setSystemSafeArea(null);
        }
    }

    @FxTest
    public void showsTheSystemsBarsOnTheRoot() {
        var platform = MobileTheme.getPlatform();
        try {
            for (var system : MobileOs.values()) {
                var root = new MobileRoot(new StackPane());
                new Stage().setScene(new Scene(root));
                var bars = root.showSystemBarsPreview(system);
                assertSame(bars, root.lookup(".system-bars-preview"), system.name());
                assertFalse(root.isOverlayShowing(), system + " drawn as the system's");
                assertEquals(system == MobileOs.DESKTOP, bars.isStatusBarVisible(), system.name());
                assertEquals(system.isIos() ? NavigationMode.THREE_BUTTON : NavigationMode.GESTURE, bars.getNavigationMode(), system.name());
                MobileTheme.setPlatform(MobileOs.ANDROID);
                assertEquals(!system.isAndroid(), bars.isNavigationBarVisible(), system + " under the Android theme");
                MobileTheme.setPlatform(MobileOs.IOS);
                assertEquals(system == MobileOs.DESKTOP, bars.isNavigationBarVisible(), system + " under the iOS theme");
            }
        } finally {
            MobileTheme.setPlatform(platform);
        }
    }

    // the theme's platform kept every preview of a scene the stage let go
    @FxTest
    public void followsTheThemeOnlyOnAWindow() {
        var platform = MobileTheme.getPlatform();
        try {
            MobileTheme.setPlatform(MobileOs.IOS);
            var root = new MobileRoot(new StackPane());
            var stage = new Stage();
            var scene = new Scene(root);
            stage.setScene(scene);
            var bars = root.showSystemBarsPreview(MobileOs.IOS);
            stage.setScene(new Scene(new StackPane()));
            MobileTheme.setPlatform(MobileOs.ANDROID);
            assertFalse(bars.isNavigationBarVisible(), "off the window");
            stage.setScene(scene);
            assertTrue(bars.isNavigationBarVisible(), "applied on the return");
        } finally {
            MobileTheme.setPlatform(platform);
        }
    }

    @FxTest
    public void widensTheSafeAreaForTheKeysOnAnIphone() {
        var platform = MobileTheme.getPlatform();
        var reported = new SimpleObjectProperty<>(new Insets(59, 0, 34, 0));
        SystemServices.setSystemSafeArea(reported);
        try {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            new MobileRoot(new StackPane()).showSystemBarsPreview(MobileOs.ANDROID);
            assertEquals(new Insets(59, 0, 34, 0), MobileTheme.getSystemSafeArea(), "an Android phone's own");
            var bars = new MobileRoot(new StackPane()).showSystemBarsPreview(MobileOs.IOS);
            assertEquals(new Insets(59, 0, 48, 0), MobileTheme.getSystemSafeArea(), "Android's bar height");
            bars.setNavigationMode(NavigationMode.GESTURE);
            assertEquals(new Insets(59, 0, 34, 0), MobileTheme.getSystemSafeArea(), "the iPhone's own under the handle");
            bars.setNavigationMode(NavigationMode.THREE_BUTTON);
            reported.set(new Insets(0, 59, 21, 59));
            assertEquals(new Insets(0, 59, 0, 59), MobileTheme.getSystemSafeArea(), "landscape, the iPhone's side on the right");
            reported.set(new Insets(0, 20, 21, 20));
            assertEquals(new Insets(0, 48, 0, 20), MobileTheme.getSystemSafeArea(), "landscape, at least Android's bar width");
            MobileTheme.setPlatform(MobileOs.IOS);
            assertEquals(new Insets(0, 20, 21, 20), MobileTheme.getSystemSafeArea(), "the iPhone's own under the iOS theme");
        } finally {
            SystemServices.setSystemSafeArea(null);
            MobileTheme.setPlatform(platform);
        }
    }

    @FxTest
    public void givesTheSafeAreaBackOnHide() {
        var platform = MobileTheme.getPlatform();
        var reported = new SimpleObjectProperty<>(new Insets(59, 0, 34, 0));
        SystemServices.setSystemSafeArea(reported);
        try {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var root = new MobileRoot(new StackPane());
            var bars = root.showSystemBarsPreview(MobileOs.IOS);
            assertEquals(new Insets(59, 0, 48, 0), MobileTheme.getSystemSafeArea(), "with the keys");
            root.hideSystemOverlay(bars);
            assertEquals(new Insets(59, 0, 34, 0), MobileTheme.getSystemSafeArea(), "the reported one");
            reported.set(new Insets(0, 59, 21, 59));
            assertEquals(new Insets(0, 59, 21, 59), MobileTheme.getSystemSafeArea(), "following the host again");
            assertTrue(bars.isNavigationBarVisible());
            MobileTheme.setPlatform(MobileOs.IOS);
            assertTrue(bars.isNavigationBarVisible(), "no longer following the platform");
        } finally {
            SystemServices.setSystemSafeArea(null);
            MobileTheme.setPlatform(platform);
        }
    }

    @FxTest
    public void drawsNothingInABandUnderOnePixel() {
        var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, new Insets(0.4, 0, 0, 0));
        bars.setStatusBarVisible(true);
        bars.setNavigationBarVisible(true);
        layOut(bars);
        assertEquals(List.of(), visibleShapes(bars));
        bars.setSafeArea(new Insets(1, 0, 1, 0));
        layOut(bars);
        assertEquals(11, visibleShapes(bars).size(), "both at one pixel");
        bars.setSafeArea(Insets.EMPTY);
        layOut(bars);
        assertEquals(List.of(), visibleShapes(bars), "none without a safe area");
    }

    @Test
    public void takesNoFocusAndNoTouch() throws Exception {
        var button = FxTestToolkit.runAndWait(() -> new Button("Below"));
        var bars = FxTestToolkit.runAndWait(() -> new SystemBarsPreview());
        var scene = FxTestToolkit.showScene(() -> {
            var content = new StackPane(button);
            button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            var root = new MobileRoot(content);
            root.showSystemOverlay(bars);
            var created = new Scene(root, 411, 914);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 411, 914);
        FxTestToolkit.runAndWait(() -> {
            bars.setSafeArea(new Insets(24, 0, 24, 0));
            bars.setNavigationBarVisible(true);
            bars.setStatusBarVisible(true);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(bars.isFocusTraversable());
            int[] pressed = {0};
            button.setOnMousePressed(event -> pressed[0]++);
            var handle = scene(bars.lookup(".handle"));
            FakeTouch.tap(scene, handle.getCenterX(), handle.getCenterY());
            FakeTouch.tap(scene, 34 + 5, 12);
            assertEquals(2, pressed[0], "on the handle and the clock");
        });
    }

    @Test
    public void takesTouchesOnTheKeysOnly() throws Exception {
        var button = FxTestToolkit.runAndWait(() -> new Button("Below"));
        var bars = FxTestToolkit.runAndWait(() -> new SystemBarsPreview());
        var scene = FxTestToolkit.showScene(() -> {
            var content = new StackPane(button);
            button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            var root = new MobileRoot(content);
            root.showSystemOverlay(bars);
            var created = new Scene(root, 411, 914);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 411, 914);
        FxTestToolkit.runAndWait(() -> {
            bars.setSafeArea(new Insets(24, 0, 48, 0));
            bars.setNavigationBarVisible(true);
            bars.setStatusBarVisible(true);
            bars.setNavigationMode(NavigationMode.THREE_BUTTON);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(bars.getParent().isPickOnBounds(), "the layer");
            int[] pressed = {0};
            int[] backs = {0};
            button.setOnMousePressed(event -> pressed[0]++);
            bars.setOnBack(event -> backs[0]++);
            for (var name : new String[]{".back", ".home", ".recents"}) {
                var key = scene(bars.lookup(name));
                assertSame(bars.lookup(name), FakeTouch.tap(scene, key.getCenterX(), key.getCenterY()), name);
                FakeTouch.tap(scene, key.getMinX() + 1, key.getMinY() + 1);
            }
            assertEquals(2, backs[0], "on back's icon and its corner");
            assertEquals(0, pressed[0], "no key lets a touch through");
            FakeTouch.tap(scene, 5, 914 - 24);
            FakeTouch.tap(scene, 34 + 5, 12);
            assertEquals(2, pressed[0], "beside the keys and on the clock");
            assertEquals(2, backs[0]);
        });
    }

    // on a root's system overlay in a scene of the size, styled and laid out
    private static SystemBarsPreview bars(MobileOs platform, ColorScheme scheme, double width, double height,
            Insets safeArea) {
        var bars = new SystemBarsPreview();
        bars.setSafeArea(safeArea);
        var root = new MobileRoot(new StackPane());
        root.showSystemOverlay(bars);
        var scene = new Scene(root, width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(scheme);
        root.applyCss();
        layOut(bars);
        return bars;
    }

    // Android's light navigation bar in the mode on the one stage, settled, with motion off as MobileTheme puts it
    private static SystemBarsPreview shown(NavigationMode mode, boolean motionOff) throws Exception {
        var bars = new SystemBarsPreview();
        bars.setSafeArea(new Insets(24, 0, 48, 0));
        bars.setNavigationBarVisible(true);
        bars.setNavigationMode(mode);
        FxTestToolkit.showScene(() -> {
            var root = new MobileRoot(new StackPane());
            root.showSystemOverlay(bars);
            var created = new Scene(root, 411, 914);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            created.getPreferences().setColorScheme(ColorScheme.LIGHT);
            return created;
        }, 411, 914);
        // after the show, where MobileTheme sets it from the app's animations when it follows the window
        bars.getScene().getRoot().pseudoClassStateChanged(PseudoClass.getPseudoClass("motion-off"), motionOff);
        FxTestToolkit.waitForIdle();
        return bars;
    }

    private static Color fill(SystemBarsPreview bars, String selector) {
        return (Color) ((Shape) bars.lookup(selector)).getFill();
    }

    private static void layOut(SystemBarsPreview bars) {
        var root = bars.getScene().getRoot();
        root.resize(bars.getScene().getWidth(), bars.getScene().getHeight());
        root.layout();
    }

    // the shapes it draws, in no hidden group
    private static List<Node> visibleShapes(Parent parent) {
        var shapes = new ArrayList<Node>();
        for (var child : parent.getChildrenUnmodifiable()) {
            if (!child.isVisible()) {
                continue;
            }
            if (child instanceof Shape) {
                shapes.add(child);
            } else if (child instanceof Parent group) {
                shapes.addAll(visibleShapes(group));
            }
        }
        return shapes;
    }

    // every visible shape inside the rows from top to bottom
    private static void assertInside(SystemBarsPreview bars, double top, double bottom) {
        for (var shape : visibleShapes(bars)) {
            var bounds = scene(shape);
            assertTrue(bounds.getMinY() >= top && bounds.getMaxY() <= bottom, shape + " in " + top + ".." + bottom + ": " + bounds);
        }
    }

    private static Bounds scene(Node node) {
        return node.localToScene(node.getBoundsInLocal());
    }

    private static Bounds bounds(List<Node> nodes) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (var node : nodes) {
            var bounds = scene(node);
            minX = Math.min(minX, bounds.getMinX());
            minY = Math.min(minY, bounds.getMinY());
            maxX = Math.max(maxX, bounds.getMaxX());
            maxY = Math.max(maxY, bounds.getMaxY());
        }
        return new BoundingBox(minX, minY, maxX - minX, maxY - minY);
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
