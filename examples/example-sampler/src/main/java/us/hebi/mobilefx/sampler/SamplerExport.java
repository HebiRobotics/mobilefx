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
 * Export pages... of the {@link SettingsPage}. A sheet picks the styles and kinds, preset to the last export's picks.
 * The export then shows the pages in turn with animations off, writes them into one zip in the documents directory, and
 * returns to the tab it started from. In each style it writes
 * <ul>
 * <li>the Settings tab as settings, the Showcase tab as showcase, and the Components tab's catalog as components,
 * <li>the catalog's pages, shown on the Components tab,
 * <li>in dev mode the test pages after them, if picked,
 * <li>and each demo, opened from the root and written as &lt;page&gt;-demo once the screen keeps to its lock. This is
 * the demo's whole page without the bars. The demo's intro is written only with the test pages.
 * </ul>
 * A full page goes to &lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png, the file names used by SamplerSnapshotTest. If
 * picked, the screen with the system's bars drawn ({@link SystemBarsPreview}) goes to
 * screen/&lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png. iOS's bars leave out the home indicator, as its own screenshots
 * do. A pattern's page is the screen it shows on. At the end a snackbar shares the zip.
 * <p>
 * In dev mode the app or its image can set the name of a zip. If that zip is not in the documents directory yet, the
 * same export runs at the start, with the test pages and without the sheet, at each text size, as
 * &lt;size&gt;/&lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png.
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
     * Exports the catalog's pages and the test pages in every style at every text size, and returns whether it runs. It
     * runs in dev mode only. The zip is set by mobilefx.sampler.autoExport, where a -D of the app or the desktop wins
     * over the image's. The export starts after the first layout, on a phone once the window fills the screen. It does
     * not run when the zip is there already.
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
                // renamed to the zip's name only once it is whole, so an export cut short runs again at the next start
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

    // the last export's picks, empty without one or when they cannot be read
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

    // Both bars shown or hidden. A screen export draws them. The rest leave out the bars the sampler shows live, e.g.
    // the desktop's or Android's handle on an iPhone.
    static void setBarsVisible(SystemBarsPreview bars, boolean visible) {
        bars.setStatusBarVisible(visible);
        bars.setNavigationBarVisible(visible);
    }

    // Each page is shown, laid out in the next pulse, and written after it. Then the next page replaces it. A demo
    // opens the same way. Its intro page comes first only with the test pages.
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
            // the last run's snackbar, or every screen of this run would show it
            if (saved != null) {
                saved.hide();
                saved = null;
            }
            // Android's gesture handle and the iPhone's own inset, whatever the settings picked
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

        // what a diff of two exports needs to tell whether they are comparable and to set up the same look again, never
        // what identifies the device or its user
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
                // a demo's page is the intro shown by its info button, written only with the test pages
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

        // opens the demo over the node's root and writes it once the screen keeps to its lock, then the next page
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

        // the style's Settings tab, before its pages on the Components tab
        private void writeSettings(String style) {
            setPlatformAndAppearance(style);
            shell.select(settingsTab);
            long settingsNanos = System.nanoTime();
            runAfterPulse(() -> {
                if (!isAtStartSize()) {
                    waitForStartSize(this::exportNextPage);
                    return;
                }
                // The Animations row shows the app's setting, not the run's off. It is set only once the style is
                // applied. In the style's pulse it would fade the scrolled bar from the last style's color, black after
                // ios-dark on an iPhone.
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

        // the style's Showcase tab, after its Settings tab, with a pattern pushed on it popped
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

        // the style's catalog, the Components tab's root, with the last style's page popped and the next one pushed
        private void writeCatalog(String style) {
            shell.select(components);
            // a detail beside the catalog would take the pages' pushes into its pane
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

        // With the status bar in the safe area's top and Android's navigation handle in its bottom, as an app cannot
        // snapshot the system's bars. iOS's own screenshots leave its home indicator out.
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

        // the bars stay hidden for the next write, and a run without screens hides them once
        private void writeWithoutBars(String name, Node node) {
            setBarsVisible(bars, false);
            writer.write(name, node);
        }

        // with the collections since the last page, which tell a slow page from a pause in the middle of one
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

        // once the window is at the run's size again, since a phone turns back a while after a demo's lock is released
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

        // Passes true once the screen keeps to the lock of the page that shows. A phone turns a while after the lock,
        // and false is passed if it did not turn within TURN_PULSES. The desktop's window, where nothing turns, gets
        // the turned size here.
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
                // again at its place, an S20's navigation bar inset arrived after the start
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
                // for the device scripts, nobody is there to share it
                Sampler.log("sampler: auto export " + auto + " " + written + " pages in "
                        + String.format(Locale.ROOT, "%.1f", millis / 1000.0) + " s");
            } else if (MobileFiles.isAvailable()) {
                // stays until it is shared or dismissed, an export may end while nobody looks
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
        // the desktop's window at the turned size of a demo's lock, see waitForOrientationLock
        private boolean swapped;
        // the screen did not turn to a demo's lock, as on an iPad, so the next demos are not waited for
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

    // the documents and support directories when null, a test's own otherwise
    static Path directory;

    // the phone's screen, a test's own in its place
    static Supplier<Rectangle2D> screen = () -> Screen.getPrimary().getBounds();

    // the pages and text sizes of the export at the start, which a test can replace
    static Supplier<List<SamplerPage>> autoPages = Samples::getAll;
    static List<TextSize> autoSizes = List.of(TextSize.SMALLEST, TextSize.DEFAULT, TextSize.LARGE, TextSize.LARGER, TextSize.LARGEST);

    // whether the screen turns to a page's lock, a phone's does, a test's own in its place
    static boolean turns = MobileOs.current() != MobileOs.DESKTOP;

    // [pulses] that a phone has to turn to a demo's lock, 2 s at 60 Hz
    private static final int TURN_PULSES = 120;

    // the last run's snackbar, hidden when the next one starts
    static Snackbar saved;

    private SamplerExport() {
    }

}
