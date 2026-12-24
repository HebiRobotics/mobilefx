package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.property.BooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.Screen;
import javafx.util.Duration;
import us.hebi.mobile.files.MobileFiles;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.OrientationLock;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Exports the pages of the sampler as images into a zip in the documents directory. The "Export pages..." row of the
 * {@link SettingsPage} opens a sheet to pick the styles and the kinds of images, starting with the picks of the last
 * export. The export then shows the pages one after the other with animations off, returns to the tab where it started,
 * and shows a snackbar that can share the zip.
 * <p>
 * Each style contains the following pages:
 * <ul>
 * <li>the Settings tab as settings, the Showcase tab as showcase, and the catalog of the Components tab as components
 * <li>the pages of the catalog and the patterns, shown on the Components tab
 * <li>each demo as &lt;page&gt;-demo, once the screen has turned to the orientation that the demo is locked to
 * <li>the test pages and the descriptions of the demos, if the test pages were picked in dev mode
 * </ul>
 * There are two kinds of images:
 * <ul>
 * <li>Full page: the whole page without the system bars, as &lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png.
 * SamplerSnapshotTest uses the same file names. For patterns and demos the whole page is the screen.
 * <li>Screen: the screen with the system bars drawn ({@link SystemBarsPreview}), as
 * screen/&lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png. The bars of iOS have no home indicator, because screenshots on
 * iOS do not show it either.
 * </ul>
 * <p>
 * In dev mode the name of a zip can be set for the app or the phone image. If this zip is not in the documents
 * directory yet, an export runs at the start without showing the sheet. It writes the full pages including the test
 * pages at each text size, as &lt;size&gt;/&lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
final class SamplerExport {

    static void showSheet(Node from, Shell.Tab showcase, Shell.Tab components, BooleanProperty slowPaths,
            SystemBarsPreview bars, boolean dev) {
        var shell = Shell.of(from);
        var group = new ListGroup();
        var picks = loadPicks();
        var picked = List.of(picks.getProperty("styles", "").split(","));
        if (picked.stream().noneMatch(STYLES::contains)) {
            picked = List.of(MobileTheme.getName());
        }
        var checks = new ArrayList<CheckBox>();
        for (String style : STYLES) {
            var check = new CheckBox();
            check.setSelected(picked.contains(style));
            check.setUserData(style);
            checks.add(check);
            group.getRows().add(ListItem.control(style, check));
        }
        var full = new CheckBox();
        full.setSelected(isPicked(picks, "full", true));
        var screen = new CheckBox();
        screen.setSelected(isPicked(picks, "screen", false));
        var statusBar = new CheckBox();
        statusBar.setSelected(isPicked(picks, "statusBar", true));
        statusBar.disableProperty().bind(screen.selectedProperty().not());
        var kinds = new ListGroup(null, ListItem.control("Full page", full), ListItem.control("Screen", screen),
                ListItem.control("System bars", statusBar));
        var tests = new CheckBox();
        tests.setSelected(isPicked(picks, "tests", false));
        var export = new Button("Export");
        export.setDefaultButton(true);
        export.disableProperty().bind(checks.stream()
                .map(check -> check.selectedProperty().not())
                .reduce((a, b) -> a.and(b))
                .orElseThrow()
                .or(full.selectedProperty().not().and(screen.selectedProperty().not())));
        var sheet = new BottomSheet("Export pages").add(group).add(kinds);
        if (dev) {
            sheet.add(new ListGroup(null, ListItem.control("Test pages", tests)));
        }
        sheet.setFooter(export);
        export.setOnAction(event -> {
            var styles = checks.stream().filter(CheckBox::isSelected).map(check -> (String) check.getUserData()).toList();
            savePicks(styles, full.isSelected(), screen.isSelected(), statusBar.isSelected(), tests.isSelected());
            boolean withTests = dev && tests.isSelected();
            var pages = Samples.getAll().stream()
                    .filter(page -> withTests || !page.getGroup().equals(Samples.CHECKS))
                    .toList();
            sheet.hide(() -> new Run(shell, showcase, components, shell.getSelectedTab(), bars, styles, pages,
                    List.of(TextSize.selectedProperty().get()), full.isSelected(), screen.isSelected(),
                    statusBar.isSelected(), slowPaths.get(), dev, withTests, getZipFile(), null).start());
        });
        sheet.show(from);
    }

