package us.hebi.mobilefx.controls;

import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pixels read back as written, transparency included, and a snapshot saves as a PNG of its size
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class PngWriterTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void pixelsReadBack() {
        FxTester.runAndWait(() -> {
            int width = 7, height = 5;
            var image = new WritableImage(width, height);
            var writer = image.getPixelWriter();
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int alpha = switch (x % 3) {
                        case 0 -> 0xFF;
                        case 1 -> 0x00;
                        default -> 0x80;
                    };
                    writer.setArgb(x, y, alpha << 24 | (37 * x) << 16 | (51 * y) << 8 | (x * y * 9));
                }
            }

            var decoded = new Image(new ByteArrayInputStream(PngWriter.encode(image)));
            assertFalse(decoded.isError());
            assertEquals(width, decoded.getWidth());
            assertEquals(height, decoded.getHeight());
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int expected = image.getPixelReader().getArgb(x, y);
                    int actual = decoded.getPixelReader().getArgb(x, y);
                    assertEquals(Integer.toHexString(expected), Integer.toHexString(actual), "pixel " + x + ", " + y);
                }
            }
        });
    }

    @FxTest
    public void opaquePixelsReadBackAsRgb() {
        FxTester.runAndWait(() -> {
            var image = new WritableImage(3, 2);
            for (int i = 0; i < 6; i++) {
                image.getPixelWriter().setArgb(i % 3, i / 3, 0xFF000000 | 0x2A0000 * i | 0x0033 * i);
            }

            var png = PngWriter.encode(image, false);
            assertEquals(2, png[25], "IHDR color type");
            var decoded = new Image(new ByteArrayInputStream(png));
            for (int i = 0; i < 6; i++) {
                assertEquals(image.getPixelReader().getArgb(i % 3, i / 3), decoded.getPixelReader().getArgb(i % 3, i / 3));
            }
        });
    }

    @FxTest
    public void savesTwiceThePixelsAtScaleTwo() throws Exception {
        var file = Path.of("target", "png-writer", "300x200@2.png");
        Files.deleteIfExists(file);
        FxTester.runAndWait(() -> {
            var region = new Region();
            region.setPrefSize(300, 200);
            new Scene(new Group(region));
            Nodes.saveSnapshot(region, file, 2, Color.web("#E96E38"));
        });

        var png = Files.readAllBytes(file);
        assertEquals(2, png[25], "IHDR color type");
        var decoded = new Image(file.toUri().toString());
        assertEquals(600, decoded.getWidth());
        assertEquals(400, decoded.getHeight());
        assertEquals(0xFFE96E38, decoded.getPixelReader().getArgb(599, 399));
    }

    @FxTest
    public void savesOnePixelSnapshot() throws Exception {
        assertSnapshotSaves(1, 1);
    }

    @FxTest
    public void savesPageSizedSnapshot() throws Exception {
        assertSnapshotSaves(300, 200);
    }

    private static void assertSnapshotSaves(int width, int height) throws Exception {
        var file = Path.of("target", "png-writer", width + "x" + height + ".png");
        Files.deleteIfExists(file);
        FxTester.runAndWait(() -> {
            var region = new Region();
            region.setPrefSize(width, height);
            region.setBackground(Background.fill(Color.web("#E96E38")));
            new Scene(new Group(region));
            assertEquals(file, Nodes.saveSnapshot(region, file));
        });

        var decoded = new Image(file.toUri().toString());
        assertFalse(decoded.isError());
        assertEquals(width, decoded.getWidth());
        assertEquals(height, decoded.getHeight());
        assertEquals(0xFFE96E38, decoded.getPixelReader().getArgb(width - 1, height - 1));
    }

}
