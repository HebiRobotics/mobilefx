package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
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
import javafx.scene.transform.Transform;
import us.hebi.mobile.files.MobileFiles;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.BottomSheet;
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
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;
import us.hebi.mobilefx.testing.FakeStatusBar;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Export pages... of the {@link SettingsPage}: a sheet to pick the styles and kinds, then in each style with animations
 * off the Settings tab and the catalog's pages, and the test pages after them if picked, shown in turn on the
 * Components tab, back on the tab it started from after, and written into one zip of the documents directory, whole as
 * &lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png as SamplerSnapshotTest names them and as the screen with its bars and a
 * drawn status bar, if picked, as screen/&lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png, the Settings tab as settings. A
 * demo is also opened and written as &lt;page&gt;-demo from the root, and a snackbar then shares the zip.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
final class SamplerExport {

    static void showSheet(Node from, Shell.Tab components) {
        var shell = Shell.of(from);
        var group = new ListGroup();
        var checks = new ArrayList<CheckBox>();
        for (String style : STYLES) {
            var check = new CheckBox();
            check.setSelected(style.equals(MobileTheme.getName()));
            check.setUserData(style);
            checks.add(check);
            group.getRows().add(ListItem.control(style, check));
        }
        var full = new CheckBox();
        full.setSelected(true);
        var screen = new CheckBox();
        var statusBar = new CheckBox();
        statusBar.setSelected(true);
        statusBar.disableProperty().bind(screen.selectedProperty().not());
        var kinds = new ListGroup(null, ListItem.control("Full page", full), ListItem.control("Screen", screen),
                ListItem.control("Status bar", statusBar));
        var tests = new CheckBox();
        var export = new Button("Export");
        export.setDefaultButton(true);
        export.disableProperty().bind(checks.stream()
                .map(check -> check.selectedProperty().not())
                .reduce((a, b) -> a.and(b))
                .orElseThrow()
                .or(full.selectedProperty().not().and(screen.selectedProperty().not())));
        var sheet = new BottomSheet("Export pages").content(group).content(kinds)
                .content(new ListGroup(null, ListItem.control("Test pages", tests))).buttons(export);
        export.setOnAction(event -> {
            var styles = checks.stream().filter(CheckBox::isSelected).map(check -> (String) check.getUserData()).toList();
            var pages = SamplerPages.all().stream()
                    .filter(page -> tests.isSelected() || !page.getGroup().equals(SamplerPages.CHECKS))
                    .toList();
            sheet.hide(() -> new Run(shell, components, styles, pages, full.isSelected(), screen.isSelected(),
                    statusBar.isSelected(), file()).start());
        });
        sheet.show(from);
    }

    // a file per run would pile up, the share sends it before the next one
    private static Path file() {
        return (directory != null ? directory : MobilePlatform.getDocumentsDirectory()).resolve("sampler-pages.zip");
    }

    // Each page shown, laid out in the next pulse and written after it, a demo then opened the same way, then the next
    // page replaces it
    private static final class Run {

        Run(Shell shell, Shell.Tab components, List<String> styles, List<SamplerPage> pages, boolean full,
                boolean screen, boolean statusBar, Path file) {
            this.shell = shell;
            this.components = components;
            this.tab = shell.getSelectedTab();
            this.styles = styles;
            this.pages = pages;
            this.full = full;
            this.screen = screen;
            this.statusBar = statusBar;
            this.file = file;
        }

        void start() {
            var window = shell.getScene().getWindow();
            scale = window.getOutputScaleX();
            width = window.getWidth();
            height = window.getHeight();
            writer = SnapshotWriter.toZip(file);
            writer.setScale(scale);
            putInfo();
            MobileTheme.setAnimations(Animations.OFF);
            startNanos = System.nanoTime();
            next();
        }

        // what a diff of two exports needs to tell whether they are comparable, never what identifies the device
        private void putInfo() {
            MobilePlatform.getDeviceModel().ifPresent(model -> writer.putInfo("model", model));
            String osVersion = MobilePlatform.getOsVersion();
            if (osVersion != null && !osVersion.isEmpty()) {
                writer.putInfo("osVersion", osVersion);
            }
            writer.putInfo("window", number(width) + "x" + number(height));
            writer.putInfo("outputScale", number(scale));
            var safeArea = Shell.safeArea(shell.getScene().getRoot());
            if (safeArea != null) {
                writer.putInfo("safeArea", number(safeArea.getTop()) + "," + number(safeArea.getRight()) + ","
                        + number(safeArea.getBottom()) + "," + number(safeArea.getLeft()));
            }
            if (MobilePlatform.isReducedMotion()) {
                writer.putInfo("reduceMotion", "true");
            }
            MobilePlatform.getAppVersion().ifPresent(version -> writer.putInfo("appVersion", version));
            MobilePlatform.getAppBuild().ifPresent(build -> writer.putInfo("appBuild", build));
            writer.putInfo("locale", Locale.getDefault().toLanguageTag());
        }

        private static String number(double value) {
            return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        }

