package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Snapshots land in the directory set at the time, named with the scale as JavaFX names scaled images, as opaque RGB, in a tree or a reproducible zip
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class SnapshotWriterTest {

    private static final Path ROOT = Path.of("target", "snapshot-writer");
    private static final Instant DOS_EPOCH = Instant.parse("1980-01-01T00:00:00Z");

    @FxTest
    public void writesTree() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(ROOT.resolve("tree"))) {
            FxTester.runAndWait(() -> {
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
            FxTester.runAndWait(() -> {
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
    }

    @FxTest
    public void namesTheme() {
        var names = new ArrayList<String>();
        FxTester.runAndWait(() -> {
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

    private static byte[] zip(Instant timestamp) {
        var out = new ByteArrayOutputStream();
        try (var snapshots = SnapshotWriter.toZip(out)) {
            snapshots.setTimestamp(timestamp);
            writePages(snapshots);
        }
        return out.toByteArray();
    }

    private static void writePages(SnapshotWriter snapshots) {
        FxTester.runAndWait(() -> {
            for (String directory : List.of("ios-light", "android-dark")) {
                snapshots.setDirectory(directory);
                snapshots.setScale(1);
                snapshots.write("home", region());
                snapshots.setScale(3);
                snapshots.write("home", region());
            }
        });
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