    /**
     * Exports all pages including the test pages in every style and at every text size, and returns whether the export
     * runs. This is only called in dev mode.
     * <p>
     * The name of the zip is set by the system property mobilefx.sampler.autoExport. A -D option of the app or the
     * desktop takes precedence over the value that was built into the image. Nothing is exported if the zip already
     * exists. The export starts after the first layout, and on a phone once the window fills the screen.
     */
    static boolean startAutoExport(Shell shell, Shell.Tab showcase, Shell.Tab components, Shell.Tab settings,
            SystemBarsPreview bars, boolean phone) {
        String runtime = System.getProperty("mobilefx.sampler.autoExport", "");
        String name = runtime.isEmpty() ? AutoExportConfig.BUILT : runtime;
        if (name.isEmpty()) {
            return false;
        }
        if (name.contains("/") || name.contains("\\") || name.contains("..")) {
            Sampler.log("sampler: auto export ignores " + name + ", a file name in the documents directory only");
            return false;
        }
        var file = getDocumentsDirectory().resolve(name);
        if (Files.exists(file)) {
            Sampler.log("sampler: auto export " + name + " is there already");
            return false;
        }
        var pages = autoPages.get();
        var sizes = autoSizes;
        var scene = shell.getScene();
        scene.addPostLayoutPulseListener(new Runnable() {
            @Override
            public void run() {
                Rectangle2D bounds = screen.get();
                if (phone && (scene.getWidth() != bounds.getWidth() || scene.getHeight() != bounds.getHeight())) {
                    if (!waiting) {
                        waiting = true;
                        Sampler.log("sampler: auto export waits for the window " + formatSize(scene.getWidth(),
                                scene.getHeight()) + " to fill the screen " + formatSize(bounds.getWidth(), bounds.getHeight()));
                    }
                    return;
                }
                scene.removePostLayoutPulseListener(this);
                // only renamed to the final name once the file is complete, so an interrupted export runs again at the
                // next start
                Platform.runLater(() -> new Run(shell, showcase, components, settings, bars, STYLES, pages, sizes, true,
                        false, false, false, true, true, file.resolveSibling(name + ".part"), name).start());
            }

            private boolean waiting;
        });
        return true;
    }

    private static String formatSize(double width, double height) {
        return Run.formatNumber(width) + "x" + Run.formatNumber(height);
    }

    // the picks of the last export, or empty if there are none or if they cannot be read
    private static Properties loadPicks() {
        var picks = new Properties();
        try (var reader = Files.newBufferedReader(getPicksFile())) {
            picks.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            picks.clear();
        }
        return picks;
    }

    private static boolean isPicked(Properties picks, String key, boolean byDefault) {
        return Boolean.parseBoolean(picks.getProperty(key, String.valueOf(byDefault)));
    }

    private static void savePicks(List<String> styles, boolean full, boolean screen, boolean statusBar, boolean tests) {
        var picks = new Properties();
        picks.setProperty("styles", String.join(",", styles));
        picks.setProperty("full", String.valueOf(full));
        picks.setProperty("screen", String.valueOf(screen));
        picks.setProperty("statusBar", String.valueOf(statusBar));
        picks.setProperty("tests", String.valueOf(tests));
        try (var writer = Files.newBufferedWriter(getPicksFile())) {
            picks.store(writer, "the last export's picks");
        } catch (IOException e) {
            Sampler.log("sampler: export cannot save its picks: " + e);
        }
    }

    private static Path getPicksFile() {
        return getSupportDirectory().resolve("sampler-export.properties");
    }

    static Path getSupportDirectory() {
        return directory != null ? directory : MobilePlatform.getSupportDirectory();
    }

    // always the same file, because a file for each run would pile up. The file gets shared before the next run.
    private static Path getZipFile() {
        return getDocumentsDirectory().resolve("sampler-pages.zip");
    }

    private static Path getDocumentsDirectory() {
        return directory != null ? directory : MobilePlatform.getDocumentsDirectory();
    }

    // Shows or hides both bars. The screen images draw them. All other images leave out the bars that the sampler shows
    // live, e.g., the bars on the desktop, or the handle of Android on an iPhone.
    static void setBarsVisible(SystemBarsPreview bars, boolean visible) {
        bars.setStatusBarVisible(visible);
        bars.setNavigationBarVisible(visible);
    }

