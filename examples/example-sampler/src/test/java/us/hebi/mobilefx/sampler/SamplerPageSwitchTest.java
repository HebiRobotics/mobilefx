package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SystemBarsPreview;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * No page of the sampler leaves an overlay on the root, and a dialog on the root closes when the next page shows. The
 * look sheet from the bar of a page sets the platform, the appearance, the accent, and the text size, and follows them
 * while it shows.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SamplerPageSwitchTest {

    @BeforeAll
    public static void start() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> {
            // as HostApplication starts it on the desktop
            var root = new MobileRoot();
            stage = new Stage();
            stage.setScene(new Scene(root, 420, 900));
            // without the saved appearance of the app, which would write the settings of the desktop
            new Sampler(MobileOs.current()).start(root);
            stage.show();
        });
        FxTestToolkit.waitForEvents();
        // the root page of the Components tab, with the catalog beside or below the page
        split = CatalogPageTest.components((MobileRoot) stage.getScene().getRoot());
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> stage.hide());
        FxTestToolkit.resetTheme();
    }

    @Test
    public void noPageShowsOnTheSamplersRoot() {
        var pages = Samples.getAll().stream().filter(page -> !page.isDemo()).toList();
        var frame = FxTestToolkit.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (int i = 0; i <= pages.size(); i++) {
            var page = pages.get(i % pages.size()).getName();
            open(page);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertSame(frame, stage.getScene().lookup(".mobile-root"), page + " in the sampler's frame");
                // the layers of the frame above its content
                assertEquals(List.of(), overlays(frame), page + " and the page before it");
            });
        }
    }

    @Test
    public void theNextPageClosesADialogOnTheSamplersRoot() throws Exception {
        var frame = FxTestToolkit.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (String button : new String[]{"Open a dialog", "Open an alert"}) {
            open("Dialogs and snackbars");
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                        .filter(onPage -> button.equals(onPage.getText())).findFirst().orElseThrow().fire();
                assertEquals(0, dialogs(), button + " without a window");
                assertEquals(1, overlays(frame).size(), button + " over the page");
                open("Buttons");
            });
            // the dialog closes with an animation
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> overlays(frame).isEmpty()));
        }
    }

    // the segments of the look sheet set the platform, appearance, and accent, and follow the theme while the sheet
    // shows
    @Test
    public void theLookSheetSetsAndFollowsThePlatformTheAppearanceAndTheAccent() {
        FxTestToolkit.runAndWait(() -> {
            var actions = Sampler.createDetailPage(Samples.getAll().get(0)).getTopAppBar().getActions();
            assertEquals(1, actions.size(), actions.toString());
            var look = (IconButton) actions.getFirst();
            assertTrue(look.getStyleClass().contains(AppearanceButton.STYLE_CLASS));
            try {
                MobileTheme.setPlatform(MobileOs.IOS);
                MobileTheme.setAppearance(Appearance.SYSTEM);
                MobileTheme.setAccent(null);
                var sheet = AppearanceButton.createSheet();
                var segments = segments(sheet);
                assertEquals(List.of(List.of("iOS", "Material"), List.of("System", "Light", "Dark"), List.of("Default", "Orange")),
                        segments.stream().map(control -> control.getSegments().stream().map(ToggleButton::getText).toList()).toList());
                assertEquals(List.of(0, 0, 0), selected(segments));
                segments.get(0).setSelectedIndex(1);
                segments.get(1).setSelectedIndex(2);
                segments.get(2).setSelectedIndex(1);
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
                assertEquals(Appearance.DARK, MobileTheme.getAppearance());
                assertEquals(SettingsPage.FIELD_ORANGE, MobileTheme.getAccent());
                MobileTheme.setPlatform(MobileOs.IOS);
                MobileTheme.setAppearance(Appearance.LIGHT);
                MobileTheme.setAccent(null);
                assertEquals(List.of(0, 1, 0), selected(segments));
                // once it hid, the theme reaches it no more
                sheet.getOnHidden().run();
                MobileTheme.setAppearance(Appearance.DARK);
                assertEquals(List.of(0, 1, 0), selected(segments));
            } finally {
                MobileTheme.setPlatform(MobileOs.IOS);
                MobileTheme.setAppearance(Appearance.SYSTEM);
                MobileTheme.setAccent(null);
            }
        });
    }

    // A step is kept when the platform changes, and uses the size of the new platform. System uses the size of the
    // system.
    @Test
    public void theLookSheetSetsTheTextSizeOnEitherPlatform() {
        FxTestToolkit.runAndWait(() -> {
            try {
                MobileTheme.setPlatform(MobileOs.IOS);
                var sheet = AppearanceButton.createSheet();
                var slider = (Slider) sheet.lookup(".slider");
                slider.setValue(slider.getMax());
                assertEquals(TextSize.LARGEST, TextSize.selectedProperty().get());
                assertEquals(53, buttonFontSize());
                assertTrue(texts(sheet).contains("AX5"), texts(sheet).toString());
                segments(sheet).getFirst().setSelectedIndex(1);
                assertEquals(26, buttonFontSize());
                assertTrue(texts(sheet).contains("200 %"), texts(sheet).toString());
                slider.setValue(0);
                assertTrue(texts(sheet).contains("System"), texts(sheet).toString());
                assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), Application.getUserAgentStylesheet());
                TextSize.selectedProperty().set(TextSize.LARGE);
                assertEquals(TextSize.LARGE.ordinal(), slider.getValue());
            } finally {
                TextSize.selectedProperty().set(TextSize.SYSTEM);
                SystemServices.setSystemFontScale(null);
                MobileTheme.setPlatform(MobileOs.IOS);
            }
        });
    }

    // the font size of a stock button in the current theme
    private static double buttonFontSize() {
        var button = new Button("Button");
        new Scene(new StackPane(button));
        button.applyCss();
        return button.getFont().getSize();
    }

    private static List<SegmentedControl> segments(BottomSheet sheet) {
        return sheet.lookupAll(".segmented-control").stream().map(SegmentedControl.class::cast).toList();
    }

    private static List<Integer> selected(List<SegmentedControl> segments) {
        return segments.stream().map(SegmentedControl::getSelectedIndex).toList();
    }

    private static List<String> texts(BottomSheet sheet) {
        return sheet.lookupAll(".label").stream().map(label -> ((Label) label).getText()).toList();
    }

    // a check under Settings, a component on its tab
    private static void open(String name) {
        var root = (MobileRoot) stage.getScene().getRoot();
        if (Samples.getAll().stream().anyMatch(page -> page.getName().equals(name) && page.getGroup().equals(Samples.CHECKS))) {
            CatalogPageTest.openCheck(root, name);
            return;
        }
        FxTestToolkit.runAndWait(() -> {
            if (!((Shell) root.getContent()).getSelectedTab().getText().equals("Components")) {
                root.lookup("#tab-components").executeAccessibleAction(AccessibleAction.FIRE);
            }
        });
        CatalogPageTest.open(split, name);
    }

    // what shows on the layers above the content of the frame
    private static List<Node> overlays(MobileRoot frame) {
        return frame.getChildrenUnmodifiable().stream().skip(1)
                .flatMap(layer -> ((Parent) layer).getChildrenUnmodifiable().stream())
                .filter(node -> !(node instanceof SystemBarsPreview)).toList();
    }

    // the number of open windows that belong to the window of the sampler
    private static long dialogs() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof Stage owned && owned.getOwner() == stage && owned.isShowing()).count();
    }

    private static Stage stage;
    private static ListDetailPage split;

}
