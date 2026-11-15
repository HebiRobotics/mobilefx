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
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An image that covers its region and is cut around the middle or fits inside it, without a size of its own, with the
 * corners of the background's radius, and the background until the image has a size
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ImageRegionTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void coversAndCropsAroundTheMiddle() throws Exception {
        FxTester.runAndWait(() -> {
            // landscape in portrait: as high as the region, wider and centered
            var portrait = sized(new ImageRegion(new WritableImage(300, 200)), 100, 200);
            var pattern = pattern(portrait);
            assertEquals(200, pattern.getHeight(), 1e-9);
            assertEquals(300, pattern.getWidth(), 1e-9);
            assertEquals(-100, pattern.getX(), 1e-9);
            assertEquals(0, pattern.getY(), 1e-9);
            assertEquals(100, portrait.fill().getWidth());
            assertEquals(200, portrait.fill().getHeight());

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
        FxTester.runAndWait(() -> {
            // landscape in portrait: as wide as the region, in the middle of its height
            var portrait = new ImageRegion(new WritableImage(300, 200));
            portrait.setContentScale(ImageRegion.ContentScale.FIT);
            sized(portrait, 100, 200);
            var fill = portrait.fill();
            assertEquals(0, fill.getLayoutX(), 1e-9);
            assertEquals(200 / 3.0, fill.getLayoutY(), 1e-9);
            assertEquals(100, fill.getWidth(), 1e-9);
            assertEquals(200 / 3.0, fill.getHeight(), 1e-9);
            var pattern = pattern(portrait);
            assertEquals(0, pattern.getX(), 1e-9);
            assertEquals(0, pattern.getY(), 1e-9);
            assertEquals(100, pattern.getWidth(), 1e-9);
            assertEquals(200 / 3.0, pattern.getHeight(), 1e-9);

            // portrait in landscape within the padding: as high as the inside, in the middle of its width
            var landscape = new ImageRegion(new WritableImage(100, 400));
            landscape.setPadding(new Insets(10));
            landscape.setContentScale(ImageRegion.ContentScale.FIT);
            sized(landscape, 220, 120);
            fill = landscape.fill();
            assertEquals(10 + 87.5, fill.getLayoutX(), 1e-9);
            assertEquals(10, fill.getLayoutY(), 1e-9);
            assertEquals(25, fill.getWidth(), 1e-9);
            assertEquals(100, fill.getHeight(), 1e-9);

            // the corners are the image's own
            landscape.setBackground(new Background(new BackgroundFill(Color.GRAY, new CornerRadii(100), Insets.EMPTY)));
            landscape.requestLayout();
            landscape.layout();
            assertEquals(25, landscape.fill().getArcWidth(), 1e-9);
        });
    }

    @FxTest
    public void switchesBetweenCropAndFit() throws Exception {
        FxTester.runAndWait(() -> {
            var region = sized(new ImageRegion(new WritableImage(300, 200)), 100, 200);
            var cropped = pattern(region);
            region.setContentScale(ImageRegion.ContentScale.FIT);
            region.layout();
            assertNotSame(cropped, region.fill().getFill());
            assertEquals(100, pattern(region).getWidth(), 1e-9);
            region.setContentScale(ImageRegion.ContentScale.CROP);
            region.layout();
            assertEquals(300, pattern(region).getWidth(), 1e-9);
            assertEquals(ImageRegion.ContentScale.CROP, new ImageRegion().getContentScale(), "by default");
        });
    }

    @FxTest
    public void hasNoSizeOfItsOwn() throws Exception {
        FxTester.runAndWait(() -> {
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
            FxTester.runAndWait(() -> {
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
                assertEquals(0, square.fill().getArcWidth(), platform.name());
                assertEquals(24, rounded.fill().getArcWidth(), platform.name());
                assertEquals(24, rounded.fill().getArcHeight(), platform.name());
                assertEquals(60, pill.fill().getArcWidth(), "half the shorter side, " + platform.name());
            });
        }
    }

    @FxTest
    public void showsTheBackgroundUntilTheImageHasASize() throws Exception {
        FxTester.runAndWait(() -> {
            var region = sized(new ImageRegion(), 100, 100);
            assertFalse(region.fill().isVisible(), "no image");

            // one that failed to load, which has no size as one that is still loading
            region.setImage(new Image("file:/no/such/picture.png"));
            assertEquals(0, region.getImage().getWidth());
            region.layout();
            assertFalse(region.fill().isVisible(), "an image without a size");

            region.setImage(new WritableImage(50, 50));
            region.layout();
            assertTrue(region.fill().isVisible(), "a loaded image");

            region.setImage(null);
            region.layout();
            assertFalse(region.fill().isVisible(), "none again");
        });
    }

    @FxTest
    public void keepsThePatternAtRest() throws Exception {
        FxTester.runAndWait(() -> {
            var region = sized(new ImageRegion(new WritableImage(300, 200)), 100, 200);
            var pattern = pattern(region);
            region.requestLayout();
            region.layout();
            assertSame(pattern, region.fill().getFill(), "same size, same image");
            region.resize(120, 200);
            region.layout();
            assertNotSame(pattern, region.fill().getFill(), "a new size");
        });
    }

    @FxTest
    public void drawsAPictureScaledToItsPixels() throws Exception {
        var picture = new WritableImage(300, 200);
        var first = new ImageRegion(picture);
        var second = new ImageRegion(picture);
        var small = new ImageRegion(new WritableImage(40, 40));
        for (var region : List.of(first, second, small)) {
            region.setPrefSize(50, 50);
        }
        var root = new Pane(first, second, small);
        var scene = FxTester.showScene(() -> new Scene(root), 200, 200);
        try {
            FxTester.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
                root.layout();
                // as wide as 75 x 50 is drawn, at the window's pixels
                assertEquals(75, pattern(first).getImage().getWidth(), 1e-9, "at 1x");
                assertEquals(50, pattern(first).getImage().getHeight(), 1e-9, "at 1x");
                stage.setRenderScaleX(2);
                stage.setRenderScaleY(2);
                root.layout();
                assertEquals(150, pattern(first).getImage().getWidth(), 1e-9, "at 2x");
                assertEquals(100, pattern(first).getImage().getHeight(), 1e-9, "at 2x");
                assertEquals(75, pattern(first).getWidth(), 1e-9, "the same rectangle");
                assertSame(pattern(first).getImage(), pattern(second).getImage(), "one picture of the same image and size");
                assertSame(small.getImage(), pattern(small).getImage(), "a source that is not larger");
                stage.setRenderScaleX(4);
                stage.setRenderScaleY(4);
                root.layout();
                assertSame(picture, pattern(first).getImage(), "a source that is not larger at 4x");
                stage.setRenderScaleX(1.5);
                stage.setRenderScaleY(1.5);
                root.layout();
                assertEquals(113, pattern(first).getImage().getWidth(), 1e-9, "at 1.5x");
                assertEquals(75, pattern(first).getImage().getHeight(), 1e-9, "at 1.5x");
                root.getChildren().remove(first);
                first.layout();
                assertSame(picture, pattern(first).getImage(), "without a window");
            });
        } finally {
            FxTester.runAndWait(() -> {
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

    private static ImagePattern pattern(ImageRegion region) {
        Rectangle fill = region.fill();
        assertTrue(fill.isVisible());
        return (ImagePattern) fill.getFill();
    }

}