    // Shows each page, writes it after the layout in the next pulse, and then replaces it with the next page. Demos
    // open in the same way. The page with the description of a demo is only written together with the test pages,
    // before the demo.
    private static final class Run {

        Run(Shell shell, Shell.Tab showcase, Shell.Tab components, Shell.Tab settingsTab, SystemBarsPreview bars,
                List<String> styles, List<SamplerPage> pages, List<TextSize> sizes, boolean full, boolean screen, boolean statusBar,
                boolean slowPaths, boolean dev, boolean tests, Path file, String auto) {
            this.shell = shell;
            this.showcase = showcase;
            this.components = components;
            this.settingsTab = settingsTab;
            this.bars = bars;
            this.statusBarShown = bars.isStatusBarVisible();
            this.navigationBarShown = bars.isNavigationBarVisible();
            this.tab = shell.getSelectedTab();
            this.styles = styles;
            this.pages = pages;
            this.sizes = sizes;
            this.full = full;
            this.screen = screen;
            this.statusBar = statusBar;
            this.slowPaths = slowPaths;
            this.dev = dev;
            this.tests = tests;
            this.file = file;
            this.auto = auto;
        }

        void start() {
            // hide the snackbar of the last run, because it would show up on every screen of this run
            if (saved != null) {
                saved.hide();
                saved = null;
            }
            // use the gesture handle of Android and the regular inset of the iPhone, regardless of the settings
            navigationMode = bars.getNavigationMode();
            bars.setNavigationMode(SystemBarsPreview.NavigationMode.GESTURE);
            var window = shell.getScene().getWindow();
            scale = window.getOutputScaleX();
            width = window.getWidth();
            height = window.getHeight();
            writer = SnapshotWriter.toZip(file);
            writer.setScale(scale);
            if (auto != null) {
                System.setProperty(SnapshotWriter.TIMING, "true");
            }
            putInfo();
            TextSize.selectedProperty().set(sizes.get(0));
            MobileTheme.setAnimations(Animations.OFF);
            startNanos = System.nanoTime();
            exportNextPage();
        }

        // The information that a diff of two exports needs to tell whether they are comparable, and to set up the same
        // look again. It must never identify the device or the user.
        private void putInfo() {
            MobilePlatform.getDeviceModel().ifPresent(model -> writer.putInfo("model", model));
            MobilePlatform.getOsVersion().filter(version -> !version.isEmpty())
                    .ifPresent(version -> writer.putInfo("osVersion", version));
            writer.putInfo("window", formatNumber(width) + "x" + formatNumber(height));
            writer.putInfo("outputScale", formatNumber(scale));
            putSafeArea();
            if (MobilePlatform.isReducedMotion()) {
                writer.putInfo("reduceMotion", "true");
            }
            if (auto == null) {
                var textSize = TextSize.selectedProperty().get();
                writer.putInfo("textSize", textSize.name());
                writer.putInfo("textScaleIos", formatNumber(textSize.getScale(MobileOs.IOS)));
                writer.putInfo("textScaleAndroid", formatNumber(textSize.getScale(MobileOs.ANDROID)));
            } else {
                // each in the order of createTextSizes
                writer.putInfo("textSizes", String.join(",", sizes.stream().map(TextSize::name).toList()));
                writer.putInfo("textScalesIos", String.join(",", sizes.stream()
                        .map(size -> formatNumber(size.getScale(MobileOs.IOS))).toList()));
                writer.putInfo("textScalesAndroid", String.join(",", sizes.stream()
                        .map(size -> formatNumber(size.getScale(MobileOs.ANDROID))).toList()));
            }
            writer.putInfo("systemFontScale", formatNumber(MobileFx.fontScaleProperty().get()));
            var accent = MobileTheme.getAccent();
            writer.putInfo("accent", accent == null ? "default" : "#" + accent.toString().substring(2));
            writer.putInfo("androidMotion", MobileTheme.getAndroidMotion().name());
            writer.putInfo("animations", animations.name());
            if (dev && slowPaths) {
                writer.putInfo("outlineSlowPaths", "true");
            }
            String css = dev ? describeCssOverride() : "";
            if (!css.isEmpty()) {
                writer.putInfo("cssOverride", css);
            }
            MobilePlatform.getAppVersion().ifPresent(version -> writer.putInfo("appVersion", version));
            MobilePlatform.getAppBuild().ifPresent(build -> writer.putInfo("appBuild", build));
            if (auto != null) {
                writer.putInfo("autoExport", auto);
            }
            writer.putInfo("locale", Locale.getDefault().toLanguageTag());
        }

