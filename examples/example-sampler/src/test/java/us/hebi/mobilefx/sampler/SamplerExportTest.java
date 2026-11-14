package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.image.Image;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;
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
 * Export pages... of the look menu: its sheet with the current style and the full page checked, no export without a
 * style or a kind, a zip with every page in each style picked, the screen at the window's size and the demos opened
 * over the root, then the theme as it was and no demo left showing
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class SamplerExportTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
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
        var sheet = showSheet(root);
        var checks = FxTester.runAndWait(() -> sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList());
        var styles = checks.subList(0, SamplerExport.STYLES.size());
        var kinds = checks.subList(SamplerExport.STYLES.size(), checks.size());
        var button = FxTester.runAndWait(() -> (Button) sheet.lookup(".buttons .button"));
        FxTester.runAndWait(() -> {
            assertEquals(SamplerExport.STYLES, styles.stream().map(CheckBox::getUserData).toList());
            assertEquals(List.of(true, false, false, false), styles.stream().map(CheckBox::isSelected).toList());
            assertEquals(List.of(true, false), kinds.stream().map(CheckBox::isSelected).toList());
            assertFalse(button.isDisabled());
            styles.get(0).setSelected(false);
            assertTrue(button.isDisabled());
            styles.get(0).setSelected(true);
            kinds.get(0).setSelected(false);
            assertTrue(button.isDisabled());
            kinds.get(0).setSelected(true);
            styles.get(3).setSelected(true);
        });

        var start = Instant.now();
        var zip = export(root, button);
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
            assertEquals(2 * (SamplerPages.all().size() + DEMOS.size()) + 1, names.size());
            // UTC wall time in the DOS field, in steps of 2 s
            var utcStart = LocalDateTime.ofInstant(start.minus(Duration.ofSeconds(2)), ZoneOffset.UTC);
            var utcEnd = LocalDateTime.ofInstant(end, ZoneOffset.UTC);
            var time = file.getEntry(names.get(0)).getTimeLocal();
            assertFalse(time.isBefore(utcStart), time + " before " + utcStart);
            assertFalse(time.isAfter(utcEnd), time + " after " + utcEnd);
        }
        assertTrue(Files.size(zip) > 0);
    }

    @Test
    public void exportsTheScreenAndTheDemos() throws Exception {
        SamplerExport.directory = directory;
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            MobileTheme.setAppearance(Appearance.DARK);
        });
        var root = CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852);
        var sheet = showSheet(root);
        var checks = FxTester.runAndWait(() -> sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList());
        FxTester.runAndWait(() -> checks.get(checks.size() - 1).setSelected(true));
        var zip = export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".buttons .button")));

        FxTester.runAndWait(() -> {
            assertFalse(root.isFullScreenShowing());
            assertTrue(root.lookupAll(".full-screen-cover").isEmpty());
        });
        double scale = FxTester.runAndWait(() -> root.getScene().getWindow().getOutputScaleX());
        int width = (int) Math.round(FxTester.runAndWait(() -> root.getScene().getWidth()) * scale);
        int height = (int) Math.round(FxTester.runAndWait(() -> root.getScene().getHeight()) * scale);
        assertFalse(DEMOS.isEmpty());
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : SamplerPages.all()) {
                String name = SamplerExport.fileName(page.getName()) + ".png";
                assertTrue(pages.contains("android-dark/" + name), name);
                assertTrue(pages.contains("screen/android-dark/" + name), name);
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("screen/android-dark/" + name)))));
                assertEquals(width + "x" + height, (int) image.getWidth() + "x" + (int) image.getHeight(), name);
            }
            for (var page : DEMOS) {
                String name = SamplerExport.fileName(page.getName() + " - demo") + ".png";
                assertTrue(pages.contains("android-dark/" + name), name);
                assertTrue(pages.contains("screen/android-dark/" + name), name);
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/" + name)))));
                assertEquals(width + "x" + height, (int) image.getWidth() + "x" + (int) image.getHeight(), name);
            }
            assertEquals(2 * (SamplerPages.all().size() + DEMOS.size()) + 1, names.size());
        }
    }

    private static BottomSheet showSheet(MobileRoot root) throws Exception {
        FxTester.runAndWait(() -> {
            var look = (MenuButton) root.lookup("." + LookMenu.STYLE_CLASS);
            MenuItem export = look.getItems().get(look.getItems().size() - 1);
            assertEquals("Export pages...", export.getText());
            export.fire();
            FxTester.finishTransitions();
        });
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (BottomSheet) root.lookupAll(".bottom-sheet").stream()
                .filter(node -> ((BottomSheet) node).isShowing()).findFirst().orElseThrow());
    }

    private Path export(MobileRoot root, Button button) throws Exception {
        FxTester.runAndWait(button::fire);
        FxTester.waitFor(120, TimeUnit.SECONDS, () -> root.lookupAll(".snackbar").stream()
                .anyMatch(node -> ((Snackbar) node).getMessage().startsWith("Saved ")));
        return directory.resolve("sampler-pages.zip");
    }

    private static final List<SamplerPage> DEMOS = SamplerPages.all().stream().filter(SamplerPage::isDemo).toList();

    @TempDir
    Path directory;

}
