package us.hebi.mobilefx.controls;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;

/**
 * Writes a JavaFX image as a PNG with 8 bit per channel. It does not need AWT, so it also works on the phones.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class PngWriter {

    /**
     * Returns the image as the bytes of a PNG file. The app stores expect RGB, so an opaque image is written as RGB.
     * Any other image is written as RGBA.
     */
    public static byte[] encode(Image image) {
        var png = new ByteArrayOutputStream();
        try {
            write(image, png);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return png.toByteArray();
    }

    /**
     * Writes the image as a PNG file and leaves the stream open. An opaque image is written as RGB, and any other image
     * as RGBA.
     */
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