        private void putSafeArea() {
            var safeArea = Shell.findSafeArea(shell.getScene().getRoot());
            if (safeArea != null) {
                writer.putInfo("safeArea", formatNumber(safeArea.getTop()) + "," + formatNumber(safeArea.getRight()) + ","
                        + formatNumber(safeArea.getBottom()) + "," + formatNumber(safeArea.getLeft()));
            }
        }

        // the stylesheets that CssReload loads instead of the ones of the themes, by name and size
        private static String describeCssOverride() {
            var files = new ArrayList<String>();
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                String name = CssReload.getFileName(platform);
                var attributes = CssReload.readAttributes(getSupportDirectory().resolve("theme").resolve(name));
                if (attributes != null) {
                    files.add(name + " " + attributes.size() + " bytes");
                }
            }
            return String.join(", ", files);
        }

        private static String formatNumber(double value) {
            return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        }

        private void exportNextPage() {
            if (index == styles.size() * pages.size()) {
                if (++sizeIndex == sizes.size()) {
                    finish(null);
                    return;
                }
                index = 0;
                settings = 0;
                TextSize.selectedProperty().set(sizes.get(sizeIndex));
            }
            try {
                String style = styles.get(index / pages.size());
                if (index / pages.size() == settings) {
                    writeSettings(style);
                    return;
                }
                SamplerPage page = pages.get(index % pages.size());
                // the page of a demo is the description behind the info button, only written with the test pages
                if (page.isDemo() && !tests) {
                    writeDemo(style, page, shell);
                    return;
                }
                long pageNanos = System.nanoTime();
                Region content = page.isPattern() ? null : page.createContent();
                var detail = page.isPattern() ? page.createPattern() : Sampler.createDetailPage(page, content);
                detail.setOrientationLock(width > height ? OrientationLock.LANDSCAPE : OrientationLock.PORTRAIT);
                if (!pushed) {
                    shell.push(detail);
                    pushed = true;
                } else {
                    shell.replace(detail, Shell.SlideDirection.NEXT);
                }
                runAfterPulse(() -> {
                    // the phone turned while the page was showing, so the page is shown again after it turned back
                    if (!isAtStartSize()) {
                        waitForStartSize(this::exportNextPage);
                        return;
                    }
                    // a pattern is written as the whole screen like a demo, because it brings separate bars above the
                    // scroll pane
                    write(style, toFileName(page.getName()), page.isPattern() ? shell.getScene().getRoot() : content);
                    log(getDirectoryName(style), toFileName(page.getName()), pageNanos);
                    written++;
                    if (!page.isDemo()) {
                        index++;
                        waitForStartSize(this::exportNextPage);
                        return;
                    }
                    writeDemo(style, page, content);
                });
            } catch (RuntimeException e) {
                finish(e);
            }
        }

        // Opens the demo on the root of the node, writes it once the screen has turned to the locked orientation, and
        // continues with the next page
        private void writeDemo(String style, SamplerPage page, Node from) {
            long demoNanos = System.nanoTime();
            var demo = page.openDemo(from);
            runAfterPulse(() -> waitForOrientationLock(toFileName(page.getName() + " - demo"), 0, turned -> {
                boolean resized = swapped;
                try {
                    if (turned) {
                        // the whole page of a demo is the screen
                        write(style, toFileName(page.getName() + " - demo"), shell.getScene().getRoot());
                    }
                } finally {
                    MobileRoot.of(from).hideFullScreen(demo);
                    if (swapped) {
                        shell.getScene().getWindow().setWidth(width);
                        shell.getScene().getWindow().setHeight(height);
                        swapped = false;
                    }
                }
                if (turned) {
                    log(getDirectoryName(style), toFileName(page.getName() + " - demo"), demoNanos);
                    written++;
                }
                index++;
                if (resized) {
                    runAfterPulse(() -> waitForStartSize(this::exportNextPage));
                } else {
                    waitForStartSize(this::exportNextPage);
                }
            }));
        }

