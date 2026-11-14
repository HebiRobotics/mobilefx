package us.hebi.mobilefx.controls;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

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
        write(image, out, !isOpaque(image));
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

    private static void write(Image image, OutputStream out, boolean alpha) throws IOException {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        var reader = image.getPixelReader();
        int bytesPerPixel = alpha ? 4 : 3;
        var argb = new int[width];
        var row = new byte[1 + bytesPerPixel * width]; // filter type 0 (none) up front

        var pixels = new ByteArrayOutputStream();
        try (var deflater = new DeflaterOutputStream(pixels)) {
            for (int y = 0; y < height; y++) {
                reader.getPixels(0, y, width, 1, PixelFormat.getIntArgbInstance(), argb, 0, width);
                for (int x = 0; x < width; x++) {
                    int pixel = argb[x];
                    int offset = 1 + bytesPerPixel * x;
                    row[offset] = (byte) (pixel >> 16);
                    row[offset + 1] = (byte) (pixel >> 8);
                    row[offset + 2] = (byte) pixel;
                    if (alpha) {
                        row[offset + 3] = (byte) (pixel >>> 24);
                    }
                }
                deflater.write(row);
            }
        }

        var png = new DataOutputStream(out);
        png.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        var header = new ByteArrayOutputStream();
        var headerData = new DataOutputStream(header);
        headerData.writeInt(width);
        headerData.writeInt(height);
        headerData.write(new byte[]{8, (byte) (alpha ? 6 : 2), 0, 0, 0}); // 8 bit, RGBA or RGB, deflate, filter method 0, no interlace
        chunk(png, "IHDR", header.toByteArray());
        chunk(png, "IDAT", pixels.toByteArray());
        chunk(png, "IEND", new byte[0]);
        png.flush();
    }

    private static void chunk(DataOutputStream out, String type, byte[] data) throws IOException {
        var typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        var crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.writeInt(data.length);
        out.write(typeBytes);
        out.write(data);
        out.writeInt((int) crc.getValue());
    }

    private PngWriter() {
    }

}
