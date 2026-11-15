package us.hebi.mobilefx.controls;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.transform.Transform;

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
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Snapshots of nodes as PNG files in a directory tree or one zip, named as JavaFX names scaled images, e.g. ios-dark/home@3x.png
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class SnapshotWriter implements AutoCloseable {

    /** The scale of the node's window, 1 without one, e.g. on the JVM */
    public static final double DEVICE_SCALE = Double.NaN;

    /** Writes into the directory, which it creates as needed */
    public static SnapshotWriter toDirectory(Path directory) {
        return new SnapshotWriter(Objects.requireNonNull(directory));
    }

    /** Writes into a new zip file with stored entries and a snapshots.json manifest */
    public static SnapshotWriter toZip(Path file) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            return toZip(new BufferedOutputStream(Files.newOutputStream(file)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Writes a zip into the stream, which is closed with the writer */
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

    /** {@link #DEVICE_SCALE} by default */
    public double getScale() {
        return scale;
    }

    public void setScale(double value) {
        if (!Double.isNaN(value) && !(value > 0 && !Double.isInfinite(value))) {
            throw new IllegalArgumentException("scale " + value);
        }
        scale = value;
    }

    /** Opaque, white by default, so the snapshots are written as RGB, as the app stores want */
    public Paint getFill() {
        return fill;
    }

    /** Opaque, a snapshot of a node is always RGB */
    public void setFill(Paint value) {
        if (!value.isOpaque()) {
            throw new IllegalArgumentException("fill not opaque: " + value);
        }
        fill = value;
    }

    /** Where the next writes go, relative to the root with forward slashes, e.g. "de/ios-dark", the root by default */
    public String getDirectory() {
        return directory;
    }

    public void setDirectory(String value) {
        if (value.startsWith("/") || value.contains("\\") || value.contains(":") || ("/" + value + "/").contains("/../")) {
            throw new IllegalArgumentException("directory " + value);
        }
        directory = value;
    }

    /** The time of every zip entry as UTC in the DOS field, by default when the writer was created, ignored for a directory */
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

    /** Adds a fact to the manifest's "info" object in the order put, e.g. the app version, ignored for a directory */
    public SnapshotWriter putInfo(String key, String value) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("key " + key);
        }
        info.put(key, Objects.requireNonNull(value, key));
        return this;
    }

    /**
     * Writes the node as it shows now, so lay it out and draw it first. A scene's root is the window as shown, cut to
     * the scene, a scroll pane's content the whole page. FX thread only.
     */
    public void write(String name, Node node) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("not on the FX thread: " + Thread.currentThread().getName());
        }
        double scale = this.scale;
        if (Double.isNaN(scale)) {
            var window = node.getScene() == null ? null : node.getScene().getWindow();
            scale = window == null ? 1 : window.getOutputScaleX();
        }
        var path = path(name, scale);
        var params = new SnapshotParameters();
        params.setTransform(Transform.scale(scale, scale));
        params.setFill(fill);
        var scene = node.getScene();
        var bounds = scene != null && scene.getRoot() == node
                ? new Rectangle2D(0, 0, scene.getWidth() * scale, scene.getHeight() * scale)
                : snapshotBounds(node, params);
        int x = (int) Math.floor(bounds.getMinX());
        int y = (int) Math.floor(bounds.getMinY());
        int width = Math.max((int) Math.ceil(bounds.getMaxX()) - x, 1);
        int height = Math.max((int) Math.ceil(bounds.getMaxY()) - y, 1);
        if (width <= tileSize && height <= tileSize) {
            if (scene != null && scene.getRoot() == node) {
                params.setViewport(bounds);
            }
            write(path, PngWriter.encoder(node.snapshot(params, null)), scale);
            return;
        }
        // the iPhone 14 Pro (iOS 27) drew a 1179 x 12878 px page blank, whole and in tiles of 4096 px, but complete in
        // tiles of 2048 px. The cause is unknown, so the 2048 is measured, not derived. The bands are encoded as they
        // come, so only one is held, and a snapshot into an image renders the image's size, so the last band and tile
        // use part of the buffer. A render that does not happen leaves the transparent mark, which the RGB encoder
        // rejects, instead of the band before.
        var png = new PngEncoder(width, false);
        var band = new WritableImage(width, Math.min(tileSize, height));
        var tile = width > tileSize ? new WritableImage(tileSize, (int) band.getHeight()) : null;
        for (int bandY = 0; bandY < height; bandY += tileSize) {
            int bandHeight = Math.min(tileSize, height - bandY);
            if (tile == null) {
                params.setViewport(new Rectangle2D(x, y + bandY, width, bandHeight));
                band.getPixelWriter().setArgb(0, 0, 0);
                node.snapshot(params, band);
            } else {
                for (int tileX = 0; tileX < width; tileX += tileSize) {
                    int tileWidth = Math.min(tileSize, width - tileX);
                    params.setViewport(new Rectangle2D(x + tileX, y + bandY, tileWidth, bandHeight));
                    tile.getPixelWriter().setArgb(0, 0, 0);
                    node.snapshot(params, tile);
                    band.getPixelWriter().setPixels(tileX, 0, tileWidth, bandHeight, tile.getPixelReader(), 0, 0);
                }
            }
            png.write(band, 0, bandHeight);
        }
        write(path, png, scale);
    }

    // as Node.doSnapshot sizes its image: in floats after the CSS and layout pass, which a 1 px snapshot runs
    private static Rectangle2D snapshotBounds(Node node, SnapshotParameters params) {
        params.setViewport(new Rectangle2D(0, 0, 1, 1));
        node.snapshot(params, null);
        params.setViewport(null);
        var bounds = params.getTransform().transform(node.getBoundsInParent());
        float minX = (float) bounds.getMinX();
        float minY = (float) bounds.getMinY();
        return new Rectangle2D(minX, minY, (float) bounds.getMaxX() - minX, (float) bounds.getMaxY() - minY);
    }

    /** Writes the image as it is, e.g. a snapshot with its own parameters, named with the scale set here. Any thread. */
    public void write(String name, Image image) {
        if (Double.isNaN(scale)) {
            throw new IllegalStateException("an image needs the scale it was taken at");
        }
        var path = path(name, scale);
        write(path, PngWriter.encoder(image), scale);
    }

    // relative to the root, checked before the snapshot and the encode
    private String path(String name, double scale) {
        if (closed) {
            throw new IllegalStateException("closed");
        }
        var path = (directory.isEmpty() || directory.endsWith("/") ? directory : directory + "/") + fileName(name, scale);
        if (zip != null && entries.containsKey(path)) {
            throw new IllegalArgumentException("duplicate entry " + path);
        }
        return path;
    }

    private void write(String path, PngEncoder png, double scale) {
        if (zip != null) {
            entries.put(path, scale);
            writeEntry(path, png.toByteArray());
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

    // as ImageTools.getScaledImageName: none at 1, else e.g. @2x or @2.625x
    private static String fileName(String name, double scale) {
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
        return name + "@" + decimal(scale) + "x.png";
    }

    private static String decimal(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    // stored with only the DOS time set, so equal pixels give equal zip bytes
    private void writeEntry(String path, byte[] bytes) {
        var crc = new CRC32();
        crc.update(bytes);
        var entry = new ZipEntry(path);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(bytes.length);
        entry.setCompressedSize(bytes.length);
        entry.setCrc(crc.getValue());
        // ZipEntry takes exactly 1980-01-01 00:00 for "before 1980" and adds a time field in the JVM's zone,
        // a millisecond later writes the same DOS time without one
        var time = LocalDateTime.ofInstant(timestamp, ZoneOffset.UTC);
        entry.setTimeLocal(time.equals(DOS_EPOCH) ? time.plusNanos(1_000_000) : time);
        try {
            zip.putNextEntry(entry);
            zip.write(bytes);
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Writes the snapshots.json manifest and closes the zip, nothing to flush for a directory */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (zip == null) {
            return;
        }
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
                    .append(", \"scale\": ").append(decimal(entry.getValue())).append("}");
            separator = ",\n";
        }
        json.append(entries.isEmpty() ? "]\n}\n" : "\n  ]\n}\n");
        try (zip) {
            writeEntry("snapshots.json", json.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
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

    static int tileSize = 2048;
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

}
