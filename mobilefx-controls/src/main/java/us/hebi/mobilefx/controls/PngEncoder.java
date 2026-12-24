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
 * A PNG written in bands of rows, for an image too tall to hold at once. It gives the same bytes as {@link PngWriter}
 * for the same pixels. After ByteArrayOutputStream. Any one thread.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
final class PngEncoder {

    /** [px] one stream of the given color type. RGB throws on a pixel that is not opaque. */
    PngEncoder(int width, boolean alpha) {
        this(width, alpha, new Buffers(), true);
    }

    /** The same in reused buffers, which hold its file until the next encoder takes them */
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
     * Appends the rows from fromRow inclusive to toRow exclusive of an image of this width or wider, using its left
     * columns, such as of a reused screen buffer. The encoder is unusable after a throw from the rows.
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
            // Rows are deflated together, as every call into the deflater pins its arrays in a native image.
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

    // ends the deflater's native memory now instead of with the Cleaner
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

    /** Writes the PNG file and leaves the stream open. No more rows can be added after it. */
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

    /** [bytes] of the PNG file, which ends the rows */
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
     * The arrays and deflater of one encoder after another, such as a writer's, so they grow once. {@link #end} frees
     * them.
     */
    static final class Buffers {

        /** Ends the deflater's native memory, after which no encoder can start in them */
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

    // the deflated rows, read in place instead of copied out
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
