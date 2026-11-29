package us.hebi.mobilefx.sampler;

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
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileFxml;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Motion;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.MobileFxLauncher;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;
import us.hebi.mobilefx.web.WebView;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;

/**
 * The sampler: a shell whose Showcase tab has the demos ({@link Showcase}), each with a shell of its own full screen
 * over it, and the patterns beside or above the one that shows, whose Components tab lists the pages in the
 * {@link Catalog} beside or above the page that shows, and whose
 * Settings tab is the {@link SettingsPage}, in a phone-sized window on the desktop. On a phone with the system's dark
 * mode, reduced motion and touches from the platform library, and the host's frame counter and the slow paths' outlines in the settings. JavaFX's and the controls' stock
 * texts are in the phone's language where the library has it, dates and numbers in the phone's format. In {@link DevMode} it logs
 * the locale and time zone it started with, then every change of the scene's color scheme and reduced motion, and a stylesheet pushed into the theme directory of its files
 * replaces the theme's ({@link CssReload}), a page named in its files opens at the start ({@link LaunchPage}) and the
 * web inspectors may attach to its web pages.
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

    // in dev mode or as the store build, e.g. a test's of the store build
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
            // replaces the launcher's, logged for the device scripts, which cannot feel it
            MobileTheme.Host.setSystemHaptics(kind -> {
                log("sampler: haptic " + kind);
                MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name()));
            });
        }
        TextSize.install();
        if (FxmlPage.ON) {
            MobileFxml.enableReflection();
        }

        var shell = new Shell();
        var showcase = shell.addTab("Showcase", SHOWCASE, tab -> showcase(shell));
        var components = shell.addTab("Components", COMPONENTS, tab -> components(shell));
        var slowPaths = new SlowPathsOverlay(root);
        var bars = root.showSystemBarsPreview(system);
        bars.setOnBack(event -> back(root));
        // the settings' pick, which an export leaves for the handle while it runs
        var navigation = new SimpleObjectProperty<>(bars.getNavigationMode());
        navigation.addListener((obs, old, mode) -> bars.setNavigationMode(mode));
        var settings = shell.addTab("Settings", Icons.SETTINGS, tab -> new SettingsPage(SamplerPages.all().stream()
                .filter(page -> page.getGroup().equals(SamplerPages.CHECKS)).toList(), showcase, components,
                slowPaths.showingProperty(), navigation, bars, dev));
        root.setContent(shell);

        if (!dev) {
            return;
        }
        log("sampler: built from " + DevMode.commit());
        var scene = root.getScene();
        WebView.setInspectable(true);
        CssReload.start(MobilePlatform.getSupportDirectory().resolve("theme"));
        SamplerFonts.install(scene);
        boolean exporting = SamplerExport.autoExport(shell, showcase, components, settings, bars,
                system != MobileOs.DESKTOP);
        LaunchPage.open(shell, showcase, components, settings, exporting);

        scene.getPreferences().colorSchemeProperty().addListener(obs -> log(scene));
        scene.getPreferences().reducedMotionProperty().addListener(obs -> log(scene));
        log(scene);
        logLocale();
    }

    // the demos' cards and the patterns beside the first of them, Onboarding, until one is picked, or alone with the
    // pattern pushed above them
    private static Page showcase(Shell shell) {
        var demos = SamplerPages.all().stream().filter(page -> page.getGroup().equals(SamplerPages.DEMOS)).toList();
        var placeholder = detail(demos.stream().filter(page -> page.getName().equals("Onboarding")).findFirst().orElseThrow());
        var showcase = new Showcase(demos);
        var split = new ListDetailPage(showcase, placeholder);
        showcase.getTopAppBar().getActions().add(listLookMenu(shell, split, placeholder));
        showcase.setOnOpen(sample -> split.showDetail(detail(sample)));
        return split;
    }

    // the catalog of the pages that are neither demos nor checks beside a placeholder, or alone with the page pushed above it
    private static Page components(Shell shell) {
        var placeholder = new Page("", new EmptyState(COMPONENTS, "Pick a component", ""));
        var catalog = new Catalog("Components", SamplerPages.all().stream()
                .filter(page -> !page.getGroup().equals(SamplerPages.DEMOS) && !page.getGroup().equals(SamplerPages.CHECKS)).toList());
        var split = new ListDetailPage(catalog, placeholder);
        catalog.getTopAppBar().getActions().add(listLookMenu(shell, split, placeholder));
        catalog.setOnOpen(sample -> split.showDetail(detail(sample)));
        return split;
    }

    // the list's palette button, gone while the detail or the placeholder beside it has its own
    private static IconButton listLookMenu(Shell shell, ListDetailPage split, Page placeholder) {
        var look = LookMenu.create();
        look.visibleProperty().bind(Bindings.createBooleanBinding(() -> split.getTiledFrom() == null
                        || shell.getWidthClass().compareTo(split.getTiledFrom()) < 0
                        || (split.getDetail() == null ? placeholder : split.getDetail()).getTopAppBar().getActions().stream()
                        .noneMatch(action -> action.getStyleClass().contains(LookMenu.STYLE_CLASS)),
                split.detailProperty(), split.tiledFromProperty(), shell.widthClassProperty()));
        look.managedProperty().bind(look.visibleProperty());
        return look;
    }

    // The page in a scroll, a demo's intro too, and the menu that shows it in the other platform's look and appearance,
    // a pattern's own page with the menu
    static Page detail(SamplerPage sample) {
        return sample.isPattern() ? sample.createPattern() : detail(sample, sample.create());
    }

    static Page detail(SamplerPage sample, Region content) {
        logMenuItems(content);
        var page = new StackPane(content);
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = Page.scrollPane(page);
        // the bar takes a grouped page's background from the page's own content
        if (content.getStyleClass().contains(Styles.GROUPED)) {
            scroll.getStyleClass().add(Styles.GROUPED);
        }
        var detail = new Page(sample.getName(), refreshing(content, page, scroll));
        detail.getTopAppBar().getActions().add(LookMenu.create());
        detail.setTabBarVisible(false);
        return detail;
    }

    // the scroll, with a pull at its top above it for a page that refreshes
    private static Node refreshing(Region content, StackPane page, ScrollPane scroll) {
        if (!SamplerPages.refreshes(content)) {
            return scroll;
        }
        return new PullToRefresh(scroll, () -> {
            log("sampler: refreshed");
            return true;
        });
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
                + ", motion on " + Motion.isOn(scene.getRoot()));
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
