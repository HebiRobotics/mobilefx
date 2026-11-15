package us.hebi.mobilefx.controls;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/**
 * A PNG written in bands of rows, for an image too tall to hold at once, with the bytes of {@link PngWriter} for the
 * same pixels. After ByteArrayOutputStream. Any one thread.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
final class PngEncoder {

    /** [px] one stream of the given color type, RGB throws on a pixel that is not opaque */
    PngEncoder(int width, boolean alpha) {
        if (width < 1) {
            throw new IllegalArgumentException("width " + width);
        }
        this.width = width;
        this.alpha = alpha;
        this.argb = new int[width];
        pixels = new ByteArrayOutputStream();
        stream = new DeflaterOutputStream(pixels);
        row = new byte[1 + (alpha ? 4 : 3) * width]; // filter type 0 (none) up front
    }

    public int getWidth() {
        return width;
    }

    /** [px] the rows written so far */
    public int getHeight() {
        return height;
    }

    /**
     * Appends the rows from fromRow inclusive to toRow exclusive of an image of this width, e.g. a reused band buffer.
     * The encoder is unusable after a throw from the rows.
     */
    public void write(Image image, int fromRow, int toRow) {
        if (idat != null) {
            throw new IllegalStateException("already written with " + height + " rows");
        }
        checkUsable();
        if ((int) image.getWidth() != width) {
            throw new IllegalArgumentException("width " + (int) image.getWidth() + " instead of " + width);
        }
        Objects.checkFromToIndex(fromRow, toRow, (int) image.getHeight());
        var reader = image.getPixelReader();
        try {
            for (int y = fromRow; y < toRow; y++) {
                reader.getPixels(0, y, width, 1, PixelFormat.getIntArgbInstance(), argb, 0, width);
                if (!alpha && !isOpaque(argb)) {
                    throw new IllegalArgumentException("pixel not opaque in row " + height + " of an RGB png");
                }
                stream.write(row());
                height++;
            }
        } catch (IOException e) {
            discard(e);
            throw new UncheckedIOException(e);
        } catch (RuntimeException | Error e) {
            discard(e);
            throw e;
        }
    }

    // ends the deflater's native memory now instead of with the Cleaner
    private void discard(Throwable cause) {
        try {
            stream.close();
        } catch (IOException e) {
            cause.addSuppressed(e);
        }
        stream = null;
        pixels = null;
        row = null;
    }

    private void checkUsable() {
        if (stream == null) {
            throw new IllegalStateException("unusable after a failed write");
        }
    }

    private static boolean isOpaque(int[] argb) {
        for (int pixel : argb) {
            if ((pixel >>> 24) != 0xFF) {
                return false;
            }
        }
        return true;
    }

    private byte[] row() {
        int bytesPerPixel = alpha ? 4 : 3;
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
        return row;
    }

    /** Writes the PNG file, after which no more rows can be added, and leaves the stream open */
    public void writeTo(OutputStream out) throws IOException {
        finish();
        var png = new DataOutputStream(out);
        png.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        var header = new ByteArrayOutputStream();
        var headerData = new DataOutputStream(header);
        headerData.writeInt(width);
        headerData.writeInt(height);
        headerData.write(new byte[]{8, (byte) (alpha ? 6 : 2), 0, 0, 0}); // 8 bit, RGBA or RGB, deflate, filter method 0, no interlace
        chunk(png, "IHDR", header.toByteArray());
        chunk(png, "IDAT", idat);
        chunk(png, "IEND", new byte[0]);
        png.flush();
    }

    public byte[] toByteArray() {
        var png = new ByteArrayOutputStream();
        try {
            writeTo(png);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return png.toByteArray();
    }

    private void finish() throws IOException {
        if (idat != null) {
            return;
        }
        checkUsable();
        if (height == 0) {
            throw new IllegalStateException("no rows");
        }
        stream.close();
        idat = pixels.toByteArray();
        stream = null;
        pixels = null;
        row = null;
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

    private final int width;
    private final boolean alpha;
    private final int[] argb;
    private ByteArrayOutputStream pixels;
    private DeflaterOutputStream stream;
    private byte[] row;
    private int height;
    private byte[] idat;

}
