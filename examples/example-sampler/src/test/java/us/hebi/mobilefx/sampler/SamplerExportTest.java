package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.event.ActionEvent;
import javafx.scene.AccessibleAction;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.stage.Window;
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
import us.hebi.mobilefx.controls.OrientationLock;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.controls.SystemBarsPreview.NavigationMode;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Export pages... on the Settings tab. The sheet starts with the current style and the full page checked, and needs at
 * least one style and one kind. The next sheet starts with the picks of the last export.
 * <p>
 * The zip has the Settings and Showcase tabs, the catalog, and its pages for each style. The test pages are only
 * included if they are checked. The store build leaves out the info sheet of the demos and does not open it. The info
 * in the zip has the settings of the look.
 * <p>
 * The full pages are opaque. The screens have the size of the window, also after a demo turned the phone. A status bar
 * is drawn over the top of the safe area unless it is unchecked. The scrolled Settings tab is under the bar of the
 * exported style. The demos open over the root, and their full pages leave out the bars that the sampler draws on the
 * desktop and on an iPhone with the Android theme.
 * <p>
 * Afterwards the theme is the same as before and no demo is left open. The export at the start does nothing for a zip
 * name with a path. SamplerAutoExportTest has the other tests for it.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class SamplerExportTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        // initializes the constant before the tests set the property, because it keeps the first value
        assertEquals("", AutoExportConfig.BUILT);
    }

    @AfterAll
    public static void reset() {
        SamplerExport.directory = null;
        FxTestToolkit.runAndWait(() -> {
            if (host != null) {
                host.close();
            }
            List.copyOf(Window.getWindows()).forEach(Window::hide);
        });
        FxTestToolkit.resetTheme();
    }

    @Test
    public void exportsTheCheckedStyles() throws Exception {
        SamplerExport.directory = directory;
        Files.createDirectories(directory.resolve("theme"));
        Files.writeString(directory.resolve("theme").resolve("android.css"), ".root { }\n");
        Files.writeString(directory.resolve("theme").resolve("ios.css"), "");
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            MobileTheme.setAppearance(Appearance.LIGHT);
            MobileTheme.setAccent(SettingsPage.FIELD_ORANGE);
        });
        var root = CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852);
        var sheet = showSheet(root);
        var checks = FxTestToolkit.runAndWait(() -> sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList());
        var styles = checks.subList(0, SamplerExport.STYLES.size());
        var kinds = checks.subList(SamplerExport.STYLES.size(), checks.size());
        var button = FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button"));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(SamplerExport.STYLES, styles.stream().map(CheckBox::getUserData).toList());
            assertEquals(List.of(true, false, false, false), styles.stream().map(CheckBox::isSelected).toList());
            assertEquals(List.of(true, false, true, false), kinds.stream().map(CheckBox::isSelected).toList());
            assertTrue(kinds.get(2).isDisabled());
            kinds.get(1).setSelected(true);
            assertFalse(kinds.get(2).isDisabled());
            kinds.get(1).setSelected(false);
            assertFalse(button.isDisabled());
            styles.get(0).setSelected(false);
            assertTrue(button.isDisabled());
            styles.get(0).setSelected(true);
            kinds.get(0).setSelected(false);
            assertTrue(button.isDisabled());
            kinds.get(0).setSelected(true);
            styles.get(3).setSelected(true);
        });

        // For each style this selects the Settings tab, the Showcase, and the Components tab, where it opens the pages
        // as the catalog shows them. It ends on Settings.
        var shell = FxTestToolkit.runAndWait(() -> (Shell) root.getContent());
        var settings = FxTestToolkit.runAndWait(shell::getSelectedTab);
        var tabs = new ArrayList<Shell.Tab>();
        FxTestToolkit.runAndWait(() -> shell.selectedTabProperty().addListener((obs, old, tab) -> tabs.add(tab)));
        var start = Instant.now();
        var zip = export(root, button);
        var end = Instant.now();

        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of("Showcase", "Components", "Settings", "Showcase", "Components", "Settings"),
                    tabs.stream().map(Shell.Tab::getText).toList());
            assertInstanceOf(SettingsPage.class, shell.getCurrentPage());
            assertEquals("ios-light", MobileTheme.getName());
            assertEquals(Animations.SYSTEM, MobileTheme.getAnimations());
        });
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
            for (String name : names.subList(0, names.size() - 1)) {
                assertTrue(manifest.contains("\"" + name + "\""), name);
            }
            double scale = FxTestToolkit.runAndWait(() -> root.getScene().getWindow().getOutputScaleX());
            String info = "  \"info\": {\n"
                    + "    \"window\": \"393x852\",\n"
                    + "    \"outputScale\": \"" + BigDecimal.valueOf(scale).stripTrailingZeros().toPlainString() + "\",\n";
            assertTrue(manifest.contains(info), manifest);
            assertTrue(manifest.contains("    \"locale\": \"" + Locale.getDefault().toLanguageTag() + "\"\n  },\n"), manifest);
            // The settings of the look. The empty ios.css counts as none, and no path reveals the name of the user.
            String facts = manifest.substring(manifest.indexOf(info), manifest.indexOf("\n  },\n"));
            assertTrue(facts.contains("    \"textSize\": \"SYSTEM\",\n"), facts);
            assertTrue(facts.contains("    \"textScaleIos\": \""), facts);
            assertTrue(facts.contains("    \"accent\": \"#e96e38ff\",\n"), facts);
            assertTrue(facts.contains("    \"cssOverride\": \"android.css 10 bytes\",\n"), facts);
            assertFalse(facts.contains("/") || facts.contains("\\"), facts);
            // without the scale of the window, e.g. @1.5x on a scaled desktop
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (String style : List.of("ios-light", "android-dark")) {
                assertTrue(pages.contains(style + "/settings.png"), style);
                assertTrue(pages.contains(style + "/showcase.png"), style);
                assertTrue(pages.contains(style + "/components.png"), style);
                for (var page : Samples.getAll()) {
                    String name = style + "/" + SamplerExport.toFileName(page.getName()) + ".png";
                    assertEquals(!page.getGroup().equals(Samples.CHECKS) && !page.isDemo(), pages.contains(name), name);
                }
            }
            assertEquals(2 * (3 + CATALOG.size()) + 1, names.size());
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
        var root = startAndroidDark();
        var sheet = showSheet(root);
        FxTestToolkit.runAndWait(() -> {
            check(sheet, "Screen").setSelected(true);
            check(sheet, "Test pages").setSelected(true);
        });
        var window = FxTestToolkit.runAndWait(() -> root.getScene().getWindow());
        var turns = new AtomicInteger();
        FxTestToolkit.runAndWait(() -> SystemServices.setOnOrientationLockChanged(lock -> turn(window, lock, turns)));
        Path zip;
        boolean turning = SamplerExport.turns;
        SamplerExport.turns = true;
        try {
            zip = export(root, FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button")));
        } finally {
            SamplerExport.turns = turning;
            FxTestToolkit.runAndWait(() -> SystemServices.setOnOrientationLockChanged(host.getOrientationLocks()::add));
        }

        FxTestToolkit.runAndWait(() -> {
            assertFalse(root.isFullScreenShowing());
            assertTrue(root.lookupAll(".full-screen-cover").isEmpty());
        });
        assertEquals(2 * LANDSCAPE_DEMOS.size(), turns.get());
        double scale = FxTestToolkit.runAndWait(() -> root.getScene().getWindow().getOutputScaleX());
        int width = (int) Math.round(FxTestToolkit.runAndWait(() -> root.getScene().getWidth()) * scale);
        int height = (int) Math.round(FxTestToolkit.runAndWait(() -> root.getScene().getHeight()) * scale);
        assertFalse(DEMOS.isEmpty());
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            // the demos' intros with the test pages
            var all = new ArrayList<>(Samples.getAll().stream().map(page -> SamplerExport.toFileName(page.getName())).toList());
            all.add("settings");
            all.add("showcase");
            all.add("components");
            for (String page : all) {
                String name = page + ".png";
                assertTrue(pages.contains("android-dark/" + name), name);
                assertTrue(pages.contains("screen/android-dark/" + name), name);
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("screen/android-dark/" + name)))));
                assertEquals(width + "x" + height, (int) image.getWidth() + "x" + (int) image.getHeight(), name);
                var full = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/" + name)))));
                assertEquals(0xFF, full.getPixelReader().getArgb(0, 0) >>> 24, name + " opaque");
                assertEquals(0xFF, full.getPixelReader().getArgb((int) full.getWidth() - 1, (int) full.getHeight() - 1) >>> 24,
                        name + " opaque");
            }
            // the whole rows, not what the scroll shows of them
            var settings = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/settings.png")))));
            assertTrue(settings.getHeight() > height, "settings " + settings.getHeight() + " over " + height);
            var showcase = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/showcase.png")))));
            assertTrue(showcase.getHeight() > height, "showcase " + showcase.getHeight() + " over " + height);
            var catalog = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/components.png")))));
            assertTrue(catalog.getHeight() > height, "components " + catalog.getHeight() + " over " + height);
            for (var page : DEMOS) {
                String name = SamplerExport.toFileName(page.getName() + " - demo") + ".png";
                assertTrue(pages.contains("android-dark/" + name), name);
                assertTrue(pages.contains("screen/android-dark/" + name), name);
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/" + name)))));
                // a landscape demo is written after the phone turned to it
                String size = LANDSCAPE_DEMOS.contains(page.getName()) ? height + "x" + width : width + "x" + height;
                assertEquals(size, (int) image.getWidth() + "x" + (int) image.getHeight(), name);
                // the whole page of the demo is the same as the screen, except for the drawn status bar
                var screen = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("screen/android-dark/" + name)))));
                int band = (int) Math.round(26 * scale);
                int changed = 0;
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int before = image.getPixelReader().getArgb(x, y);
                        int after = screen.getPixelReader().getArgb(x, y);
                        if (y >= band) {
                            if (before != after && !name.equals(MSAA_DEMO)) {
                                assertEquals(before, after, name + " at " + x + "," + y);
                            }
                        } else if (before != after) {
                            changed++;
                        }
                    }
                }
                assertTrue(changed > 100, name + " changed " + changed);
            }
            assertEquals(2 * (3 + Samples.getAll().size() + DEMOS.size()) + 1, names.size());
        }
    }

    // a landscape demo at the turned size on the desktop, where nothing turns, and the window at its own size again
    // after
    @Test
    public void exportsALandscapeDemoTurnedOnTheDesktop() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark();
        var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) showSheet(root).getScene().getRoot().lookup(".footer .button")));

        FxTestToolkit.runAndWait(() -> assertEquals("393.0x852.0", root.getScene().getWidth() + "x" + root.getScene().getHeight()));
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG_DEMOS) {
                String name = "android-dark/" + SamplerExport.toFileName(page.getName() + " - demo") + ".png";
                assertTrue(pages.contains(name), name);
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf(name)))));
                assertEquals(LANDSCAPE_DEMOS.contains(page.getName()), image.getWidth() > image.getHeight(),
                        name + " " + image.getWidth() + "x" + image.getHeight());
            }
        }
    }

    // if the phone does not turn to landscape for a demo, the demo is left out instead of cut off in portrait
    @Test
    public void skipsALandscapeDemoWhenThePhoneDoesNotTurn() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark();
        var button = FxTestToolkit.runAndWait(() -> (Button) showSheet(root).getScene().getRoot().lookup(".footer .button"));
        boolean turning = SamplerExport.turns;
        SamplerExport.turns = true;
        Path zip;
        try {
            zip = export(root, button);
        } finally {
            SamplerExport.turns = turning;
        }

        try (var file = new ZipFile(zip.toFile())) {
            var pages = file.stream().map(ZipEntry::getName).map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG_DEMOS) {
                String name = "android-dark/" + SamplerExport.toFileName(page.getName() + " - demo") + ".png";
                assertEquals(!LANDSCAPE_DEMOS.contains(page.getName()), pages.contains(name), name);
            }
        }
    }

    // The store build only exports what looks good. For a demo, this is the full page without the intro behind the info
    // button. The intro is not opened either.
    @Test
    public void leavesTheDemosIntrosOutOfTheStoreBuild() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark(new Sampler(MobileOs.current(), false));
        var opened = new ArrayList<String>();
        FxTestToolkit.runAndWait(() -> ((Shell) root.getContent()).currentPageProperty().addListener((obs, old, page) -> {
            if (page != null) {
                opened.add(page.getTopAppBar().getTitle());
            }
        }));
        var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) showSheet(root).getScene().getRoot().lookup(".footer .button")));

        try (var file = new ZipFile(zip.toFile())) {
            var pages = file.stream().map(ZipEntry::getName).map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG) {
                if (!page.isPattern()) {
                    assertEquals(!page.isDemo(), opened.contains(page.getName()), page.getName() + " opened");
                }
                String name = "android-dark/" + SamplerExport.toFileName(page.getName()) + ".png";
                assertEquals(!page.isDemo(), pages.contains(name), name);
                String demo = "android-dark/" + SamplerExport.toFileName(page.getName() + " - demo") + ".png";
                assertEquals(page.isDemo(), pages.contains(demo), demo);
            }
            assertEquals(3 + CATALOG.size() + 1, pages.size());
        }
    }

    // on a tablet, the pages are pushed over the whole window, not into the pane of the component beside the catalog
    @Test
    public void exportsTheWholePagesOverATabletsDetail() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark(new Sampler(MobileOs.current()), new Insets(26, 0, 0, 0), 1180, 820);
        var split = CatalogPageTest.components(root);
        CatalogPageTest.open(split, "Buttons");
        FxTestToolkit.waitForEvents();
        assertNotNull(FxTestToolkit.runAndWait(split::getDetail));
        var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) showSheet(root).getScene().getRoot().lookup(".footer .button")));

        double scale = FxTestToolkit.runAndWait(() -> root.getScene().getWindow().getOutputScaleX());
        int width = (int) Math.round(FxTestToolkit.runAndWait(() -> root.getScene().getWidth()) * scale);
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG) {
                if (page.isPattern() || page.isDemo()) {
                    continue;
                }
                String name = "android-dark/" + SamplerExport.toFileName(page.getName()) + ".png";
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf(name)))));
                assertEquals(width, (int) image.getWidth(), name);
            }
        }
    }

    @Test
    public void exportsTheScreenWithoutTheStatusBar() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark();
        // if the snackbar of the last export was still up, it would be on every screen
        var last = FxTestToolkit.runAndWait(() -> {
            var snackbar = new Snackbar("Last export");
            snackbar.setDuration(javafx.util.Duration.INDEFINITE);
            snackbar.show(root.getContent());
            return snackbar;
        });
        SamplerExport.saved = last;
        var sheet = showSheet(root);
        FxTestToolkit.runAndWait(() -> {
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(false);
        });
        var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button")));
        FxTestToolkit.runAndWait(() -> assertFalse(last.isShowing()));

        assertFalse(CATALOG_DEMOS.isEmpty());
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG_DEMOS) {
                // the whole page of the demo is the same as the screen, and the band of the safe area stays empty
                String name = SamplerExport.toFileName(page.getName() + " - demo") + ".png";
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/" + name)))));
                var screen = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("screen/android-dark/" + name)))));
                assertEquals((int) image.getWidth() + "x" + (int) image.getHeight(), (int) screen.getWidth() + "x" + (int) screen.getHeight(), name);
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int before = image.getPixelReader().getArgb(x, y);
                        int after = screen.getPixelReader().getArgb(x, y);
                        if (before != after && !name.equals(MSAA_DEMO)) {
                            assertEquals(before, after, name + " at " + x + "," + y);
                        }
                    }
                }
            }
        }
    }

    @Test
    public void leavesTheLiveBarsOutOfTheWholeDemos() throws Exception {
        for (var system : new MobileOs[]{MobileOs.IOS, MobileOs.DESKTOP}) {
            SamplerExport.directory = Files.createDirectories(directory.resolve(system.name()));
            var root = startAndroidDark(system, new Insets(59, 0, 34, 0));
            var sheet = showSheet(root);
            FxTestToolkit.runAndWait(() -> check(sheet, "Screen").setSelected(true));
            var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button")));
            FxTestToolkit.runAndWait(() -> {
                var bars = (SystemBarsPreview) root.lookup(".system-bars-preview");
                assertTrue(bars.isNavigationBarVisible(), system + " live again");
                assertEquals(system == MobileOs.DESKTOP, bars.isStatusBarVisible(), system + " live again");
            });
            try (var file = new ZipFile(zip.toFile())) {
                var names = file.stream().map(ZipEntry::getName).toList();
                var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
                for (var page : CATALOG_DEMOS) {
                    // the pill is only in the bottom band of the screen
                    String name = SamplerExport.toFileName(page.getName() + " - demo") + ".png";
                    var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/" + name)))));
                    var screen = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("screen/android-dark/" + name)))));
                    int band = (int) Math.round(34 * image.getHeight() / 852);
                    int changed = 0;
                    for (int y = (int) image.getHeight() - band; y < image.getHeight(); y++) {
                        for (int x = 0; x < image.getWidth(); x++) {
                            if (image.getPixelReader().getArgb(x, y) != screen.getPixelReader().getArgb(x, y)) {
                                changed++;
                            }
                        }
                    }
                    assertTrue(changed > 100, system + " " + name + " changed " + changed);
                }
            }
        }
    }

    @Test
    public void leavesTheHomeIndicatorOutOfTheIosScreen() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark(MobileOs.IOS, new Insets(59, 0, 34, 0));
        var sheet = showSheet(root);
        FxTestToolkit.runAndWait(() -> {
            for (var style : SamplerExport.STYLES) {
                check(sheet, style).setSelected(style.equals("ios-light"));
            }
            check(sheet, "Full page").setSelected(true);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(true);
        });
        var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button")));

        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG_DEMOS) {
                String name = SamplerExport.toFileName(page.getName() + " - demo") + ".png";
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("ios-light/" + name)))));
                var screen = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("screen/ios-light/" + name)))));
                int band = (int) Math.round(34 * image.getHeight() / 852);
                int top = 0;
                int bottom = 0;
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        if (image.getPixelReader().getArgb(x, y) != screen.getPixelReader().getArgb(x, y)) {
                            if (y < band * 2) {
                                top++;
                            } else if (y >= image.getHeight() - band) {
                                bottom++;
                            }
                        }
                    }
                }
                assertTrue(top > 0, name + " status bar missing");
                assertEquals(0, bottom, name + " home indicator drawn");
            }
        }
    }

    @Test
    public void exportsTheScrolledSettingsWithTheBarOfItsStyle() throws Exception {
        SamplerExport.directory = directory;
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            MobileTheme.setAppearance(Appearance.DARK);
            if (host != null) {
                host.close();
            }
            host = FakeHost.install();
            host.setSafeArea(new Insets(59, 0, 34, 0));
        });
        var root = CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852, MobileOs.IOS);
        FxTestToolkit.runAndWait(() -> {
            root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE);
            FxTestToolkit.waitForIdle();
        });
        FxTestToolkit.waitForEvents();
        // at its end, where Export pages... is, with the bar collapsed over the rows
        FxTestToolkit.runAndWait(() -> ((ScrollPane) ((SettingsPage) ((Shell) root.getContent()).getCurrentPage()).getContent()).setVvalue(1));
        FxTestToolkit.waitForEvents();
        var sheet = showSheet(root);
        FxTestToolkit.runAndWait(() -> {
            var checks = sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList();
            for (int i = 0; i < SamplerExport.STYLES.size(); i++) {
                checks.get(i).setSelected(SamplerExport.STYLES.get(i).equals("ios-light"));
            }
            check(sheet, "Full page").setSelected(false);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(true);
        });
        var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button")));

        try (var file = new ZipFile(zip.toFile())) {
            var entry = file.stream().filter(e -> e.getName().startsWith("screen/ios-light/settings")).findFirst().orElseThrow();
            var image = new Image(file.getInputStream(entry));
            double scale = image.getWidth() / Samples.PHONE_WIDTH;
            // the status bar is over the light bar, which looks like the page background beside the cards, and not over
            // the bar of ios-dark
            int bar = image.getPixelReader().getArgb((int) (5 * scale), (int) (5 * scale));
            int page = image.getPixelReader().getArgb((int) (5 * scale), (int) (300 * scale));
            assertEquals(Integer.toHexString(page), Integer.toHexString(bar));
        }
    }

    @Test
    public void opensWithTheLastPicks() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark();
        var sheet = showSheet(root);
        FxTestToolkit.runAndWait(() -> {
            check(sheet, "ios-light").setSelected(true);
            check(sheet, "android-dark").setSelected(false);
            check(sheet, "Full page").setSelected(false);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(false);
            check(sheet, "Test pages").setSelected(true);
        });
        export(root, FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button")));

        var again = showSheet(root);
        FxTestToolkit.runAndWait(() -> {
            var checks = again.lookupAll(".check-box").stream().map(CheckBox.class::cast).map(CheckBox::isSelected).toList();
            assertEquals(List.of(true, false, false, false, false, true, false, true), checks);
        });
    }

    @Test
    public void exportsThePillUnder3ButtonNavigation() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark(MobileOs.IOS, new Insets(59, 0, 34, 0));
        var bars = FxTestToolkit.runAndWait(() -> (SystemBarsPreview) root.lookup(".system-bars-preview"));
        assertEquals(NavigationMode.THREE_BUTTON, FxTestToolkit.runAndWait(() -> bars.getNavigationMode()), "live");
        var sheet = showSheet(root);
        FxTestToolkit.runAndWait(() -> {
            var checks = sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList();
            for (int i = 0; i < SamplerExport.STYLES.size(); i++) {
                checks.get(i).setSelected(SamplerExport.STYLES.get(i).equals("android-dark"));
            }
            check(sheet, "Full page").setSelected(false);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(true);
        });
        var zip = export(root, FxTestToolkit.runAndWait(() -> (Button) sheet.getScene().getRoot().lookup(".footer .button")));
        assertEquals(NavigationMode.THREE_BUTTON, FxTestToolkit.runAndWait(() -> bars.getNavigationMode()), "live again");

        try (var file = new ZipFile(zip.toFile())) {
            var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(manifest.contains("    \"safeArea\": \"59,0,34,0\",\n"), manifest);
            var entry = file.stream().filter(e -> e.getName().startsWith("screen/android-dark/components")).findFirst().orElseThrow();
            var image = new Image(file.getInputStream(entry));
            double scale = image.getWidth() / Samples.PHONE_WIDTH;
            var pixels = image.getPixelReader();
            // The handle is 10 above the bottom of the 34 high band of the iPhone. There is no back key at a quarter
            // of the width, at the height where a 48 high bar would center it.
            int handle = pixels.getArgb((int) (Samples.PHONE_WIDTH / 2 * scale), (int) ((852 - 12) * scale));
            int handleBeside = pixels.getArgb((int) (5 * scale), (int) ((852 - 12) * scale));
            int back = pixels.getArgb((int) (Samples.PHONE_WIDTH / 4 * scale), (int) ((852 - 24) * scale));
            int backBeside = pixels.getArgb((int) (5 * scale), (int) ((852 - 24) * scale));
            assertNotEquals(Integer.toHexString(handleBeside), Integer.toHexString(handle), "the pill");
            assertEquals(Integer.toHexString(backBeside), Integer.toHexString(back), "no back key");
        }
    }

    @Test
    public void exportsNothingForAPath() throws Exception {
        SamplerExport.directory = directory;
        Files.createDirectories(directory.resolve("pages"));
        System.setProperty(AUTO_EXPORT, "pages/fd738e28.zip");
        try {
            startAndroidDark();
            FxTestToolkit.waitFor(javafx.util.Duration.seconds(1));
            try (var files = Files.list(directory.resolve("pages"))) {
                assertEquals(List.of(), files.toList());
            }
        } finally {
            System.clearProperty(AUTO_EXPORT);
        }
    }

    // once its end is written
    static boolean isWritten(Path zip) {
        try (var file = new ZipFile(zip.toFile())) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static MobileRoot startAndroidDark() throws Exception {
        return startAndroidDark(MobileOs.current(), new Insets(26, 0, 0, 0));
    }

    static MobileRoot startAndroidDark(MobileOs system, Insets safeArea) throws Exception {
        return startAndroidDark(new Sampler(system), safeArea);
    }

    private static MobileRoot startAndroidDark(Sampler sampler) throws Exception {
        return startAndroidDark(sampler, new Insets(26, 0, 0, 0));
    }

    private static MobileRoot startAndroidDark(Sampler sampler, Insets safeArea) throws Exception {
        return startAndroidDark(sampler, safeArea, Samples.PHONE_WIDTH, 852);
    }

    private static MobileRoot startAndroidDark(Sampler sampler, Insets safeArea, double width, double height) throws Exception {
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            MobileTheme.setAppearance(Appearance.DARK);
            if (host != null) {
                host.close();
            }
            host = FakeHost.install();
            host.setSafeArea(safeArea);
        });
        return CatalogPageTest.startSampler(width, height, sampler);
    }

    private static BottomSheet showSheet(MobileRoot root) throws Exception {
        FxTestToolkit.runAndWait(() -> {
            root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE);
            FxTestToolkit.waitForIdle();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var page = (SettingsPage) ((Shell) root.getContent()).getCurrentPage();
            SamplerTests.row(page.getContent(), "Export pages...")
                    .fireEvent(new ActionEvent());
            FxTestToolkit.waitForIdle();
        });
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> (BottomSheet) root.lookupAll(".bottom-sheet").stream()
                .filter(node -> ((BottomSheet) node).isShowing()).findFirst().orElseThrow());
    }

    private static CheckBox check(BottomSheet sheet, String title) {
        return (CheckBox) SamplerTests.row(sheet, title).getTrailing();
    }

    // The phone turns a few pulses after it gets a lock, like an S20 that turned back from the landscape of a demo.
    // With ANY it stays where it is, like a phone that is held sideways or lies flat.
    private static void turn(Window window, OrientationLock lock, AtomicInteger turns) {
        if (lock != OrientationLock.LANDSCAPE && lock != OrientationLock.PORTRAIT) {
            return;
        }
        var scene = window.getScene();
        scene.addPreLayoutPulseListener(new Runnable() {
            @Override
            public void run() {
                if (pulses++ < 4) {
                    Platform.requestNextPulse();
                    return;
                }
                scene.removePreLayoutPulseListener(this);
                if ((lock == OrientationLock.LANDSCAPE) != window.getWidth() > window.getHeight()) {
                    swap(window);
                    turns.incrementAndGet();
                }
            }

            int pulses;
        });
    }

    // resizes immediately like a phone that turns, because centering applies the size before the pulse would
    private static void swap(Window window) {
        double width = window.getWidth();
        window.setWidth(window.getHeight());
        window.setHeight(width);
        window.centerOnScreen();
    }

    private Path export(MobileRoot root, Button button) throws Exception {
        FxTestToolkit.runAndWait(button::fire);
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> root.lookupAll(".snackbar").stream()
                .anyMatch(node -> ((Snackbar) node).getMessage().startsWith("Saved "))));
        return SamplerExport.directory.resolve("sampler-pages.zip");
    }

    static FakeHost host;
    static final String AUTO_EXPORT = "mobilefx.sampler.autoExport";
    static final List<SamplerPage> DEMOS = Samples.getAll().stream().filter(SamplerPage::isDemo).toList();
    private static final List<SamplerPage> CATALOG = Samples.getAll().stream()
            .filter(page -> !page.getGroup().equals(Samples.CHECKS)).toList();
    private static final List<SamplerPage> CATALOG_DEMOS = CATALOG.stream().filter(SamplerPage::isDemo).toList();
    // the demos that lock the phone to landscape
    private static final Set<String> LANDSCAPE_DEMOS = Set.of("Orientation lock", "Robot Teleop");
    // its antialiased SubScene comes out a little different in each snapshot on the GPU, where meshes meet
    private static final String MSAA_DEMO = SamplerExport.toFileName("3D viewer - demo") + ".png";

    @TempDir
    Path directory;

}
