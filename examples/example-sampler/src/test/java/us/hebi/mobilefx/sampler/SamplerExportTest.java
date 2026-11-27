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
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.ScreenOrientation;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.controls.SystemBarsPreview.NavigationMode;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTester;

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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Export pages... of the Settings tab: its sheet with the current style and the full page checked, no export without a
 * style or a kind, a zip with the Settings and Showcase tabs, the catalog and its pages in each style picked and the
 * test pages only when checked, the full pages opaque, the screen at the window's size also once a demo turned the
 * phone, with a drawn status bar over the safe area's top or without it when unchecked, the scrolled Settings tab under
 * the bar of its style, not the live one's, and the demos opened over the root, their whole pages without the bars the
 * sampler shows live on an iPhone under the Android theme and on the desktop, then the theme as it was and no demo left
 * showing, the look's settings in its info, the store build's without the demos' intros, not even opened, and the next
 * sheet with the last export's picks.
 * At the start the catalog's and the test pages in every style at every text size into the zip the property names, once,
 * and nothing for a name with a path
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class SamplerExportTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        // read before the tests set the property, as the image's it would stay
        assertEquals("", AutoExport.BUILT);
    }

    @AfterAll
    public static void reset() {
        SamplerExport.directory = null;
        FxTester.runAndWait(() -> {
            if (host != null) {
                host.close();
            }
            List.copyOf(Window.getWindows()).forEach(Window::hide);
        });
        FxTester.resetTheme();
    }

    @Test
    public void exportsTheCheckedStyles() throws Exception {
        SamplerExport.directory = directory;
        Files.createDirectories(directory.resolve("theme"));
        Files.writeString(directory.resolve("theme").resolve("android.css"), ".root { }\n");
        Files.writeString(directory.resolve("theme").resolve("ios.css"), "");
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            MobileTheme.setAppearance(Appearance.LIGHT);
            MobileTheme.setAccent(SettingsPage.FIELD_ORANGE);
        });
        var root = CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852);
        var sheet = showSheet(root);
        var checks = FxTester.runAndWait(() -> sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList());
        var styles = checks.subList(0, SamplerExport.STYLES.size());
        var kinds = checks.subList(SamplerExport.STYLES.size(), checks.size());
        var button = FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button"));
        FxTester.runAndWait(() -> {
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

        // each style's Settings tab, its Showcase, then its pages on the Components tab, as the catalog shows them, then back on Settings
        var shell = FxTester.runAndWait(() -> (Shell) root.getContent());
        var settings = FxTester.runAndWait(shell::getSelectedTab);
        var tabs = new ArrayList<Shell.Tab>();
        FxTester.runAndWait(() -> shell.selectedTabProperty().addListener((obs, old, tab) -> tabs.add(tab)));
        var start = Instant.now();
        var zip = export(root, button);
        var end = Instant.now();

        FxTester.runAndWait(() -> {
            assertEquals(List.of("Showcase", "Components", "Settings", "Showcase", "Components", "Settings"),
                    tabs.stream().map(Shell.Tab::getName).toList());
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
            double scale = FxTester.runAndWait(() -> root.getScene().getWindow().getOutputScaleX());
            String info = "  \"info\": {\n"
                    + "    \"window\": \"393x852\",\n"
                    + "    \"outputScale\": \"" + BigDecimal.valueOf(scale).stripTrailingZeros().toPlainString() + "\",\n";
            assertTrue(manifest.contains(info), manifest);
            assertTrue(manifest.contains("    \"locale\": \"" + Locale.getDefault().toLanguageTag() + "\"\n  },\n"), manifest);
            // the look's settings, the empty ios.css as none, and no path that could name the user
            String facts = manifest.substring(manifest.indexOf(info), manifest.indexOf("\n  },\n"));
            assertTrue(facts.contains("    \"textSize\": \"SYSTEM\",\n"), facts);
            assertTrue(facts.contains("    \"textScaleIos\": \""), facts);
            assertTrue(facts.contains("    \"accent\": \"#e96e38ff\",\n"), facts);
            assertTrue(facts.contains("    \"cssOverride\": \"android.css 10 bytes\",\n"), facts);
            assertFalse(facts.contains("/") || facts.contains("\\"), facts);
            // without the window's scale, e.g. @1.5x on a scaled desktop
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (String style : List.of("ios-light", "android-dark")) {
                assertTrue(pages.contains(style + "/settings.png"), style);
                assertTrue(pages.contains(style + "/showcase.png"), style);
                assertTrue(pages.contains(style + "/components.png"), style);
                for (var page : SamplerPages.all()) {
                    String name = style + "/" + SamplerExport.fileName(page.getName()) + ".png";
                    assertEquals(!page.getGroup().equals(SamplerPages.CHECKS) && !page.isDemo(), pages.contains(name), name);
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
        FxTester.runAndWait(() -> {
            check(sheet, "Screen").setSelected(true);
            check(sheet, "Test pages").setSelected(true);
        });
        var window = FxTester.runAndWait(() -> root.getScene().getWindow());
        var turns = new AtomicInteger();
        FxTester.runAndWait(() -> MobileTheme.Host.setSystemOrientationLock(lock -> turn(window, lock, turns)));
        Path zip;
        boolean turning = SamplerExport.turns;
        SamplerExport.turns = true;
        try {
            zip = export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button")));
        } finally {
            SamplerExport.turns = turning;
            FxTester.runAndWait(() -> MobileTheme.Host.setSystemOrientationLock(host.getOrientationLocks()::add));
        }

        FxTester.runAndWait(() -> {
            assertFalse(root.isFullScreenShowing());
            assertTrue(root.lookupAll(".full-screen-cover").isEmpty());
        });
        assertEquals(2 * LANDSCAPE_DEMOS.size(), turns.get());
        double scale = FxTester.runAndWait(() -> root.getScene().getWindow().getOutputScaleX());
        int width = (int) Math.round(FxTester.runAndWait(() -> root.getScene().getWidth()) * scale);
        int height = (int) Math.round(FxTester.runAndWait(() -> root.getScene().getHeight()) * scale);
        assertFalse(DEMOS.isEmpty());
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            // the demos' intros with the test pages
            var all = new ArrayList<>(SamplerPages.all().stream().map(page -> SamplerExport.fileName(page.getName())).toList());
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
                String name = SamplerExport.fileName(page.getName() + " - demo") + ".png";
                assertTrue(pages.contains("android-dark/" + name), name);
                assertTrue(pages.contains("screen/android-dark/" + name), name);
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf("android-dark/" + name)))));
                // a landscape demo's once the phone turned to it
                String size = LANDSCAPE_DEMOS.contains(page.getName()) ? height + "x" + width : width + "x" + height;
                assertEquals(size, (int) image.getWidth() + "x" + (int) image.getHeight(), name);
                // the demo's whole page is the screen, but for the drawn status bar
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
            assertEquals(2 * (3 + SamplerPages.all().size() + DEMOS.size()) + 1, names.size());
        }
    }

    // a landscape demo at the turned size on the desktop, where nothing turns, and the window at its own size again after
    @Test
    public void exportsALandscapeDemoTurnedOnTheDesktop() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark();
        var zip = export(root, FxTester.runAndWait(() -> (Button) showSheet(root).lookup(".footer .button")));

        FxTester.runAndWait(() -> assertEquals("393.0x852.0", root.getScene().getWidth() + "x" + root.getScene().getHeight()));
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG_DEMOS) {
                String name = "android-dark/" + SamplerExport.fileName(page.getName() + " - demo") + ".png";
                assertTrue(pages.contains(name), name);
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf(name)))));
                assertEquals(LANDSCAPE_DEMOS.contains(page.getName()), image.getWidth() > image.getHeight(),
                        name + " " + image.getWidth() + "x" + image.getHeight());
            }
        }
    }

    // a phone that does not turn to a demo's landscape leaves the demo out, not cut off in portrait
    @Test
    public void skipsALandscapeDemoWhenThePhoneDoesNotTurn() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark();
        var button = FxTester.runAndWait(() -> (Button) showSheet(root).lookup(".footer .button"));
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
                String name = "android-dark/" + SamplerExport.fileName(page.getName() + " - demo") + ".png";
                assertEquals(!LANDSCAPE_DEMOS.contains(page.getName()), pages.contains(name), name);
            }
        }
    }

    // the store build's export only what looks good: a demo's whole page, not the intro that its info button shows,
    // which it does not open either
    @Test
    public void leavesTheDemosIntrosOutOfTheStoreBuild() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark(new Sampler(MobileOs.current(), false));
        var opened = new ArrayList<String>();
        FxTester.runAndWait(() -> ((Shell) root.getContent()).currentPageProperty().addListener((obs, old, page) -> {
            if (page != null) {
                opened.add(page.getTopAppBar().getTitle());
            }
        }));
        var zip = export(root, FxTester.runAndWait(() -> (Button) showSheet(root).lookup(".footer .button")));

        try (var file = new ZipFile(zip.toFile())) {
            var pages = file.stream().map(ZipEntry::getName).map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG) {
                if (!page.isPattern()) {
                    assertEquals(!page.isDemo(), opened.contains(page.getName()), page.getName() + " opened");
                }
                String name = "android-dark/" + SamplerExport.fileName(page.getName()) + ".png";
                assertEquals(!page.isDemo(), pages.contains(name), name);
                String demo = "android-dark/" + SamplerExport.fileName(page.getName() + " - demo") + ".png";
                assertEquals(page.isDemo(), pages.contains(demo), demo);
            }
            assertEquals(3 + CATALOG.size() + 1, pages.size());
        }
    }

    // a tablet's pages pushed over the whole window, not into the pane of the component that shows beside the catalog
    @Test
    public void exportsTheWholePagesOverATabletsDetail() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark(new Sampler(MobileOs.current()), new Insets(26, 0, 0, 0), 1180, 820);
        var split = CatalogTest.split(root);
        CatalogTest.open(split, "Buttons");
        FxTester.waitForEvents();
        assertNotNull(FxTester.runAndWait(split::getDetail));
        var zip = export(root, FxTester.runAndWait(() -> (Button) showSheet(root).lookup(".footer .button")));

        double scale = FxTester.runAndWait(() -> root.getScene().getWindow().getOutputScaleX());
        int width = (int) Math.round(FxTester.runAndWait(() -> root.getScene().getWidth()) * scale);
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG) {
                if (page.isPattern() || page.isDemo()) {
                    continue;
                }
                String name = "android-dark/" + SamplerExport.fileName(page.getName()) + ".png";
                var image = new Image(file.getInputStream(file.getEntry(names.get(pages.indexOf(name)))));
                assertEquals(width, (int) image.getWidth(), name);
            }
        }
    }

    @Test
    public void exportsTheScreenWithoutTheStatusBar() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark();
        // the last export's snackbar, still up, would be on every screen
        var last = FxTester.runAndWait(() -> {
            var snackbar = new Snackbar("Last export");
            snackbar.setDuration(javafx.util.Duration.INDEFINITE);
            snackbar.show(root.getContent());
            return snackbar;
        });
        SamplerExport.saved = last;
        var sheet = showSheet(root);
        FxTester.runAndWait(() -> {
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(false);
        });
        var zip = export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button")));
        FxTester.runAndWait(() -> assertFalse(last.isShowing()));

        assertFalse(CATALOG_DEMOS.isEmpty());
        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG_DEMOS) {
                // the demo's whole page is the screen, the safe area's band left empty
                String name = SamplerExport.fileName(page.getName() + " - demo") + ".png";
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
            FxTester.runAndWait(() -> check(sheet, "Screen").setSelected(true));
            var zip = export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button")));
            FxTester.runAndWait(() -> {
                var bars = (SystemBarsPreview) root.lookup(".system-bars-preview");
                assertTrue(bars.isNavigationBarVisible(), system + " live again");
                assertEquals(system == MobileOs.DESKTOP, bars.isStatusBarVisible(), system + " live again");
            });
            try (var file = new ZipFile(zip.toFile())) {
                var names = file.stream().map(ZipEntry::getName).toList();
                var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
                for (var page : CATALOG_DEMOS) {
                    // the pill only in the screen's bottom band
                    String name = SamplerExport.fileName(page.getName() + " - demo") + ".png";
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
        FxTester.runAndWait(() -> {
            for (var style : SamplerExport.STYLES) {
                check(sheet, style).setSelected(style.equals("ios-light"));
            }
            check(sheet, "Full page").setSelected(true);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(true);
        });
        var zip = export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button")));

        try (var file = new ZipFile(zip.toFile())) {
            var names = file.stream().map(ZipEntry::getName).toList();
            var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
            for (var page : CATALOG_DEMOS) {
                String name = SamplerExport.fileName(page.getName() + " - demo") + ".png";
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
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            MobileTheme.setAppearance(Appearance.DARK);
            if (host != null) {
                host.close();
            }
            host = FakeHost.install();
            host.setSafeArea(new Insets(59, 0, 34, 0));
        });
        var root = CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852, MobileOs.IOS);
        FxTester.runAndWait(() -> {
            root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE);
            FxTester.finishTransitions();
        });
        FxTester.waitForEvents();
        // at its end, where Export pages... is, with the bar collapsed over the rows
        FxTester.runAndWait(() -> ((ScrollPane) ((SettingsPage) ((Shell) root.getContent()).getCurrentPage()).getContent()).setVvalue(1));
        FxTester.waitForEvents();
        var sheet = showSheet(root);
        FxTester.runAndWait(() -> {
            var checks = sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList();
            for (int i = 0; i < SamplerExport.STYLES.size(); i++) {
                checks.get(i).setSelected(SamplerExport.STYLES.get(i).equals("ios-light"));
            }
            check(sheet, "Full page").setSelected(false);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(true);
        });
        var zip = export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button")));

        try (var file = new ZipFile(zip.toFile())) {
            var entry = file.stream().filter(e -> e.getName().startsWith("screen/ios-light/settings")).findFirst().orElseThrow();
            var image = new Image(file.getInputStream(entry));
            double scale = image.getWidth() / SamplerPages.PHONE_WIDTH;
            // the status bar over the light bar as over the page's background beside its cards, not over ios-dark's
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
        FxTester.runAndWait(() -> {
            check(sheet, "ios-light").setSelected(true);
            check(sheet, "android-dark").setSelected(false);
            check(sheet, "Full page").setSelected(false);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(false);
            check(sheet, "Test pages").setSelected(true);
        });
        export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button")));

        var again = showSheet(root);
        FxTester.runAndWait(() -> {
            var checks = again.lookupAll(".check-box").stream().map(CheckBox.class::cast).map(CheckBox::isSelected).toList();
            assertEquals(List.of(true, false, false, false, false, true, false, true), checks);
        });
    }

    @Test
    public void exportsEveryStyleAndTextSizeAtTheStart() throws Exception {
        SamplerExport.directory = directory;
        var zip = directory.resolve("fd738e28.zip");
        FxTester.runAndWait(() -> TextSize.selectedProperty().set(TextSize.LARGE));
        System.setProperty(AUTO_EXPORT, "fd738e28.zip");
        try {
            var root = startAndroidDark();
            FxTester.waitFor(120, TimeUnit.SECONDS, () -> isWritten(zip));
            assertFalse(Files.exists(directory.resolve("fd738e28.zip.part")), "renamed when whole");
            FxTester.runAndWait(() -> {
                var shell = (Shell) root.getContent();
                assertEquals("Showcase", shell.getSelectedTab().getName());
                assertFalse(shell.getCurrentPage() instanceof SettingsPage);
                assertEquals(TextSize.LARGE, TextSize.selectedProperty().get());
                assertEquals("android-dark", MobileTheme.getName());
                assertTrue(root.lookupAll(".snackbar").isEmpty());
            });
            try (var file = new ZipFile(zip.toFile())) {
                var names = file.stream().map(ZipEntry::getName).toList();
                var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(manifest.contains("    \"textSizes\": \"SMALLEST,DEFAULT,LARGE,LARGER,LARGEST\",\n"), manifest);
                assertTrue(manifest.contains("    \"textScalesAndroid\": \"0.8,1,1.3,1.5,2\",\n"), manifest);
                assertTrue(manifest.contains("    \"autoExport\": \"fd738e28.zip\",\n"), manifest);
                assertFalse(manifest.contains("\"textSize\""), manifest);
                var pages = names.stream().map(name -> name.replaceAll("@[0-9.]+x\\.png$", ".png")).toList();
                for (String size : List.of("smallest", "default", "large", "larger", "largest")) {
                    for (String style : SamplerExport.STYLES) {
                        assertTrue(pages.contains(size + "/" + style + "/settings.png"), size + "/" + style);
                        assertTrue(pages.contains(size + "/" + style + "/showcase.png"), size + "/" + style);
                        assertTrue(pages.contains(size + "/" + style + "/components.png"), size + "/" + style);
                        // the test pages and the demos' intros too, as only dev mode runs it
                        for (var page : SamplerPages.all()) {
                            String name = size + "/" + style + "/" + SamplerExport.fileName(page.getName()) + ".png";
                            assertTrue(pages.contains(name), name);
                        }
                    }
                }
                assertEquals(20 * (3 + SamplerPages.all().size() + DEMOS.size()) + 1, names.size());
            }

            // the next start finds it there
            var written = Files.getLastModifiedTime(zip);
            var again = startAndroidDark();
            FxTester.waitOut(javafx.util.Duration.seconds(1));
            assertEquals(written, Files.getLastModifiedTime(zip));
            FxTester.runAndWait(() -> assertEquals("Showcase", ((Shell) again.getContent()).getSelectedTab().getName()));
        } finally {
            System.clearProperty(AUTO_EXPORT);
            FxTester.runAndWait(() -> TextSize.selectedProperty().set(TextSize.SYSTEM));
        }
    }

    @Test
    public void exportsThePillUnder3ButtonNavigation() throws Exception {
        SamplerExport.directory = directory;
        var root = startAndroidDark(MobileOs.IOS, new Insets(59, 0, 34, 0));
        var bars = FxTester.runAndWait(() -> (SystemBarsPreview) root.lookup(".system-bars-preview"));
        assertEquals(NavigationMode.THREE_BUTTON, FxTester.runAndWait(() -> bars.getNavigationMode()), "live");
        var sheet = showSheet(root);
        FxTester.runAndWait(() -> {
            var checks = sheet.lookupAll(".check-box").stream().map(CheckBox.class::cast).toList();
            for (int i = 0; i < SamplerExport.STYLES.size(); i++) {
                checks.get(i).setSelected(SamplerExport.STYLES.get(i).equals("android-dark"));
            }
            check(sheet, "Full page").setSelected(false);
            check(sheet, "Screen").setSelected(true);
            check(sheet, "System bars").setSelected(true);
        });
        var zip = export(root, FxTester.runAndWait(() -> (Button) sheet.lookup(".footer .button")));
        assertEquals(NavigationMode.THREE_BUTTON, FxTester.runAndWait(() -> bars.getNavigationMode()), "live again");

        try (var file = new ZipFile(zip.toFile())) {
            var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(manifest.contains("    \"safeArea\": \"59,0,34,0\",\n"), manifest);
            var entry = file.stream().filter(e -> e.getName().startsWith("screen/android-dark/components")).findFirst().orElseThrow();
            var image = new Image(file.getInputStream(entry));
            double scale = image.getWidth() / SamplerPages.PHONE_WIDTH;
            var pixels = image.getPixelReader();
            // the handle 10 above the bottom of the iPhone's 34 band, no back key at a quarter of the width where 48 would
            // center it
            int handle = pixels.getArgb((int) (SamplerPages.PHONE_WIDTH / 2 * scale), (int) ((852 - 12) * scale));
            int handleBeside = pixels.getArgb((int) (5 * scale), (int) ((852 - 12) * scale));
            int back = pixels.getArgb((int) (SamplerPages.PHONE_WIDTH / 4 * scale), (int) ((852 - 24) * scale));
            int backBeside = pixels.getArgb((int) (5 * scale), (int) ((852 - 24) * scale));
            assertNotEquals(Integer.toHexString(handleBeside), Integer.toHexString(handle), "the pill");
            assertEquals(Integer.toHexString(backBeside), Integer.toHexString(back), "no back key");
        }
    }

    @Test
    public void waitsOnAPhoneUntilTheWindowFillsTheScreen() throws Exception {
        SamplerExport.directory = directory;
        var zip = directory.resolve("fd738e28.zip");
        var screen = SamplerExport.screen;
        SamplerExport.screen = () -> new Rectangle2D(0, 0, SamplerPages.PHONE_WIDTH, 900);
        System.setProperty(AUTO_EXPORT, "fd738e28.zip");
        try {
            var root = startAndroidDark(MobileOs.ANDROID, new Insets(26, 0, 0, 0));
            FxTester.waitOut(javafx.util.Duration.seconds(1));
            assertFalse(Files.exists(directory.resolve("fd738e28.zip.part")), "not at a smaller window's size");

            FxTester.runAndWait(() -> {
                var scene = root.getScene();
                SamplerExport.screen = () -> new Rectangle2D(0, 0, scene.getWidth(), scene.getHeight());
                root.requestLayout();
            });
            // the navigation bar's inset after the start, as on an S20
            FxTester.waitFor(10, TimeUnit.SECONDS, () -> Files.exists(directory.resolve("fd738e28.zip.part")));
            FxTester.runAndWait(() -> host.setSafeArea(new Insets(26, 0, 48, 0)));
            FxTester.waitFor(120, TimeUnit.SECONDS, () -> isWritten(zip));
            try (var file = new ZipFile(zip.toFile())) {
                var manifest = new String(file.getInputStream(file.getEntry("snapshots.json")).readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(manifest.contains("    \"window\": \"393x852\",\n"), manifest);
                assertTrue(manifest.contains("\",\n    \"safeArea\": \"26,0,48,0\",\n"), manifest);
            }
        } finally {
            SamplerExport.screen = screen;
            System.clearProperty(AUTO_EXPORT);
        }
    }

    @Test
    public void exportsNothingForAPath() throws Exception {
        SamplerExport.directory = directory;
        Files.createDirectories(directory.resolve("pages"));
        System.setProperty(AUTO_EXPORT, "pages/fd738e28.zip");
        try {
            startAndroidDark();
            FxTester.waitOut(javafx.util.Duration.seconds(1));
            try (var files = Files.list(directory.resolve("pages"))) {
                assertEquals(List.of(), files.toList());
            }
        } finally {
            System.clearProperty(AUTO_EXPORT);
        }
    }

    // once its end is written
    private static boolean isWritten(Path zip) {
        try (var file = new ZipFile(zip.toFile())) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static MobileRoot startAndroidDark() throws Exception {
        return startAndroidDark(MobileOs.current(), new Insets(26, 0, 0, 0));
    }

    private static MobileRoot startAndroidDark(MobileOs system, Insets safeArea) throws Exception {
        return startAndroidDark(new Sampler(system), safeArea);
    }

    private static MobileRoot startAndroidDark(Sampler sampler) throws Exception {
        return startAndroidDark(sampler, new Insets(26, 0, 0, 0));
    }

    private static MobileRoot startAndroidDark(Sampler sampler, Insets safeArea) throws Exception {
        return startAndroidDark(sampler, safeArea, SamplerPages.PHONE_WIDTH, 852);
    }

    private static MobileRoot startAndroidDark(Sampler sampler, Insets safeArea, double width, double height) throws Exception {
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            MobileTheme.setAppearance(Appearance.DARK);
            if (host != null) {
                host.close();
            }
            host = FakeHost.install();
            host.setSafeArea(safeArea);
        });
        return CatalogTest.startSampler(width, height, sampler);
    }

    private static BottomSheet showSheet(MobileRoot root) throws Exception {
        FxTester.runAndWait(() -> {
            root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE);
            FxTester.finishTransitions();
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var page = (SettingsPage) ((Shell) root.getContent()).getCurrentPage();
            page.getContent().lookupAll(".list-item").stream().map(ListItem.class::cast)
                    .filter(row -> "Export pages...".equals(row.getTitle())).findFirst().orElseThrow()
                    .fireEvent(new ActionEvent());
            FxTester.finishTransitions();
        });
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (BottomSheet) root.lookupAll(".bottom-sheet").stream()
                .filter(node -> ((BottomSheet) node).isShowing()).findFirst().orElseThrow());
    }

    private static CheckBox check(BottomSheet sheet, String title) {
        return (CheckBox) sheet.lookupAll(".list-item").stream().map(ListItem.class::cast)
                .filter(row -> title.equals(row.getTitle())).findFirst().orElseThrow().getTrailing();
    }

    // the phone turns to a lock a few pulses after it, as an S20 turned back from a demo's landscape. It stays where it
    // is under ANY, as a phone held sideways or lying flat
    private static void turn(Window window, ScreenOrientation lock, AtomicInteger turns) {
        if (lock != ScreenOrientation.LANDSCAPE && lock != ScreenOrientation.PORTRAIT) {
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
                if ((lock == ScreenOrientation.LANDSCAPE) != window.getWidth() > window.getHeight()) {
                    swap(window);
                    turns.incrementAndGet();
                }
            }

            int pulses;
        });
    }

    // right away as a phone's turn, centering applies the size before the pulse would
    private static void swap(Window window) {
        double width = window.getWidth();
        window.setWidth(window.getHeight());
        window.setHeight(width);
        window.centerOnScreen();
    }

    private Path export(MobileRoot root, Button button) throws Exception {
        FxTester.runAndWait(button::fire);
        FxTester.waitFor(120, TimeUnit.SECONDS, () -> FxTester.runAndWait(() -> root.lookupAll(".snackbar").stream()
                .anyMatch(node -> ((Snackbar) node).getMessage().startsWith("Saved "))));
        return SamplerExport.directory.resolve("sampler-pages.zip");
    }

    private static FakeHost host;
    private static final String AUTO_EXPORT = "mobilefx.sampler.autoExport";
    private static final List<SamplerPage> DEMOS = SamplerPages.all().stream().filter(SamplerPage::isDemo).toList();
    private static final List<SamplerPage> CATALOG = SamplerPages.all().stream()
            .filter(page -> !page.getGroup().equals(SamplerPages.CHECKS)).toList();
    private static final List<SamplerPage> CATALOG_DEMOS = CATALOG.stream().filter(SamplerPage::isDemo).toList();
    // the demos that lock the phone to landscape
    private static final Set<String> LANDSCAPE_DEMOS = Set.of("Orientation lock", "Robot Teleop");
    // its antialiased SubScene comes out a little different in each snapshot on the GPU, where meshes meet
    private static final String MSAA_DEMO = SamplerExport.fileName("3D viewer - demo") + ".png";

    @TempDir
    Path directory;

}
