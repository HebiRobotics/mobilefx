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
 * The sampler app with all controls and demos. It is a shell with three tabs, and on the desktop it runs in a
 * phone-sized window:
 * <ul>
 * <li>Showcase: the demos and patterns ({@link ShowcasePage}). A demo opens full screen in a separate shell. A pattern
 * opens beside the list, or is pushed on top if there is not enough room.
 * <li>Components: the pages of the {@link CatalogPage}. They also open beside the list or are pushed on top.
 * <li>Settings: the {@link SettingsPage}
 * </ul>
 * <p>
 * On a phone, dark mode, reduced motion, and touches come from the platform library. The settings can turn on the frame
 * counter of the host and the outlines of the slow paths. The built-in texts of JavaFX and the controls use the
 * language of the phone if the library has it, and dates and numbers use the format of the phone.
 * <p>
 * In {@link DevMode} the sampler
 * <ul>
 * <li>logs the locale and time zone at the start, and every change of the color scheme and reduced motion,
 * <li>replaces the stylesheet of the theme with a file that was pushed into the theme directory ({@link CssReload}),
 * <li>opens a page at the start if one is set in a file in the support directory ({@link LaunchPageOpener}),
 * <li>and lets web inspectors attach to the web pages.
 * </ul>
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Sampler implements MobileApplication {

    // the main class of the native image, which the host launches by name
    public static void main(String[] args) {
        MobileFxLauncher.launch(new Sampler(), args);
    }

    public Sampler() {
        this(MobileOs.current());
        persistAppearance = true;
    }

    // for a specific system, e.g., an iPhone in a test
    Sampler(MobileOs system) {
        this(system, DevMode.ON);
    }

    // in dev mode or as the store build, e.g. for a test of the store build
    Sampler(MobileOs system, boolean dev) {
        this.system = system;
        this.dev = dev;
    }

    /**
     * Prints a line for the device scripts and the tests. This does nothing outside of dev mode.
     */
    public static void log(String line) {
        if (DevMode.ON) {
            System.out.println(line);
        }
    }

    // only set in the app that the hosts launch by name, because tests would overwrite the settings of the desktop
    private boolean persistAppearance;

    @Override
    public void start(MobileRoot root) {
        if (persistAppearance) {
            MobileFx.persistAppearance();
        }
        if (dev) {
            // The device scripts can't feel haptics, so this replaces the haptics of the launcher and logs each one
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
        // The navigation mode that is picked in the settings. It is separate from the mode of the bars, because an
        // export uses the gesture handle while it runs.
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

    // Creates the page that shows a sample. The content is in a scroll pane, and the bar has the palette button that
    // switches the platform and the appearance. For a demo the content is the description. A pattern already is a
    // complete page with this button.
    static Page createDetailPage(SamplerPage sample) {
        return sample.isPattern() ? sample.createPattern() : createDetailPage(sample, sample.createContent());
    }

    static Page createDetailPage(SamplerPage sample, Region content) {
        logMenuItems(content);
        var page = new StackPane(content);
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = Page.createScrollPane(page);
        // the bar takes the background of the page content, so the scroll pane has to be grouped like the content
        // inside it
        if (content.getStyleClass().contains(Styles.GROUPED)) {
            scroll.getStyleClass().add(Styles.GROUPED);
        }
        var detail = new Page(sample.getName(), addPullToRefresh(content, page, scroll));
        detail.getTopAppBar().getActions().add(AppearanceButton.create());
        detail.setTabBarVisible(false);
        return detail;
    }

    // the scroll pane, inside a pull to refresh if the page supports it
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

    // the items of a MenuButton change nothing on the page, so log when one was picked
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

    // logs the phone settings that were passed by the host, and shows whether the image has the formats of the locale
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

    // four rounded squares, like the icon that other catalogs use for components
    private static final Icon COMPONENTS = Icon.ofPath("components", "Components",
            "M5.5 4h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M15 4h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M5.5 13.5h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M15 13.5h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z");

    // rectangle.stack of SF Symbols, a card with two behind it
    private static final Icon SHOWCASE = Icon.ofPath("showcase", "Showcase",
            "M7 9h10a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2zM6.5 6h11M8.5 3h7");

    private final MobileOs system;
    private final boolean dev;

}
