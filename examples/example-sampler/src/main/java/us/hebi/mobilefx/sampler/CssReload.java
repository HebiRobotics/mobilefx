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
 * Debug hook of the phone sampler. An ios.css or android.css pushed into the directory replaces the stylesheet of that
 * platform's theme until it is removed. The pushed file is loaded again whenever its time or size changes, so a
 * stylesheet change shows on a phone without a build. Each reload logs one line, followed by the file's CSS parse
 * errors.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class CssReload {

    /**
     * Applies what is in the directory and starts watching it, on the FX thread after MobileTheme.install()
     */
    static void start(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            Sampler.log("sampler: css reload cannot create " + directory + ": " + e);
        }
        var reload = new CssReload(directory, Sampler::log);
        var thread = new Thread(reload::watch, "css-reload");
        thread.setDaemon(true);
        thread.start();
    }

    CssReload(Path directory, Consumer<String> log) {
        this.directory = directory;
        this.log = log;
        // by the time this listener runs, MobileTheme's own listener has set the theme's stylesheet
        MobileTheme.platformProperty().addListener((obs, old, platform) -> {
            applied = null;
            check();
        });
        log.accept("sampler: css reload watches " + directory);
        check();
    }

    /**
     * Loads the platform's file when it is new or has changed, and the theme's own stylesheet once the file is gone.
     * On the FX thread.
     */
    void check() {
        MobileOs platform = MobileTheme.getPlatform();
        Path file = directory.resolve(fileName(platform));
        BasicFileAttributes attributes = attributes(file);
        String version = version(attributes);
        if (Objects.equals(version, applied)) {
            return;
        }
        applied = version;
        // JavaFX caches a stylesheet by its URL and reads a file again only when its MD5 changed. After the theme's own
        // stylesheet, the file always counts as new.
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

    // The file times and sizes are read off the FX thread, which is only told about a change. No Timeline, since a
    // running animation requests a pulse every frame and the phone surveys count the frames at rest.
    private void watch() {
        try {
            String seen = versions();
            // checks once more at the start, for a push between the first check and here
            boolean changing = true;
            while (true) {
                Thread.sleep(POLL_MILLIS);
                String now = versions();
                // a copy that is still being written differs from poll to poll, so it is read once it rests
                if (!now.equals(seen)) {
                    changing = true;
                } else if (changing) {
                    changing = false;
                    Platform.runLater(this::check);
                }
                seen = now;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String versions() {
        return version(attributes(directory.resolve(fileName(MobileOs.IOS))))
                + " " + version(attributes(directory.resolve(fileName(MobileOs.ANDROID))));
    }

    static String fileName(MobileOs platform) {
        return platform == MobileOs.IOS ? "ios.css" : "android.css";
    }

    // null without the file. An empty file counts as none, for a host that can copy files but not remove them.
    static BasicFileAttributes attributes(Path file) {
        try {
            var attributes = Files.readAttributes(file, BasicFileAttributes.class);
            return attributes.size() == 0 ? null : attributes;
        } catch (IOException e) {
            return null;
        }
    }

    private static String version(BasicFileAttributes attributes) {
        return attributes == null ? null : attributes.lastModifiedTime().toMillis() + "-" + attributes.size();
    }

    private final Path directory;
    private final Consumer<String> log;
    // null while the theme's own stylesheet is set
    private String applied;

    private static final long POLL_MILLIS = 500;

}
