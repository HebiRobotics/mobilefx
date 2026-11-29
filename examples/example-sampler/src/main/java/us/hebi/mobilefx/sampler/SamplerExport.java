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
import us.hebi.mobilefx.controls.ScreenOrientation;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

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
 * Export pages... of the {@link SettingsPage}: a sheet to pick the styles and kinds, as the last export picked them,
 * then in each style with animations off the Settings tab and the catalog's pages, and in dev mode the test pages after them if
 * picked, shown in turn on the Components tab, back on the tab it started from after, and written into one zip of the
 * documents directory, whole as &lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png as SamplerSnapshotTest names them and as
 * the screen with the system's bars drawn ({@link SystemBarsPreview}, iOS's without the home indicator as in its own
 * screenshots), if picked, as screen/&lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png, the Settings tab as settings, the
 * Showcase tab as showcase and the Components tab's catalog as components. A pattern's page is the screen it shows on. A demo is also opened and written as &lt;page&gt;-demo from the root, its whole page
 * without the bars, once the screen keeps to its lock, its intro only with the test pages, and a snackbar then shares the zip. At the start in dev mode, if the app or its image names a zip that is not
 * in the documents directory yet, the same with the test pages and without the sheet into that zip at each text size, as &lt;size&gt;/&lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png.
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
        var sheet = new BottomSheet("Export pages").content(group).content(kinds);
        if (dev) {
            sheet.content(new ListGroup(null, ListItem.control("Test pages", tests)));
        }
        sheet.footer(export);
        export.setOnAction(event -> {
            var styles = checks.stream().filter(CheckBox::isSelected).map(check -> (String) check.getUserData()).toList();
            savePicks(styles, full.isSelected(), screen.isSelected(), statusBar.isSelected(), tests.isSelected());
            boolean withTests = dev && tests.isSelected();
            var pages = SamplerPages.all().stream()
                    .filter(page -> withTests || !page.getGroup().equals(SamplerPages.CHECKS))
                    .toList();
            sheet.hide(() -> new Run(shell, showcase, components, shell.getSelectedTab(), bars, styles, pages,
                    List.of(TextSize.selectedProperty().get()), full.isSelected(), screen.isSelected(),
                    statusBar.isSelected(), slowPaths.get(), dev, withTests, file(), null).start());
        });
        sheet.show(from);
    }

    /**
     * Exports the catalog's pages and, as it runs in dev mode only, the test pages in every style at every text size into
     * the zip that mobilefx.sampler.autoExport names, the app's or a desktop's -D over the image's, after the first
     * layout, unless the zip is there already, and on a phone once the window fills the screen, and returns whether it
     * runs
     */
    static boolean autoExport(Shell shell, Shell.Tab showcase, Shell.Tab components, Shell.Tab settings,
            SystemBarsPreview bars, boolean phone) {
        String runtime = System.getProperty("mobilefx.sampler.autoExport", "");
        String name = runtime.isEmpty() ? AutoExport.BUILT : runtime;
        if (name.isEmpty()) {
            return false;
        }
        if (name.contains("/") || name.contains("\\") || name.contains("..")) {
            Sampler.log("sampler: auto export ignores " + name + ", a file name in the documents directory only");
            return false;
        }
        var file = documents().resolve(name);
        if (Files.exists(file)) {
            Sampler.log("sampler: auto export " + name + " is there already");
            return false;
        }
        var pages = SamplerPages.all();
        var sizes = List.of(TextSize.SMALLEST, TextSize.DEFAULT, TextSize.LARGE, TextSize.LARGER, TextSize.LARGEST);
        var scene = shell.getScene();
        scene.addPostLayoutPulseListener(new Runnable() {
            @Override
            public void run() {
                Rectangle2D bounds = screen.get();
                if (phone && (scene.getWidth() != bounds.getWidth() || scene.getHeight() != bounds.getHeight())) {
                    if (!waiting) {
                        waiting = true;
                        Sampler.log("sampler: auto export waits for the window " + size(scene.getWidth(),
                                scene.getHeight()) + " to fill the screen " + size(bounds.getWidth(), bounds.getHeight()));
                    }
                    return;
                }
                scene.removePostLayoutPulseListener(this);
                // under the name only once it is whole, so an export cut short runs again at the next start
                Platform.runLater(() -> new Run(shell, showcase, components, settings, bars, STYLES, pages, sizes, true,
                        false, false, false, true, true, file.resolveSibling(name + ".part"), name).start());
            }

            private boolean waiting;
        });
        return true;
    }

    private static String size(double width, double height) {
        return Run.number(width) + "x" + Run.number(height);
    }

    // the last export's, empty without one or when it cannot be read
    private static Properties loadPicks() {
        var picks = new Properties();
        try (var reader = Files.newBufferedReader(picksFile())) {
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
        try (var writer = Files.newBufferedWriter(picksFile())) {
            picks.store(writer, "the last export's picks");
        } catch (IOException e) {
            Sampler.log("sampler: export cannot save its picks: " + e);
        }
    }

    private static Path picksFile() {
        return support().resolve("sampler-export.properties");
    }

    static Path support() {
        return directory != null ? directory : MobilePlatform.getSupportDirectory();
    }

    // a file per run would pile up, the share sends it before the next one
    private static Path file() {
        return documents().resolve("sampler-pages.zip");
    }

    private static Path documents() {
        return directory != null ? directory : MobilePlatform.getDocumentsDirectory();
    }

    // both bars shown or hidden: drawn on a screen export, and the ones the sampler shows live, e.g. the desktop's or
    // Android's handle on an iPhone, left out of the rest
    static void showBars(SystemBarsPreview bars, boolean visible) {
        bars.setStatusBarVisible(visible);
        bars.setNavigationBarVisible(visible);
    }

    // Each page shown, laid out in the next pulse and written after it, then the next page replaces it. A demo opens the
    // same way, after its intro page only with the test pages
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
            // the last run's, or every screen of this one would show it
            if (saved != null) {
                saved.hide();
                saved = null;
            }
            // Android's gesture handle and the iPhone's own inset whatever the settings pick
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
            next();
        }

        // what a diff of two exports needs to tell whether they are comparable and to set up the same look again, never
        // what identifies the device or its user
        private void putInfo() {
            MobilePlatform.getDeviceModel().ifPresent(model -> writer.putInfo("model", model));
            MobilePlatform.getOsVersion().filter(version -> !version.isEmpty())
                    .ifPresent(version -> writer.putInfo("osVersion", version));
            writer.putInfo("window", number(width) + "x" + number(height));
            writer.putInfo("outputScale", number(scale));
            putSafeArea();
            if (MobilePlatform.isReducedMotion()) {
                writer.putInfo("reduceMotion", "true");
            }
            if (auto == null) {
                var textSize = TextSize.selectedProperty().get();
                writer.putInfo("textSize", textSize.name());
                writer.putInfo("textScaleIos", number(textSize.scale(MobileOs.IOS)));
                writer.putInfo("textScaleAndroid", number(textSize.scale(MobileOs.ANDROID)));
            } else {
                // each in the order of textSizes
                writer.putInfo("textSizes", String.join(",", sizes.stream().map(TextSize::name).toList()));
                writer.putInfo("textScalesIos", String.join(",", sizes.stream()
                        .map(size -> number(size.scale(MobileOs.IOS))).toList()));
                writer.putInfo("textScalesAndroid", String.join(",", sizes.stream()
                        .map(size -> number(size.scale(MobileOs.ANDROID))).toList()));
            }
            writer.putInfo("systemFontScale", number(MobileFx.fontScaleProperty().get()));
            var accent = MobileTheme.getAccent();
            writer.putInfo("accent", accent == null ? "default" : "#" + accent.toString().substring(2));
            writer.putInfo("androidMotion", MobileTheme.getAndroidMotion().name());
            writer.putInfo("animations", animations.name());
            if (dev && slowPaths) {
                writer.putInfo("outlineSlowPaths", "true");
            }
            String css = dev ? cssOverride() : "";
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
            var safeArea = Shell.safeArea(shell.getScene().getRoot());
            if (safeArea != null) {
                writer.putInfo("safeArea", number(safeArea.getTop()) + "," + number(safeArea.getRight()) + ","
                        + number(safeArea.getBottom()) + "," + number(safeArea.getLeft()));
            }
        }

        // the stylesheets that CssReload loads in place of the themes', by name and size
        private static String cssOverride() {
            var files = new ArrayList<String>();
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                String name = CssReload.fileName(platform);
                var attributes = CssReload.attributes(support().resolve("theme").resolve(name));
                if (attributes != null) {
                    files.add(name + " " + attributes.size() + " bytes");
                }
            }
            return String.join(", ", files);
        }

        private static String number(double value) {
            return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        }

        private void next() {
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
                // a demo's page is the intro that its info button shows, opened and written with the test pages only
                if (page.isDemo() && !tests) {
                    writeDemo(style, page, shell);
                    return;
                }
                long pageNanos = System.nanoTime();
                Region content = page.isPattern() ? null : page.create();
                var detail = page.isPattern() ? page.createPattern() : Sampler.detail(page, content);
                detail.setOrientationLock(width > height ? ScreenOrientation.LANDSCAPE : ScreenOrientation.PORTRAIT);
                if (!pushed) {
                    shell.push(detail);
                    pushed = true;
                } else {
                    shell.replace(detail, true);
                }
                afterPulse(() -> {
                    // the phone turned under it, shown again once it is back
                    if (!isAtRunSize()) {
                        atRunSize(this::next);
                        return;
                    }
                    // a pattern's page is the screen, as a demo's is, with its own bars over its scroll
                    write(style, fileName(page.getName()), page.isPattern() ? shell.getScene().getRoot() : content);
                    log(directory(style), fileName(page.getName()), pageNanos);
                    written++;
                    if (!page.isDemo()) {
                        index++;
                        atRunSize(this::next);
                        return;
                    }
                    writeDemo(style, page, content);
                });
            } catch (RuntimeException e) {
                finish(e);
            }
        }

        // the demo opened over the root of the node, written once the screen keeps to its lock, then the next page
        private void writeDemo(String style, SamplerPage page, Node from) {
            long demoNanos = System.nanoTime();
            var demo = page.openDemo(from);
            afterPulse(() -> atLock(fileName(page.getName() + " - demo"), 0, turned -> {
                boolean resized = swapped;
                try {
                    if (turned) {
                        // a demo's whole page is the screen
                        write(style, fileName(page.getName() + " - demo"), shell.getScene().getRoot());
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
                    log(directory(style), fileName(page.getName() + " - demo"), demoNanos);
                    written++;
                }
                index++;
                if (resized) {
                    afterPulse(() -> atRunSize(this::next));
                } else {
                    atRunSize(this::next);
                }
            }));
        }

        // the style's Settings tab, before its pages on the Components tab
        private void writeSettings(String style) {
            apply(style);
            shell.select(settingsTab);
            long settingsNanos = System.nanoTime();
            afterPulse(() -> {
                if (!isAtRunSize()) {
                    atRunSize(this::next);
                    return;
                }
                // its Animations row as the app had it, not the run's off, only once the style is in: in the style's
                // pulse it would fade the scrolled bar from the last style's color, black from ios-dark on an iPhone
                MobileTheme.setAnimations(animations);
                try {
                    write(style, "settings", ((SettingsPage) shell.getCurrentPage()).getRows());
                } finally {
                    MobileTheme.setAnimations(Animations.OFF);
                }
                log(directory(style), "settings", settingsNanos);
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
            afterPulse(() -> {
                if (!isAtRunSize()) {
                    atRunSize(() -> writeShowcase(style));
                    return;
                }
                var split = (ListDetailPage) shell.getCurrentPage();
                write(style, "showcase", ((Showcase) split.getList()).getTop());
                log(directory(style), "showcase", showcaseNanos);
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
            afterPulse(() -> {
                if (!isAtRunSize()) {
                    atRunSize(() -> writeCatalog(style));
                    return;
                }
                var split = (ListDetailPage) shell.getCurrentPage();
                write(style, "components", ((Catalog) split.getList()).getRows());
                log(directory(style), "components", catalogNanos);
                written++;
                next();
            });
        }

        private void write(String style, String name, Node page) {
            writer.setFill(background(page));
            if (full) {
                writer.setDirectory(directory(style));
                writeWithoutBars(name, page);
            }
            if (screen) {
                writer.setDirectory("screen/" + directory(style));
                writeScreen(style, name);
            }
        }

        // the sheet's under the style alone, the auto export's under the text size first
        private String directory(String style) {
            return auto == null ? style : sizes.get(sizeIndex).name().toLowerCase(Locale.ROOT) + "/" + style;
        }

        // the page's own background behind its rows and cards, the first fill from the page up that covers all of it
        private static Paint background(Node page) {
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

        // with the status bar in the safe area's top and Android's navigation handle in its bottom, as an app cannot
        // snapshot the system's; iOS's own screenshots leave its home indicator out
        private void writeScreen(String style, String name) {
            var root = shell.getScene().getRoot();
            var safeArea = Shell.safeArea(root);
            if (!statusBar || safeArea == null || safeArea.getTop() == 0 && safeArea.getBottom() == 0) {
                writeWithoutBars(name, root);
                return;
            }
            showBars(bars, true);
            bars.setNavigationBarVisible(!style.startsWith("ios-"));
            writer.write(name, root);
        }

        // the bars stay hidden for the next write, a run without screens hides them once
        private void writeWithoutBars(String name, Node node) {
            showBars(bars, false);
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

        // once the window is at the run's size again, a phone turns back a while after a demo's lock lets go
        private void atRunSize(Runnable action) {
            if (isAtRunSize()) {
                action.run();
                return;
            }
            var window = shell.getScene().getWindow();
            InvalidationListener turned = new InvalidationListener() {
                @Override
                public void invalidated(Observable observable) {
                    if (isAtRunSize()) {
                        window.widthProperty().removeListener(this);
                        window.heightProperty().removeListener(this);
                        Platform.runLater(action);
                    }
                }
            };
            window.widthProperty().addListener(turned);
            window.heightProperty().addListener(turned);
        }

        // Once the screen keeps to the lock of the page that shows, true. A phone turns a while after the lock, false
        // if it did not within TURN_PULSES, and the desktop's window, where nothing turns, takes the turned size here
        private void atLock(String name, int pulses, Consumer<Boolean> action) {
            var window = shell.getScene().getWindow();
            var lock = MobileTheme.getAppliedOrientationLock();
            boolean landscape = lock == ScreenOrientation.LANDSCAPE || lock == ScreenOrientation.LANDSCAPE_LEFT;
            if (!landscape && lock != ScreenOrientation.PORTRAIT || landscape == window.getWidth() > window.getHeight()) {
                action.accept(true);
            } else if (!turns) {
                double turnedWidth = window.getHeight();
                window.setHeight(window.getWidth());
                window.setWidth(turnedWidth);
                swapped = true;
                afterPulse(() -> action.accept(true));
            } else if (unturned || pulses == TURN_PULSES) {
                Sampler.log("sampler: export skips " + name + ", the screen did not turn to " + lock + " in " + pulses
                        + " pulses");
                unturned = true;
                action.accept(false);
            } else {
                afterPulse(() -> atLock(name, pulses + 1, action));
            }
        }

        private boolean isAtRunSize() {
            var window = shell.getScene().getWindow();
            return window.getWidth() == width && window.getHeight() == height;
        }

        // in the next pulse once its CSS and layout passes ran, from an async snapshot's callback, so the writes see the
        // frame that pulse shows
        private void afterPulse(Runnable action) {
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
                    + " ms, " + millis / Math.max(1, written) + " ms per page, " + size() + " bytes to " + file);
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
                        .action("Share", () -> MobileFiles.shareFiles(List.of(file), "Sampler pages"));
                saved.setDuration(Duration.INDEFINITE);
                saved.setDismissActionVisible(true);
                saved.show(shell);
            } else {
                saved = Snackbar.show(shell, "Saved " + written + " pages to " + file);
            }
        }

        private long size() {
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
        // the desktop's window at the turned size of a demo's lock, see atLock
        private boolean swapped;
        // the screen did not turn to a demo's lock, as an iPad's, the next ones are not waited for
        private boolean unturned;

    }

    // e.g. "android-dark"
    private static void apply(String style) {
        int dash = style.indexOf('-');
        MobileTheme.setPlatform(MobileOs.valueOf(style.substring(0, dash).toUpperCase(Locale.ROOT)));
        MobileTheme.setAppearance(style.endsWith("-dark") ? Appearance.DARK : Appearance.LIGHT);
    }

    static String fileName(String page) {
        return page.toLowerCase(Locale.ROOT).replace(" & ", " and ").replace(" - ", "-").replace(' ', '-');
    }

    static final List<String> STYLES = List.of("ios-light", "ios-dark", "android-light", "android-dark");

    // the documents and support directories when null, a test's own otherwise
    static Path directory;

    // the phone's screen, a test's own in its place
    static Supplier<Rectangle2D> screen = () -> Screen.getPrimary().getBounds();

    // whether the screen turns to a page's lock, a phone's does, a test's own in its place
    static boolean turns = MobileOs.current() != MobileOs.DESKTOP;

    // [pulses] that a phone has to turn to a demo's lock, 2 s at 60 Hz
    private static final int TURN_PULSES = 120;

    // the last run's snackbar, hidden when the next one starts
    static Snackbar saved;

    private SamplerExport() {
    }

}
