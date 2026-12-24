package us.hebi.mobilefx.sampler;

import javafx.animation.Interpolator;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.OneTimeCodeField;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.media.MediaView;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's catalog: the demos and patterns on the Showcase, a section per group over a row per page on Components,
 * a search that keeps the matching rows under their sections, a tap that shows the page or pattern, a demo that opens
 * full screen from its page or card, and the checks in a catalog of their own under Settings
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public class CatalogPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
        FxTestToolkit.resetTheme();
    }

    @Test
    public void aSectionPerGroupOverItsPages() {
        FxTestToolkit.runAndWait(() -> {
            var expected = new ArrayList<String>();
            String group = null;
            for (SamplerPage page : Samples.getAll()) {
                if (!page.getGroup().equals(group)) {
                    group = page.getGroup();
                    expected.add("# " + group);
                }
                expected.add(page.getName() + " - " + page.getDescription());
            }
            var catalog = new CatalogPage("Components", Samples.getAll());
            // skinned, so its scroll pane holds the rows
            new Scene(new StackPane(catalog.getContent())).getRoot().applyCss();
            assertEquals(expected, lines(rows(catalog)));
        });
    }

    @Test
    public void searchKeepsTheMatchesUnderTheirSections() {
        FxTestToolkit.runAndWait(() -> {
            var catalog = new CatalogPage("Components", Samples.getAll());
            var matches = (VBox) ((ScrollPane) catalog.search.getResults()).getContent();
            catalog.search.setText("DRAWER");
            assertEquals(List.of("# Demos", "Adaptive Navigation - Phone tabs, tablet rail, sidebar & drawer"),
                    lines(matches), "by name");
            catalog.search.setText("segments");
            assertEquals(List.of("# Controls", "Selection - Checkboxes, switches, segments & chips"), lines(matches), "by what it shows");
            catalog.search.setText("RangeSlider");
            assertEquals(List.of("# Controls", "Sliders and joysticks - Sliders, range slider, joysticks"), lines(matches),
                    "by the class name without the space");
            catalog.search.setText("EmptyState");
            assertEquals(List.of("# Lists and content", "Progress and empty states - Progress, skeletons, empty states"),
                    lines(matches), "by the class name of a sample");
            catalog.search.setText("nothing like this");
            assertEquals(List.of(), lines(matches));
            assertInstanceOf(EmptyState.class, matches.getChildren().getFirst(), "none");
        });
    }

    // back collapses the search and keeps its query, as Compose's SearchBar, and the page's list keeps the filter (S20)
    @Test
    public void backKeepsTheQueryAndItsFilter() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (CatalogPage) components(root).getList();
        FxTestToolkit.runAndWait(() -> {
            catalog.search.setExpanded(true);
            catalog.search.setText("snackbar");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(new Sampler().back(root));
            assertFalse(catalog.search.isExpanded());
            assertEquals("snackbar", catalog.search.getText());
            assertEquals(List.of("# Navigation and overlays", "Dialogs and snackbars - Dialogs, sheets, menus, tooltips, snackbars"),
                    lines(rows(catalog)));
            catalog.search.setText("");
            assertEquals(COMPONENTS.size(), items(rows(catalog)).size(), "all again once it is cleared");
        });
    }

    // A tap on a result ends the search and pushes the page, the field's handles and selection go with the search's
    // focus at once, as Compose's and UIKit's do, and stay gone while the view leaves: JavaFX gave a focus that left
    // with the view's results to the scene's first control, the bar's field, which selected all its text (Android 16)
    @FxTest
    public void aTappedResultTakesTheSelectionAlong() throws Exception {
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                MobileTheme.setPlatform(platform);
                var root = startSampler(393, 852);
                var catalog = (CatalogPage) components(root).getList();
                var editor = catalog.search.getEditor();
                catalog.search.setExpanded(true);
                FxTestToolkit.waitForIdle();
                editor.requestFocus();
                editor.replaceSelection("button");
                editor.selectRange(0, 3);
                FxTestToolkit.waitForEvents();
                assertEquals(2, visibleHandles(root), platform + " the selection's handles");
                var row = items((VBox) ((ScrollPane) catalog.search.getResults()).getContent()).getFirst();
                var at = Nodes.getSceneBounds(row);
                FakeTouch.tap(root.getScene(), at.getCenterX(), at.getCenterY());
                assertFalse(catalog.search.isExpanded(), platform.toString());
                var shell = (Shell) root.getContent();
                for (int frame = 0; frame < 90; frame++) {
                    FxTestToolkit.advance(Duration.millis(1));
                    assertFalse(editor.isFocused(), platform + " frame " + frame);
                    assertEquals(0, visibleHandles(root), platform + " frame " + frame);
                    assertFalse(editor.lookup(".selection-highlight").isVisible(), platform + " frame " + frame);
                }
                assertEquals(row.getTitle(), shell.getCurrentPage().getTopAppBar().getTitle(), platform + " pushed");
            }
        } finally {
            MobileTheme.setPlatform(MobileOs.IOS);
        }
    }

    // iOS's search moves the page up with its field and leaves its bottom where it was, on the keyboard or at the
    // screen's end: the page had ended that far above them over the root's background (Android 16, the iOS look)
    @FxTest
    public void iosSearchKeepsThePageDownToTheKeyboard() throws Exception {
        try {
            MobileTheme.setPlatform(MobileOs.IOS);
            SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(24, 0, 48, 0)));
            var root = startSampler(360, 800);
            var catalog = (CatalogPage) components(root).getList();
            var shell = (Shell) root.getContent();
            var page = shell.lookupAll(".page").stream().filter(Node::isVisible).findFirst().orElseThrow();
            double bottom = bottom(page);
            catalog.search.setExpanded(true);
            FxTestToolkit.waitForIdle();
            assertTrue(page.getTranslateY() < -50, "up with the field " + page.getTranslateY());
            assertEquals(bottom, bottom(page), 0.5, "at the screen's end");
            root.setKeyboardOverlap(342, Duration.millis(200), Interpolator.LINEAR);
            FxTestToolkit.waitForIdle();
            assertEquals(800 - 342, bottom(page), 0.5, "on the keyboard");
            root.setKeyboardOverlap(0, Duration.millis(200), Interpolator.LINEAR);
            catalog.search.setExpanded(false);
            FxTestToolkit.waitForIdle();
            assertEquals(0, page.getTranslateY());
            assertEquals(bottom, bottom(page), 0.5, "back");
        } finally {
            SystemServices.setSystemSafeArea(null);
        }
    }

    private static double bottom(Node node) {
        return Nodes.getSceneBounds(node).getMaxY();
    }

    // iOS Settings' rounded square, Material's circle, switched with the platform, and the same in the search results
    @Test
    public void everyRowLeadsWithItsTileInThePlatformsLook() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (CatalogPage) components(root).getList();
        try {
            FxTestToolkit.runAndWait(() -> {
                var rows = items(rows(catalog));
                rows.forEach(row -> assertTrue(row.getLeading().getStyleClass().contains("catalog-icon"), row.getTitle()));
                assertEquals(29, ((Region) rows.getFirst().getLeading()).getWidth(), "iOS");
                MobileTheme.setPlatform(MobileOs.ANDROID);
                root.applyCss();
                root.layout();
                assertEquals(40, ((Region) rows.getFirst().getLeading()).getWidth(), "Android");
                catalog.search.setText("sheet");
                var matches = items((VBox) ((ScrollPane) catalog.search.getResults()).getContent());
                assertFalse(matches.isEmpty());
                matches.forEach(row -> assertTrue(row.getLeading().getStyleClass().contains("catalog-icon"), row.getTitle()));
            });
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // one menu for the platform and the appearance in the catalog's bar, beside Android's search bar, in place of the
    // segments that sat in the bar's center on iOS and in a row below the search bar on Android; the platform's
    // segments are in the scroll now
    @Test
    public void theCatalogsBarHasTheLookMenu() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (CatalogPage) components(root).getList();
        try {
            FxTestToolkit.runAndWait(() -> {
                var bar = catalog.getTopAppBar();
                for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                    MobileTheme.setPlatform(platform);
                    var look = (IconButton) bar.getActions().getLast();
                    assertTrue(look.getStyleClass().contains(AppearanceButton.STYLE_CLASS), platform.toString());
                    assertNull(bar.getTitleGraphic(), platform.toString());
                    assertNull(bar.lookup(".segmented-control"), platform.toString());
                }
                MobileTheme.setPlatform(MobileOs.IOS);
                lookPlatform(1);
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
            });
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the first tab: a large title without a search, the highlight demos as cards, the other demos as rows under
    // App Screens and Platform & Navigation and what the app is below them, on both platforms
    @Test
    public void theShowcaseHasTheCardsAndTheScreens() throws Exception {
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
                var showcase = showcase(startSampler(393, 852));
                FxTestToolkit.runAndWait(() -> {
                    var bar = showcase.getTopAppBar();
                    assertEquals("MobileFX", bar.getTitle(), platform.toString());
                    assertEquals(TopAppBar.TitleSize.LARGE, bar.getTitleSize(), platform.toString());
                    assertNull(bar.getSearch(), platform.toString());
                    assertEquals(List.of("Live Charts", "3D Viewer", "Native Maps", "Native Camera"),
                            showcase.getContent().lookupAll(".card").stream().map(CatalogPageTest::cardName).toList());
                    assertEquals(List.of("Demos", "App Screens", "Platform & Navigation"), showcase.getContent().lookupAll(".app-section-title")
                            .stream().map(title -> ((Label) title).getText()).toList());
                    var groups = showcase.getTop().getChildren().stream().filter(ListGroup.class::isInstance)
                            .map(ListGroup.class::cast).toList();
                    assertEquals(2, groups.size());
                    assertEquals(List.of("Onboarding", "Chat", "Robot Teleop", "Alerts Inbox", "Photos & Video",
                            "Product Catalog", "Sign-in Flow", "Loading & Offline", "Lottie Animations"), titles(groups.get(0)));
                    assertEquals(List.of("Platform Services", "Hybrid Web View", "Adaptive Navigation"), titles(groups.get(1)));
                    assertEquals(Sampler.ABOUT, groups.get(1).getFooter());
                });
            }
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the second tab: the pages that are neither demos nor checks under their groups, below a search
    @Test
    public void theComponentsTabListsTheRest() throws Exception {
        var catalog = (CatalogPage) components(startSampler(393, 852)).getList();
        FxTestToolkit.runAndWait(() -> {
            assertEquals("Components", catalog.getTopAppBar().getTitle());
            assertEquals("Search components", catalog.search.getPromptText());
            assertSame(catalog.search, catalog.getTopAppBar().getSearch());
            assertEquals(List.of(Samples.CONTROLS, Samples.CONTENT, Samples.NAVIGATION, Samples.STYLES),
                    rows(catalog).getChildren().stream().map(group -> ((ListGroup) group).getHeader()).toList());
            assertEquals(COMPONENTS.stream().map(SamplerPage::getName).toList(), items(rows(catalog)).stream().map(ListItem::getTitle).toList());
        });
    }

    // the cards' drawings kept two columns of cards 386 dp wide on the S20's 360 dp, past the screen's edge (S20)
    @Test
    public void theShowcaseFitsA360dpPhone() throws Exception {
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
                var showcase = showcase(startSampler(360, 800));
                FxTestToolkit.runAndWait(() -> {
                    var scroll = (ScrollPane) showcase.getContent();
                    double viewport = scroll.getViewportBounds().getWidth();
                    assertTrue(((Region) scroll.getContent()).getWidth() <= viewport, platform + " " + viewport);
                    for (var card : showcase.getContent().lookupAll(".card")) {
                        var at = Nodes.getSceneBounds(card);
                        assertTrue(at.getMinX() >= 0 && at.getMaxX() <= 360, platform + " " + cardName(card) + " at " + at);
                    }
                });
            }
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the segments below the bar pick the platform and follow it when the look sheet picks one, Android's as Material
    // (App Store guideline 2.3.10)
    @Test
    public void theSegmentsSwitchThePlatformBothWays() throws Exception {
        var showcase = showcase(startSampler(393, 852));
        try {
            FxTestToolkit.runAndWait(() -> {
                var segments = (SegmentedControl) showcase.getContent().lookup(".segmented-control");
                assertEquals(List.of("iOS", "Material"), segments.getSegments().stream().map(ToggleButton::getText).toList());
                assertEquals(0, segments.getSelectedIndex(), "iOS to start with");
                segments.getSegments().get(1).fire();
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
                assertEquals(1, segments.getSelectedIndex());
                lookPlatform(0);
                assertEquals(MobileOs.IOS, MobileTheme.getPlatform());
                assertEquals(0, segments.getSelectedIndex(), "followed the look sheet");
                assertTrue(segments.getSegments().get(0).isSelected());
            });
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the platform's segment of a look sheet picked, its listeners gone after
    private static void lookPlatform(int index) {
        var sheet = AppearanceButton.createSheet();
        ((SegmentedControl) sheet.lookup(".segmented-control")).setSelectedIndex(index);
        sheet.getOnHidden().run();
    }

    // the catalog's first screen in the four themes, to look at
    @Test
    public void writesSnapshots() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"))) {
            snapshots.setScale(1);
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var root = startSampler(393, 1300);
                    FxTestToolkit.runAndWait(() -> snapshots.write("catalog-" + platform.name().toLowerCase(Locale.ROOT) + "-"
                            + scheme.name().toLowerCase(Locale.ROOT), root));
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static List<String> titles(ListGroup group) {
        return group.getRows().stream().map(row -> ((ListItem) row).getTitle()).toList();
    }

    private static String cardName(Node card) {
        return ((Label) card.lookup(".app-card > .label")).getText();
    }

    @Test
    public void aTapShowsThePageAndBackLeavesIt() throws Exception {
        var root = startSampler(393, 852);
        var split = components(root);
        var shell = (Shell) root.getContent();
        open(split, "Buttons");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(split.getDetail(), shell.getCurrentPage(), "pushed on a phone");
            assertEquals("Buttons", shell.getCurrentPage().getTopAppBar().getTitle());
            assertTrue(new Sampler().back(root));
            assertSame(split, shell.getCurrentPage(), "back at the catalog");
            assertTrue(new Sampler().back(root));
            assertEquals("Showcase", shell.getSelectedTab().getText(), "then on the first tab");
            assertFalse(new Sampler().back(root), "the app leaves");
        });
    }

    // a demo opens full screen from its row, back pops inside it, then closes it over the catalog
    @FxTest
    public void backPopsInsideTheDemoThenClosesIt() throws Exception {
        var root = startSampler(393, 852);
        var shell = (Shell) root.getContent();
        var showcase = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(showcase, "Adaptive Navigation");
        var demo = openDemo(root);
        var demoRoot = FxTestToolkit.runAndWait(demo::getCurrentPage);
        FxTestToolkit.runAndWait(() -> {
            assertNotNull(demoRoot.getTopAppBar().lookup(".close-button"), "a way out on iOS");
            assertNotNull(demoRoot.getTopAppBar().lookup(".info-button"), "the intro");
            assertNotNull(demoRoot.getTopAppBar().lookup("." + AppearanceButton.STYLE_CLASS), "the look");
            demo.push(new Page("Pushed", new Label()));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(new Sampler().back(root));
            assertSame(demoRoot, demo.getCurrentPage(), "the demo's page went");
            assertTrue(root.isFullScreenShowing(), "the demo stays");
            assertTrue(new Sampler().back(root));
            assertFalse(root.isFullScreenShowing(), "then it closes");
            assertSame(showcase, shell.getCurrentPage(), "over the catalog");
        });
        FxTestToolkit.waitFor(Duration.seconds(1));
        FxTestToolkit.runAndWait(() -> assertNull(root.lookup(".full-screen-cover"), "gone after its exit"));
    }

    // a pattern beside the Showcase on a tablet, in place of Onboarding, with the look and its intro in its bar
    @Test
    public void aTabletShowsAPatternBesideTheShowcase() throws Exception {
        var root = startSampler(1180, 820);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        FxTestToolkit.runAndWait(() -> {
            assertNull(split.getDetail());
            assertNotNull(root.lookup(".onboarding"), "Onboarding until one is picked");
        });
        open(split, "Product Catalog");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(split, shell.getCurrentPage(), "not pushed");
            assertFalse(root.isFullScreenShowing(), "no demo");
            var bar = split.getDetail().getTopAppBar();
            assertEquals("Product Catalog", bar.getTitle());
            assertNull(bar.getNavigationIcon(), "no back beside the list");
            assertTrue(bar.getActions().getFirst().getStyleClass().contains(AppearanceButton.STYLE_CLASS), "the look");
            bar.getActions().getLast().executeAccessibleAction(AccessibleAction.FIRE);
            assertTrue(texts(root.lookupAll(".bottom-sheet")).contains("Frame counter"), "the intro");
        });
    }

    // Onboarding beside the Showcase from the start, with one palette button, ends pointing to the list and replays
    @Test
    public void onboardingBesideTheShowcaseEndsPointingToIt() throws Exception {
        var root = startSampler(1180, 820);
        var shell = (Shell) root.getContent();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(1, root.lookupAll("." + AppearanceButton.STYLE_CLASS).stream().filter(Node::isVisible).count(), "one palette");
            ((Button) root.lookup(".onboarding-top > .button")).fire();
        });
        FxTestToolkit.waitForEvents();
        var end = FxTestToolkit.runAndWait(() -> {
            assertTrue(shell.getCurrentPage() instanceof ListDetailPage, "beside the list");
            return (EmptyState) root.lookupAll(".empty-state").stream().filter(empty -> empty.isVisible()
                    && "Pick a demo".equals(((EmptyState) empty).getTitle())).findFirst().orElseThrow();
        });
        FxTestToolkit.runAndWait(() -> ((Button) end.getAction()).fire());
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertNull(end.getScene(), "the end went");
            assertNotNull(root.lookup(".onboarding-top > .button"), "the slides again");
        });
    }

    // Onboarding pushed on a phone goes back to the Showcase at its end
    @FxTest
    public void onboardingOnAPhoneEndsBackAtTheShowcase() throws Exception {
        var phone = startSampler(393, 852);
        var phoneShell = (Shell) phone.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) phoneShell.getCurrentPage());
        open(split, "Onboarding");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertNotSame(split, phoneShell.getCurrentPage(), "pushed");
            ((Button) phone.lookup(".onboarding-top > .button")).fire();
        });
        FxTestToolkit.waitFor(Duration.seconds(1));
        FxTestToolkit.runAndWait(() -> assertSame(split, phoneShell.getCurrentPage(), "back at the Showcase"));
    }

    // the list's palette button showed beside the detail's on a tablet
    @FxTest
    public void onePaletteButtonShowsTiledAndCollapsed() throws Exception {
        for (double[] size : new double[][]{{1180, 820}, {393, 852}}) {
            var root = startSampler(size[0], size[1]);
            String what = size[0] + " x " + size[1];
            var showcase = FxTestToolkit.runAndWait(() -> (ListDetailPage) ((Shell) root.getContent()).getCurrentPage());
            assertEquals(1, FxTestToolkit.runAndWait(() -> paletteButtons(root)), what + " beside the placeholder");
            open(showcase, "Product Catalog");
            FxTestToolkit.waitForIdle();
            assertEquals(1, FxTestToolkit.runAndWait(() -> paletteButtons(root)), what + " with a pattern");
            var components = components(root);
            assertEquals(1, FxTestToolkit.runAndWait(() -> paletteButtons(root)), what + " beside the components' placeholder");
            open(components, "Buttons");
            FxTestToolkit.waitForIdle();
            assertEquals(1, FxTestToolkit.runAndWait(() -> paletteButtons(root)), what + " with a component");
        }
    }

    // what a pattern beside the list pushes stays in its pane, and back or the flow's end is the pattern beside the
    // list again: Sign-in's code and welcome, an alert
    @Test
    public void aPatternsPushFromThePaneComesBackToIt() throws Exception {
        var root = startSampler(1180, 820);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(split, "Sign-in Flow");
        FxTestToolkit.waitForEvents();
        var email = FxTestToolkit.runAndWait(split::getDetail);
        FxTestToolkit.runAndWait(() -> {
            email.getContent().lookup(".accent").executeAccessibleAction(AccessibleAction.FIRE);
            assertSame(split, shell.getCurrentPage(), "pushed in the pane");
            assertNull(email.getContent().getScene(), "the code in the email's place");
            ((OneTimeCodeField) shell.lookup(".one-time-code-field")).getEditor().setText("000000");
            assertNull(shell.lookup(".one-time-code-field"), "the welcome in the code's place");
            assertSame(split, shell.getCurrentPage());
            shell.lookup(".empty-state .button").executeAccessibleAction(AccessibleAction.FIRE);
            assertSame(split, shell.getCurrentPage(), "Start over");
            assertSame(email, split.getDetail(), "the first step beside the list");
            assertNotNull(email.getContent().getScene());
        });
        open(split, "Alerts Inbox");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var alerts = split.getDetail();
            alerts.getContent().lookup(".list-item").fireEvent(new ActionEvent());
            assertSame(split, shell.getCurrentPage(), "the alert in the pane");
            assertNull(alerts.getContent().getScene());
            assertTrue(new Sampler().back(root));
            assertSame(split, shell.getCurrentPage());
            assertSame(alerts, split.getDetail(), "the list of alerts beside the Showcase");
            assertNotNull(alerts.getContent().getScene());
        });
    }

    // on a phone a pattern is pushed on the Showcase as a component's page is on Components, and what it pushes above
    // it
    @Test
    public void aPhonePushesAPatternOnTheShowcase() throws Exception {
        var root = startSampler(393, 852);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(split, "Alerts Inbox");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var alerts = shell.getCurrentPage();
            assertSame(split.getDetail(), alerts, "pushed");
            assertEquals("Alerts Inbox", alerts.getTopAppBar().getTitle());
            assertNotNull(alerts.getTopAppBar().getNavigationIcon(), "with a back");
            assertFalse(alerts.isTabBarVisible());
            assertFalse(root.isFullScreenShowing(), "no demo");
            alerts.getContent().lookup(".list-item").fireEvent(new ActionEvent());
            assertEquals("Tready", shell.getCurrentPage().getTopAppBar().getTitle(), "the alert above it");
            assertFalse(shell.getCurrentPage().isTabBarVisible());
            assertTrue(new Sampler().back(root));
            assertSame(alerts, shell.getCurrentPage());
            assertTrue(new Sampler().back(root));
            assertSame(split, shell.getCurrentPage(), "back at the Showcase");
        });
    }

    // a pattern beside the Showcase on a tablet: Chat, then Photos & Video, whose video is pushed in its pane, keeps
    // its player over a tab switch and closes it on back to the poster over the gallery beside the list
    @Test
    public void aTabletShowsChatAndPhotosBesideTheShowcase() throws Exception {
        var root = startSampler(1180, 820);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(split, "Chat");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(split, shell.getCurrentPage(), "not pushed");
            assertFalse(root.isFullScreenShowing(), "no demo");
            assertEquals("Chat", split.getDetail().getTopAppBar().getTitle());
            assertNull(split.getDetail().getTopAppBar().getNavigationIcon(), "no back beside the list");
            assertNotNull(split.getList().getContent().getScene(), "beside the list");
        });
        open(split, "Photos & Video");
        FxTestToolkit.waitForEvents();
        var gallery = FxTestToolkit.runAndWait(split::getDetail);
        FxTestToolkit.runAndWait(() -> {
            assertEquals("Photos", gallery.getTopAppBar().getTitle());
            FakeTouch.revealAndTap(gallery.getContent().lookup(".gallery-play").getParent());
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> ((IconButton) root.lookup(".gallery-viewer-play")).fire());
        FxTestToolkit.waitForEvents();
        var view = FxTestToolkit.runAndWait(() -> {
            assertSame(split, shell.getCurrentPage(), "the video in the pane");
            assertNull(gallery.getContent().getScene());
            assertNotNull(split.getList().getContent().getScene(), "still beside the list");
            return (MediaView) shell.lookup(".media-view");
        });
        select(root, "Components");
        select(root, "Showcase");
        FxTestToolkit.runAndWait(() -> {
            assertSame(view, shell.lookup(".media-view"), "the same video in the pane");
            assertFalse(view.isClosed(), "kept over the tab switch");
            assertTrue(new Sampler().back(root));
            assertSame(split, shell.getCurrentPage());
            assertSame(gallery, split.getDetail(), "the gallery beside the Showcase");
            assertNotNull(gallery.getContent().getScene());
            assertTrue(view.isClosed(), "closed with its page");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertNotNull(root.lookup(".gallery-viewer-play"), "back on the video's poster"));
    }

    // Show layers in a pattern's intro stays on for the video it pushes in its pane, whose player and controls it
    // outlines, and goes off once the pattern leaves for another
    @Test
    public void aPatternsLayersShowWhatItPushed() throws Exception {
        var root = startSampler(1180, 820);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(split, "Photos & Video");
        FxTestToolkit.waitForEvents();
        var gallery = FxTestToolkit.runAndWait(split::getDetail);
        FxTestToolkit.runAndWait(() -> ((IconButton) gallery.getTopAppBar().getActions().getLast()).fire());
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            ((Switch) root.lookup(".bottom-sheet .switch")).fire();
            ((BottomSheet) root.lookup(".bottom-sheet")).hide();
            FxTestToolkit.waitForIdle();
            FakeTouch.revealAndTap(gallery.getContent().lookup(".gallery-play").getParent());
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> ((IconButton) root.lookup(".gallery-viewer-play")).fire());
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertNull(gallery.getContent().getScene(), "the video in the pane");
            assertTrue(isShowingLayers(shell), "still on");
            var view = shell.lookup(".media-view");
            var outline = shell.lookup(".layers-native-view");
            assertNotNull(outline, "the player's outline");
            assertEquals(Nodes.getSceneBounds(view), Nodes.getSceneBounds(outline), "around the player");
            var controls = shell.lookup(".video-controls");
            var tag = ((Region) shell.lookup(".layers")).getChildrenUnmodifiable().stream()
                    .filter(child -> child.getStyleClass().contains("layers-tag")).findFirst().orElseThrow();
            assertTrue(tag.isVisible(), "the JavaFX tag");
            assertTrue(Nodes.getSceneBounds(controls).contains(Nodes.getSceneBounds(tag)), "on the controls");
            assertTrue(new Sampler().back(root));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertTrue(isShowingLayers(shell), "on over the gallery again"));
        open(split, "Chat");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(isShowingLayers(shell), "off with the gallery");
            assertNull(shell.lookup(".layers-native-view"), "no outline");
        });
    }

    // the shell's other tabs never get a pattern's layers, which go off with its tab
    @Test
    public void aPatternsLayersStayOnItsTab() throws Exception {
        var root = startSampler(1180, 820);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(split, "Photos & Video");
        FxTestToolkit.waitForEvents();
        var gallery = FxTestToolkit.runAndWait(split::getDetail);
        FxTestToolkit.runAndWait(() -> ((IconButton) gallery.getTopAppBar().getActions().getLast()).fire());
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            ((Switch) root.lookup(".bottom-sheet .switch")).fire();
            ((BottomSheet) root.lookup(".bottom-sheet")).hide();
            FxTestToolkit.waitForIdle();
            assertTrue(isShowingLayers(shell));
        });
        select(root, "Components");
        FxTestToolkit.runAndWait(() -> {
            assertFalse(isShowingLayers(shell), "off on another tab");
            assertNull(shell.lookup(".layers"), "no tag or outline");
        });
        select(root, "Showcase");
        FxTestToolkit.runAndWait(() -> assertFalse(isShowingLayers(shell), "still off"));
    }

    // a card's demo is an app of its own over the Showcase, also on a tablet
    @FxTest
    public void aCardStillOpensFullScreen() throws Exception {
        var root = startSampler(1180, 820);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(split, "Native Maps");
        var demo = openDemo(root);
        FxTestToolkit.runAndWait(() -> {
            assertNotNull(demo);
            assertTrue(root.isFullScreenShowing());
            assertNull(split.getDetail(), "not beside the Showcase");
            assertSame(split, shell.getCurrentPage());
            root.hideFullScreen(demo);
        });
    }

    // the desktop has no web view, so Hybrid Web View's empty state shows beside the Showcase, whose list still scrolls
    // to its last row inside the window
    @Test
    public void theShowcaseScrollsToItsEndBesideHybridWebView() throws Exception {
        var root = startSampler(1229, 768);
        var shell = (Shell) root.getContent();
        var split = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        open(split, "Hybrid Web View");
        FxTestToolkit.waitForEvents();
        var scroll = FxTestToolkit.runAndWait(() -> {
            assertInstanceOf(EmptyState.class, split.getDetail().getContent(), "no web view on the desktop");
            var list = (ScrollPane) split.getList().getContent();
            assertTrue(Nodes.getSceneBounds(list).getMaxY() <= root.getScene().getHeight(), "the list's viewport inside the window");
            list.setVvalue(list.getVmax());
            return list;
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var last = ((ShowcasePage) split.getList()).getTop().lookupAll(".list-item").stream().reduce((first, second) -> second).orElseThrow();
            assertTrue(Nodes.getSceneBounds(last).getMaxY() <= root.getScene().getHeight(), "the last row inside the window");
            assertTrue(Nodes.getSceneBounds(scroll).contains(Nodes.getSceneBounds(last)), "and in the viewport");
        });
    }

    private static List<String> texts(Collection<Node> nodes) {
        return nodes.stream().flatMap(node -> node.lookupAll(".label").stream())
                .map(label -> ((Label) label).getText()).toList();
    }

    @Test
    public void theChecksAreUnderSettings() throws Exception {
        var root = startSampler(393, 852);
        var shell = (Shell) root.getContent();
        FxTestToolkit.runAndWait(() -> assertFalse(lines(rows((CatalogPage) components(root).getList())).contains("# Test pages"), "not among the components"));
        var checks = checks(root);
        FxTestToolkit.runAndWait(() -> {
            var expected = new ArrayList<String>(List.of("# Test pages"));
            Samples.getAll().stream().filter(page -> page.getGroup().equals("Test pages"))
                    .forEach(page -> expected.add(page.getName() + " - " + page.getDescription()));
            assertEquals(expected, lines(rows(checks)));
            assertEquals("Test pages", checks.getTopAppBar().getTitle());
        });
        open(checks, "Long list");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals("Long list", shell.getCurrentPage().getTopAppBar().getTitle(), "pushed over the checks");
            assertTrue(new Sampler().back(root));
            assertSame(checks, shell.getCurrentPage(), "back at the checks");
        });
    }

    /**
     * Stops a demo that runs from its show, the Live Chart, so that it comes to rest. Call on the FX thread.
     */
    static void stopRunning(Shell demo) {
        if (demo.getCurrentPage().getFab() instanceof FloatingActionButton fab && "Stop".equals(fab.getText())) {
            fab.fire();
        }
    }

    /**
     * The sampler as HostApplication starts it on the desktop, in a scene of the size
     */
    static MobileRoot startSampler(double width, double height) throws Exception {
        return startSampler(width, height, MobileOs.current());
    }

    /**
     * The same on the system given, e.g. an iPhone with the safe area given to the theme's host
     */
    static MobileRoot startSampler(double width, double height, MobileOs system) throws Exception {
        return startSampler(width, height, new Sampler(system));
    }

    /**
     * The same with the sampler given, e.g. the store build's
     */
    static MobileRoot startSampler(double width, double height, Sampler sampler) throws Exception {
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot());
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            sampler.start(root);
            return scene;
        }, width, height);
        FxTestToolkit.waitForEvents();
        return root;
    }

    /**
     * The demo's shell once it is up, after a tap on its row
     */
    static Shell openDemo(MobileRoot sampler) throws Exception {
        FxTestToolkit.waitFor(Duration.seconds(1));
        return FxTestToolkit.runAndWait(() -> (Shell) sampler.lookup(".full-screen-cover .shell"));
    }

    /**
     * The Components tab's root, the catalog beside or below the page, while no page is pushed
     */
    static ListDetailPage components(MobileRoot sampler) {
        select(sampler, "Components");
        return FxTestToolkit.runAndWait(() -> (ListDetailPage) ((Shell) sampler.getContent()).getCurrentPage());
    }

    /**
     * The Showcase tab's list, with a pattern pushed on it popped
     */
    static ShowcasePage showcase(MobileRoot sampler) {
        select(sampler, "Showcase");
        return FxTestToolkit.runAndWait(() -> {
            var shell = (Shell) sampler.getContent();
            shell.popToRoot();
            return (ShowcasePage) ((ListDetailPage) shell.getCurrentPage()).getList();
        });
    }

    private static void select(MobileRoot sampler, String tab) {
        FxTestToolkit.runAndWait(() -> {
            if (!((Shell) sampler.getContent()).getSelectedTab().getText().equals(tab)) {
                sampler.lookup("#tab-" + tab.toLowerCase(Locale.ROOT)).executeAccessibleAction(AccessibleAction.FIRE);
            }
        });
        FxTestToolkit.waitForEvents();
    }

    /**
     * A tap on the page's row, which pushes the page or takes the place of the one that shows, a pattern's row or a
     * demo's card on the Showcase
     */
    static void open(ListDetailPage split, String name) {
        if (Samples.getAll().stream().noneMatch(page -> page.getName().equals(name) && page.getGroup().equals(Samples.DEMOS))) {
            open((CatalogPage) split.getList(), name);
            return;
        }
        var showcase = showcase((MobileRoot) FxTestToolkit.runAndWait(() -> split.getList().<Node>getContent().getScene().getRoot()));
        FxTestToolkit.runAndWait(() -> showcase.getTop().lookupAll(".list-item").stream()
                .filter(row -> name.equals(((ListItem) row).getTitle()))
                .findFirst().or(() -> showcase.getTop().lookupAll(".card").stream().filter(card -> name.equals(cardName(card))).findFirst())
                .orElseThrow().fireEvent(new ActionEvent()));
    }

    /**
     * The Settings tab's catalog of the test pages, which its Test pages row pushes
     */
    static CatalogPage checks(MobileRoot sampler) {
        FxTestToolkit.runAndWait(() -> sampler.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> sampler.lookupAll(".list-item").stream()
                .filter(row -> "Test pages".equals(((ListItem) row).getTitle()))
                .findFirst().orElseThrow().fireEvent(new ActionEvent()));
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> (CatalogPage) ((Shell) sampler.getContent()).getCurrentPage());
    }

    /**
     * A tap on the check's row under Settings, which pushes the page
     */
    static void openCheck(MobileRoot sampler, String name) {
        open(checks(sampler), name);
        FxTestToolkit.waitForEvents();
    }

    // a page's row, or the search's row of one that a search filters out
    private static void open(CatalogPage catalog, String name) {
        FxTestToolkit.runAndWait(() -> items(rows(catalog)).stream()
                .filter(row -> name.equals(row.getTitle())).findFirst()
                .orElseGet(() -> {
                    catalog.search.setText(name);
                    return items((VBox) ((ScrollPane) catalog.search.getResults()).getContent()).stream()
                            .filter(row -> name.equals(row.getTitle())).findFirst().orElseThrow();
                })
                .fireEvent(new ActionEvent()));
    }

    // in the scroll pane, below the large title and the search bar that the app bar puts above them
    private static VBox rows(CatalogPage catalog) {
        return (VBox) catalog.getContent().lookup(".list-group").getParent();
    }

    private static final List<SamplerPage> COMPONENTS = Samples.getAll().stream()
            .filter(page -> !page.getGroup().equals(Samples.DEMOS) && !page.getGroup().equals(Samples.CHECKS)).toList();

    // the look menus in the scene that show, also their bars and pages
    private static long paletteButtons(MobileRoot root) {
        return root.lookupAll("." + AppearanceButton.STYLE_CLASS).stream().filter(CatalogPageTest::shows).count();
    }

    // the layers' overlay over the shell
    private static boolean isShowingLayers(Shell shell) {
        return shell.getChildren().stream().anyMatch(child -> child.getStyleClass().contains("layers"));
    }

    private static boolean shows(Node node) {
        for (var at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static long visibleHandles(MobileRoot root) {
        return root.lookupAll(".text-handle").stream().filter(Node::isVisible).count();
    }

    private static List<ListItem> items(VBox rows) {
        return rows.getChildren().stream().filter(ListGroup.class::isInstance).flatMap(group -> ((ListGroup) group).getRows().stream())
                .filter(ListItem.class::isInstance).map(ListItem.class::cast).toList();
    }

    // a group's header after a #, a row's title and subtitle
    private static List<String> lines(VBox rows) {
        var lines = new ArrayList<String>();
        for (Node node : rows.getChildren()) {
            if (node instanceof ListGroup group) {
                lines.add("# " + group.getHeader());
                for (Node row : group.getRows()) {
                    if (row instanceof ListItem item) {
                        lines.add(item.getTitle() + " - " + item.getSubtitle());
                    }
                }
            }
        }
        return lines;
    }

}
