package us.hebi.mobilefx.controls;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.shape.StrokeType;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An icon is a single region that gets its size and stroke from the theme. The size is 24 px including the margin of
 * the glyph. Every glyph has a centered round stroke, which stays 1.8 px when a rule gives the box another size.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class IconsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void oneRegionSizedAndStrokedByTheTheme() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var icon = (Region) Icons.CHECK.create();
                assertEquals(List.of("icon", "icon-check"), icon.getStyleClass(), platform.name());
                assertTrue(icon.getChildrenUnmodifiable().isEmpty(), platform.name());
                layOut(platform, icon, "");
                assertEquals(new BoundingBox(0, 0, 24, 24), icon.getLayoutBounds(), platform.name());
                assertEquals(24, icon.minWidth(-1), platform.name());
                assertEquals(24, icon.maxHeight(-1), platform.name());

                var stroke = icon.getBorder().getStrokes().getFirst();
                assertEquals(1.8, stroke.getWidths().getTop(), platform.name());
                assertEquals(StrokeType.CENTERED, stroke.getTopStyle().getType(), platform.name());
                assertEquals(StrokeLineCap.ROUND, stroke.getTopStyle().getLineCap(), platform.name());
                assertEquals(StrokeLineJoin.ROUND, stroke.getTopStyle().getLineJoin(), platform.name());
                assertFalse(icon.isScaleShape(), platform.name() + " a scaled shape gets an inner stroke");
                assertTrue(icon.isCache(), platform.name() + " drawn from a texture, not rasterized for every frame");
            });
        }
    }

    // The path is M5 12.5l4.5 4.5L19 7.5, so the bounds are the path plus half the stroke. It is not stretched to the
    // box.
    @FxTest
    public void glyphKeepsItsMarginAndItsAspect() {
        FxTestToolkit.runAndWait(() -> {
            var icon = (Region) Icons.CHECK.create();
            layOut(MobileOs.IOS, icon, "");
            assertBounds(4.1, 6.6, 19.9, 17.9, icon.getBoundsInLocal(), "24");

            layOut(MobileOs.IOS, icon, size(30));
            assertEquals(30, icon.getWidth());
            assertBounds(5 * 1.25 - 0.9, 7.5 * 1.25 - 0.9, 19 * 1.25 + 0.9, 17 * 1.25 + 0.9, icon.getBoundsInLocal(), "30");
            assertEquals(1.8, icon.getBorder().getStrokes().getFirst().getWidths().getTop(), "the stroke does not grow");

            layOut(MobileOs.IOS, icon, size(24));
            assertBounds(4.1, 6.6, 19.9, 17.9, icon.getBoundsInLocal(), "back at 24");
        });
    }

    // an icon that an app creates from a path is drawn like the library icon with the same path
    @FxTest
    public void pathIconIsDrawnLikeIcons() {
        FxTestToolkit.runAndWait(() -> {
            var own = Icon.ofPath("done", "Done", "M5 12.5l4.5 4.5L19 7.5");
            assertEquals("Done", own.getText());
            var icon = (Region) own.create();
            assertEquals(List.of("icon", "icon-done"), icon.getStyleClass());
            assertTrue(icon.isCache());
            assertFalse(icon.isScaleShape());

            var library = (Region) Icons.CHECK.create();
            for (double size : new double[]{24, 30, 48}) {
                layOut(MobileOs.IOS, icon, size(size));
                layOut(MobileOs.IOS, library, size(size));
                assertEquals(size, icon.getWidth(), "at " + size);
                assertEquals(library.getBoundsInLocal(), icon.getBoundsInLocal(), "at " + size);
            }
            assertBounds(5 * 2 - 0.9, 7.5 * 2 - 0.9, 19 * 2 + 0.9, 17 * 2 + 0.9, icon.getBoundsInLocal(), "48");
        });
    }

    // The circles of INFO and SEARCH are arcs. The rotation and the flags of an arc must not be scaled.
    @FxTest
    public void arcsScaleWithTheirBox() {
        FxTestToolkit.runAndWait(() -> {
            var info = (Region) Icons.INFO.create();
            layOut(MobileOs.ANDROID, info, size(48));
            assertBounds(6 - 0.9, 6 - 0.9, 42 + 0.9, 42 + 0.9, info.getBoundsInLocal(), "a circle of 9 around 12, 12");

            var search = (Region) Icons.SEARCH.create();
            layOut(MobileOs.ANDROID, search, size(48));
            assertBounds(7 - 0.9, 7 - 0.9, 40 + 0.9, 40 + 0.9, search.getBoundsInLocal(), "a circle of 7 around 10.5, 10.5 and the handle to 20, 20");
        });
    }

    // Compares the drawn pixels to the bounds. For example, the two lines of ADD enclose no area, so an inner stroke
    // would draw nothing.
    @FxTest
    public void everyGlyphIsDrawnWhereItsBoundsAre() {
        for (Icons glyph : Icons.values()) {
            for (double size : new double[]{24, 30}) {
                FxTestToolkit.runAndWait(() -> {
                    String what = glyph + " at " + size;
                    var icon = (Region) glyph.create();
                    var root = layOut(MobileOs.IOS, icon, size(size));
                    assertTrue(new BoundingBox(0, 0, size, size).contains(icon.getBoundsInLocal()), what + " inside its box");
                    var bounds = icon.getBoundsInParent();
                    var pixels = root.snapshot(null, null).getPixelReader();
                    Color background = pixels.getColor(0, 0);
                    int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
                    for (int y = 0; y < root.getHeight(); y++) {
                        for (int x = 0; x < root.getWidth(); x++) {
                            if (Math.abs(pixels.getColor(x, y).getBrightness() - background.getBrightness()) > 0.3) {
                                minX = Math.min(minX, x);
                                minY = Math.min(minY, y);
                                maxX = Math.max(maxX, x + 1);
                                maxY = Math.max(maxY, y + 1);
                            }
                        }
                    }
                    assertEquals(bounds.getMinX(), minX, 1, what);
                    assertEquals(bounds.getMinY(), minY, 1, what);
                    assertEquals(bounds.getMaxX(), maxX, 1, what);
                    assertEquals(bounds.getMaxY(), maxY, 1, what);
                    });
            }
        }
    }

    // the round symbol in a UITabBar is 24.3 pt across (iOS 27, iPhone 14 Pro), and the Material icon is a box of 24 dp
    @FxTest
    public void tabBarSizes() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                boolean ios = platform.isIos();
                var shell = new Shell();
                shell.addTab("One", Icons.INFO, page("One"));
                shell.addTab("Two", Icons.CHECK, page("Two"));
                var root = new MobileRoot(shell);
                var scene = new Scene(root, 393, 852);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                // the second pass is for the chrome, which changes with the height from the first layout
                for (int i = 0; i < 2; i++) {
                    root.applyCss();
                    root.resize(393, 852);
                    root.layout();
                }
                var icon = (Region) shell.lookup("#tab-one .icon");
                assertEquals(ios ? 30 : 24, icon.getWidth(), platform.name());
                assertEquals(ios ? 30 : 24, icon.getHeight(), platform.name());
                assertEquals(ios ? 24.3 : 19.8, icon.getBoundsInLocal().getWidth(), 0.01, platform.name() + " the circle of INFO");
                assertEquals(1.8, icon.getBorder().getStrokes().getFirst().getWidths().getTop(), platform.name());

                // the bar of a phone in landscape keeps the pill around a 24 px icon on both
                root.resize(852, 393);
                for (int i = 0; i < 2; i++) {
                    root.applyCss();
                    root.layout();
                }
                assertEquals(24, icon.getWidth(), platform.name() + " landscape");
            });
        }
    }

    // any button can look like the overflow button of the top app bar, e.g., the menu at the end of a row
    @FxTest
    public void overflowFollowsThePlatform() {
        var platform = FxTestToolkit.runAndWait(MobileTheme::getPlatform);
        try {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                var button = new MenuButton();
                Icons.bindOverflowButton(button);
                assertEquals(List.of("icon", "icon-more"), button.getGraphic().getStyleClass());
                assertEquals("More options", button.getAccessibleText());

                MobileTheme.setPlatform(MobileOs.IOS);
                assertEquals(List.of("icon", "icon-more_horiz"), button.getGraphic().getStyleClass());
                assertEquals("More", button.getAccessibleText());
            });
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
        }
    }

    // UIKit's chevron on iOS, Material's arrow on Android
    @FxTest
    public void backArrowShowsThePlatformsGlyph() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var arrow = (Pane) Icons.createBackArrow();
                assertEquals(List.of("back-arrow"), arrow.getStyleClass(), platform.name());
                var root = new Pane(arrow);
                new Scene(root, 64, 64).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                var shown = arrow.getChildren().stream().filter(Node::isVisible).map(icon -> icon.getStyleClass().getLast()).toList();
                assertEquals(List.of(platform.isIos() ? "icon-back" : "icon-arrow_back"), shown, platform.name());
            });
        }
    }

    private static Pane layOut(MobileOs platform, Region icon, String style) {
        var root = icon.getParent() instanceof Pane pane ? pane : new Pane(icon);
        if (root.getScene() == null) {
            new Scene(root, 64, 64);
        }
        root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        icon.setStyle(style);
        icon.relocate(8, 8);
        root.applyCss();
        root.resize(64, 64);
        root.layout();
        return root;
    }

    private static Page page(String title) {
        var content = new StackPane();
        return new Page(title, content);
    }

    private static String size(double size) {
        return "-fx-min-width: %1$spx; -fx-min-height: %1$spx; -fx-pref-width: %1$spx; -fx-pref-height: %1$spx; -fx-max-width: %1$spx; -fx-max-height: %1$spx;".formatted(size);
    }

    private static void assertBounds(double minX, double minY, double maxX, double maxY, Bounds actual, String message) {
        assertEquals(minX, actual.getMinX(), 0.01, message + " min x");
        assertEquals(minY, actual.getMinY(), 0.01, message + " min y");
        assertEquals(maxX, actual.getMaxX(), 0.01, message + " max x");
        assertEquals(maxY, actual.getMaxY(), 0.01, message + " max y");
    }

}
