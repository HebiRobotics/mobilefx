package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.sampler.SamplerExportTest.*;

/**
 * On a phone, the export at the start waits until the window fills the screen. The class is separate, so a second test
 * JVM can run it beside the other export tests.
 *
 * @author Florian Enner
 * @since 11 Dec 2026
 */
public class SamplerAutoExportWindowTest {

    @BeforeAll
    public static void install() throws Exception {
        SamplerExportTest.install();
    }

    @AfterAll
    public static void reset() {
        SamplerExportTest.reset();
    }

    @Test
    public void waitsOnAPhoneUntilTheWindowFillsTheScreen() throws Exception {
        SamplerExport.directory = directory;
        var zip = directory.resolve("fd738e28.zip");
        var screen = SamplerExport.screen;
        var pages = SamplerExport.autoPages;
        var sizes = SamplerExport.autoSizes;
        SamplerExport.screen = () -> new Rectangle2D(0, 0, Samples.PHONE_WIDTH, 900);
        // the start and the window matter here, not the pages
        SamplerExport.autoPages = () -> List.of(Samples.getAll().get(0));
        SamplerExport.autoSizes = List.of(TextSize.DEFAULT);
        System.setProperty(AUTO_EXPORT, "fd738e28.zip");
        try {
            var root = startAndroidDark(MobileOs.ANDROID, new Insets(26, 0, 0, 0));
            FxTestToolkit.waitFor(javafx.util.Duration.seconds(1));
            assertFalse(Files.exists(directory.resolve("fd738e28.zip.part")), "not at a smaller window's size");

            FxTestToolkit.runAndWait(() -> {
                var scene = root.getScene();
                SamplerExport.screen = () -> new Rectangle2D(0, 0, scene.getWidth(), scene.getHeight());
                // the inset of the navigation bar comes after the start, as on an S20
                scene.addPostLayoutPulseListener(new Runnable() {
                    @Override
                    public void run() {
                        if (Files.exists(directory.resolve("fd738e28.zip.part"))) {
                            scene.removePostLayoutPulseListener(this);
                            host.setSafeArea(new Insets(26, 0, 48, 0));
                        }
                    }
                });
                root.requestLayout();
            });
            FxTestToolkit.waitFor(() -> isWritten(zip));
            try (var file = new ZipFile(zip.toFile())) {
                var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(manifest.contains("    \"window\": \"393x852\",\n"), manifest);
                assertTrue(manifest.contains("\",\n    \"safeArea\": \"26,0,48,0\",\n"), manifest);
            }
        } finally {
            SamplerExport.screen = screen;
            SamplerExport.autoPages = pages;
            SamplerExport.autoSizes = sizes;
            System.clearProperty(AUTO_EXPORT);
        }
    }

    @TempDir
    Path directory;

}
