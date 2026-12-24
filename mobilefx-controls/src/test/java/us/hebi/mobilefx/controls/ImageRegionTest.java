package us.hebi.mobilefx.controls;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.lang.ref.WeakReference;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An image covers the region and is cropped around the middle, or it fits inside. It does not give the region a size.
 * The corners follow the radius of the background, which shows until the image has a size.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ImageRegionTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void coversAndCropsAroundTheMiddle() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            // landscape in portrait: as high as the region, wider and centered
            var portrait = sized(new ImageRegion(new WritableImage(300, 200)), 100, 200);
            var pattern = pattern(portrait);
            assertEquals(200, pattern.getHeight(), 1e-9);
            assertEquals(300, pattern.getWidth(), 1e-9);
            assertEquals(-100, pattern.getX(), 1e-9);
            assertEquals(0, pattern.getY(), 1e-9);
            assertEquals(100, portrait.getFillRectangle().getWidth());
            assertEquals(200, portrait.getFillRectangle().getHeight());

            // portrait in landscape: as wide as the region, higher and centered
            var landscape = sized(new ImageRegion(new WritableImage(100, 400)), 200, 100);
            pattern = pattern(landscape);
            assertEquals(200, pattern.getWidth(), 1e-9);
            assertEquals(800, pattern.getHeight(), 1e-9);
            assertEquals(0, pattern.getX(), 1e-9);
            assertEquals(-350, pattern.getY(), 1e-9);
            assertFalse(pattern.isProportional());
        });
    }

    @FxTest
    public void fitsInsideAroundTheMiddle() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            // landscape in portrait: as wide as the region, in the middle of its height
            var portrait = new ImageRegion(new WritableImage(300, 200));
            portrait.setContentMode(ImageRegion.ContentMode.FIT);
            sized(portrait, 100, 200);
            var fill = portrait.getFillRectangle();
            assertEquals(0, fill.getLayoutX(), 1e-9);
            assertEquals(67, fill.getLayoutY(), 1e-9);
            assertEquals(100, fill.getWidth(), 1e-9);
            assertEquals(67, fill.getHeight(), 1e-9);
            var pattern = pattern(portrait);
            assertEquals(0, pattern.getX(), 1e-9);
            assertEquals(0, pattern.getY(), 1e-9);
            assertEquals(100, pattern.getWidth(), 1e-9);
            assertEquals(67, pattern.getHeight(), 1e-9);

            // portrait in landscape within the padding: as high as the inside, in the middle of its width
            var landscape = new ImageRegion(new WritableImage(100, 400));
            landscape.setPadding(new Insets(10));
            landscape.setContentMode(ImageRegion.ContentMode.FIT);
            sized(landscape, 220, 120);
            fill = landscape.getFillRectangle();
            assertEquals(10 + 88, fill.getLayoutX(), 1e-9);
            assertEquals(10, fill.getLayoutY(), 1e-9);
            assertEquals(25, fill.getWidth(), 1e-9);
            assertEquals(100, fill.getHeight(), 1e-9);

            // the corners round the image, not the region
            landscape.setBackground(new Background(new BackgroundFill(Color.GRAY, new CornerRadii(100), Insets.EMPTY)));
            landscape.requestLayout();
            landscape.layout();
            assertEquals(25, landscape.getFillRectangle().getArcWidth(), 1e-9);
        });
    }

    @FxTest
    public void fitsOnWholeDevicePixels() throws Exception {
        var region = new ImageRegion(resource("picture-300x200.png"));
        region.setContentMode(ImageRegion.ContentMode.FIT);
        region.setPrefSize(100, 101);
        var root = new Pane(region);
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 200, 200);
        try {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(3);
                stage.setRenderScaleY(3);
                root.layout();
                // 17.17 pt above and below, 51.5 px if not snapped
                assertEquals(51, region.getFillRectangle().getLayoutY() * 3, 1e-9, "at 3x");
                assertEquals(200, region.getFillRectangle().getHeight() * 3, 1e-9, "at 3x");
                stage.setRenderScaleX(2);
                stage.setRenderScaleY(2);
                root.layout();
                // 66.67 pt high, 133.3 px if not snapped
                assertEquals(34, region.getFillRectangle().getLayoutY() * 2, 1e-9, "at 2x");
                assertEquals(134, region.getFillRectangle().getHeight() * 2, 1e-9, "at 2x");
                assertEquals(200, pattern(region).getImage().getWidth(), 1e-9, "at 2x");
                assertEquals(134, pattern(region).getImage().getHeight(), 1e-9, "at 2x");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
            });
        }
    }

    @FxTest
    public void switchesBetweenCropAndFit() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var region = sized(new ImageRegion(new WritableImage(300, 200)), 100, 200);
            var cropped = pattern(region);
            region.setContentMode(ImageRegion.ContentMode.FIT);
            region.layout();
            assertNotSame(cropped, region.getFillRectangle().getFill());
            assertEquals(100, pattern(region).getWidth(), 1e-9);
            region.setContentMode(ImageRegion.ContentMode.CROP);
            region.layout();
            assertEquals(300, pattern(region).getWidth(), 1e-9);
            assertEquals(ImageRegion.ContentMode.CROP, new ImageRegion().getContentMode(), "by default");
        });
    }

    @FxTest
    public void hasNoSizeOfItsOwn() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var region = new ImageRegion(new WritableImage(1200, 800));
            var root = new StackPane(region);
            new Scene(root, 186, 160).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            root.applyCss();
            root.layout();
            assertEquals(0, region.prefWidth(-1));
            assertEquals(0, region.prefHeight(-1));
            assertEquals(0, region.minWidth(-1));
            assertEquals(0, region.minHeight(-1));
            assertEquals(186, region.getWidth());
            assertEquals(160, region.getHeight());
        });
    }

    @FxTest
    public void cornersFromTheBackgroundRadius() throws Exception {
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxTestToolkit.runAndWait(() -> {
                var square = new ImageRegion(new WritableImage(40, 40));
                var rounded = new ImageRegion(new WritableImage(40, 40));
                rounded.setStyle("-fx-background-radius: 12;");
                var pill = new ImageRegion(new WritableImage(40, 40));
                pill.setStyle("-fx-background-radius: 100;");
                var root = new StackPane(square, rounded, pill);
                for (var region : List.of(square, rounded, pill)) {
                    region.setMaxSize(120, 60);
                }
                new Scene(root, 200, 200).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();
                assertEquals(0, square.getFillRectangle().getArcWidth(), platform.name());
                assertEquals(24, rounded.getFillRectangle().getArcWidth(), platform.name());
                assertEquals(24, rounded.getFillRectangle().getArcHeight(), platform.name());
                assertEquals(60, pill.getFillRectangle().getArcWidth(), "half the shorter side, " + platform.name());
            });
        }
    }

    @FxTest
    public void showsTheBackgroundUntilTheImageHasASize() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var region = sized(new ImageRegion(), 100, 100);
            assertFalse(region.getFillRectangle().isVisible(), "no image");

            // an image that failed to load has no size, like one that is still loading
            region.setImage(new Image("file:/no/such/picture.png"));
            assertEquals(0, region.getImage().getWidth());
            region.layout();
            assertFalse(region.getFillRectangle().isVisible(), "an image without a size");

            region.setImage(new WritableImage(50, 50));
            region.layout();
            assertTrue(region.getFillRectangle().isVisible(), "a loaded image");

            region.setImage(null);
            region.layout();
            assertFalse(region.getFillRectangle().isVisible(), "none again");
        });
    }

    @FxTest
    public void keepsThePatternAtRest() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var region = sized(new ImageRegion(new WritableImage(300, 200)), 100, 200);
            var pattern = pattern(region);
            region.requestLayout();
            region.layout();
            assertSame(pattern, region.getFillRectangle().getFill(), "same size, same image");
            region.resize(120, 200);
            region.layout();
            assertNotSame(pattern, region.getFillRectangle().getFill(), "a new size");
        });
    }

    // A picture that outlives its pages, e.g. a static placeholder. A shown region draws a copy of it.
    @FxTest
    public void sharedImageDoesNotKeepTheRegionAlive() throws Exception {
        var shared = resource("picture-300x200.png");
        var root = new Pane();
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 200, 200);
        var region = FxTestToolkit.runAndWait(() -> {
            var stage = (Stage) scene.getWindow();
            stage.setRenderScaleX(1);
            stage.setRenderScaleY(1);
            var shown = new ImageRegion(shared);
            shown.setPrefSize(50, 50);
            root.getChildren().add(shown);
            root.layout();
            assertNotSame(shared, pattern(shown).getImage(), "a copy");
            root.getChildren().clear();
            return new WeakReference<>(shown);
        });
        // the pulse that lets go of the removed node
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            for (int i = 0; i < 20 && region.get() != null; i++) {
                System.gc();
            }
            assertNull(region.get(), "the image keeps no region");
        });
        assertEquals(300, shared.getWidth());
    }

    // a page the Shell takes out and shows again
    @FxTest
    public void drawsTheSameCopyWhenPutBack() throws Exception {
        var region = new ImageRegion(resource("picture-300x200.png"));
        region.setPrefSize(50, 50);
        var root = new Pane(region);
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 200, 200);
        FxTestToolkit.runAndWait(() -> {
            var stage = (Stage) scene.getWindow();
            stage.setRenderScaleX(1);
            stage.setRenderScaleY(1);
            root.layout();
            var copy = pattern(region).getImage();
            assertNotSame(region.getImage(), copy, "a copy");
            root.getChildren().remove(region);
            region.layout();
            root.getChildren().add(region);
            root.layout();
            assertSame(copy, pattern(region).getImage(), "the copy it drew before");
        });
    }

    @FxTest
    public void drawsAPictureScaledToItsPixels() throws Exception {
        var picture = resource("picture-300x200.png");
        var first = new ImageRegion(picture);
        var second = new ImageRegion(picture);
        var small = new ImageRegion(new WritableImage(40, 40));
        var writable = new ImageRegion(new WritableImage(300, 200));
        for (var region : List.of(first, second, small, writable)) {
            region.setPrefSize(50, 50);
        }
        var root = new Pane(first, second, small, writable);
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 200, 200);
        try {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
                root.layout();
                // the visible 200 x 200 px of the picture, scaled to the pixels of the fill
                assertEquals(50, pattern(first).getImage().getWidth(), 1e-9, "at 1x");
                assertEquals(50, pattern(first).getImage().getHeight(), 1e-9, "at 1x");
                stage.setRenderScaleX(2);
                stage.setRenderScaleY(2);
                root.layout();
                assertEquals(100, pattern(first).getImage().getWidth(), 1e-9, "at 2x");
                assertEquals(100, pattern(first).getImage().getHeight(), 1e-9, "at 2x");
                assertEquals(0, pattern(first).getX(), 1e-9, "the fill's rectangle");
                assertEquals(50, pattern(first).getWidth(), 1e-9, "the fill's rectangle");
                assertEquals(100, pattern(second).getImage().getWidth(), 1e-9, "a copy of its own at 2x");
                assertSame(small.getImage(), pattern(small).getImage(), "a source that is not larger");
                assertSame(writable.getImage(), pattern(writable).getImage(), "a source that may still change");
                stage.setRenderScaleX(4);
                stage.setRenderScaleY(4);
                root.layout();
                assertSame(picture, pattern(first).getImage(), "a source that is not larger at 4x");
                stage.setRenderScaleX(1.5);
                stage.setRenderScaleY(1.5);
                root.layout();
                assertEquals(75, pattern(first).getImage().getWidth(), 1e-9, "at 1.5x");
                assertEquals(75, pattern(first).getImage().getHeight(), 1e-9, "at 1.5x");
                assertEquals(50, pattern(first).getWidth(), 1e-9, "the fill's rectangle");
                stage.setRenderScaleX(0.4);
                stage.setRenderScaleY(0.4);
                root.layout();
                assertEquals(20, pattern(first).getImage().getWidth(), 1e-9, "at 0.4x");
                root.getChildren().remove(first);
                first.layout();
                assertSame(picture, pattern(first).getImage(), "without a window");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
            });
        }
    }

    @FxTest
    public void drawsEachSizeFromItsOwnCopy() throws Exception {
        // a large avatar that is laid out before a medium one and one in a group, all with the same image
        var picture = resource("picture-300x200.png");
        var large = new ImageRegion(picture);
        large.setPrefSize(64, 64);
        var medium = new ImageRegion(picture);
        medium.setPrefSize(40, 40);
        var grouped = new ImageRegion(picture);
        grouped.setPrefSize(36, 36);
        var root = new Pane();
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 200, 200);
        try {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(3);
                stage.setRenderScaleY(3);
                root.getChildren().addAll(large, medium, grouped);
                root.layout();
                assertEquals(192, pattern(large).getImage().getWidth(), 1e-9, "64 pt");
                assertEquals(120, pattern(medium).getImage().getWidth(), 1e-9, "40 pt");
                assertEquals(108, pattern(grouped).getImage().getWidth(), 1e-9, "36 pt");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
            });
        }
    }

    @FxTest
    public void averagesTheVisiblePixels() throws Exception {
        // 2 x 2 blocks of black, white, white and transparent
        var checker = new ImageRegion(resource("checker-4x4.png"));
        // columns of gray 0, 100 and 200
        var columns = new ImageRegion(resource("columns-3x3.png"));
        // rows of gray 0, 100 and 200
        var rows = new ImageRegion(resource("rows-3x3.png"));
        // columns of gray 0, 30, ... 210, of which the middle four show
        var wide = new ImageRegion(resource("columns-8x4.png"));
        for (var region : List.of(checker, columns, rows, wide)) {
            region.setPrefSize(2, 2);
        }
        // a white column and a transparent one
        var half = new ImageRegion(resource("half-transparent-2x2.png"));
        half.setPrefSize(1, 1);
        var root = new Pane(checker, columns, rows, wide, half);
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 200, 200);
        try {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
                root.layout();
                var pixels = pattern(checker).getImage().getPixelReader();
                assertEquals(0xFF000000, pixels.getArgb(0, 0));
                assertEquals(0xFFFFFFFF, pixels.getArgb(1, 0));
                assertEquals(0xFFFFFFFF, pixels.getArgb(0, 1));
                assertEquals(0x00000000, pixels.getArgb(1, 1));

                // 1.5 source pixels each: (0 + 0.5 * 100) / 1.5 = 33.3 and (0.5 * 100 + 200) / 1.5 = 166.7
                pixels = pattern(columns).getImage().getPixelReader();
                for (int y = 0; y < 2; y++) {
                    assertEquals(0xFF212121, pixels.getArgb(0, y), "33");
                    assertEquals(0xFFA7A7A7, pixels.getArgb(1, y), "167");
                }
                pixels = pattern(rows).getImage().getPixelReader();
                for (int x = 0; x < 2; x++) {
                    assertEquals(0xFF212121, pixels.getArgb(x, 0), "33");
                    assertEquals(0xFFA7A7A7, pixels.getArgb(x, 1), "167");
                }

                // (60 + 90) / 2 = 75 and (120 + 150) / 2 = 135
                pixels = pattern(wide).getImage().getPixelReader();
                for (int y = 0; y < 2; y++) {
                    assertEquals(0xFF4B4B4B, pixels.getArgb(0, y), "75");
                    assertEquals(0xFF878787, pixels.getArgb(1, y), "135");
                }

                // averaged premultiplied, so the white keeps its color at half the alpha
                assertEquals(0x80FFFFFF, pattern(half).getImage().getPixelReader().getArgb(0, 0));
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
            });
        }
    }

    private static ImageRegion sized(ImageRegion region, double width, double height) {
        region.resize(width, height);
        region.layout();
        return region;
    }

    private static Image resource(String name) {
        var image = new Image(ImageRegionTest.class.getResource(name).toExternalForm());
        assertFalse(image.isError(), name);
        return image;
    }

    private static ImagePattern pattern(ImageRegion region) {
        Rectangle fill = region.getFillRectangle();
        assertTrue(fill.isVisible());
        return (ImagePattern) fill.getFill();
    }

}
