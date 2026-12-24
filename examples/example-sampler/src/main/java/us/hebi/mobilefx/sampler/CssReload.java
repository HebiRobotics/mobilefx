package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.CssParser;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Debug hook of the sampler that shows stylesheet changes on a phone without a new build. An ios.css or
 * android.css file in the directory replaces the stylesheet of that platform until the file is removed. The file is
 * loaded again whenever the modification time or the size changes. Each reload logs one line, followed by the CSS parse
 * errors of the file.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class CssReload {

    /**
     * Applies the files in the directory and starts watching them. Has to be called on the FX thread after
     * MobileTheme.install().
     */
    static void start(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            Sampler.log("sampler: css reload cannot create " + directory + ": " + e);
        }
        var reload = new CssReload(directory, Sampler::log);
        var thread = new Thread(reload::pollForChanges, "css-reload");
        thread.setDaemon(true);
        thread.start();
    }

    CssReload(Path directory, Consumer<String> log) {
        this.directory = directory;
        this.log = log;
        // MobileTheme has already set the stylesheet of the theme when this listener runs
        MobileTheme.platformProperty().addListener((obs, old, platform) -> {
            applied = null;
            reloadIfChanged();
        });
        log.accept("sampler: css reload watches " + directory);
        reloadIfChanged();
    }

    /**
     * Loads the file of the platform if it is new or has changed, or the stylesheet of the theme once the file is gone.
     * Has to be called on the FX thread.
     */
    void reloadIfChanged() {
        MobileOs platform = MobileTheme.getPlatform();
        Path file = directory.resolve(getFileName(platform));
        BasicFileAttributes attributes = readAttributes(file);
        String version = getVersion(attributes);
        if (Objects.equals(version, applied)) {
            return;
        }
        applied = version;
        // JavaFX caches a stylesheet by URL and only reads a file again if the MD5 has changed. Setting the stylesheet
        // of the theme first makes the file always count as new.
        Application.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        if (attributes == null) {
            log.accept("sampler: css reload " + file.getFileName() + " removed, back to the theme's own");
            return;
        }
        var errors = CssParser.errorsProperty();
        int known = errors.size();
        Application.setUserAgentStylesheet(file.toUri().toString());
        int count = errors.size() - known;
        log.accept("sampler: css reload " + file.getFileName() + " " + attributes.size() + " bytes, "
                + count + (count == 1 ? " error" : " errors"));
        errors.subList(known, errors.size()).forEach(error -> log.accept("sampler css: " + error));
    }

    // Reads the file times and sizes on a separate thread and only calls the FX thread after a change. This is not a
    // Timeline, because a running animation requests a pulse on every frame, and the checks on phones count the frames
    // at rest.
    private void pollForChanges() {
        try {
            String seen = getVersions();
            // checks once more at the start, in case a file was pushed between the first check and here
            boolean changing = true;
            while (true) {
                Thread.sleep(POLL_MILLIS);
                String now = getVersions();
                // a file changes between polls while it is being copied, so it is only read once it stays the same
                if (!now.equals(seen)) {
                    changing = true;
                } else if (changing) {
                    changing = false;
                    Platform.runLater(this::reloadIfChanged);
                }
                seen = now;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String getVersions() {
        return getVersion(readAttributes(directory.resolve(getFileName(MobileOs.IOS))))
                + " " + getVersion(readAttributes(directory.resolve(getFileName(MobileOs.ANDROID))));
    }

    static String getFileName(MobileOs platform) {
        return platform.isIos() ? "ios.css" : "android.css";
    }

    // Null if the file is missing or empty. Some hosts can copy files but not remove them, so an empty file counts as
    // removed.
    static BasicFileAttributes readAttributes(Path file) {
        try {
            var attributes = Files.readAttributes(file, BasicFileAttributes.class);
            return attributes.size() == 0 ? null : attributes;
        } catch (IOException e) {
            return null;
        }
    }

    private static String getVersion(BasicFileAttributes attributes) {
        return attributes == null ? null : attributes.lastModifiedTime().toMillis() + "-" + attributes.size();
    }

    private final Path directory;
    private final Consumer<String> log;
    // null while the stylesheet of the theme is set
    private String applied;

    private static final long POLL_MILLIS = 500;

}
