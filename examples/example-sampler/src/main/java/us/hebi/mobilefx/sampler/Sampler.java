package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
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
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.controls.SystemBarsPreview.NavigationMode;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.MobileFxLauncher;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The sampler: a shell whose Sampler tab lists the apps and pages in the {@link Catalog} beside or above the page that
 * shows, a demo with a shell of its own full screen over it, and whose Settings tab is the {@link SettingsPage}, in a
 * phone-sized window on the desktop. On a phone with the system's dark mode, reduced motion and touches from the
 * platform library, and the host's frame counter and the slow paths' outlines in the settings. JavaFX's and the controls' stock
 * texts are in the phone's language where the library has it, dates and numbers in the phone's format. In {@link DevMode} it logs
 * the locale and time zone it started with, then every change of the scene's color scheme and reduced motion, and a stylesheet pushed into the theme directory of its files
 * replaces the theme's ({@link CssReload}).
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
        // MobileFx only once the toolkit runs: an iPhone reports its insets the moment MobileFx loads
        this(MobileOs.current(), MobileFx::safeAreaProperty);
        persistAppearance = true;
    }

    // on the system given with the safe area it reports, e.g. a test's iPhone with its own
    Sampler(MobileOs system, Supplier<ObservableValue<Insets>> safeArea) {
        this(system, safeArea, DevMode.ON);
    }

    // in dev mode or as the store build, e.g. a test's of the store build
    Sampler(MobileOs system, Supplier<ObservableValue<Insets>> safeArea, boolean dev) {
        this.system = system;
        this.safeArea = safeArea;
        this.dev = dev;
    }

    /**
     * A line for the device scripts and the tests, in dev mode only
     */
    static void log(String line) {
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
        // replaces the launcher's, logged for the device scripts, which cannot feel it
        MobileTheme.Host.setSystemHaptics(kind -> {
            System.out.println("sampler: haptic " + kind);
            MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name()));
        });
        TextSize.install();
        if (FxmlPage.ON) {
            MobileFxml.enableReflection();
        }

        var shell = new Shell();
        var components = shell.addTab("Sampler", COMPONENTS, tab -> components());
        var slowPaths = new SlowPathsOverlay(root);
        var bars = new SystemBarsPreview();
        bars.setOnBack(event -> back(root));
        root.showSystemOverlay(bars);
        // the settings' pick, which an export leaves for the handle while it runs
        var navigation = new SimpleObjectProperty<>(system == MobileOs.IOS ? NavigationMode.THREE_BUTTON : NavigationMode.GESTURE);
        var settings = shell.addTab("Settings", Icons.SETTINGS, tab -> new SettingsPage(SamplerPages.all().stream()
                .filter(page -> page.getGroup().equals(SamplerPages.CHECKS)).toList(), components, slowPaths.showingProperty(),
                navigation, bars, dev));
        root.setContent(shell);
        // Android's navigation bar on an iPhone under the Android theme, 3-button navigation until the settings pick
        // gestures, its back as Android's system back, and both bars with the handle in the desktop's preview of a
        // phone's safe area (-Dmobilefx.safeArea)
        bars.setStatusBarVisible(system == MobileOs.DESKTOP);
        bars.setNavigationMode(navigation.get());
        navigation.addListener((obs, old, mode) -> bars.setNavigationMode(mode));
        Runnable handle = () -> bars.setNavigationBarVisible(system == MobileOs.DESKTOP
                || system == MobileOs.IOS && MobileTheme.getPlatform() == MobileOs.ANDROID);
        MobileTheme.platformProperty().addListener(obs -> handle.run());
        handle.run();
        if (system == MobileOs.IOS) {
            var reported = safeArea.get();
            // [pt] the keys above the iPhone's home indicator in a band of Android's navigation_bar_height, 48 dp. In
            // landscape, where iOS reports both sides alike, down the right as Android's ROTATION_90, at least its
            // navigation_bar_width and no less than the iPhone's own side, nothing at the bottom
            MobileTheme.Host.setSystemSafeArea(Bindings.createObjectBinding(() -> {
                var insets = reported.getValue();
                boolean keys = MobileTheme.getPlatform() == MobileOs.ANDROID && bars.getNavigationMode() == NavigationMode.THREE_BUTTON;
                if (insets == null || !keys) {
                    return insets;
                }
                boolean landscape = insets.getLeft() > 0 || insets.getRight() > 0;
                return landscape
                        ? new Insets(insets.getTop(), Math.max(48, insets.getRight()), 0, insets.getLeft())
                        : new Insets(insets.getTop(), insets.getRight(), 48, insets.getLeft());
            }, reported, MobileTheme.platformProperty(), bars.navigationModeProperty()));
        }

        if (!dev) {
            return;
        }
        var scene = root.getScene();
        CssReload.start(MobilePlatform.getSupportDirectory().resolve("theme"));
        SamplerFonts.install(scene);
        SamplerExport.autoExport(shell, components, settings, bars, system != MobileOs.DESKTOP);

        scene.getPreferences().colorSchemeProperty().addListener(obs -> log(scene));
        scene.getPreferences().reducedMotionProperty().addListener(obs -> log(scene));
        log(scene);
        logLocale();
    }

    // the catalog beside a placeholder, or alone with the page pushed above it, in dev mode with a mark in its bar
    private static Page components(boolean dev) {
        var placeholder = new Page("", new EmptyState(COMPONENTS, "Pick a component", ""));
        var pages = SamplerPages.all().stream().filter(page -> !page.getGroup().equals(SamplerPages.CHECKS)).toList();
        var catalog = new Catalog("MobileFX", pages);
        catalog.search.setPromptText("Search apps and components");
        catalog.getTopAppBar().getActions().add(LookMenu.create());
        catalog.setHeader(CatalogApps.platforms());
        catalog.setApps(pages.stream().filter(page -> page.getGroup().equals(SamplerPages.DEMOS)).toList());
        catalog.setFooter(ABOUT);
        var split = new ListDetailPage(catalog, placeholder);
        catalog.setOnOpen(sample -> split.showDetail(detail(sample)));
        return split;
    }

    // The page in a scroll, a demo's intro too, and the menu that shows it in the other platform's look and appearance
    static Page detail(SamplerPage sample) {
        return detail(sample, sample.create());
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
        return detail;
    }

    // the scroll, with a pull at its top above it for a page that refreshes
    private static Node refreshing(Region content, StackPane page, ScrollPane scroll) {
        if (!SamplerPages.refreshes(content)) {
            return scroll;
        }
        return new PullToRefresh(scroll, page, () -> {
            log("sampler: refreshed");
            return true;
        }).getArea();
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

    static final String ABOUT = "JavaFX controls that follow UIKit on iOS and Material 3 on Android. Every control in this app"
            + " is drawn by JavaFX.";

    static final String ATTRIBUTIONS = "The Android robot is reproduced or modified from work created and shared by Google and"
            + " used according to terms described in the Creative Commons 3.0 Attribution License. Android is a trademark of"
            + " Google LLC.";

    // four rounded squares, as the catalogs' own icon for their components
    private static final Icon COMPONENTS = Icon.ofPath("components", "Components",
            "M5.5 4h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M15 4h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M5.5 13.5h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M15 13.5h3.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-3.5a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5z");

    private final MobileOs system;
    private final Supplier<ObservableValue<Insets>> safeArea;
    private final boolean dev;

}
