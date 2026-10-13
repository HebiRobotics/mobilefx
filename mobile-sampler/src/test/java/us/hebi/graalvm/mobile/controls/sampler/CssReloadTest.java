package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.FxPlatform;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileTheme;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The phone sampler's stylesheet reload: a file in the watched directory replaces the theme's stylesheet
 * on a showing control, again after every change, per platform, and the theme's own comes back without it.
 * The checks are called as the watching thread would, on the FX thread.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class CssReloadTest {

    // One for all tests, as its listener on the theme's platform stays
    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        directory = Files.createTempDirectory("css reload");
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            MobileTheme.setPlatform(MobileOs.IOS);
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            reload = new CssReload(directory, log::add);
        });
        started = List.copyOf(log);
    }

    @AfterEach
    public void removeFiles() throws IOException {
        Files.deleteIfExists(directory.resolve("ios.css"));
        Files.deleteIfExists(directory.resolve("android.css"));
        FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            reload.check();
            log.clear();
        });
    }

    @AfterAll
    public static void reset() throws IOException {
        Files.deleteIfExists(directory);
        FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void noFileLeavesTheThemesStylesheet() throws Exception {
        assertEquals(List.of("sampler: css reload watches " + directory), started);
        var button = show();
        check();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertEquals(IOS_HEIGHT, height(button), 0.5);

        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        check();
        assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), Application.getUserAgentStylesheet());
        assertEquals(ANDROID_HEIGHT, height(button), 0.5);
        assertEquals(List.of(), log);
    }

    @Test
    public void fileReplacesTheThemeAfterEveryChange() throws Exception {
        var button = show();
        Path file = write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        check();
        assertEquals(90, height(button), 0.5);
        assertEquals(List.of("sampler: css reload ios.css " + Files.size(file) + " bytes, 0 errors"), log);

        write(MobileOs.IOS, ".button { -fx-min-height: 64px; }");
        check();
        assertEquals(64, height(button), 0.5, "the second write");
        assertEquals(2, log.size());

        check();
        assertEquals(2, log.size(), "not loaded again while it rests");
    }

    @Test
    public void platformSwitchPicksItsFileOrTheThemes() throws Exception {
        var button = show();
        write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        check();
        assertEquals(90, height(button), 0.5);

        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxPlatform.waitForEvents();
        assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), Application.getUserAgentStylesheet(), "no android.css");
        assertEquals(ANDROID_HEIGHT, height(button), 0.5);

        write(MobileOs.ANDROID, ".button { -fx-min-height: 100px; }");
        check();
        assertEquals(100, height(button), 0.5);

        // without a check, as from the sampler's switch
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        FxPlatform.waitForEvents();
        assertEquals(90, height(button), 0.5);
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxPlatform.waitForEvents();
        assertEquals(100, height(button), 0.5);
    }

    @Test
    public void removedOrEmptyFileBringsTheThemeBack() throws Exception {
        var button = show();
        Path file = write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        check();
        assertEquals(90, height(button), 0.5);

        Files.delete(file);
        check();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertEquals(IOS_HEIGHT, height(button), 0.5);
        assertEquals("sampler: css reload ios.css removed, back to the theme's own", log.get(log.size() - 1));

        write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        check();
        assertEquals(90, height(button), 0.5, "pushed again");

        // what a host pushes that cannot remove a file
        Files.write(file, new byte[0]);
        check();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertEquals(IOS_HEIGHT, height(button), 0.5);
    }

    @Test
    public void syntaxErrorIsLoggedAndTheRestApplies() throws Exception {
        var button = show();
        Path file = write(MobileOs.IOS, ".button { -fx-min-height: 90px; }\n.broken { -fx-padding: ; }");
        check();
        assertEquals(90, height(button), 0.5);
        assertEquals(2, log.size(), log.toString());
        assertEquals("sampler: css reload ios.css " + Files.size(file) + " bytes, 1 error", log.get(0));
        assertTrue(log.get(1).startsWith("sampler css: ") && log.get(1).contains("ios.css"), log.get(1));
    }

    private static Button show() throws Exception {
        var button = new Button("plain");
        FxPlatform.showScene(() -> new Scene(new StackPane(button)), 300, 400);
        FxPlatform.waitForEvents();
        return button;
    }

    private static void check() {
        FxPlatform.runAndWait(reload::check);
        FxPlatform.waitForEvents();
    }

    private static double height(Button button) {
        return FxPlatform.runAndWait(button::getHeight);
    }

    // The platform's whole theme with the rules after it, as a push of a changed theme is. Each write gets a
    // time of its own, two of the same size within the file system's resolution are one to the reload.
    private static Path write(MobileOs platform, String rules) throws Exception {
        String theme;
        try (var stream = URI.create(MobileTheme.getStylesheet(platform)).toURL().openStream()) {
            theme = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        Path file = directory.resolve(platform == MobileOs.IOS ? "ios.css" : "android.css");
        Files.writeString(file, theme + "\n" + rules + "\n");
        Files.setLastModifiedTime(file, FileTime.fromMillis(modified += 2000));
        return file;
    }

    private static Path directory;
    private static CssReload reload;
    private static List<String> started;
    private static final List<String> log = new ArrayList<>();
    private static long modified = System.currentTimeMillis();

    private static final double IOS_HEIGHT = 44;
    private static final double ANDROID_HEIGHT = 48;

}
