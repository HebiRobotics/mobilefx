package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The stylesheet reload of the phone sampler. A file in the watched directory replaces the stylesheet of the theme for
 * one platform, also on a control that already shows, and is loaded again after every change. Without the file, the
 * stylesheet of the theme comes back. The tests call reloadIfChanged on the FX thread like the polling thread does.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class CssReloadTest {

    // one for all tests, because its listener on the platform of the theme is never removed
    @BeforeAll
    public static void install() throws Exception {
        directory = Files.createTempDirectory("css reload");
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> {
            reload = new CssReload(directory, log::add);
        });
        started = List.copyOf(log);
    }

    @AfterEach
    public void removeFiles() throws IOException {
        Files.deleteIfExists(directory.resolve("ios.css"));
        Files.deleteIfExists(directory.resolve("android.css"));
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            reload.reloadIfChanged();
            log.clear();
        });
    }

    @AfterAll
    public static void reset() throws IOException {
        Files.deleteIfExists(directory);
        FxTestToolkit.resetTheme();
    }

    @Test
    public void noFileLeavesTheThemesStylesheet() throws Exception {
        assertEquals(List.of("sampler: css reload watches " + directory), started);
        var button = show();
        reloadAndWait();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertEquals(IOS_HEIGHT, height(button), 0.5);

        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        reloadAndWait();
        assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), Application.getUserAgentStylesheet());
        assertEquals(ANDROID_HEIGHT, height(button), 0.5);
        assertEquals(List.of(), log);
    }

    @Test
    public void fileReplacesTheThemeAfterEveryChange() throws Exception {
        var button = show();
        Path file = write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        reloadAndWait();
        assertEquals(90, height(button), 0.5);
        assertEquals(List.of("sampler: css reload ios.css " + Files.size(file) + " bytes, 0 errors"), log);

        write(MobileOs.IOS, ".button { -fx-min-height: 64px; }");
        reloadAndWait();
        assertEquals(64, height(button), 0.5, "the second write");
        assertEquals(2, log.size());

        reloadAndWait();
        assertEquals(2, log.size(), "not loaded again while it rests");
    }

    @Test
    public void platformSwitchPicksItsFileOrTheThemes() throws Exception {
        var button = show();
        write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        reloadAndWait();
        assertEquals(90, height(button), 0.5);

        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxTestToolkit.waitForEvents();
        assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), Application.getUserAgentStylesheet(), "no android.css");
        assertEquals(ANDROID_HEIGHT, height(button), 0.5);

        write(MobileOs.ANDROID, ".button { -fx-min-height: 100px; }");
        reloadAndWait();
        assertEquals(100, height(button), 0.5);

        // without a check, like the switch in the sampler
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        FxTestToolkit.waitForEvents();
        assertEquals(90, height(button), 0.5);
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxTestToolkit.waitForEvents();
        assertEquals(100, height(button), 0.5);
    }

    @Test
    public void removedOrEmptyFileBringsTheThemeBack() throws Exception {
        var button = show();
        Path file = write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        reloadAndWait();
        assertEquals(90, height(button), 0.5);

        Files.delete(file);
        reloadAndWait();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertEquals(IOS_HEIGHT, height(button), 0.5);
        assertEquals("sampler: css reload ios.css removed, back to the theme's own", log.get(log.size() - 1));

        write(MobileOs.IOS, ".button { -fx-min-height: 90px; }");
        reloadAndWait();
        assertEquals(90, height(button), 0.5, "pushed again");

        // a host that cannot remove a file pushes an empty one
        Files.write(file, new byte[0]);
        reloadAndWait();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertEquals(IOS_HEIGHT, height(button), 0.5);
    }

    @Test
    public void syntaxErrorIsLoggedAndTheRestApplies() throws Exception {
        var button = show();
        Path file = write(MobileOs.IOS, ".button { -fx-min-height: 90px; }\n.broken { -fx-padding: ; }");
        reloadAndWait();
        assertEquals(90, height(button), 0.5);
        assertEquals(2, log.size(), log.toString());
        assertEquals("sampler: css reload ios.css " + Files.size(file) + " bytes, 1 error", log.get(0));
        assertTrue(log.get(1).startsWith("sampler css: ") && log.get(1).contains("ios.css"), log.get(1));
    }

    private static Button show() throws Exception {
        var button = new Button("plain");
        FxTestToolkit.showScene(() -> new Scene(new StackPane(button)), 300, 400);
        FxTestToolkit.waitForEvents();
        return button;
    }

    private static void reloadAndWait() {
        FxTestToolkit.runAndWait(reload::reloadIfChanged);
        FxTestToolkit.waitForEvents();
    }

    private static double height(Button button) {
        return FxTestToolkit.runAndWait(button::getHeight);
    }

    // Writes the whole theme of the platform followed by the rules, like a push of a changed theme. Each write gets a
    // separate time, because the reload does not notice two writes of the same size within the time resolution of the
    // file system.
    private static Path write(MobileOs platform, String rules) throws Exception {
        String theme;
        try (var stream = MobileTheme.class.getResourceAsStream(platform.isIos() ? "theme/ios.css" : "theme/android.css")) {
            theme = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        Path file = directory.resolve(platform.isIos() ? "ios.css" : "android.css");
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