        // writes the Settings tab in the style, before the pages on the Components tab
        private void writeSettings(String style) {
            setPlatformAndAppearance(style);
            shell.select(settingsTab);
            long settingsNanos = System.nanoTime();
            runAfterPulse(() -> {
                if (!isAtStartSize()) {
                    waitForStartSize(this::exportNextPage);
                    return;
                }
                // OFF is only used for the run, so the Animations row should show the setting of the app. The setting
                // can only be restored once the style has been applied. Otherwise, the scrolled bar would fade from the
                // color of the last style, e.g., from black after ios-dark on an iPhone.
                MobileTheme.setAnimations(animations);
                try {
                    write(style, "settings", ((SettingsPage) shell.getCurrentPage()).getRows());
                } finally {
                    MobileTheme.setAnimations(Animations.OFF);
                }
                log(getDirectoryName(style), "settings", settingsNanos);
                written++;
                settings++;
                writeShowcase(style);
            });
        }

        // writes the Showcase tab in the style after the Settings tab, without a pattern that was pushed on it
        private void writeShowcase(String style) {
            shell.select(showcase);
            shell.popToRoot();
            ((ListDetailPage) shell.getCurrentPage()).clearDetail();
            long showcaseNanos = System.nanoTime();
            runAfterPulse(() -> {
                if (!isAtStartSize()) {
                    waitForStartSize(() -> writeShowcase(style));
                    return;
                }
                var split = (ListDetailPage) shell.getCurrentPage();
                write(style, "showcase", ((ShowcasePage) split.getList()).getTop());
                log(getDirectoryName(style), "showcase", showcaseNanos);
                written++;
                writeCatalog(style);
            });
        }

        // writes the catalog at the root of the Components tab, without the last page of the previous style
        private void writeCatalog(String style) {
            shell.select(components);
            // if there was a detail beside the catalog, the next pages would be pushed into the pane of the detail
            shell.popToRoot();
            ((ListDetailPage) shell.getCurrentPage()).clearDetail();
            pushed = false;
            long catalogNanos = System.nanoTime();
            runAfterPulse(() -> {
                if (!isAtStartSize()) {
                    waitForStartSize(() -> writeCatalog(style));
                    return;
                }
                var split = (ListDetailPage) shell.getCurrentPage();
                write(style, "components", ((CatalogPage) split.getList()).getRows());
                log(getDirectoryName(style), "components", catalogNanos);
                written++;
                exportNextPage();
            });
        }

        private void write(String style, String name, Node page) {
            writer.setFill(findBackground(page));
            if (full) {
                writer.setDirectory(getDirectoryName(style));
                writeWithoutBars(name, page);
            }
            if (screen) {
                writer.setDirectory("screen/" + getDirectoryName(style));
                writeScreen(style, name);
            }
        }

        // the export from the sheet has a directory for each style, and the auto export has one for each text size
        // above that
        private String getDirectoryName(String style) {
            return auto == null ? style : sizes.get(sizeIndex).name().toLowerCase(Locale.ROOT) + "/" + style;
        }

        // the background behind the rows and cards, which is the first opaque fill without insets on the page or a
        // parent
        private static Paint findBackground(Node page) {
            for (Node node = page; node != null; node = node.getParent()) {
                if (node instanceof Region region && region.getBackground() != null) {
                    for (BackgroundFill fill : region.getBackground().getFills()) {
                        if (fill.getFill().isOpaque() && fill.getInsets().equals(Insets.EMPTY)) {
                            return fill.getFill();
                        }
                    }
                }
            }
            return Color.WHITE;
        }

        // Draws the status bar at the top of the safe area and the navigation handle of Android at the bottom, because
        // an app cannot take a snapshot of the system bars. Screenshots on iOS do not show the home indicator, so it is
        // left out.
        private void writeScreen(String style, String name) {
            var root = shell.getScene().getRoot();
            var safeArea = Shell.findSafeArea(root);
            if (!statusBar || safeArea == null || safeArea.getTop() == 0 && safeArea.getBottom() == 0) {
                writeWithoutBars(name, root);
                return;
            }
            setBarsVisible(bars, true);
            bars.setNavigationBarVisible(!style.startsWith("ios-"));
            writer.write(name, root);
        }

        // keeps the bars hidden for the next write, so a run without screens only hides them once
        private void writeWithoutBars(String name, Node node) {
            setBarsVisible(bars, false);
            writer.write(name, node);
        }

