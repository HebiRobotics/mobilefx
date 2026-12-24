package us.hebi.mobilefx.controls;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;

/**
 * A JavaFX image as an 8 bit RGBA or RGB PNG, without AWT, so also on the phones
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class PngWriter {

    /** The image as the bytes of a PNG file, RGB when the image is opaque, as the app stores want */
    public static byte[] encode(Image image) {
        var png = new ByteArrayOutputStream();
        try {
            write(image, png);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return png.toByteArray();
    }

    /** Writes the image as a PNG file, RGB when the image is opaque, and leaves the stream open */
    public static void write(Image image, OutputStream out) throws IOException {
        createEncoder(image).writeTo(out);
    }

    /** Returns an encoder that contains the image, with alpha only if the image needs it */
    static PngEncoder createEncoder(Image image) {
        var png = new PngEncoder((int) image.getWidth(), !isOpaque(image));
        png.writeRows(image, 0, (int) image.getHeight());
        return png;
    }

    private static boolean isOpaque(Image image) {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        var reader = image.getPixelReader();
        var argb = new int[width];
        for (int y = 0; y < height; y++) {
            reader.getPixels(0, y, width, 1, PixelFormat.getIntArgbInstance(), argb, 0, width);
            for (int pixel : argb) {
                if ((pixel >>> 24) != 0xFF) {
                    return false;
                }
            }
        }
        return true;
    }

    private PngWriter() {
    }

}
