package us.hebi.mobilefx.sampler;

import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileFxml;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Motion;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFxLauncher;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;

/**
 * The sampler: a shell whose Components tab lists the pages in the {@link Catalog} beside or above the page that
 * shows, a demo with a shell of its own full screen over it, and whose Settings tab is the {@link SettingsPage}, in a
 * phone-sized window on the desktop. On a phone with the system's dark mode, reduced motion and touches from the
 * platform library, and the host's frame counter in the settings. At the start it logs the locale and time zone it
 * started with, then every change of the scene's color scheme and reduced motion. JavaFX's stock texts are in English
 * as its own, dates and numbers in the phone's format. A stylesheet pushed into the theme directory of its files
 * replaces the theme's ({@link CssReload}).
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Sampler implements MobileApplication {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        useEnglishTexts();
        MobileFxLauncher.launch(new Sampler(), args);
    }

    // JavaFX's stock texts in English as the sampler's own, ResourceBundle reads the default locale, while dates and
    // numbers keep the phone's format
    static void useEnglishTexts() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.ENGLISH);
        Locale.setDefault(Locale.Category.FORMAT, format);
    }

    @Override
    public void start(MobileRoot root) {
        // replaces the launcher's, logged for the device scripts, which cannot feel it
        MobileTheme.setSystemHaptics(kind -> {
            System.out.println("sampler: haptic " + kind);
            MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name()));
        });
        if (FxmlPage.ON) {
            MobileFxml.enableReflection();
        }

        var shell = new Shell();
        shell.addTab("Components", COMPONENTS, tab -> components());
        shell.addTab("Settings", Icons.SETTINGS, tab -> new SettingsPage(SamplerPages.all().stream()
                .filter(page -> page.getGroup().equals(SamplerPages.CHECKS)).toList()));
        root.setContent(shell);

        var scene = root.getScene();
        CssReload.start(MobilePlatform.getSupportDirectory().resolve("theme"));
        SamplerFonts.install(scene);

        scene.getPreferences().colorSchemeProperty().addListener(obs -> log(scene));
        scene.getPreferences().reducedMotionProperty().addListener(obs -> log(scene));
        log(scene);
        logLocale();
    }

    @Override
    public boolean back(MobileRoot root) {
        return systemBack(root);
    }

    // Android's back on the phone: an open popup closes, then a menu or a dialog in the scene, then an open demo goes
    // back or closes (MobileRoot.back), then the sampler's shell. The Overlays page's dialogs on roots of their own
    // are samples on the page, not open.
    static boolean systemBack(Parent page) {
        if (page.getScene() != null && MobileTheme.hidePopup(page.getScene().getWindow())) {
            return true;
        }
        if (MobileRoot.of(page) instanceof MobileRoot root && root.back()) {
            return true;
        }
        return page.lookup(".shell") instanceof Shell shell && shell.back();
    }

    // the catalog beside a placeholder, or alone with the page pushed above it
    private static Page components() {
        var placeholder = new Page("", new EmptyState(COMPONENTS, "Pick a component", ""));
        var catalog = new Catalog("Components", SamplerPages.all().stream()
                .filter(page -> !page.getGroup().equals(SamplerPages.CHECKS)).toList());
        catalog.getTopAppBar().getActions().add(LookMenu.create());
        catalog.setFooter(ABOUT);
        var split = new ListDetailPage(catalog, placeholder);
        catalog.setOnOpen(sample -> split.showDetail(detail(sample)));
        return split;
    }

    // The page in a scroll, a demo's intro too, and the menu that shows it in the other platform's look and appearance
    static Page detail(SamplerPage sample) {
        var content = sample.create();
        logMenuItems(content);
        var page = new StackPane(content);
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        // the bar takes a grouped page's background from the page's own content
        if (content.getStyleClass().contains("grouped")) {
            scroll.getStyleClass().add("grouped");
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
            System.out.println("sampler: refreshed");
            return true;
        }).getArea();
    }

    // A row of a MenuButton changes nothing on its page, so the log says that it fired
    private static void logMenuItems(Region content) {
        for (String selector : new String[]{".menu-button", ".split-menu-button"}) {
            for (Node node : content.lookupAll(selector)) {
                if (node instanceof MenuButton menu) {
                    for (MenuItem item : menu.getItems()) {
                        item.addEventHandler(ActionEvent.ACTION, event -> System.out.println("sampler: menu item " + item.getText()));
                    }
                }
            }
        }
    }

    private static void log(Scene scene) {
        System.out.println("sampler: color scheme " + scene.getPreferences().getColorScheme()
                + ", reduced motion " + scene.getPreferences().isReducedMotion()
                + ", motion on " + Motion.isOn(scene.getRoot()));
    }

    // What the host passed of the phone's settings, and whether the image has the locale's formats
    private static void logLocale() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        var now = LocalDateTime.now();
        System.out.println("sampler: locale " + Locale.getDefault() + ", format " + format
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

}
