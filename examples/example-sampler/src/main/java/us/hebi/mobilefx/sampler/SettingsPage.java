package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.LicensesPage;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.AndroidMotion;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.controls.SystemBarsPreview.NavigationMode;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;
import us.hebi.mobilefx.testing.SlowPathOutlines;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The sampler's settings as a phone's settings screen:
 * <ul>
 * <li>the look and the motion, as values that open their platform's choice,
 * <li>the host's frame counter and the slow path outlines ({@link SlowPathOutlines}),
 * <li>in dev mode the test pages opened by the tests and the device scripts,
 * <li>and the app's version and what it is, with its open source licenses and the export of the pages and of this one
 * ({@link SamplerExport}).
 * </ul>
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class SettingsPage extends Page {

    SettingsPage(List<SamplerPage> checks, Shell.Tab showcase, Shell.Tab components, BooleanProperty slowPaths,
            ObjectProperty<NavigationMode> navigation, SystemBarsPreview bars, boolean dev) {
        super("Settings");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var developer = new ListGroup("Developer", createFrameCounterRow(), ListItem.toggle("Outline slow paths", slowPaths));
        if (dev) {
            developer.getRows().add(createChecksRow(checks));
        }
        developer.setFooter("Tools for checking how the app draws and behaves.");
        var appearance = new ListGroup("Appearance",
                createChoicesRow("Platform", MobileTheme.platformProperty(), List.of(MobileOs.IOS, MobileOs.ANDROID), "iOS", "Material"),
                createChoicesRow("Theme", MobileTheme.appearanceProperty(),
                        List.of(Appearance.SYSTEM, Appearance.LIGHT, Appearance.DARK), "System", "Light", "Dark"),
                createChoicesRow("Accent", MobileTheme.accentProperty(), Arrays.asList(null, FIELD_ORANGE), "Default", "Orange"));
        // Only shown while the sampler draws the navigation bar of Android. This is the case on the desktop, and on an
        // iPhone with the Material look.
        var mode = createChoicesRow("Material navigation", navigation,
                List.of(NavigationMode.THREE_BUTTON, NavigationMode.GESTURE), "3-button", "Gestures");
        InvalidationListener drawn = obs -> {
            appearance.getRows().remove(mode);
            if (bars.isNavigationBarVisible()) {
                appearance.getRows().add(mode);
            }
        };
        bars.navigationBarVisibleProperty().addListener(drawn);
        drawn.invalidated(null);
        var aboutGroup = new ListGroup("About", createVersionRow(), createAboutRow(), createLicensesRow(),
                createExportRow(showcase, components, slowPaths, bars, dev));
        if (Boolean.getBoolean("mobilefx.kiosk")) {
            aboutGroup.getRows().add(ListItem.disclosure("Quit", Platform::exit));
        }
        rows = new VBox(
                appearance,
                new ListGroup("Motion",
                        createChoicesRow("Animations", MobileTheme.animationsProperty(), List.of(Animations.SYSTEM,
                                Animations.FULL, Animations.REDUCED, Animations.CROSS_FADE, Animations.OFF), "System", "Full", "Reduced", "Cross-fade", "Off"),
                        createChoicesRow("Material motion", MobileTheme.androidMotionProperty(),
                                List.of(AndroidMotion.STANDARD, AndroidMotion.EXPRESSIVE, AndroidMotion.VIEWS), "Standard", "Expressive", "Classic (Views)")),
                developer,
                aboutGroup);
        setContent(Page.createGroupedScrollPane(rows));
    }

    // the whole page for the export, which the scroll would cut to what shows
    VBox getRows() {
        return rows;
    }

    // the texts have the same order as the values
    private static <T> ListItem createChoicesRow(String title, ObjectProperty<T> property, List<T> values, String... texts) {
        return ListItem.choice(title, values, value -> texts[values.indexOf(value)], property);
    }

    private static ListItem createFrameCounterRow() {
        return ListItem.toggle("Frame counter", MobileFx.frameCounterVisibleProperty());
    }

    // the test pages in a catalog of their own, pushed on the tab. Its rows push their pages.
    private ListItem createChecksRow(List<SamplerPage> pages) {
        return ListItem.disclosure("Test pages", () -> {
            var catalog = new CatalogPage("Test pages", pages);
            catalog.setOnOpen(sample -> getShell().push(Sampler.createDetailPage(sample)));
            getShell().push(catalog);
        });
    }

    // the store build's version and build number, none on the desktop outside a jar
    private static ListItem createVersionRow() {
        var row = new ListItem();
        row.setTitle("Version");
        row.setValue(getVersionText());
        return row;
    }

    private static String getVersionText() {
        return MobilePlatform.getAppVersion()
                .map(version -> MobilePlatform.getAppBuild().map(build -> version + " (" + build + ")").orElse(version))
                .orElse("Development build");
    }

    private ListItem createAboutRow() {
        return ListItem.disclosure("About", () -> new BottomSheet("About").addMessage(Sampler.ABOUT).addMessage(getRuntimeVersions()).show(getContent()));
    }

    // the versions of JavaFX and Java that the app runs on, with Java as feature.interim.update
    static String getRuntimeVersions() {
        var lines = new ArrayList<String>();
        String javaFx = System.getProperty("javafx.runtime.version");
        if (javaFx != null) {
            lines.add("JavaFX " + removeBuild(javaFx));
        }
        var java = Runtime.version();
        lines.add("Java " + java.feature() + "." + java.interim() + "." + java.update());
        return String.join("\n", lines);
    }

    private static String removeBuild(String version) {
        int build = version.indexOf('+');
        return build < 0 ? version : version.substring(0, build);
    }

    // the library's licenses, then the sampler's
    private ListItem createLicensesRow() {
        return ListItem.disclosure("Open source licenses", () -> {
            var page = new LicensesPage("MobileFX Sampler", getVersionText(), "© 2026 HEBI Robotics");
            page.getLicenses().addAll(SamplerLicenses.getAll());
            getShell().push(page);
        });
    }

    private ListItem createExportRow(Shell.Tab showcase, Shell.Tab components, BooleanProperty slowPaths,
            SystemBarsPreview bars, boolean dev) {
        return ListItem.disclosure("Export pages...",
                () -> SamplerExport.showSheet(getContent(), showcase, components, slowPaths, bars, dev));
    }

    private final VBox rows;

    // HEBI's brand color
    static final Color FIELD_ORANGE = Color.web("#E96E38");

}
