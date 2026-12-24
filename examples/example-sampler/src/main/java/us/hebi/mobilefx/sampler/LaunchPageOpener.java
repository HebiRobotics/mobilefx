package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Debug hook of the sampler that opens a page at the start, so the device scripts can reach it without any taps.
 * The page is set in sampler-launch.properties in the support directory, by the name in the catalog or by the file name
 * of the export. It opens in the same way as with a tap on the row. The file stays for the next start.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class LaunchPageOpener {

    /**
     * Opens the page that is set in the file after the first layout, unless the auto export runs
     */
    static void openIfRequested(Shell shell, Shell.Tab showcase, Shell.Tab components, Shell.Tab settings, boolean exporting) {
        Path file = SamplerExport.getSupportDirectory().resolve("sampler-launch.properties");
        // an empty file counts as none, because some hosts can copy files but not remove them
        if (CssReload.readAttributes(file) == null) {
            return;
        }
        var launch = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            launch.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            Sampler.log("sampler: launch page cannot read " + file + ": " + e);
            return;
        }
        String name = launch.getProperty("page", "").trim();
        if (name.isEmpty()) {
            return;
        }
        if (exporting) {
            Sampler.log("sampler: launch page " + name + " skipped, the auto export runs");
            return;
        }
        String wanted = SamplerExport.toFileName(name);
        var page = Samples.getAll().stream()
                .filter(sample -> hasFileName(sample, wanted))
                .findFirst().orElse(null);
        if (page == null) {
            Sampler.log("sampler: launch page " + name + " not found");
            return;
        }
        var scene = shell.getScene();
        scene.addPostLayoutPulseListener(new Runnable() {
            @Override
            public void run() {
                scene.removePostLayoutPulseListener(this);
                Platform.runLater(() -> show(shell, showcase, components, settings, page));
            }
        });
    }

    // a demo can also be set by the file name of the export that shows the whole demo
    private static boolean hasFileName(SamplerPage page, String fileName) {
        String own = SamplerExport.toFileName(page.getName());
        return fileName.equals(own) || page.isDemo() && fileName.equals(own + "-demo");
    }

    // Opens the page like a tap on the row. A demo opens above the current tab, a test page is pushed on the Settings
    // tab, a pattern shows on the Showcase tab, and any other page shows on the Components tab.
    private static void show(Shell shell, Shell.Tab showcase, Shell.Tab components, Shell.Tab settings, SamplerPage page) {
        if (page.isDemo()) {
            page.openDemo(shell);
        } else if (page.getGroup().equals(Samples.CHECKS)) {
            shell.select(settings);
            shell.push(Sampler.createDetailPage(page));
        } else {
            shell.select(page.isPattern() ? showcase : components);
            ((ListDetailPage) shell.getCurrentPage()).showDetail(Sampler.createDetailPage(page));
        }
        Sampler.log("sampler: launch page " + page.getName());
    }

    private LaunchPageOpener() {
    }

}
