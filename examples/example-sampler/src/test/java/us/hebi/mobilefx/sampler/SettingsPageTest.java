package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.LicensesPage;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.AndroidMotion;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.controls.SystemBarsPreview.NavigationMode;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Settings tab of the sampler has a row for each setting. A choice sets the property, and every row follows the
 * properties when they change elsewhere.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public class SettingsPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> MobileFx.frameCounterVisibleProperty().set(false));
        FxTestToolkit.resetTheme();
    }

    @Test
    public void choosesEachSettingAndFollowsTheProperties() throws Exception {
        for (MobileOs start : PLATFORMS) {
            MobileOs other = start.isIos() ? MobileOs.ANDROID : MobileOs.IOS;
            var root = startOnSettings(start, Animations.SYSTEM);
            // with the reduced motion of the system, so a menu or a dialog opens and closes at once
            FxTestToolkit.runAndWait(() -> root.getScene().getPreferences().setReducedMotion(true));
            FxTestToolkit.waitForEvents();
            var rows = rows(root);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of("# Appearance", "Platform", "Theme", "Accent", "Material navigation", "# Motion", "Animations", "Material motion",
                        "# Developer", "Frame counter", "Outline slow paths", "Test pages", "# About", "Version", "About", "Open source licenses", "Export pages..."), lines(rows), start.name());
                assertEquals(List.of(text(start), "System", "Default", "Gestures", "System", "Standard"), values(rows), start.name());
            });
            choose(root, rows, "Platform", List.of("iOS", "Material"), text(start), text(other));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(other, MobileTheme.getPlatform(), start + " applied at once");
                assertEquals(MobileTheme.getStylesheet(other), Application.getUserAgentStylesheet(), start.name());
            });
            choose(root, rows, "Theme", List.of("System", "Light", "Dark"), "System", "Dark");
            assertEquals(Appearance.DARK, FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().get()), start.name());
            choose(root, rows, "Accent", List.of("Default", "Orange"), "Default", "Orange");
            assertEquals(SettingsPage.FIELD_ORANGE, FxTestToolkit.runAndWait(() -> MobileTheme.getAccent()), start.name());
            var bars = FxTestToolkit.runAndWait(() -> (SystemBarsPreview) root.lookup(".system-bars-preview"));
            choose(root, rows, "Material navigation", List.of("3-button", "Gestures"), "Gestures", "3-button");
            assertEquals(NavigationMode.THREE_BUTTON, FxTestToolkit.runAndWait(() -> bars.getNavigationMode()), start.name());
            choose(root, rows, "Animations", List.of("System", "Full", "Reduced", "Cross-fade", "Off"), "System", "Off");
            assertEquals(Animations.OFF, FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().get()), start.name());
            choose(root, rows, "Material motion", List.of("Standard", "Expressive", "Classic (Views)"), "Standard", "Expressive");
            assertEquals(AndroidMotion.EXPRESSIVE, FxTestToolkit.runAndWait(() -> MobileTheme.androidMotionProperty().get()), start.name());
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of(text(other), "Dark", "Orange", "3-button", "Off", "Expressive"), values(rows), start + " the values moved");
                var frameCounter = (Switch) row(rows, "Frame counter").getTrailing();
                frameCounter.fire();
                assertTrue(MobileFx.frameCounterVisibleProperty().get(), start.name());
                // from elsewhere, e.g. the smoke hook or the bars' look menu
                MobileFx.frameCounterVisibleProperty().set(false);
                MobileTheme.appearanceProperty().set(Appearance.LIGHT);
                MobileTheme.animationsProperty().set(Animations.FULL);
                MobileTheme.androidMotionProperty().set(AndroidMotion.STANDARD);
                MobileTheme.setAccent(null);
                MobileTheme.setPlatform(start);
                assertFalse(frameCounter.isSelected(), start.name());
                assertEquals(List.of(text(start), "Light", "Default", "3-button", "Full", "Standard"), values(rows), start + " follows the properties");
                root.getScene().getWindow().hide();
            });
        }
    }

    // the navigation row only shows while the sampler draws the Android bar, which includes an iPhone in the Material
    // look
    @Test
    public void showsTheNavigationWhereItsBarIsDrawn() throws Exception {
        var root = startOnSettings(MobileOs.IOS, Animations.OFF);
        var rows = rows(root);
        FxTestToolkit.runAndWait(() -> {
            var bars = (SystemBarsPreview) root.lookup(".system-bars-preview");
            assertTrue(lines(rows).contains("Material navigation"));
            bars.setNavigationBarVisible(false);
            assertFalse(lines(rows).contains("Material navigation"));
            bars.setNavigationBarVisible(true);
            assertEquals("Material navigation", lines(rows).get(4));
            root.getScene().getWindow().hide();
        });
    }

    // the only way out of the sampler in kiosk mode, because no key closes it
    @Test
    public void offersQuitInKioskMode() throws Exception {
        var plain = startOnSettings(MobileOs.IOS, Animations.OFF);
        var plainRows = rows(plain);
        FxTestToolkit.runAndWait(() -> {
            assertFalse(lines(plainRows).contains("Quit"));
            plain.getScene().getWindow().hide();
        });
        System.setProperty("mobilefx.kiosk", "true");
        try {
            var root = startOnSettings(MobileOs.IOS, Animations.OFF);
            var rows = rows(root);
            FxTestToolkit.runAndWait(() -> {
                assertEquals("Quit", lines(rows).getLast());
                root.getScene().getWindow().hide();
            });
        } finally {
            System.clearProperty("mobilefx.kiosk");
        }
    }

    // The developer rows have a note about what they are for. The rows about the app are the version, the description,
    // and the licenses.
    @Test
    public void saysWhatTheTestPagesAndTheAppAre() throws Exception {
        var root = startOnSettings(MobileOs.IOS, Animations.OFF);
        var rows = rows(root);
        FxTestToolkit.runAndWait(() -> {
            var developer = (ListGroup) row(rows, "Test pages").getParent().getParent();
            assertEquals("Tools for checking how the app draws and behaves.",
                    ((Label) developer.getChildren().getLast()).getText());
            assertFalse(row(rows, "Version").getValue().isEmpty());
            row(rows, "About").fireEvent(new ActionEvent());
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var sheet = root.lookup(".bottom-sheet");
            assertTrue(sheet.lookupAll(".label").stream().anyMatch(label -> Sampler.ABOUT.equals(((Label) label).getText())));
            // the versions the test runs on, as numbers without their builds
            var versions = sheet.lookupAll(".label").stream().map(label -> ((Label) label).getText())
                    .filter(text -> text != null && text.startsWith("JavaFX ")).toList();
            assertEquals(1, versions.size(), versions.toString());
            assertTrue(versions.getFirst().matches("JavaFX \\d[^+\\s]*\nJava " + Runtime.version().feature() + "\\.\\d+\\.\\d+"), versions.getFirst());
            row(rows, "Open source licenses").fireEvent(new ActionEvent());
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var licenses = (LicensesPage) ((Shell) root.getContent()).getCurrentPage();
            assertTrue(licenses.getLicenses().stream().noneMatch(license -> license.getName().equals("Android robot")));
            var names = licenses.getLicenses().stream().map(LicensesPage.License::getName).toList();
            int first = names.indexOf("ChartFX");
            assertNotEquals(-1, first, "no ChartFX row in " + names);
            assertEquals(List.of("ChartFX", "Ikonli", "Font Awesome", "ControlsFX", "SLF4J", "lottie4j", "Jackson",
                            "Lottie animations", "HdrHistogram", "androidx.webkit", "AndroidX Media3"),
                    names.subList(first, names.size()));
            String chartFx = licenses.getLicenses().get(first).getText();
            assertTrue(chartFx.contains("GNU LESSER GENERAL PUBLIC LICENSE") && chartFx.contains("GNU GENERAL PUBLIC LICENSE"));
            for (LicensesPage.License license : licenses.getLicenses().subList(first, names.size())) {
                assertFalse(license.getText().isBlank(), license.getName());
            }
            root.getScene().getWindow().hide();
        });
    }

    // The switch restyles the scene while the page of the tab may still be moving from its entrance
    @Test
    public void switchesThePlatformWithMotionOn() throws Exception {
        var errors = new CopyOnWriteArrayList<Throwable>();
        var handler = FxTestToolkit.runAndWait(() -> Thread.currentThread().getUncaughtExceptionHandler());
        FxTestToolkit.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> errors.add(error)));
        try {
            for (MobileOs start : PLATFORMS) {
                MobileOs other = start.isIos() ? MobileOs.ANDROID : MobileOs.IOS;
                var root = startOnSettings(start, Animations.FULL);
                var rows = rows(root);
                choose(root, rows, "Platform", List.of("iOS", "Material"), text(start), text(other));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertEquals(other, MobileTheme.getPlatform(), start.name());
                    assertEquals(MobileTheme.getStylesheet(other), Application.getUserAgentStylesheet(), start.name());
                    assertEquals(List.of(text(other), "System", "Default", "Gestures", "Full", "Standard"), values(rows), start + " in " + other);
                    root.getScene().getWindow().hide();
                });
            }
        } finally {
            FxTestToolkit.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler(handler));
        }
        assertEquals(List.of(), errors);
    }

    // the sampler after a tap on the Settings tab
    private static MobileRoot startOnSettings(MobileOs platform, Animations animations) throws Exception {
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            MobileTheme.appearanceProperty().set(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(animations);
            MobileTheme.androidMotionProperty().set(AndroidMotion.STANDARD);
            MobileTheme.setAccent(null);
        });
        var root = CatalogPageTest.startSampler(393, 852);
        FxTestToolkit.runAndWait(() -> {
            var tab = root.lookup("#tab-settings");
            assertEquals("Settings", tab.getAccessibleText(), platform.name());
            tab.executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertInstanceOf(SettingsPage.class, ((Shell) root.getContent()).getCurrentPage(), platform.name()));
        return root;
    }

    // A tap on the row opens the choices with a check at the current value. This is a menu on iOS, and a dialog with a
    // title on Android. A tap on a choice sets the value and closes the menu or dialog.
    private static void choose(MobileRoot root, VBox rows, String title, List<String> choices, String checked, String choice) throws Exception {
        boolean ios = FxTestToolkit.runAndWait(() -> MobileTheme.getPlatform().isIos());
        String form = ios ? ".scene-menu" : ".scene-dialog";
        FxTestToolkit.runAndWait(() -> row(rows, title).fireEvent(new ActionEvent()));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var shown = root.lookup(form);
            if (!ios) {
                assertEquals(title, ((SceneDialog) shown).getDialogPane().getHeaderText());
            }
            var shownChoices = new ArrayList<String>();
            var checks = new ArrayList<String>();
            for (Node row : shown.lookupAll(ios ? ".menu-item" : ".radio-button")) {
                shownChoices.add((String) row.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                if (Boolean.TRUE.equals(row.queryAccessibleAttribute(AccessibleAttribute.SELECTED))) {
                    checks.add((String) row.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                }
            }
            assertEquals(choices, shownChoices, title);
            assertEquals(List.of(checked), checks, title);
            shown.lookupAll(ios ? ".menu-item" : ".radio-button").stream()
                    .filter(row -> choice.equals(row.queryAccessibleAttribute(AccessibleAttribute.TEXT))).findFirst().orElseThrow()
                    .executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> root.lookup(form) == null));
    }

    private static VBox rows(MobileRoot root) {
        // in the scroll pane, below the large title that the app bar puts above them
        return FxTestToolkit.runAndWait(() -> (VBox) ((Shell) root.getContent()).getCurrentPage().getContent().lookup(".list-group").getParent());
    }

    private static ListItem row(VBox rows, String title) {
        return items(rows).stream().filter(row -> title.equals(row.getTitle())).findFirst().orElseThrow();
    }

    private static List<ListItem> items(VBox rows) {
        return rows.getChildren().stream().filter(ListGroup.class::isInstance).flatMap(group -> ((ListGroup) group).getRows().stream())
                .filter(ListItem.class::isInstance).map(ListItem.class::cast).toList();
    }

    // the header of a group after a #, and the title of a row
    private static List<String> lines(VBox rows) {
        var lines = new ArrayList<String>();
        for (Node node : rows.getChildren()) {
            if (node instanceof ListGroup group) {
                lines.add("# " + group.getHeader());
                for (Node row : group.getRows()) {
                    if (row instanceof ListItem item) {
                        lines.add(item.getTitle());
                    }
                }
            }
        }
        return lines;
    }

    // the value of the Platform row
    private static String text(MobileOs platform) {
        return platform.isIos() ? "iOS" : "Material";
    }

    // the value at the end of each row that opens a choice
    private static List<String> values(VBox rows) {
        var values = new ArrayList<String>();
        for (ListItem row : items(rows)) {
            if (row.getOnAction() != null && !row.getValue().isEmpty()) {
                values.add(row.getValue());
            }
        }
        return values;
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
