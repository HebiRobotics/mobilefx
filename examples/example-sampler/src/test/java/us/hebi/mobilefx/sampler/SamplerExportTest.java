package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Export pages... of the look menu: its sheet with the current style checked, no export without a style, and a zip
 * with every page in each style picked, then the theme as it was
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class SamplerExportTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.startOrAttach();
        FxTester.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
    }

    @AfterAll
    public static void reset() {
        SamplerExport.directory = null;
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.setAnimations(Animations.SYSTEM);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void exportsTheCheckedStyles() throws Exception {
        SamplerExport.directory = directory;
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            MobileTheme.setAppearance(Appearance.LIGHT);
        });
        var root = CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852);
        FxTester.runAndWait(() -> {
            var look = (MenuButton) root.lookup("." + LookMenu.STYLE_CLASS);
            MenuItem export = look.getItems().get(look.getItems().size() - 1);
            assertEquals("Export pages...", export.getText());
            export.fire();
            FxTester.finishTransitions();
        });
        FxTester.waitForEvents();

        var sheet = FxTester.runAndWait(() -> (BottomSheet) root.lookupAll(".bottom-sheet").stream()
                .filter(node -> ((BottomSheet) node).isShowing()).findFirst().orElseThrow());
        var checks = FxTester.runAndWait(() -> sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList());
        var button = FxTester.runAndWait(() -> (Button) sheet.lookup(".buttons .button"));
        FxTester.runAndWait(() -> {
            assertEquals(SamplerExport.STYLES, checks.stream().map(CheckBox::getUserData).toList());
            assertEquals(List.of(true, false, false, false), checks.stream().map(CheckBox::isSelected).toList());
            assertFalse(button.isDisabled());
            checks.get(0).setSelected(false);
            assertTrue(button.isDisabled());
            checks.get(0).setSelected(true);
            checks.get(3).setSelected(true);
        });

        var start = Instant.now();
        FxTester.runAndWait(button::fire);
        var zip = directory.resolve("sampler-pages.zip");
        FxTester.waitFor(120, TimeUnit.SECONDS, () -> root.lookupAll(".snackbar").stream()
                .anyMatch(node -> ((Snackbar) node).getMessage().startsWith("Saved ")));
        var end = Instant.now();

        FxTester.runAndWait(() -> {
            assertEquals("ios-light", MobileTheme.getName());
            assertEquals(Animations.SYSTEM, MobileTheme.getAnimations());
        });
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
            for (String name : names.subList(0, names.size() - 1)) {
                assertTrue(manifest.contains("\"" + name + "\""), name);
            }
            // without the window's scale, e.g. @1.5x on a scaled desktop
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (String style : List.of("ios-light", "android-dark")) {
                for (var page : SamplerPages.all()) {
                    String name = style + "/" + SamplerExport.fileName(page.getName()) + ".png";
                    assertTrue(pages.contains(name), name);
                }
            }
            assertEquals(2 * SamplerPages.all().size() + 1, names.size());
            // UTC wall time in the DOS field, in steps of 2 s
            var utcStart = LocalDateTime.ofInstant(start.minus(Duration.ofSeconds(2)), ZoneOffset.UTC);
            var utcEnd = LocalDateTime.ofInstant(end, ZoneOffset.UTC);
            var time = file.getEntry(names.get(0)).getTimeLocal();
            assertFalse(time.isBefore(utcStart), time + " before " + utcStart);
            assertFalse(time.isAfter(utcEnd), time + " after " + utcEnd);
        }
        assertTrue(Files.size(zip) > 0);
    }

    @TempDir
    Path directory;

}
