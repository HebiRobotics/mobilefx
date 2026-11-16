package us.hebi.mobilefx.testing;

import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The fake system bars on a root's system overlay: both off by default, each property showing its bar in its band, the
 * status glyphs beside the island on iOS and from the edges on Android, iOS's row inside a band lower than the
 * island's, Android's battery dimmed past its level, the handle 108 x 4 centered 10 above the bottom, iOS's home
 * indicator 5 high, 0.3574 of the short side wide and centered 8 above the bottom, black on light and white on dark, the system's safe area until its own is set, nothing in a
 * band under a pixel, and no focus and no touch
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class FakeSystemBarsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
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
        assertInstanceOf(MaterialFakeSystemBarsSkin.class, bars.getSkin());
        bars.setStatusBarVisible(true);
        layout(bars);
        assertEquals(10, visibleShapes(bars).size(), "clock, signal, Wi-Fi and battery");
        assertInside(bars, 0, 26);
        bars.setStatusBarVisible(false);
        bars.setNavigationBarVisible(true);
        layout(bars);
        assertEquals(List.of(bars.lookup(".handle")), visibleShapes(bars));
        assertInside(bars, 852 - 24, 852);

        bars = bars(MobileOs.IOS, ColorScheme.LIGHT, 393, 852, new Insets(59, 0, 34, 0));
        assertInstanceOf(CupertinoFakeSystemBarsSkin.class, bars.getSkin());
        bars.setStatusBarVisible(true);
        layout(bars);
        assertEquals(15, visibleShapes(bars).size(), "clock, signal, Wi-Fi and battery");
        assertInside(bars, 0, 59);
        bars.setStatusBarVisible(false);
        bars.setNavigationBarVisible(true);
        layout(bars);
        assertEquals(List.of(bars.lookup(".home-indicator")), visibleShapes(bars));
        assertInside(bars, 852 - 34, 852);
    }

    @FxTest
    public void placesTheStatusGlyphs() {
        var ios = bars(MobileOs.IOS, ColorScheme.LIGHT, 393, 852, new Insets(59, 0, 34, 0));
        ios.setStatusBarVisible(true);
        layout(ios);
        double island = 126;
        var clock = bounds(ios.lookupAll(".fill").stream().filter(node -> scene(node).getMaxX() < 393 / 2.0).toList());
        var icons = bounds(ios.lookupAll(".fill").stream().filter(node -> scene(node).getMinX() > 393 / 2.0).toList());
        assertTrue(clock.getMaxX() < (393 - island) / 2, "the clock left of the island " + clock);
        assertTrue(icons.getMinX() > (393 + island) / 2, "the icons right of it " + icons);
        assertEquals(28.67, icons.getCenterY(), 1, "about the battery's middle");

        var android = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, new Insets(26, 0, 24, 0));
        android.setStatusBarVisible(true);
        layout(android);
        var glyphs = bounds(visibleShapes(android));
        assertEquals(34, glyphs.getMinX(), 0.5, "the clock's inset");
        assertEquals(393 - 35, glyphs.getMaxX(), 0.5, "the battery's");
        assertEquals(13, glyphs.getCenterY(), 0.5, "centered in the band");
    }

    @FxTest
    public void movesTheIosRowIntoALowBand() {
        var bars = bars(MobileOs.IOS, ColorScheme.LIGHT, 360, 800, new Insets(26, 0, 0, 0));
        bars.setStatusBarVisible(true);
        layout(bars);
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
            layout(bars);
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
            layout(bars);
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
            layout(bars);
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
        layout(narrow);
        assertEquals(134, scene(narrow.lookup(".home-indicator")).getWidth(), 0.01, "on a 375 wide screen");
        var landscape = bars(MobileOs.IOS, ColorScheme.LIGHT, 852, 393, new Insets(0, 59, 21, 59));
        landscape.setNavigationBarVisible(true);
        layout(landscape);
        var bounds = scene(landscape.lookup(".home-indicator"));
        assertEquals(140, bounds.getWidth(), 0.01, "of the short side");
        assertEquals(852 / 2.0, bounds.getCenterX(), 0.01, "centered");
        assertEquals(393 - 8, bounds.getMaxY(), 0.01, "8 above the bottom");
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
    public void followsTheSystemSafeAreaUntilItsOwnIsSet() {
        var system = new SimpleObjectProperty<>(new Insets(26, 0, 24, 0));
        MobileTheme.Host.setSystemSafeArea(system);
        try {
            var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, null);
            bars.setNavigationBarVisible(true);
            layout(bars);
            assertEquals(852 - 10, scene(bars.lookup(".handle")).getMaxY(), 0.01);
            system.set(new Insets(26, 0, 0, 0));
            layout(bars);
            assertEquals(List.of(), visibleShapes(bars), "no bottom band");
            bars.setSafeArea(new Insets(0, 0, 24, 0));
            layout(bars);
            assertEquals(List.of(bars.lookup(".handle")), visibleShapes(bars), "its own");
            assertEquals(852 - 10, scene(bars.lookup(".handle")).getMaxY(), 0.01, "its own");
            system.set(new Insets(26, 0, 48, 0));
            bars.setSafeArea(Insets.EMPTY);
            layout(bars);
            assertEquals(List.of(), visibleShapes(bars), "its own over the system's");
        } finally {
            MobileTheme.Host.setSystemSafeArea(null);
        }
    }

    @FxTest
    public void drawsNothingInABandUnderOnePixel() {
        var bars = bars(MobileOs.ANDROID, ColorScheme.LIGHT, 393, 852, new Insets(0.4, 0, 0, 0));
        bars.setStatusBarVisible(true);
        bars.setNavigationBarVisible(true);
        layout(bars);
        assertEquals(List.of(), visibleShapes(bars));
        bars.setSafeArea(new Insets(1, 0, 1, 0));
        layout(bars);
        assertEquals(11, visibleShapes(bars).size(), "both at one pixel");
        bars.setSafeArea(Insets.EMPTY);
        layout(bars);
        assertEquals(List.of(), visibleShapes(bars), "none without a safe area");
    }

    @Test
    public void takesNoFocusAndNoTouch() throws Exception {
        var button = FxTester.runAndWait(() -> new Button("Below"));
        var bars = FxTester.runAndWait(() -> new FakeSystemBars());
        var scene = FxTester.showScene(() -> {
            var content = new StackPane(button);
            button.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            var root = new MobileRoot(content);
            root.showSystemOverlay(bars);
            var created = new Scene(root, 411, 914);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 411, 914);
        FxTester.runAndWait(() -> {
            bars.setSafeArea(new Insets(24, 0, 24, 0));
            bars.setNavigationBarVisible(true);
            bars.setStatusBarVisible(true);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertFalse(bars.isFocusTraversable());
            assertTrue(bars.isMouseTransparent());
            int[] pressed = {0};
            button.setOnMousePressed(event -> pressed[0]++);
            var handle = scene(bars.lookup(".handle"));
            Touch.tap(scene, handle.getCenterX(), handle.getCenterY());
            Touch.tap(scene, 34 + 5, 12);
            assertEquals(2, pressed[0], "on the handle and the clock");
        });
    }

    // on a root's system overlay in a scene of the size, styled and laid out
    private static FakeSystemBars bars(MobileOs platform, ColorScheme scheme, double width, double height, Insets safeArea) {
        var bars = new FakeSystemBars();
        bars.setSafeArea(safeArea);
        var root = new MobileRoot(new StackPane());
        root.showSystemOverlay(bars);
        var scene = new Scene(root, width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(scheme);
        root.applyCss();
        layout(bars);
        return bars;
    }

    private static void layout(FakeSystemBars bars) {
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
    private static void assertInside(FakeSystemBars bars, double top, double bottom) {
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