        // also logs the garbage collections since the last page, to tell a slow page from one that was paused
        private static void log(String style, String name, long startNanos) {
            long count = 0;
            long millis = 0;
            for (var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
                count += Math.max(0, collector.getCollectionCount());
                millis += Math.max(0, collector.getCollectionTime());
            }
            var runtime = Runtime.getRuntime();
            Sampler.log("sampler: export " + style + "/" + name
                    + " in " + (System.nanoTime() - startNanos) / 1_000_000 + " ms, gc " + (count - gcCount)
                    + " (" + (millis - gcMillis) + " ms), heap " + (runtime.totalMemory() - runtime.freeMemory()) / 1_000_000
                    + " MB");
            gcCount = count;
            gcMillis = millis;
        }

        private static long gcCount;
        private static long gcMillis;

        // Runs the action once the window has the size from the start of the run again. A phone takes a while to turn
        // back after the orientation lock of a demo is released.
        private void waitForStartSize(Runnable action) {
            if (isAtStartSize()) {
                action.run();
                return;
            }
            var window = shell.getScene().getWindow();
            InvalidationListener turned = new InvalidationListener() {
                @Override
                public void invalidated(Observable observable) {
                    if (isAtStartSize()) {
                        window.widthProperty().removeListener(this);
                        window.heightProperty().removeListener(this);
                        Platform.runLater(action);
                    }
                }
            };
            window.widthProperty().addListener(turned);
            window.heightProperty().addListener(turned);
        }

        // Passes true once the screen has turned to the orientation lock of the current page. A phone takes a while to
        // turn, and false is passed if it did not turn within TURN_PULSES. The desktop does not turn, so the window is
        // resized to the turned size instead.
        private void waitForOrientationLock(String name, int pulses, Consumer<Boolean> action) {
            var window = shell.getScene().getWindow();
            var lock = MobileTheme.getAppliedOrientationLock();
            boolean landscape = lock == OrientationLock.LANDSCAPE || lock == OrientationLock.LANDSCAPE_LEFT;
            if (!landscape && lock != OrientationLock.PORTRAIT || landscape == window.getWidth() > window.getHeight()) {
                action.accept(true);
            } else if (!turns) {
                double turnedWidth = window.getHeight();
                window.setHeight(window.getWidth());
                window.setWidth(turnedWidth);
                swapped = true;
                runAfterPulse(() -> action.accept(true));
            } else if (unturned || pulses == TURN_PULSES) {
                Sampler.log("sampler: export skips " + name + ", the screen did not turn to " + lock + " in " + pulses
                        + " pulses");
                unturned = true;
                action.accept(false);
            } else {
                runAfterPulse(() -> waitForOrientationLock(name, pulses + 1, action));
            }
        }

        private boolean isAtStartSize() {
            var window = shell.getScene().getWindow();
            return window.getWidth() == width && window.getHeight() == height;
        }

        // Runs the action once the CSS and layout passes of the next pulse are done. It uses the callback of an async
        // snapshot, so the images show the frame of that pulse.
        private void runAfterPulse(Runnable action) {
            var probe = new SnapshotParameters();
            probe.setViewport(new Rectangle2D(0, 0, 1, 1));
            shell.getScene().getRoot().snapshot(settled -> {
                try {
                    action.run();
                } catch (RuntimeException e) {
                    finish(e);
                }
                return null;
            }, probe, null);
        }

