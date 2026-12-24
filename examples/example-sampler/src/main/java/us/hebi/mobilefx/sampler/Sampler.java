package us.hebi.mobilefx.sampler;

import javafx.animation.PauseTransition;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileFxml;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Motion;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.MobileFxLauncher;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;
import us.hebi.mobilefx.testing.SlowPathOutlines;
import us.hebi.mobilefx.web.WebView;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;

/**
 * The sampler, a shell with three tabs, in a phone-sized window on the desktop. The Showcase tab has the demos
 * ({@link ShowcasePage}). A demo opens full screen in a shell of its own, and a pattern opens beside the list or above it.
 * The Components tab lists the pages of the {@link CatalogPage}, with the picked page beside the list or pushed above it.
 * The Settings tab is the {@link SettingsPage}.
 * <p>
 * On a phone, dark mode, reduced motion, and touches come from the platform library. The settings toggle the host's
 * frame counter and the outlines of the slow paths. The stock texts of JavaFX and the controls are in the phone's
 * language where the library has it, and dates and numbers use the phone's format.
 * <p>
 * In {@link DevMode} the sampler
 * <ul>
 * <li>logs the locale and time zone at the start, then every change of the color scheme and reduced motion,
 * <li>replaces the theme's stylesheet with one pushed into the theme directory of its files ({@link CssReload}),
 * <li>opens the page set in its files at the start ({@link LaunchPageOpener}),
 * <li>and lets the web inspectors attach to its web pages.
 * </ul>
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Sampler implements MobileApplication {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        MobileFxLauncher.launch(new Sampler(), args);
    }

    public Sampler() {
        this(MobileOs.current());
        persistAppearance = true;
    }

    // on the system given, e.g. a test's iPhone
    Sampler(MobileOs system) {
        this(system, DevMode.ON);
    }

    // in dev mode or as the store build, e.g. for a test of the store build
    Sampler(MobileOs system, boolean dev) {
        this.system = system;
        this.dev = dev;
    }

    /**
     * A line for the device scripts and the tests, in dev mode only
     */
    public static void log(String line) {
        if (DevMode.ON) {
            System.out.println(line);
        }
    }

    // only the app saves the appearance (the hosts launch it by name), tests would write the desktop's settings
    private boolean persistAppearance;

    @Override
    public void start(MobileRoot root) {
        if (persistAppearance) {
            MobileFx.persistAppearance();
        }
        if (dev) {
            // replaces the haptics of the launcher and logs each one for the device scripts, which cannot feel it
            SystemServices.setOnPlayHaptic(kind -> {
                log("sampler: haptic " + kind);
                MobilePlatform.playHaptic(MobilePlatform.Haptic.valueOf(kind.name()));
            });
        }
        TextSize.install();
        if (FxmlPage.ON) {
            MobileFxml.enableReflection();
        }

        var shell = new Shell();
        var showcase = shell.addTab("Showcase", SHOWCASE, tab -> createShowcase());
        var components = shell.addTab("Components", COMPONENTS, tab -> createComponents());
        var slowPaths = SlowPathOutlines.install(root);
        var bars = root.showSystemBarsPreview(system);
        bars.setOnBack(event -> back(root));
        // the navigation mode picked in the settings, apart from the bars' because an export sets the gesture handle
        // while it runs
        var navigation = new SimpleObjectProperty<>(bars.getNavigationMode());
        navigation.addListener((obs, old, mode) -> bars.setNavigationMode(mode));
        var settings = shell.addTab("Settings", Icons.SETTINGS, tab -> new SettingsPage(Samples.getAll().stream()
                .filter(page -> page.getGroup().equals(Samples.CHECKS)).toList(), showcase, components,
                slowPaths.showingProperty(), navigation, bars, dev));
        root.setContent(shell);

        if (!dev) {
            return;
        }
        log("sampler: built from " + DevMode.getCommit());
        var scene = root.getScene();
        WebView.setInspectable(true);
        CssReload.start(MobilePlatform.getSupportDirectory().resolve("theme"));
        SamplerFonts.install(scene);
        boolean exporting = SamplerExport.startAutoExport(shell, showcase, components, settings, bars,
                system != MobileOs.DESKTOP);
        LaunchPageOpener.openIfRequested(shell, showcase, components, settings, exporting);

        scene.getPreferences().colorSchemeProperty().addListener(obs -> log(scene));
        scene.getPreferences().reducedMotionProperty().addListener(obs -> log(scene));
        log(scene);
        logLocale();
    }

    // The list of demos, with the Onboarding demo beside it until another one is picked. If there is no room beside the
    // list, the picked pattern is pushed on top.
    private static Page createShowcase() {
        var demos = Samples.getAll().stream().filter(page -> page.getGroup().equals(Samples.DEMOS)).toList();
        var placeholder = createDetailPage(demos.stream().filter(page -> page.getName().equals("Onboarding")).findFirst().orElseThrow());
        var showcase = new ShowcasePage(demos);
        var split = new ListDetailPage(showcase, placeholder);
        showcase.getTopAppBar().getActions().add(createListAppearanceButton(split, placeholder));
        showcase.setOnOpen(sample -> split.showDetail(createDetailPage(sample)));
        return split;
    }

    // The catalog of all pages that are neither demos nor checks, with a placeholder beside it. If there is no room
    // beside the catalog, the picked page is pushed on top.
    private static Page createComponents() {
        var placeholder = new Page("", new EmptyState(COMPONENTS, "Pick a component", ""));
        var catalog = new CatalogPage("Components", Samples.getAll().stream()
                .filter(page -> !page.getGroup().equals(Samples.DEMOS) && !page.getGroup().equals(Samples.CHECKS)).toList());
        var split = new ListDetailPage(catalog, placeholder);
        catalog.getTopAppBar().getActions().add(createListAppearanceButton(split, placeholder));
        catalog.setOnOpen(sample -> split.showDetail(createDetailPage(sample)));
        return split;
    }

    // the palette button of the list, which is hidden while the page beside the list also has one
    private static IconButton createListAppearanceButton(ListDetailPage split, Page placeholder) {
        var look = AppearanceButton.create();
        look.visibleProperty().bind(Bindings.createBooleanBinding(() -> !split.isTiled()
                        || (split.getDetail() == null ? placeholder : split.getDetail()).getTopAppBar().getActions().stream()
                        .noneMatch(action -> action.getStyleClass().contains(AppearanceButton.STYLE_CLASS)),
                split.detailProperty(), split.tiledProperty()));
        look.managedProperty().bind(look.visibleProperty());
        return look;
    }

    // The page in a scroll, for a demo with its intro, and the menu that shows it in the other platform's look and
    // appearance. A pattern brings its own page with the menu.
    static Page createDetailPage(SamplerPage sample) {
        return sample.isPattern() ? sample.createPattern() : createDetailPage(sample, sample.createContent());
    }

    static Page createDetailPage(SamplerPage sample, Region content) {
        logMenuItems(content);
        var page = new StackPane(content);
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = Page.createScrollPane(page);
        // the bar takes a grouped page's background from the page's own content
        if (content.getStyleClass().contains(Styles.GROUPED)) {
            scroll.getStyleClass().add(Styles.GROUPED);
        }
        var detail = new Page(sample.getName(), addPullToRefresh(content, page, scroll));
        detail.getTopAppBar().getActions().add(AppearanceButton.create());
        detail.setTabBarVisible(false);
        return detail;
    }

    // the scroll, with a pull at its top above it for a page that refreshes
    private static Node addPullToRefresh(Region content, StackPane page, ScrollPane scroll) {
        if (!Samples.hasPullToRefresh(content)) {
            return scroll;
        }
        var done = new PauseTransition(Duration.seconds(1));
        var pull = new PullToRefresh(scroll, () -> {
            log("sampler: refreshed");
            done.playFromStart();
        });
        done.setOnFinished(event -> pull.setRefreshing(false));
        return pull;
    }

    // A row of a MenuButton changes nothing on its page, so the log says that it fired
    private static void logMenuItems(Region content) {
        for (String selector : new String[]{".menu-button", ".split-menu-button"}) {
            for (Node node : content.lookupAll(selector)) {
                if (node instanceof MenuButton menu) {
                    for (MenuItem item : menu.getItems()) {
                        item.addEventHandler(ActionEvent.ACTION, event -> log("sampler: menu item " + item.getText()));
                    }
                }
            }
        }
    }

    private static void log(Scene scene) {
        log("sampler: color scheme " + scene.getPreferences().getColorScheme()
                + ", reduced motion " + scene.getPreferences().isReducedMotion()
                + ", motion on " + Motion.isAnimated(scene.getRoot()));
    }

    // What the host passed of the phone's settings, and whether the image has the locale's formats
    private static void logLocale() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        var now = LocalDateTime.now();
        log("sampler: locale " + Locale.getDefault() + ", format " + format
                + ", zone " + ZoneId.systemDefault() + ", now " + now
                + ", week starts " + WeekFields.of(format).getFirstDayOfWeek()
                + ", short " + DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).format(now)
                + " " + DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(now));
    }

    static final String ABOUT = "All controls are drawn by JavaFX, with styling that follows UIKit on iOS and Material 3 on Android.";

    // four rounded squares, as the catalogs' own icon for their components
    private static final Icon COMPONENTS = Icon.ofPath("components", "Components",
            "M5.5 4h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M15 4h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M5.5 13.5h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M15 13.5h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z");

    // SF Symbols' rectangle.stack: a card with two behind it
    private static final Icon SHOWCASE = Icon.ofPath("showcase", "Showcase",
            "M7 9h10a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2zM6.5 6h11M8.5 3h7");

    private final MobileOs system;
    private final boolean dev;

}
