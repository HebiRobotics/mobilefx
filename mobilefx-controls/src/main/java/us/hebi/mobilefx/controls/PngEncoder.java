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
import java.util.zip.Deflater;

/**
 * Writes a PNG in bands of rows, for images that are too tall to keep in memory at once. The bytes are the same as
 * those of {@link PngWriter} for the same pixels. The methods are similar to ByteArrayOutputStream. It can be used on
 * any thread, but only on one at a time.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
final class PngEncoder {

    /**
     * Creates an encoder for a single file. The width is in pixels. Without alpha, a pixel that is not opaque throws.
     */
    PngEncoder(int width, boolean alpha) {
        this(width, alpha, new Buffers(), true);
    }

    /**
     * Creates an encoder with reused buffers. They hold the file until the next encoder starts with the same buffers.
     */
    PngEncoder(int width, boolean alpha, Buffers buffers) {
        this(width, alpha, buffers, false);
    }

    private PngEncoder(int width, boolean alpha, Buffers buffers, boolean owned) {
        if (width < 1) {
            throw new IllegalArgumentException("width " + width);
        }
        this.width = width;
        this.alpha = alpha;
        this.buffers = Objects.requireNonNull(buffers);
        this.owned = owned;
        rowBytes = 1 + (alpha ? 4 : 3) * width; // filter type 0 (none) up front
        batch = Math.max(STAGING / rowBytes, 1) * rowBytes;
        buffers.start(this, width, batch);
    }

    public int getWidth() {
        return width;
    }

    /** [px] the rows written so far */
    public int getHeight() {
        return height;
    }

    /**
     * Appends the rows from fromRow (inclusive) to toRow (exclusive). The image can be wider than the PNG, such as a
     * reused screen buffer. In this case only the left columns are written. The encoder can't be used anymore after an
     * exception from reading or writing the rows.
     */
    public void writeRows(Image image, int fromRow, int toRow) {
        if (finished) {
            throw new IllegalStateException("already written with " + height + " rows");
        }
        checkUsable();
        if ((int) image.getWidth() < width) {
            throw new IllegalArgumentException("width " + (int) image.getWidth() + " below " + width);
        }
        Objects.checkFromToIndex(fromRow, toRow, (int) image.getHeight());
        var reader = image.getPixelReader();
        var argb = buffers.argb;
        try {
            // Several rows are deflated together, because every call into the deflater pins its arrays in a native
            // image.
            int staged = 0;
            for (int y = fromRow; y < toRow; y++) {
                reader.getPixels(0, y, width, 1, PixelFormat.getIntArgbInstance(), argb, 0, width);
                if (!alpha && !isOpaque(argb, width)) {
                    throw new IllegalArgumentException("pixel not opaque in row " + height + " of an RGB png");
                }
                stageRow(staged);
                staged += rowBytes;
                height++;
                if (staged == batch) {
                    deflate(staged);
                    staged = 0;
                }
            }
            deflate(staged);
        } catch (RuntimeException | Error e) {
            discard();
            throw e;
        }
    }

    // as DeflaterOutputStream.write
    private void deflate(int length) {
        if (length == 0) {
            return;
        }
        buffers.deflater.setInput(buffers.rows, 0, length);
        while (!buffers.deflater.needsInput()) {
            drain();
        }
    }

    private void drain() {
        int length = buffers.deflater.deflate(buffers.deflated, 0, buffers.deflated.length);
        buffers.idat.write(buffers.deflated, 0, length);
    }

    // frees the native memory of the deflater now instead of waiting for the Cleaner
    private void discard() {
        usable = false;
        if (owned) {
            buffers.end();
        }
    }

    private void checkUsable() {
        if (!usable) {
            throw new IllegalStateException("unusable after a failed write");
        }
        if (buffers.encoder != this) {
            throw new IllegalStateException("buffers taken by the next encoder");
        }
    }

    private static boolean isOpaque(int[] argb, int width) {
        for (int x = 0; x < width; x++) {
            if ((argb[x] >>> 24) != 0xFF) {
                return false;
            }
        }
        return true;
    }

    // writes the row at the offset in the staged rows, starting with the filter byte
    private void stageRow(int start) {
        var rows = buffers.rows;
        var argb = buffers.argb;
        int bytesPerPixel = alpha ? 4 : 3;
        rows[start] = 0;
        for (int x = 0; x < width; x++) {
            int pixel = argb[x];
            int offset = start + 1 + bytesPerPixel * x;
            rows[offset] = (byte) (pixel >> 16);
            rows[offset + 1] = (byte) (pixel >> 8);
            rows[offset + 2] = (byte) pixel;
            if (alpha) {
                rows[offset + 3] = (byte) (pixel >>> 24);
            }
        }
    }

    /** Writes the PNG file and leaves the stream open. No more rows can be added afterwards. */
    public void writeTo(OutputStream out) throws IOException {
        finish();
        var png = new DataOutputStream(out);
        png.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        var header = new ByteArrayOutputStream();
        var headerData = new DataOutputStream(header);
        headerData.writeInt(width);
        headerData.writeInt(height);
        headerData.write(new byte[]{8, (byte) (alpha ? 6 : 2), 0, 0, 0}); // 8 bit, RGBA or RGB, deflate, filter method 0, no interlace
        var headerBytes = header.toByteArray();
        writeChunk(png, "IHDR", headerBytes, headerBytes.length);
        writeChunk(png, "IDAT", buffers.idat.getArray(), buffers.idat.size());
        writeChunk(png, "IEND", headerBytes, 0);
        png.flush();
    }

    /** Finishes the PNG and returns the file size in bytes. No more rows can be added afterwards. */
    public long finishAndGetSize() {
        finish();
        return SIGNATURE_AND_CHUNKS + 13 + buffers.idat.size();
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

    private void finish() {
        checkUsable();
        if (finished) {
            return;
        }
        if (height == 0) {
            throw new IllegalStateException("no rows");
        }
        buffers.deflater.finish();
        while (!buffers.deflater.finished()) {
            drain();
        }
        finished = true;
        if (owned) {
            buffers.end();
        }
    }

    private static void writeChunk(DataOutputStream out, String type, byte[] data, int length) throws IOException {
        var typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        var crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data, 0, length);
        out.writeInt(length);
        out.write(typeBytes);
        out.write(data, 0, length);
        out.writeInt((int) crc.getValue());
    }

    /**
     * The arrays and the deflater, which can be reused by one encoder after another. This way the arrays only grow
     * once. {@link #end} frees the native memory.
     */
    static final class Buffers {

        /** Frees the native memory of the deflater. No encoder can start with these buffers afterwards. */
        void end() {
            deflater.end();
        }

        private void start(PngEncoder encoder, int width, int batch) {
            deflater.reset();
            idat.reset();
            if (rows.length < batch) {
                rows = new byte[batch];
            }
            if (argb.length < width) {
                argb = new int[width];
            }
            this.encoder = encoder;
        }

        // the fastest level, 2.4x faster than the default for 36 % larger UI screenshots
        private final Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        private final Bytes idat = new Bytes();
        private final byte[] deflated = new byte[STAGING];
        private byte[] rows = new byte[0];
        private int[] argb = new int[0];
        private PngEncoder encoder;

    }

    // gives access to the deflated rows without a copy
    private static final class Bytes extends ByteArrayOutputStream {
        Bytes() {
            super(STAGING);
        }

        byte[] getArray() {
            return buf;
        }
    }

    private final int width;
    private final boolean alpha;
    private static final int STAGING = 64 * 1024;
    private static final int SIGNATURE_AND_CHUNKS = 8 + 3 * 12; // the signature, then length, type and CRC per chunk
    private final Buffers buffers;
    private final boolean owned;
    private final int rowBytes;
    private final int batch;
    private int height;
    private boolean usable = true;
    private boolean finished;

}
