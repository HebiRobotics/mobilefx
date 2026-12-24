package us.hebi.mobilefx.controls;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.transform.Scale;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes snapshots of nodes as PNG files into a directory or a zip file. The file names contain the scale in the same
 * way as JavaFX expects it for scaled images, such as ios-dark/home@3x.png. This class is experimental and may change
 * in any release.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class SnapshotWriter implements AutoCloseable {

    /** Uses the scale of the window that shows the node, or 1 for a node without a window */
    public static final double DEVICE_SCALE = Double.NaN;

    /** Creates a writer for a directory, which is created if it does not exist */
    public static SnapshotWriter toDirectory(Path directory) {
        return new SnapshotWriter(Objects.requireNonNull(directory));
    }

    /**
     * Creates a writer for a new zip file. The images are stored without compression, and a snapshots.json manifest is
     * added at the end.
     */
    public static SnapshotWriter toZip(Path file) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            return toZip(new BufferedOutputStream(Files.newOutputStream(file)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Creates a writer for a zip in the given stream. Closing the writer also closes the stream. */
    public static SnapshotWriter toZip(OutputStream out) {
        return new SnapshotWriter(new ZipOutputStream(Objects.requireNonNull(out)));
    }

    private SnapshotWriter(Path root) {
        this.root = root;
        this.zip = null;
    }

    private SnapshotWriter(ZipOutputStream zip) {
        this.root = null;
        this.zip = zip;
    }

    /** The scale of the snapshots. The default is {@link #DEVICE_SCALE}. */
    public double getScale() {
        return scale;
    }

    public void setScale(double value) {
        if (!Double.isNaN(value) && !(value > 0 && !Double.isInfinite(value))) {
            throw new IllegalArgumentException("scale " + value);
        }
        scale = value;
    }

    /** The background behind the node. The default is white. */
    public Paint getFill() {
        return fill;
    }

    /**
     * Sets the background behind the node. The app stores expect RGB for screenshots, so snapshots of nodes are always
     * written without alpha, and the background has to be opaque.
     */
    public void setFill(Paint value) {
        if (!value.isOpaque()) {
            throw new IllegalArgumentException("fill not opaque: " + value);
        }
        fill = value;
    }

    /**
     * The directory for the next snapshots, relative to the root and with forward slashes, such as "de/ios-dark". The
     * default is the root.
     */
    public String getDirectory() {
        return directory;
    }

    public void setDirectory(String value) {
        if (value.startsWith("/") || value.contains("\\") || value.contains(":") || ("/" + value + "/").contains("/../")) {
            throw new IllegalArgumentException("directory " + value);
        }
        directory = value;
    }

    /**
     * The timestamp of all zip entries, written as UTC in the DOS time field. The default is the time when the writer
     * was created. It is ignored for a directory.
     */
    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant value) {
        int year = LocalDateTime.ofInstant(value, ZoneOffset.UTC).getYear();
        if (year < 1980 || year > 2107) {
            throw new IllegalArgumentException("timestamp outside the zip range: " + value);
        }
        timestamp = value;
    }

    /**
     * Adds an entry to the "info" object of the manifest, such as the app version. The entries keep the order in which
     * they were added. They are ignored for a directory.
     */
    public SnapshotWriter putInfo(String key, String value) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("key " + key);
        }
        info.put(key, Objects.requireNonNull(value, key));
        return this;
    }

    /**
     * Writes the current state of the node. The node should already have been laid out and drawn. After a change, call
     * this method in the callback of an asynchronous snapshot.
     * <ul>
     * <li>The root of a scene shows the content of the window, cut off at the size of the scene.</li>
     * <li>The content of a scroll pane shows the whole page, cut off at the width of the scene.</li>
     * </ul>
     * The method returns before the PNG is stored. If storing fails, the next call to write or close throws an
     * exception, and the writer can't be used anymore. FX thread only.
     */
    public void write(String name, Node node) {
        checkFxThread();
        double scale = resolveScale(node);
        var restore = NativeView.hideHoles(node);
        try {
            write(resolvePath(name, scale), node, scale, fill);
        } finally {
            restore.run();
        }
    }

    private static void checkFxThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("not on the FX thread: " + Thread.currentThread().getName());
        }
    }

    private double resolveScale(Node node) {
        if (!Double.isNaN(scale)) {
            return scale;
        }
        var window = node.getScene() == null ? null : node.getScene().getWindow();
        return window == null ? 1 : window.getOutputScaleX();
    }

    private void write(String path, Node node, double scale, Paint fill) {
        long start = System.nanoTime();
        transform.setX(scale);
        transform.setY(scale);
        params.setTransform(transform);
        params.setFill(fill);
        var scene = node.getScene();
        var bounds = scene != null && scene.getRoot() == node
                ? new Rectangle2D(0, 0, scene.getWidth() * scale, scene.getHeight() * scale)
                : computeSnapshotBounds(node, params);
        int x = (int) Math.floor(bounds.getMinX());
        int y = (int) Math.floor(bounds.getMinY());
        int width = Math.max((int) Math.ceil(bounds.getMaxX()) - x, 1);
        int height = Math.max((int) Math.ceil(bounds.getMaxY()) - y, 1);
        // Every write uses two buffers with the size of the scene, because nothing outside of the screen can show.
        // Wider nodes are cut off at the width of the scene, and taller nodes are written in bands with the height of
        // the scene. Larger images are not safe: the iPhone 14 Pro drew a page of 1179 x 12878 px blank, both as a
        // whole and in bands of 4096 px, but it renders a screen of 2556 px. The worker encodes one band while the next
        // one renders into the other buffer.
        // A snapshot into an existing image only renders the size of that image, so a short node or the last band only
        // uses a part of the buffer. The transparent pixel at the top left shows if a render did not happen. The RGB
        // encoder then throws, instead of writing the content of the previous band again.
        long waiting = System.nanoTime();
        resizeBuffers(scene, scale, width, height);
        long waited = System.nanoTime() - waiting;
        var page = new PendingSnapshot(path, Math.min(width, bufferWidth));
        int bandRows = bufferHeight;
        long rendering = 0;
        int bands = 0;
        for (int bandY = 0; bandY < height; bandY += bandRows) {
            checkFailure();
            int bandHeight = Math.min(bandRows, height - bandY);
            params.setViewport(new Rectangle2D(x, y + bandY, page.width, bandHeight));
            waiting = System.nanoTime();
            var band = takeBuffer();
            long rendered = System.nanoTime();
            waited += rendered - waiting;
            boolean last = bandY + bandRows >= height;
            try {
                band.getPixelWriter().setArgb(0, 0, 0);
                node.snapshot(params, band);
                rendering += System.nanoTime() - rendered;
                bands++;
                if (last) {
                    page.setup = System.nanoTime() - start - rendering - waited;
                    page.rendering = rendering;
                    page.waited = waited;
                    page.bands = bands;
                }
                worker.execute(() -> encode(page, band, bandHeight, last));
            } catch (RuntimeException | Error e) {
                returnBuffer(band);
                throw e;
            }
            if (last && zip != null) {
                entries.put(path, scale);
            }
        }
    }

    // Runs on the worker. Only the worker uses pngBuffers and stores node snapshots, so pages are encoded and stored in
    // the order of the writes.
    private void encode(PendingSnapshot page, WritableImage band, int rows, boolean last) {
        try {
            if (failure != null) {
                return;
            }
            long encoding = System.nanoTime();
            if (page.png == null) {
                page.png = new PngEncoder(page.width, false, pngBuffers);
            }
            page.png.writeRows(band, 0, rows);
            page.encoding += System.nanoTime() - encoding;
            if (!last) {
                return;
            }
            long stored = System.nanoTime();
            store(page.path, page.png);
            if (Boolean.getBoolean(TIMING)) {
                System.out.println("snapshot " + page.path + ", setup " + page.setup / 1_000_000
                        + " ms, render " + page.rendering / 1_000_000 + " ms in " + page.bands
                        + " bands, waited " + page.waited / 1_000_000 + " ms, encode " + page.encoding / 1_000_000
                        + " ms, store " + (System.nanoTime() - stored) / 1_000_000 + " ms");
            }
        } catch (RuntimeException | Error e) {
            failure = new IllegalStateException("snapshot " + page.path + " not written", e);
        } finally {
            returnBuffer(band);
        }
    }

    // The buffers have the size of the scene in physical px, or the size of the node if it has no scene. They are only
    // replaced when this size changes, and only after the worker has returned both buffers.
    private void resizeBuffers(Scene scene, double scale, int width, int height) {
        int newWidth = scene == null ? width : Math.max((int) Math.ceil(scene.getWidth() * scale), 1);
        int newHeight = Math.min(bandLimit, scene == null ? height : Math.max((int) Math.ceil(scene.getHeight() * scale), 1));
        if (newWidth != bufferWidth || newHeight != bufferHeight) {
            freeBuffers.acquireUninterruptibly(BUFFERS);
            buffers.clear();
            bufferWidth = newWidth;
            bufferHeight = newHeight;
            freeBuffers.release(BUFFERS);
        }
    }

    // blocks while the worker holds both buffers
    private WritableImage takeBuffer() {
        freeBuffers.acquireUninterruptibly();
        var buffer = buffers.poll();
        if (buffer != null) {
            return buffer;
        }
        try {
            return new WritableImage(bufferWidth, bufferHeight);
        } catch (RuntimeException | Error e) {
            freeBuffers.release();
            throw e;
        }
    }

    private void returnBuffer(WritableImage buffer) {
        buffers.add(buffer);
        freeBuffers.release();
    }

    // Computes the same size as Node.doSnapshot, which uses floats after the CSS and layout pass. The snapshot of 1 px
    // runs this pass.
    private static Rectangle2D computeSnapshotBounds(Node node, SnapshotParameters params) {
        params.setViewport(new Rectangle2D(0, 0, 1, 1));
        node.snapshot(params, null);
        params.setViewport(null);
        var bounds = params.getTransform().transform(node.getBoundsInParent());
        float minX = (float) bounds.getMinX();
        float minY = (float) bounds.getMinY();
        return new Rectangle2D(minX, minY, (float) bounds.getMaxX() - minX, (float) bounds.getMaxY() - minY);
    }

    /**
     * Writes an existing image, such as a snapshot with custom parameters. The file name contains the scale from
     * {@link #setScale}, which has to be set to the scale of the image. The image is written after all earlier node
     * snapshots. This method can be called from any thread.
     */
    public void write(String name, Image image) {
        if (Double.isNaN(scale)) {
            throw new IllegalStateException("an image needs the scale it was taken at");
        }
        var path = resolvePath(name, scale);
        freeBuffers.acquireUninterruptibly(BUFFERS);
        try {
            checkFailure();
            var png = PngWriter.createEncoder(image);
            if (zip != null) {
                entries.put(path, scale);
            }
            store(path, png);
        } finally {
            freeBuffers.release(BUFFERS);
        }
    }

    // returns the path relative to the root, called before the snapshot and the encoding so an error shows early
    private String resolvePath(String name, double scale) {
        if (closed) {
            throw new IllegalStateException("closed");
        }
        checkFailure();
        var path = (directory.isEmpty() || directory.endsWith("/") ? directory : directory + "/") + createFileName(name, scale);
        if (zip != null && entries.containsKey(path)) {
            throw new IllegalArgumentException("duplicate entry " + path);
        }
        return path;
    }

    private void checkFailure() {
        if (failure != null) {
            throw failure;
        }
    }

    private void store(String path, PngEncoder png) {
        if (zip != null) {
            try {
                var crc = new CheckedOutputStream(OutputStream.nullOutputStream(), new CRC32());
                png.writeTo(crc);
                writeEntry(path, png.finishAndGetSize(), crc.getChecksum().getValue(), png::writeTo);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return;
        }
        var file = root.resolve(path);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            try (var out = new BufferedOutputStream(Files.newOutputStream(file))) {
                png.writeTo(out);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // same as ImageTools.getScaledImageName: no suffix at a scale of 1, otherwise a suffix such as @2x or @2.625x
    private static String createFileName(String name, double scale) {
        if (name.isEmpty() || name.contains("/") || name.contains("\\")) {
            throw new IllegalArgumentException("name " + name);
        }
        if (name.endsWith(".png")) {
            return name;
        }
        if (name.contains(".")) {
            throw new IllegalArgumentException("name " + name);
        }
        if (scale == 1) {
            return name + ".png";
        }
        return name + "@" + formatDecimal(scale) + "x.png";
    }

    private static String formatDecimal(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private void writeEntry(String path, byte[] bytes) {
        var crc = new CRC32();
        crc.update(bytes);
        try {
            writeEntry(path, bytes.length, crc.getValue(), out -> out.write(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private interface Content {
        void writeTo(OutputStream out) throws IOException;
    }

    // Only the DOS time is set for an entry, so equal pixels result in an identical zip. The content is written
    // directly without a copy.
    private void writeEntry(String path, long size, long crc, Content content) throws IOException {
        var entry = new ZipEntry(path);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(size);
        entry.setCompressedSize(size);
        entry.setCrc(crc);
        // ZipEntry uses exactly 1980-01-01 00:00 as the marker for "before 1980", and adds an extra time field in the
        // time zone of the JVM. One millisecond later the DOS time is the same, but there is no extra field.
        var time = LocalDateTime.ofInstant(timestamp, ZoneOffset.UTC);
        entry.setTimeLocal(time.equals(DOS_EPOCH) ? time.plusNanos(1_000_000) : time);
        zip.putNextEntry(entry);
        content.writeTo(zip);
        zip.closeEntry();
    }

    /**
     * Waits until all snapshots are stored. For a zip it then writes the snapshots.json manifest and closes the file or
     * stream.
     */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        freeBuffers.acquireUninterruptibly(BUFFERS);
        worker.shutdown();
        pngBuffers.end();
        if (zip == null) {
            checkFailure();
            return;
        }
        try (zip) {
            checkFailure();
            writeManifest();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void writeManifest() {
        var json = new StringBuilder("{\n");
        json.append("  \"timestamp\": ").append(quote(LocalDateTime.ofInstant(timestamp, ZoneOffset.UTC).toString())).append(",\n");
        json.append("  \"platform\": ").append(quote(MobileOs.current().name().toLowerCase(Locale.ROOT))).append(",\n");
        if (!info.isEmpty()) {
            json.append("  \"info\": {");
            String separator = "\n";
            for (var fact : info.entrySet()) {
                json.append(separator).append("    ").append(quote(fact.getKey())).append(": ").append(quote(fact.getValue()));
                separator = ",\n";
            }
            json.append("\n  },\n");
        }
        json.append("  \"entries\": [");
        String separator = "\n";
        for (var entry : entries.entrySet()) {
            json.append(separator).append("    {\"path\": ").append(quote(entry.getKey()))
                    .append(", \"scale\": ").append(formatDecimal(entry.getValue())).append("}");
            separator = ",\n";
        }
        json.append(entries.isEmpty() ? "]\n}\n" : "\n  ]\n}\n");
        writeEntry("snapshots.json", json.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String quote(String value) {
        var json = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            if (c == '"' || c == '\\') {
                json.append('\\').append(c);
            } else if (c < 0x20) {
                json.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            } else {
                json.append(c);
            }
        }
        return json.append('"').toString();
    }

    /**
     * System property that prints the duration of each write if it is set to true, e.g.,
     * -Dmobilefx.snapshotWriter.timing=true
     */
    public static final String TIMING = "mobilefx.snapshotWriter.timing";
    static int bandLimit = Integer.MAX_VALUE;
    private static final LocalDateTime DOS_EPOCH = LocalDateTime.of(1980, 1, 1, 0, 0);
    private final Path root;
    private final ZipOutputStream zip;
    private final Map<String, Double> entries = new LinkedHashMap<>();
    private final Map<String, String> info = new LinkedHashMap<>();
    private Instant timestamp = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private boolean closed;
    private double scale = DEVICE_SCALE;
    private Paint fill = Color.WHITE;
    private String directory = "";
    private final SnapshotParameters params = new SnapshotParameters();
    private final Scale transform = new Scale();

    // The FX thread takes a free buffer and renders a snapshot into it. The worker encodes and stores the content, and
    // then returns the buffer.
    private static final int BUFFERS = 2;
    private final Semaphore freeBuffers = new Semaphore(BUFFERS);
    private final Queue<WritableImage> buffers = new ConcurrentLinkedQueue<>();
    private int bufferWidth;
    private int bufferHeight;
    private final PngEncoder.Buffers pngBuffers = new PngEncoder.Buffers();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "snapshot-png");
        thread.setDaemon(true);
        return thread;
    });
    private volatile RuntimeException failure;

    // The encoder and the timing of a single write. The FX thread sets its values before it hands over the last band.
    private static final class PendingSnapshot {

        PendingSnapshot(String path, int width) {
            this.path = path;
            this.width = width;
        }

        final String path;
        final int width;
        PngEncoder png;
        long setup;
        long rendering;
        long waited;
        long encoding;
        int bands;

    }

}
