package us.hebi.mobilefx.controls;

import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import us.hebi.mobilefx.testing.FxTest;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Bands give the bytes of PngWriter for the whole image, in the color type the caller names, and misuse throws
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public class PngEncoderTest {

    private static final int WIDTH = 37;
    private static final int HEIGHT = 50;

    @FxTest
    public void opaqueBandsMatchPngWriter() {
        assertBandsMatchPngWriter(image(-1, -1), 2);
    }

    @FxTest
    public void lateTransparentPixelMatchesPngWriter() {
        assertBandsMatchPngWriter(image(WIDTH - 1, HEIGHT - 1), 6);
    }

    @FxTest
    public void earlyTransparentPixelMatchesPngWriter() {
        assertBandsMatchPngWriter(image(3, 0), 6);
    }

    @FxTest
    public void countsRows() throws Exception {
        var png = new PngEncoder(WIDTH, false);
        var image = image(-1, -1);
        png.writeRows(image, 0, 7);
        png.writeRows(image, 7, 7);
        assertEquals(7, png.getHeight());
        png.writeRows(image, 40, HEIGHT);
        assertEquals(17, png.getHeight());
        assertEquals(WIDTH, png.getWidth());

        var bytes = png.toByteArray();
        assertEquals(WIDTH, ByteBuffer.wrap(bytes, 16, 4).getInt(), "IHDR width");
        assertEquals(17, ByteBuffer.wrap(bytes, 20, 4).getInt(), "IHDR height");
        var out = new ByteArrayOutputStream();
        png.writeTo(out);
        assertArrayEquals(bytes, out.toByteArray());
        var decoded = new Image(new ByteArrayInputStream(bytes));
        assertFalse(decoded.isError());
        assertEquals(17, decoded.getHeight());
        assertEquals(image.getPixelReader().getArgb(5, 40), decoded.getPixelReader().getArgb(5, 7));
    }

    @FxTest
    public void rejectsMisuse() {
        assertThrows(IllegalArgumentException.class, () -> new PngEncoder(0, false));
        var png = new PngEncoder(WIDTH, false);
        var other = assertThrows(IllegalArgumentException.class, () -> png.writeRows(new WritableImage(WIDTH - 1, 4), 0, 4));
        assertTrue(other.getMessage().contains("36"), other.getMessage());
        var image = image(-1, -1);
        assertThrows(IndexOutOfBoundsException.class, () -> png.writeRows(image, -1, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> png.writeRows(image, 0, HEIGHT + 1));
        assertThrows(IndexOutOfBoundsException.class, () -> png.writeRows(image, 5, 4));
        assertEquals(0, png.getHeight());
        assertThrows(IllegalStateException.class, png::toByteArray, "no rows");

        png.writeRows(image, 0, 1);
        png.toByteArray();
        assertThrows(IllegalStateException.class, () -> png.writeRows(image, 1, 2));
    }

    @FxTest
    public void rgbRejectsTransparentPixel() {
        var png = new PngEncoder(WIDTH, false);
        png.writeRows(image(-1, -1), 0, 3);
        var transparent = assertThrows(IllegalArgumentException.class, () -> png.writeRows(image(2, 4), 0, 10));
        assertTrue(transparent.getMessage().contains("row 7"), transparent.getMessage());
    }

    @FxTest
    public void unusableAfterThrow() {
        var png = new PngEncoder(WIDTH, false);
        assertThrows(IllegalArgumentException.class, () -> png.writeRows(image(2, 4), 0, 10));
        assertThrows(IllegalStateException.class, () -> png.writeRows(image(-1, -1), 0, 3));
        assertThrows(IllegalStateException.class, png::toByteArray);
    }

    @FxTest
    public void reusedBuffersMatchPngWriter() {
        var buffers = new PngEncoder.Buffers();
        var image = image(-1, -1);
        var narrow = new WritableImage(image.getPixelReader(), 0, 0, 5, HEIGHT);
        for (var expected : new Image[]{image, narrow, image}) {
            var png = new PngEncoder((int) expected.getWidth(), false, buffers);
            png.writeRows(expected, 0, HEIGHT);
            assertArrayEquals(PngWriter.encode(expected), png.toByteArray(), "width " + expected.getWidth());
        }
        var first = new PngEncoder(WIDTH, false, buffers);
        first.writeRows(image, 0, 1);
        var failed = new PngEncoder(WIDTH, false, buffers);
        assertThrows(IllegalStateException.class, first::toByteArray, "taken by the next one");
        assertThrows(IllegalArgumentException.class, () -> failed.writeRows(image(2, 4), 0, 10));
        var next = new PngEncoder(WIDTH, false, buffers);
        next.writeRows(image, 0, HEIGHT);
        assertArrayEquals(PngWriter.encode(image), next.toByteArray(), "after a failed one");
        buffers.end();
    }

    // fed in bands of a reused buffer as SnapshotWriter does, the last one by its row range
    private static void assertBandsMatchPngWriter(Image image, int colorType) {
        var expected = PngWriter.encode(image);
        assertEquals(colorType, expected[25], "IHDR color type");
        for (int rows : new int[]{1, 16, HEIGHT}) {
            var png = new PngEncoder(WIDTH, colorType == 6);
            var band = new WritableImage(WIDTH, rows);
            for (int y = 0; y < HEIGHT; y += rows) {
                int bandRows = Math.min(rows, HEIGHT - y);
                band.getPixelWriter().setPixels(0, 0, WIDTH, bandRows, image.getPixelReader(), 0, y);
                png.writeRows(band, 0, bandRows);
            }
            assertArrayEquals(expected, png.toByteArray(), "bands of " + rows);
        }
    }

    // opaque but for x, y if set
    private static WritableImage image(int transparentX, int transparentY) {
        var image = new WritableImage(WIDTH, HEIGHT);
        var writer = image.getPixelWriter();
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                writer.setArgb(x, y, 0xFF000000 | (37 * x) << 16 | (51 * y) << 8 | ((x * y * 9) ^ (y * 31)) & 0xFF);
            }
        }
        if (transparentX >= 0) {
            writer.setArgb(transparentX, transparentY, 0x80112233);
        }
        return image;
    }

}
