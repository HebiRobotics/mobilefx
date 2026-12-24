package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.function.Supplier;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Snapshots go to the directory that is set when they are written, as opaque RGB and with the scale in the name like
 * for scaled images in JavaFX. The root of a scene is cut to the scene, and a wide node to the width of its scene. A
 * large node is written in bands with the same bytes as a whole one. The output is a directory tree or a reproducible
 * zip.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
@Tag("theme-install")
public class SnapshotWriterTest {

    private static final Path ROOT = Path.of("target", "snapshot-writer");
    private static final Instant DOS_EPOCH = Instant.parse("1980-01-01T00:00:00Z");

    @FxTest
    public void writesTree() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("tree"))) {
            FxTestToolkit.runAndWait(() -> {
                snapshots.write("root", region());
                snapshots.setDirectory("ios-light");
                snapshots.write("home", region());
                snapshots.setDirectory("de/ios-dark");
                snapshots.write("home", region());
            });
        }
        assertSnapshot(ROOT.resolve("tree/root.png"), 30, 20);
        assertSnapshot(ROOT.resolve("tree/ios-light/home.png"), 30, 20);
        assertSnapshot(ROOT.resolve("tree/de/ios-dark/home.png"), 30, 20);
    }

    @FxTest
    public void namesScale() throws Exception {
        var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("scale"))) {
            FxTestToolkit.runAndWait(() -> {
                snapshots.setScale(2);
                snapshots.write("two", region());
                snapshots.setScale(2.625);
                snapshots.write("fraction", region());
                snapshots.write("given.png", region());
                snapshots.setScale(1);
                snapshots.write("one", region());
            });
        } finally {
            Locale.setDefault(defaultLocale);
        }
        assertSnapshot(ROOT.resolve("scale/two@2x.png"), 60, 40);
        assertSnapshot(ROOT.resolve("scale/fraction@2.625x.png"), 79, 53);
        assertSnapshot(ROOT.resolve("scale/given.png"), 79, 53);
        assertSnapshot(ROOT.resolve("scale/one.png"), 30, 20);
    }

    @FxTest
    public void cutsARootToItsScene() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("root"))) {
            FxTestToolkit.runAndWait(() -> {
                var root = new Pane(box(-8, 10, Color.LIME), box(10, 5, Color.RED), box(25, 20, Color.BLUE));
                root.setBackground(Background.fill(Color.WHITE));
                new Scene(root, 30, 20);
                snapshots.setScale(2);
                snapshots.write("root", root);
            });
        }
        var file = ROOT.resolve("root/root@2x.png");
        assertSnapshot(file, 60, 40);
        var pixels = new Image(file.toUri().toString()).getPixelReader();
        assertEquals(Color.LIME, pixels.getColor(1, 1));
        assertEquals(Color.RED, pixels.getColor(22, 2));
        assertEquals(Color.BLUE, pixels.getColor(59, 2));
        assertEquals(Color.WHITE, pixels.getColor(12, 2));
    }

    @FxTest
    public void hidesNativeViewHoles() throws Exception {
        var hole = new Rectangle[1];
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("native-view"))) {
            FxTestToolkit.runAndWait(() -> {
                var view = new NativeView(new NativeView.Peer() {
                    @Override
                    public void setFrame(double x, double y, double width, double height) {
                    }

                    @Override
                    public void setShown(boolean shown) {
                    }

                    @Override
                    public void setInteractive(boolean interactive) {
                    }

                    @Override
                    public int getId() {
                        return 0;
                    }

                    @Override
                    public void close() {
                    }
                });
                view.setPrefSize(10, 10);
                view.relocate(10, 5);
                // the hole is transparent on the desktop, so a red fill shows where it would cut
                hole[0] = (Rectangle) view.getChildrenUnmodifiable().getFirst();
                hole[0].setFill(Color.RED);
                hole[0].setWidth(10);
                hole[0].setHeight(10);
                var page = new Pane(view);
                page.setBackground(Background.fill(Color.WHITE));
                new Scene(page, 30, 20);
                snapshots.setScale(1);
                snapshots.write("page", page);
            });
        }
        var pixels = new Image(ROOT.resolve("native-view/page.png").toUri().toString()).getPixelReader();
        // The hole is not in the snapshot. The color is the background of the view or the page, depending on the theme
        // of an earlier test.
        var where = pixels.getColor(15, 10);
        assertNotEquals(Color.RED, where);
        assertEquals(1, where.getOpacity());
        assertTrue(hole[0].isVisible(), "restored");
    }

    @FxTest
    public void cutsAWideNodeToItsScene() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("wide"))) {
            FxTestToolkit.runAndWait(() -> {
                var page = new Pane(box(0, 20, Color.RED), box(20, 30, Color.BLUE));
                new Scene(new Group(page), 30, 20);
                snapshots.setScale(2);
                snapshots.write("page", page);
            });
        }
        var image = new Image(ROOT.resolve("wide/page@2x.png").toUri().toString());
        assertEquals(60, image.getWidth());
        assertEquals(20, image.getHeight());
        var pixels = image.getPixelReader();
        assertEquals(Color.RED, pixels.getColor(39, 5));
        assertEquals(Color.BLUE, pixels.getColor(59, 5));
    }

    @FxTest
    public void writesLargeNodeInBands() throws Exception {
        var colors = new ArrayList<Color>();
        for (int i = 0; i < 10; i++) {
            colors.add(Color.rgb(25 * i, 255 - 25 * i, i % 2 * 255));
        }
        int bandLimit = SnapshotWriter.bandLimit;
        SnapshotWriter.bandLimit = 150;
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("tiles"))) {
            FxTestToolkit.runAndWait(() -> {
                var bands = new VBox();
                for (var color : colors) {
                    var band = new Region();
                    band.setBackground(Background.fill(color));
                    band.setPrefSize(100, 500);
                    bands.getChildren().add(band);
                }
                bands.relocate(7, 3);
                var root = new Group(bands);
                new Scene(root);
                root.applyCss();
                root.layout();
                snapshots.setScale(2);
                snapshots.write("bands", bands);
            });
        } finally {
            SnapshotWriter.bandLimit = bandLimit;
        }
        var png = Files.readAllBytes(ROOT.resolve("tiles/bands@2x.png"));
        assertEquals(2, png[25], "IHDR color type");
        var decoded = new Image(new ByteArrayInputStream(png));
        assertEquals(200, decoded.getWidth());
        assertEquals(10000, decoded.getHeight());
        var pixels = decoded.getPixelReader();
        for (int y : new int[]{0, 149, 150, 999, 1000, 2999, 3000, 5549, 5550, 9999}) {
            for (int x : new int[]{0, 149, 150, 199}) {
                assertEquals(colors.get(y / 1000), pixels.getColor(x, y), "pixel " + x + ", " + y);
            }
        }
    }

    @FxTest
    public void bandsOfAStaleNodeEqualTheWhole() throws Exception {
        assertBandsAsWhole("stale", 2, () -> {
            var top = box(0, 20, Color.RED);
            var bottom = box(0, 20, Color.BLUE);
            var column = new VBox(top, bottom);
            var root = new Group(column);
            new Scene(root);
            root.applyCss();
            root.layout();
            top.setPrefHeight(60);
            return column;
        });
    }

    @FxTest
    public void tilesOffsetNodeAsWhole() throws Exception {
        assertBandsAsWhole("offset", 3, () -> {
            var shapes = new Group(new Rectangle(10, 30, Color.RED), new Rectangle(4, 6, 10, 30));
            shapes.relocate(11.0 / 3, 7.25);
            new Scene(new Group(shapes));
            return shapes;
        });
    }

    @FxTest
    public void tilesFractionalNodeAsWhole() throws Exception {
        assertBandsAsWhole("fraction", 3, () -> {
            var rectangle = new Rectangle(22.0 / 3, 101.0 / 3, Color.RED);
            new Scene(new Group(rectangle));
            return rectangle;
        });
    }

    @FxTest
    public void tilesNarrowNodeAsWhole() throws Exception {
        assertBandsAsWhole("narrow", 1, () -> {
            var shapes = new Group(new Rectangle(12, 70, Color.RED), new Rectangle(2.5, 3.25, 6, 60));
            new Scene(new Group(shapes));
            return shapes;
        });
    }

    @FxTest
    public void tilesWideNodeAsWhole() throws Exception {
        assertBandsAsWhole("wide", 1, () -> {
            var shapes = new Group(new Rectangle(70, 20, Color.RED), new Rectangle(5.5, 3.25, 60, 12));
            new Scene(new Group(shapes));
            return shapes;
        });
    }

    @FxTest
    public void opaqueFillHidesTranslucentContent() throws Exception {
        for (double scale : new double[]{1, 3}) {
            assertBandsAsWhole("translucent-" + (int) scale, scale, () -> {
                var shapes = new Group(new Rectangle(20, 40, Color.rgb(255, 0, 0, 0.5)),
                        new Circle(10.3, 20.7, 6, Color.rgb(0, 0, 255, 0.3)));
                shapes.setOpacity(0.6);
                new Scene(new Group(shapes));
                return shapes;
            });
        }
    }

    @FxTest
    public void zipTilesAsWhole() {
        var whole = new ByteArrayOutputStream();
        var tiles = new ByteArrayOutputStream();
        int bandLimit = SnapshotWriter.bandLimit;
        try (var wholeZip = SnapshotWriter.toZip(whole); var tilesZip = SnapshotWriter.toZip(tiles)) {
            wholeZip.setTimestamp(DOS_EPOCH);
            tilesZip.setTimestamp(DOS_EPOCH);
            FxTestToolkit.runAndWait(() -> {
                wholeZip.setScale(2);
                wholeZip.write("home", region());
                SnapshotWriter.bandLimit = 16;
                tilesZip.setScale(2);
                tilesZip.write("home", region());
            });
        } finally {
            SnapshotWriter.bandLimit = bandLimit;
        }
        assertArrayEquals(whole.toByteArray(), tiles.toByteArray());
    }

    @FxTest
    public void writesImageAsIs() throws Exception {
        var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("image"));
        var image = new WritableImage(6, 4);
        assertThrows(IllegalStateException.class, () -> snapshots.write("image", image));
        var offThread = assertThrows(CompletionException.class,
                () -> CompletableFuture.runAsync(() -> snapshots.write("node", new Region())).join());
        assertInstanceOf(IllegalStateException.class, offThread.getCause());
        snapshots.setScale(3);
        CompletableFuture.runAsync(() -> snapshots.write("image", image)).join();
        var file = ROOT.resolve("image/image@3x.png");
        var png = Files.readAllBytes(file);
        assertEquals(6, png[25], "IHDR color type");
        assertEquals(6, new Image(new ByteArrayInputStream(png)).getWidth());
    }

    @FxTest
    public void rejectsNamesAndDirectories() {
        var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("rejects"));
        snapshots.setScale(1);
        var image = new WritableImage(6, 4);
        for (String name : List.of("", "a/b", "a\\b", "home.jpg", "home.png.txt")) {
            assertThrows(IllegalArgumentException.class, () -> snapshots.write(name, image), name);
        }
        for (String directory : List.of("..", "a/../b", "a/..", "/a", "a\\b", "C:x")) {
            assertThrows(IllegalArgumentException.class, () -> snapshots.setDirectory(directory), directory);
        }
        for (double scale : new double[]{0, -1, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> snapshots.setScale(scale), "scale " + scale);
        }
        snapshots.setScale(SnapshotWriter.DEVICE_SCALE);
        assertTrue(Double.isNaN(snapshots.getScale()));
        assertThrows(IllegalArgumentException.class, () -> snapshots.setFill(Color.TRANSPARENT));
    }

    @FxTest
    public void namesTheme() {
        var names = new ArrayList<String>();
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.install();
            try {
                for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                    for (var appearance : List.of(MobileTheme.Appearance.LIGHT, MobileTheme.Appearance.DARK)) {
                        MobileTheme.setPlatform(platform);
                        MobileTheme.setAppearance(appearance);
                        names.add(MobileTheme.getName());
                    }
                }
            } finally {
                MobileTheme.setAppearance(MobileTheme.Appearance.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
                Application.setUserAgentStylesheet(null);
            }
        });
        assertEquals(List.of("ios-light", "ios-dark", "android-light", "android-dark"), names);
    }

    @FxTest
    public void writesZip() throws Exception {
        var file = ROOT.resolve("zip/pages.zip");
        try (var snapshots = SnapshotWriter.toZip(file)) {
            snapshots.setTimestamp(DOS_EPOCH);
            writePages(snapshots);
        }
        var bytes = Files.readAllBytes(file);
        assertEquals(0, bytes[10] | bytes[11], "DOS time");
        assertEquals(0x21, bytes[12] | bytes[13] << 8, "DOS date 1980-01-01");

        var names = new ArrayList<String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                names.add(entry.getName());
                assertEquals(ZipEntry.STORED, entry.getMethod(), entry.getName());
                assertEquals(LocalDateTime.of(1980, 1, 1, 0, 0), entry.getTimeLocal(), entry.getName());
                assertNull(entry.getExtra(), entry.getName());
            }
        }
        assertEquals(List.of("ios-light/home.png", "ios-light/home@3x.png", "android-dark/home.png",
                "android-dark/home@3x.png", "snapshots.json"), names);

        try (var zip = new ZipFile(file.toFile())) {
            assertNull(zip.getEntry("ios-light/home.png").getExtra());
            assertZipSnapshot(zip, "ios-light/home.png", 30, 20);
            assertZipSnapshot(zip, "android-dark/home@3x.png", 90, 60);
            var manifest = new String(zip.getInputStream(zip.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(manifest.contains("\"timestamp\": \"1980-01-01T00:00\""), manifest);
            assertTrue(manifest.contains("\"platform\": \"" + MobileOs.current().name().toLowerCase(Locale.ROOT) + "\""), manifest);
            assertFalse(manifest.contains("\"info\""), manifest);
            int last = -1;
            for (var entry : List.of("{\"path\": \"ios-light/home.png\", \"scale\": 1}", "{\"path\": \"ios-light/home@3x.png\", \"scale\": 3}",
                    "{\"path\": \"android-dark/home.png\", \"scale\": 1}", "{\"path\": \"android-dark/home@3x.png\", \"scale\": 3}")) {
                int index = manifest.indexOf(entry);
                assertTrue(index > last, entry + " in " + manifest);
                last = index;
            }
        }
    }

    @FxTest
    public void zipWritesInfoBeforeEntries() throws Exception {
        var out = new ByteArrayOutputStream();
        try (var snapshots = SnapshotWriter.toZip(out)) {
            snapshots.putInfo("model", "iPhone15,2").putInfo("note", "a \"b\" \\ c\n").putInfo("window", "393x852");
            snapshots.putInfo("model", "iPhone15,3");
            assertThrows(IllegalArgumentException.class, () -> snapshots.putInfo(null, "x"));
            assertThrows(IllegalArgumentException.class, () -> snapshots.putInfo("", "x"));
            assertThrows(NullPointerException.class, () -> snapshots.putInfo("key", null));
            writePages(snapshots);
        }
        String manifest = null;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                if (entry.getName().equals("snapshots.json")) {
                    manifest = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        assertNotNull(manifest);
        var info = "  \"info\": {\n"
                + "    \"model\": \"iPhone15,3\",\n"
                + "    \"note\": \"a \\\"b\\\" \\\\ c\\u000a\",\n"
                + "    \"window\": \"393x852\"\n"
                + "  },\n"
                + "  \"entries\": [\n";
        assertTrue(manifest.contains(info), manifest);
    }

    @FxTest
    public void zipIsReproducible() {
        var first = zip(DOS_EPOCH);
        var timeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        try {
            assertArrayEquals(first, zip(DOS_EPOCH));
        } finally {
            TimeZone.setDefault(timeZone);
        }
        assertFalse(Arrays.equals(first, zip(Instant.parse("2026-11-14T12:00:00Z"))));
    }

    @FxTest
    public void zipIsDatedWhenCreated() throws Exception {
        var before = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        var out = new ByteArrayOutputStream();
        Instant timestamp;
        try (var snapshots = SnapshotWriter.toZip(out)) {
            timestamp = snapshots.getTimestamp();
            assertFalse(timestamp.isBefore(before) || timestamp.isAfter(Instant.now()), timestamp + " for a writer created after " + before);
            writePages(snapshots);
        }
        var times = new ArrayList<LocalDateTime>();
        String manifest = null;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                times.add(entry.getTimeLocal());
                if (entry.getName().equals("snapshots.json")) {
                    manifest = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        var utc = LocalDateTime.ofInstant(timestamp, ZoneOffset.UTC);
        assertNotNull(manifest);
        assertTrue(manifest.contains("\"timestamp\": \"" + utc + "\""), manifest);
        // the DOS field holds even seconds
        var dosTime = utc.minusSeconds(utc.getSecond() % 2);
        assertEquals(Collections.nCopies(5, dosTime), times);
    }

    @FxTest
    public void zipClosesStream() {
        var closed = new boolean[1];
        var out = new ByteArrayOutputStream() {
            @Override
            public void close() {
                closed[0] = true;
            }
        };
        var snapshots = SnapshotWriter.toZip(out);
        snapshots.setScale(1);
        snapshots.write("image", new WritableImage(6, 4));
        assertFalse(closed[0]);
        snapshots.close();
        assertTrue(closed[0]);
        assertThrows(IllegalStateException.class, () -> snapshots.write("again", new WritableImage(6, 4)));
    }

    @FxTest
    public void closedRejectsBeforeSnapshot() {
        var laidOut = new boolean[1];
        var node = new Region() {
            @Override
            protected void layoutChildren() {
                laidOut[0] = true;
            }
        };
        var snapshots = SnapshotWriter.toZip(new ByteArrayOutputStream());
        snapshots.close();
        assertThrows(IllegalStateException.class, () -> snapshots.write("home", node));
        assertFalse(laidOut[0], "snapshotted");
    }

    @FxTest
    public void zipRejectsDuplicatesAndTimestamps() {
        var snapshots = SnapshotWriter.toZip(new ByteArrayOutputStream());
        snapshots.setScale(1);
        snapshots.setDirectory("ios-light");
        snapshots.write("home", new WritableImage(6, 4));
        var duplicate = assertThrows(IllegalArgumentException.class, () -> snapshots.write("home.png", new WritableImage(6, 4)));
        assertTrue(duplicate.getMessage().contains("ios-light/home.png"), duplicate.getMessage());
        for (String timestamp : List.of("1979-12-31T23:59:59Z", "2108-01-01T00:00:00Z")) {
            assertThrows(IllegalArgumentException.class, () -> snapshots.setTimestamp(Instant.parse(timestamp)), timestamp);
        }
        snapshots.setTimestamp(Instant.parse("2107-12-31T23:59:58Z"));
        snapshots.close();
    }

    @FxTest
    public void zipKeepsWriteOrder() throws Exception {
        var colors = List.of(Color.RED, Color.LIME, Color.BLUE, Color.YELLOW, Color.MAGENTA, Color.CYAN);
        var out = new ByteArrayOutputStream();
        int bandLimit = SnapshotWriter.bandLimit;
        SnapshotWriter.bandLimit = 8;
        try (var snapshots = SnapshotWriter.toZip(out)) {
            FxTestToolkit.runAndWait(() -> {
                snapshots.setScale(1);
                for (int i = 0; i < colors.size(); i++) {
                    snapshots.write("page" + i, page(colors.get(i), 20 + i % 2 * 10, 30));
                }
            });
        } finally {
            SnapshotWriter.bandLimit = bandLimit;
        }
        var names = new ArrayList<String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                names.add(entry.getName());
                if (entry.getName().endsWith(".png")) {
                    int i = names.size() - 1;
                    var decoded = new Image(new ByteArrayInputStream(zip.readAllBytes()));
                    int width = 20 + i % 2 * 10;
                    assertEquals(width, decoded.getWidth(), entry.getName());
                    assertEquals(30, decoded.getHeight(), entry.getName());
                    for (int y : new int[]{0, 7, 8, 29}) {
                        for (int x : new int[]{0, width - 1}) {
                            assertEquals(colors.get(i), decoded.getPixelReader().getColor(x, y), entry.getName() + " " + x + ", " + y);
                        }
                    }
                }
            }
        }
        assertEquals(List.of("page0.png", "page1.png", "page2.png", "page3.png", "page4.png", "page5.png", "snapshots.json"), names);
    }

    // a lost buffer would block the next write or close for good
    @FxTest
    public void aSnapshotThatThrowsGivesItsBufferBack() throws Exception {
        var out = new ByteArrayOutputStream();
        int bandLimit = SnapshotWriter.bandLimit;
        SnapshotWriter.bandLimit = 8;
        try (var snapshots = SnapshotWriter.toZip(out)) {
            FxTestToolkit.runAndWait(() -> {
                snapshots.setScale(1);
                var broken = new Region() {
                    @Override
                    public WritableImage snapshot(SnapshotParameters params, WritableImage image) {
                        throw new IllegalStateException("broken snapshot");
                    }
                };
                broken.setPrefSize(20, 30);
                new Scene(broken);
                for (int i = 0; i < 3; i++) {
                    var e = assertThrows(IllegalStateException.class, () -> snapshots.write("broken", broken));
                    assertEquals("broken snapshot", e.getMessage());
                }
                snapshots.write("page", page(Color.RED, 20, 30));
            });
        } finally {
            SnapshotWriter.bandLimit = bandLimit;
        }
        var names = new ArrayList<String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                names.add(entry.getName());
                if (entry.getName().endsWith(".png")) {
                    var decoded = new Image(new ByteArrayInputStream(zip.readAllBytes()));
                    assertEquals(Color.RED, decoded.getPixelReader().getColor(19, 29), "the page after the failures");
                }
            }
        }
        assertEquals(List.of("page.png", "snapshots.json"), names);
    }

    @FxTest
    public void zipFailureShowsOnNextWriteAndClose() {
        var closed = new boolean[1];
        var out = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("disk full");
            }

            @Override
            public void close() {
                closed[0] = true;
            }
        };
        var snapshots = SnapshotWriter.toZip(out);
        snapshots.setScale(1);
        snapshots.setDirectory("ios-light");
        FxTestToolkit.runAndWait(() -> snapshots.write("home", region()));
        var failure = assertThrows(IllegalStateException.class, () -> snapshots.write("image", new WritableImage(6, 4)));
        assertTrue(failure.getMessage().contains("ios-light/home.png"), failure.getMessage());
        assertInstanceOf(UncheckedIOException.class, failure.getCause());
        assertSame(failure, assertThrows(IllegalStateException.class, snapshots::close));
        assertTrue(closed[0], "stream closed");
    }

    @FxTest
    public void closeStoresEveryPage() throws Exception {
        var out = new ByteArrayOutputStream();
        var snapshots = SnapshotWriter.toZip(out);
        FxTestToolkit.runAndWait(() -> {
            snapshots.setScale(2);
            for (int i = 0; i < 5; i++) {
                snapshots.write("page" + i, region());
            }
            snapshots.close();
        });
        var names = new ArrayList<String>();
        String manifest = null;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                names.add(entry.getName());
                var bytes = zip.readAllBytes();
                if (entry.getName().equals("snapshots.json")) {
                    manifest = new String(bytes, StandardCharsets.UTF_8);
                } else {
                    var decoded = new Image(new ByteArrayInputStream(bytes));
                    assertEquals(60, decoded.getWidth(), entry.getName());
                    assertEquals(0xFFFFFFFF, decoded.getPixelReader().getArgb(59, 39), entry.getName());
                }
            }
        }
        assertEquals(List.of("page0@2x.png", "page1@2x.png", "page2@2x.png", "page3@2x.png", "page4@2x.png", "snapshots.json"), names);
        assertNotNull(manifest);
        for (int i = 0; i < 5; i++) {
            assertTrue(manifest.contains("{\"path\": \"page" + i + "@2x.png\", \"scale\": 2}"), manifest);
        }
    }

    private static byte[] zip(Instant timestamp) {
        var out = new ByteArrayOutputStream();
        try (var snapshots = SnapshotWriter.toZip(out)) {
            snapshots.setTimestamp(timestamp);
            writePages(snapshots);
        }
        return out.toByteArray();
    }

    private static void writePages(SnapshotWriter snapshots) {
        FxTestToolkit.runAndWait(() -> {
            for (String directory : List.of("ios-light", "android-dark")) {
                snapshots.setDirectory(directory);
                snapshots.setScale(1);
                snapshots.write("home", region());
                snapshots.setScale(3);
                snapshots.write("home", region());
            }
        });
    }

    private static void assertBandsAsWhole(String name, double scale, Supplier<Node> node) throws Exception {
        int bandLimit = SnapshotWriter.bandLimit;
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("as-whole"))) {
            FxTestToolkit.runAndWait(() -> {
                snapshots.setScale(scale);
                snapshots.write(name + "-whole.png", node.get());
                SnapshotWriter.bandLimit = 16;
                snapshots.write(name + "-tiles.png", node.get());
            });
        } finally {
            SnapshotWriter.bandLimit = bandLimit;
        }
        var whole = Files.readAllBytes(ROOT.resolve("as-whole/" + name + "-whole.png"));
        var tiles = Files.readAllBytes(ROOT.resolve("as-whole/" + name + "-tiles.png"));
        var decoded = new Image(new ByteArrayInputStream(whole));
        assertTrue(decoded.getWidth() > 16 || decoded.getHeight() > 16, "tiled");
        assertEquals(2, whole[25], "IHDR color type");
        assertArrayEquals(whole, tiles);
    }

    private static void assertZipSnapshot(ZipFile zip, String name, int width, int height) throws Exception {
        var png = zip.getInputStream(zip.getEntry(name)).readAllBytes();
        assertEquals(2, png[25], "IHDR color type");
        var decoded = new Image(new ByteArrayInputStream(png));
        assertFalse(decoded.isError());
        assertEquals(width, decoded.getWidth(), name);
        assertEquals(height, decoded.getHeight(), name);
    }

    private static Region region() {
        var region = new Region();
        region.setPrefSize(30, 20);
        new Scene(new Group(region));
        return region;
    }

    private static Region page(Color color, double width, double height) {
        var page = new Region();
        page.setBackground(Background.fill(color));
        page.setPrefSize(width, height);
        new Scene(new Group(page));
        return page;
    }

    private static Region box(double x, double width, Color color) {
        var box = new Region();
        box.setBackground(Background.fill(color));
        box.setPrefSize(width, 10);
        box.relocate(x, 0);
        return box;
    }

    private static void assertSnapshot(Path file, int width, int height) throws Exception {
        var png = Files.readAllBytes(file);
        assertEquals(2, png[25], "IHDR color type");
        var decoded = new Image(new ByteArrayInputStream(png));
        assertFalse(decoded.isError());
        assertEquals(width, decoded.getWidth(), file.toString());
        assertEquals(height, decoded.getHeight(), file.toString());
        assertEquals(0xFFFFFFFF, decoded.getPixelReader().getArgb(width - 1, height - 1));
    }

}
