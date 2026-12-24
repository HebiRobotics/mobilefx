package us.hebi.mobilefx.sampler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.sampler.SamplerExportTest.*;

/**
 * The export at the start writes the pages of the catalog and the test pages in every style and text size into the zip
 * set by the property. It runs only once per zip. The app uses five text sizes, and this test only two. The class is
 * separate, so a second test JVM can run it beside the other export tests.
 *
 * @author Florian Enner
 * @since 11 Dec 2026
 */
public class SamplerAutoExportTest {

    @BeforeAll
    public static void install() throws Exception {
        SamplerExportTest.install();
    }

    @AfterAll
    public static void reset() {
        SamplerExportTest.reset();
    }

    @Test
    public void exportsEveryStyleAndTextSizeAtTheStart() throws Exception {
        SamplerExport.directory = directory;
        var zip = directory.resolve("fd738e28.zip");
        var sizes = SamplerExport.autoSizes;
        assertEquals(List.of(TextSize.SMALLEST, TextSize.DEFAULT, TextSize.LARGE, TextSize.LARGER, TextSize.LARGEST),
                SamplerExport.autoSizes);
        FxTestToolkit.runAndWait(() -> TextSize.selectedProperty().set(TextSize.LARGE));
        // every style at the ends of the scale, the sizes between write the same pages
        SamplerExport.autoSizes = List.of(TextSize.SMALLEST, TextSize.LARGEST);
        System.setProperty(AUTO_EXPORT, "fd738e28.zip");
        try {
            var root = startAndroidDark();
            FxTestToolkit.waitFor(() -> isWritten(zip));
            assertFalse(Files.exists(directory.resolve("fd738e28.zip.part")), "renamed when whole");
            FxTestToolkit.runAndWait(() -> {
                var shell = (Shell) root.getContent();
                assertEquals("Showcase", shell.getSelectedTab().getText());
                assertFalse(shell.getCurrentPage() instanceof SettingsPage);
                assertEquals(TextSize.LARGE, TextSize.selectedProperty().get());
                assertEquals("android-dark", MobileTheme.getName());
                assertTrue(root.lookupAll(".snackbar").isEmpty());
            });
            try (var file = new ZipFile(zip.toFile())) {
                var names = file.stream().map(ZipEntry::getName).toList();
                var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(manifest.contains("    \"textSizes\": \"SMALLEST,LARGEST\",\n"), manifest);
                assertTrue(manifest.contains("    \"textScalesAndroid\": \"0.8,2\",\n"), manifest);
                assertTrue(manifest.contains("    \"autoExport\": \"fd738e28.zip\",\n"), manifest);
                assertFalse(manifest.contains("\"textSize\""), manifest);
                var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
                for (String size : List.of("smallest", "largest")) {
                    for (String style : SamplerExport.STYLES) {
                        assertTrue(pages.contains(size + "/" + style + "/settings.png"), size + "/" + style);
                        assertTrue(pages.contains(size + "/" + style + "/showcase.png"), size + "/" + style);
                        assertTrue(pages.contains(size + "/" + style + "/components.png"), size + "/" + style);
                        // the test pages and the demos' intros too, as only dev mode runs it
                        for (var page : Samples.getAll()) {
                            String name = size + "/" + style + "/" + SamplerExport.toFileName(page.getName()) + ".png";
                            assertTrue(pages.contains(name), name);
                        }
                    }
                }
                assertEquals(8 * (3 + Samples.getAll().size() + DEMOS.size()) + 1, names.size());
            }

            // the next start finds the zip in place
            var written = Files.getLastModifiedTime(zip);
            var again = startAndroidDark();
            FxTestToolkit.waitFor(javafx.util.Duration.seconds(1));
            assertEquals(written, Files.getLastModifiedTime(zip));
            FxTestToolkit.runAndWait(() -> assertEquals("Showcase", ((Shell) again.getContent()).getSelectedTab().getText()));
        } finally {
            System.clearProperty(AUTO_EXPORT);
            SamplerExport.autoSizes = sizes;
            FxTestToolkit.runAndWait(() -> TextSize.selectedProperty().set(TextSize.SYSTEM));
        }
    }

    @TempDir
    Path directory;

}
