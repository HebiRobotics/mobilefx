package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Debug hook of the phone sampler. sampler-launch.properties in the support directory sets a page by its catalog name
 * or its export's file name. The page opens at the start as a tap on its row would, so the device scripts need no taps
 * to reach it. The file stays for the next start.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class LaunchPage {

    /**
     * Opens the file's page after the first layout, unless the auto export runs
     */
    static void open(Shell shell, Shell.Tab showcase, Shell.Tab components, Shell.Tab settings, boolean exporting) {
        Path file = SamplerExport.support().resolve("sampler-launch.properties");
        // an empty one counts as none for a host that can copy files but not remove them
        if (CssReload.attributes(file) == null) {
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
        String wanted = SamplerExport.fileName(name);
        var page = SamplerPages.all().stream()
                .filter(sample -> named(sample, wanted))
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

    // a demo also by the name of its whole-page export
    private static boolean named(SamplerPage page, String fileName) {
        String own = SamplerExport.fileName(page.getName());
        return fileName.equals(own) || page.isDemo() && fileName.equals(own + "-demo");
    }

    // as a tap on its row: a demo over the tab that shows, a test page pushed by the Settings tab's catalog, a pattern
    // shown by the Showcase, and any other page shown by the Components tab's catalog
    private static void show(Shell shell, Shell.Tab showcase, Shell.Tab components, Shell.Tab settings, SamplerPage page) {
        if (page.isDemo()) {
            page.openDemo(shell);
        } else if (page.getGroup().equals(SamplerPages.CHECKS)) {
            shell.select(settings);
            shell.push(Sampler.detail(page));
        } else {
            shell.select(page.isPattern() ? showcase : components);
            ((ListDetailPage) shell.getCurrentPage()).showDetail(Sampler.detail(page));
        }
        Sampler.log("sampler: launch page " + page.getName());
    }

    private LaunchPage() {
    }

}
