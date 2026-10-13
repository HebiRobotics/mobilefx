package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.CssParser;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileTheme;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Debug hook of the phone sampler: an ios.css or android.css pushed into the directory replaces the
 * stylesheet of that platform's theme until it is removed, and is loaded again whenever its time or size
 * changes, so a stylesheet change shows on a phone without a build. Logs one line per reload with the
 * file's CSS parse errors after it.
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
            System.out.println("sampler: css reload cannot create " + directory + ": " + e);
        }
        var reload = new CssReload(directory, System.out::println);
        var thread = new Thread(reload::watch, "css-reload");
        thread.setDaemon(true);
        thread.start();
    }

    CssReload(Path directory, Consumer<String> log) {
        this.directory = directory;
        this.log = log;
        // MobileTheme's own listener has set the theme's stylesheet by then
        MobileTheme.platformProperty().addListener((obs, old, platform) -> {
            applied = null;
            check();
        });
        log.accept("sampler: css reload watches " + directory);
        check();
    }

    /**
     * Loads the platform's file when it is new or has changed and the theme's own stylesheet once the file
     * is gone, on the FX thread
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
        // JavaFX keeps a loaded stylesheet by its URL and reads a file again only when its MD5 changed,
        // after the theme's own the file is a new one in any case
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

    // The file times and sizes are read off the FX thread, which only hears of a change. No Timeline, a
    // running animation asks for a pulse every frame and the phone surveys count the frames at rest.
    private void watch() {
        try {
            String seen = versions();
            // checks once more at the start, for a push between the first check and here
            boolean changing = true;
            while (true) {
                Thread.sleep(POLL_MILLIS);
                String now = versions();
                // a copy that is still being written differs from poll to poll, it is read once it rests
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

    private static String fileName(MobileOs platform) {
        return platform == MobileOs.IOS ? "ios.css" : "android.css";
    }

    // null without the file, an empty one counts as none for a host that can copy files but not remove them
    private static BasicFileAttributes attributes(Path file) {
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