        private void next() {
            if (index == styles.size() * pages.size()) {
                finish(null);
                return;
            }
            try {
                String style = styles.get(index / pages.size());
                if (index / pages.size() == settings) {
                    writeSettings(style);
                    return;
                }
                SamplerPage page = pages.get(index % pages.size());
                long pageNanos = System.nanoTime();
                Region content = page.create();
                var detail = Sampler.detail(page, content);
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
                    write(style, fileName(page.getName()), content);
                    log(style, fileName(page.getName()), pageNanos);
                    written++;
                    if (!page.isDemo()) {
                        index++;
                        atRunSize(this::next);
                        return;
                    }
                    long demoNanos = System.nanoTime();
                    var demo = page.openDemo(content);
                    afterPulse(() -> {
                        try {
                            // a demo's whole page is the screen
                            write(style, fileName(page.getName() + " - demo"), shell.getScene().getRoot());
                        } finally {
                            MobileRoot.of(content).hideFullScreen(demo);
                        }
                        log(style, fileName(page.getName() + " - demo"), demoNanos);
                        written++;
                        index++;
                        atRunSize(this::next);
                    });
                });
            } catch (RuntimeException e) {
                finish(e);
            }
        }

        // the style's Settings tab, the one the run started on, before its pages on the Components tab
        private void writeSettings(String style) {
            apply(style);
            shell.select(tab);
            // its Animations row as the app had it, not the run's off
            MobileTheme.setAnimations(animations);
            long settingsNanos = System.nanoTime();
            afterPulse(() -> {
                MobileTheme.setAnimations(Animations.OFF);
                if (!isAtRunSize()) {
                    atRunSize(this::next);
                    return;
                }
                write(style, "settings", ((SettingsPage) shell.getCurrentPage()).getRows());
                log(style, "settings", settingsNanos);
                written++;
                settings++;
                shell.select(components);
                next();
            });
        }

        private void write(String style, String name, Node page) {
            writer.setFill(background(page));
            if (full) {
                writer.setDirectory(style);
                writer.write(name, page);
            }
            if (screen) {
                writer.setDirectory("screen/" + style);
                writeScreen(style, name);
            }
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

        // with a drawn status bar over the safe area's top, as an app cannot snapshot the system's
        private void writeScreen(String style, String name) {
            var root = shell.getScene().getRoot();
            var safeArea = Shell.safeArea(root);
            if (!statusBar || safeArea == null || safeArea.getTop() == 0) {
                writer.write(name, root);
                return;
            }
            var params = new SnapshotParameters();
            params.setTransform(Transform.scale(scale, scale));
            params.setFill(writer.getFill());
            // cut to the scene as SnapshotWriter cuts a root
            params.setViewport(new Rectangle2D(0, 0, root.getScene().getWidth() * scale, root.getScene().getHeight() * scale));
            var scheme = style.endsWith("-dark") ? ColorScheme.DARK : ColorScheme.LIGHT;
            writer.write(name, FakeStatusBar.drawOver(root.snapshot(params, null), MobileTheme.getPlatform(), scheme,
                    safeArea.getTop(), scale));
        }

        private static void log(String style, String name, long startNanos) {
            System.out.println("sampler: export " + style + "/" + name
                    + " in " + (System.nanoTime() - startNanos) / 1_000_000 + " ms");
        }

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

        private boolean isAtRunSize() {
            var window = shell.getScene().getWindow();
            return window.getWidth() == width && window.getHeight() == height;
        }

        // after the next layout pulse, so the snapshot sees what it laid out
        private void afterPulse(Runnable action) {
            var scene = shell.getScene();
            scene.addPostLayoutPulseListener(new Runnable() {
                @Override
                public void run() {
                    scene.removePostLayoutPulseListener(this);
                    Platform.runLater(() -> {
                        try {
                            action.run();
                        } catch (RuntimeException e) {
                            finish(e);
                        }
                    });
                }
            });
        }

        private void finish(RuntimeException failure) {
            if (finished) {
                return;
            }
            finished = true;
            long millis = (System.nanoTime() - startNanos) / 1_000_000;
            try {
                writer.close();
            } catch (RuntimeException e) {
                failure = failure != null ? failure : e;
            }
            if (pushed) {
                shell.back();
            }
            shell.select(tab);
            MobileTheme.setPlatform(platform);
            MobileTheme.setAppearance(appearance);
            MobileTheme.setAnimations(animations);
            if (failure != null) {
                failure.printStackTrace();
                Snackbar.show(shell, "Export failed: " + failure.getMessage());
                return;
            }
            System.out.println("sampler: exported " + written + " pages at output scale " + scale + " in " + millis
                    + " ms, " + millis / Math.max(1, written) + " ms per page, " + size() + " bytes to " + file);
            if (MobileFiles.isAvailable()) {
                new Snackbar("Saved " + written + " pages")
                        .action("Share", () -> MobileFiles.shareFiles(List.of(file), "Sampler pages"))
                        .show(shell);
            } else {
                Snackbar.show(shell, "Saved " + written + " pages to " + file);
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
        private final Shell.Tab components;
        private final Shell.Tab tab;
        private final List<String> styles;
        private final List<SamplerPage> pages;
        private final boolean full;
        private final boolean screen;
        private final boolean statusBar;
        private final Path file;
        private final MobileOs platform = MobileTheme.getPlatform();
        private final Appearance appearance = MobileTheme.getAppearance();
        private final Animations animations = MobileTheme.getAnimations();
        private SnapshotWriter writer;
        private double scale;
        private double width;
        private double height;
        private long startNanos;
        private int index;
        private int settings;
        private int written;
        private boolean pushed;
        private boolean finished;

    }

    // e.g. "android-dark"
    private static void apply(String style) {
        int dash = style.indexOf('-');
        MobileTheme.setPlatform(MobileOs.valueOf(style.substring(0, dash).toUpperCase(Locale.ROOT)));
        MobileTheme.setAppearance(style.endsWith("-dark") ? Appearance.DARK : Appearance.LIGHT);
    }

    static String fileName(String page) {
        return page.toLowerCase(Locale.ROOT).replace(" - ", "-").replace(' ', '-');
    }

    static final List<String> STYLES = List.of("ios-light", "ios-dark", "android-light", "android-dark");

    // the documents directory when null, a test's own otherwise
    static Path directory;

    private SamplerExport() {
    }

}