        private void finish(RuntimeException failure) {
            if (finished) {
                return;
            }
            finished = true;
            long millis = (System.nanoTime() - startNanos) / 1_000_000;
            try {
                // updates the safe area, because the inset of the navigation bar on a Galaxy S20 arrived after the
                // start
                putSafeArea();
                writer.close();
            } catch (RuntimeException e) {
                failure = failure != null ? failure : e;
            }
            if (pushed) {
                shell.back();
            }
            bars.setStatusBarVisible(statusBarShown);
            bars.setNavigationBarVisible(navigationBarShown);
            shell.select(tab);
            MobileTheme.setPlatform(platform);
            MobileTheme.setAppearance(appearance);
            MobileTheme.setAnimations(animations);
            bars.setNavigationMode(navigationMode);
            TextSize.selectedProperty().set(selection);
            if (failure != null) {
                failure.printStackTrace();
                saved = Snackbar.show(shell, "Export failed: " + failure.getMessage());
                return;
            }
            Sampler.log("sampler: exported " + written + " pages at output scale " + scale + " in " + millis
                    + " ms, " + millis / Math.max(1, written) + " ms per page, " + getFileSize() + " bytes to " + file);
            if (auto != null) {
                try {
                    Files.move(file, file.resolveSibling(auto), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    e.printStackTrace();
                    return;
                }
                // only a line for the device scripts, because nobody is there to share the zip
                Sampler.log("sampler: auto export " + auto + " " + written + " pages in "
                        + String.format(Locale.ROOT, "%.1f", millis / 1000.0) + " s");
            } else if (MobileFiles.isAvailable()) {
                // stays until it is shared or dismissed, because nobody may be looking when an export ends
                saved = new Snackbar("Saved " + written + " pages")
                        .setAction("Share", () -> MobileFiles.shareFiles(List.of(file), "Sampler pages"));
                saved.setDuration(Duration.INDEFINITE);
                saved.setDismissActionVisible(true);
                saved.show(shell);
            } else {
                saved = Snackbar.show(shell, "Saved " + written + " pages to " + file);
            }
        }

        private long getFileSize() {
            try {
                return Files.size(file);
            } catch (IOException e) {
                return -1;
            }
        }

        private final Shell shell;
        private final Shell.Tab showcase;
        private final Shell.Tab components;
        private final Shell.Tab settingsTab;
        private final SystemBarsPreview bars;
        private final boolean statusBarShown;
        private final boolean navigationBarShown;
        private final Shell.Tab tab;
        private final List<String> styles;
        private final List<SamplerPage> pages;
        private final List<TextSize> sizes;
        private final boolean full;
        private final boolean screen;
        private final boolean statusBar;
        private final boolean slowPaths;
        private final boolean dev;
        private final boolean tests;
        private final Path file;
        private final String auto;
        private final MobileOs platform = MobileTheme.getPlatform();
        private final Appearance appearance = MobileTheme.getAppearance();
        private final Animations animations = MobileTheme.getAnimations();
        private SystemBarsPreview.NavigationMode navigationMode;
        private final TextSize selection = TextSize.selectedProperty().get();
        private SnapshotWriter writer;
        private double scale;
        private double width;
        private double height;
        private long startNanos;
        private int index;
        private int sizeIndex;
        private int settings;
        private int written;
        private boolean pushed;
        private boolean finished;
        // the desktop window was resized to the turned size of a demo, see waitForOrientationLock
        private boolean swapped;
        // the screen did not turn for a demo, such as on an iPad, so the export does not wait for the next demos
        private boolean unturned;

    }

    // e.g. "android-dark"
    private static void setPlatformAndAppearance(String style) {
        int dash = style.indexOf('-');
        MobileTheme.setPlatform(MobileOs.valueOf(style.substring(0, dash).toUpperCase(Locale.ROOT)));
        MobileTheme.setAppearance(style.endsWith("-dark") ? Appearance.DARK : Appearance.LIGHT);
    }

    static String toFileName(String page) {
        return page.toLowerCase(Locale.ROOT).replace(" & ", " and ").replace(" - ", "-").replace(' ', '-');
    }

    static final List<String> STYLES = List.of("ios-light", "ios-dark", "android-light", "android-dark");

    // replaces the documents and support directories in a test, otherwise null
    static Path directory;

    // the screen of the phone, which a test can replace
    static Supplier<Rectangle2D> screen = () -> Screen.getPrimary().getBounds();

    // the pages and text sizes of the export at the start, which a test can replace
    static Supplier<List<SamplerPage>> autoPages = Samples::getAll;
    static List<TextSize> autoSizes = List.of(TextSize.SMALLEST, TextSize.DEFAULT, TextSize.LARGE, TextSize.LARGER, TextSize.LARGEST);

    // whether the screen turns to the orientation lock of a page, like on a phone. A test can replace this.
    static boolean turns = MobileOs.current() != MobileOs.DESKTOP;

    // [pulses] how long a phone may take to turn to the orientation lock of a demo, 2 s at 60 Hz
    private static final int TURN_PULSES = 120;

    // the snackbar of the last run, which is hidden when the next one starts
    static Snackbar saved;

    private SamplerExport() {
    }

}
