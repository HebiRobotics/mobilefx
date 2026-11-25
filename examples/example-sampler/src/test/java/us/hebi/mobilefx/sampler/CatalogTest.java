package us.hebi.mobilefx.sampler;

import javafx.animation.Interpolator;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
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
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's catalog: the demos on the Showcase, a section per group over a row per page on Components, a search
 * that keeps the matching rows under their sections, a tap that shows the page, a demo that opens full screen from its
 * page, and the checks in a catalog of their own under Settings
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public class CatalogTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
        FxTester.resetTheme();
    }

    @Test
    public void aSectionPerGroupOverItsPages() {
        FxTester.runAndWait(() -> {
            var expected = new ArrayList<String>();
            String group = null;
            for (SamplerPage page : SamplerPages.all()) {
                if (!page.getGroup().equals(group)) {
                    group = page.getGroup();
                    expected.add("# " + group);
                }
                expected.add(page.getName() + " - " + page.getDescription());
            }
            var catalog = new Catalog("Components", SamplerPages.all());
            // skinned, so its scroll pane holds the rows
            new Scene(new StackPane(catalog.getContent())).getRoot().applyCss();
            assertEquals(expected, lines(rows(catalog)));
        });
    }

    @Test
    public void searchKeepsTheMatchesUnderTheirSections() {
        FxTester.runAndWait(() -> {
            var catalog = new Catalog("Components", SamplerPages.all());
            var matches = (VBox) ((ScrollPane) catalog.search.getResults()).getContent();
            catalog.search.setText("DRAWER");
            assertEquals(List.of("# Navigation and overlays", "Adaptive navigation - Tabs, rail, sidebar, and drawer"),
                    lines(matches), "by name");
            catalog.search.setText("segments");
            assertEquals(List.of("# Controls", "Selection - Check box, switch, segments, chips"), lines(matches), "by what it shows");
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

    // back collapses the search and keeps its query, as Compose's SearchBar, and the page's list keeps the filter (S20 round db7250fc)
    @Test
    public void backKeepsTheQueryAndItsFilter() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (Catalog) split(root).getList();
        FxTester.runAndWait(() -> {
            catalog.search.setExpanded(true);
            catalog.search.setText("drawer");
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(new Sampler().back(root));
            assertFalse(catalog.search.isExpanded());
            assertEquals("drawer", catalog.search.getText());
            assertEquals(List.of("# Navigation and overlays", "Adaptive navigation - Tabs, rail, sidebar, and drawer"),
                    lines(rows(catalog)));
            catalog.search.setText("");
            assertEquals(COMPONENTS.size(), items(rows(catalog)).size(), "all again once it is cleared");
        });
    }

    // A tap on a result ends the search and pushes the page, the field's handles and selection go with the search's
    // focus at once, as Compose's and UIKit's do, and stay gone while the view leaves: JavaFX gave a focus that left
    // with the view's results to the scene's first control, the bar's field, which selected all its text (Android 16 round
    // c8ac0841)
    @FxTest
    public void aTappedResultTakesTheSelectionAlong() throws Exception {
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                MobileTheme.setPlatform(platform);
                var root = startSampler(393, 852);
                var catalog = (Catalog) split(root).getList();
                var editor = catalog.search.getEditor();
                catalog.search.setExpanded(true);
                FxTester.finishTransitions();
                editor.requestFocus();
                editor.replaceSelection("button");
                editor.selectRange(0, 3);
                FxTester.waitForEvents();
                assertEquals(2, visibleHandles(root), platform + " the selection's handles");
                var row = items((VBox) ((ScrollPane) catalog.search.getResults()).getContent()).getFirst();
                var at = row.localToScene(row.getLayoutBounds());
                Touch.tap(root.getScene(), at.getCenterX(), at.getCenterY());
                assertFalse(catalog.search.isExpanded(), platform.toString());
                var shell = (Shell) root.getContent();
                for (int frame = 0; frame < 90; frame++) {
                    FxTester.advance(Duration.millis(1));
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
    // screen's end: the page had ended that far above them over the root's background (Android 16 round c8ac0841, the iOS look)
    @FxTest
    public void iosSearchKeepsThePageDownToTheKeyboard() throws Exception {
        try {
            MobileTheme.setPlatform(MobileOs.IOS);
            MobileTheme.Host.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(24, 0, 48, 0)));
            var root = startSampler(360, 800);
            var catalog = (Catalog) split(root).getList();
            var shell = (Shell) root.getContent();
            var page = shell.lookupAll(".page").stream().filter(Node::isVisible).findFirst().orElseThrow();
            double bottom = bottom(page);
            catalog.search.setExpanded(true);
            FxTester.finishTransitions();
            assertTrue(page.getTranslateY() < -50, "up with the field " + page.getTranslateY());
            assertEquals(bottom, bottom(page), 0.5, "at the screen's end");
            root.applyKeyboard(342, Duration.millis(200), Interpolator.LINEAR);
            FxTester.finishTransitions();
            assertEquals(800 - 342, bottom(page), 0.5, "on the keyboard");
            root.applyKeyboard(0, Duration.millis(200), Interpolator.LINEAR);
            catalog.search.setExpanded(false);
            FxTester.finishTransitions();
            assertEquals(0, page.getTranslateY());
            assertEquals(bottom, bottom(page), 0.5, "back");
        } finally {
            MobileTheme.Host.setSystemSafeArea(null);
        }
    }

    private static double bottom(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMaxY();
    }

    // iOS Settings' rounded square, Material's circle, switched with the platform, and the same in the search results
    @Test
    public void everyRowLeadsWithItsTileInThePlatformsLook() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (Catalog) split(root).getList();
        try {
            FxTester.runAndWait(() -> {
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
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // one menu for the platform and the appearance in the catalog's bar, beside Android's search bar, in place of the
    // segments that sat in the bar's center on iOS and in a row below the search bar on Android; the platform's
    // segments are in the scroll now
    @Test
    public void theCatalogsBarHasTheLookMenu() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (Catalog) split(root).getList();
        try {
            FxTester.runAndWait(() -> {
                var bar = catalog.getTopAppBar();
                for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                    MobileTheme.setPlatform(platform);
                    var look = (IconButton) bar.getActions().getLast();
                    assertTrue(look.getStyleClass().contains(LookMenu.STYLE_CLASS), platform.toString());
                    assertNull(bar.getTitleGraphic(), platform.toString());
                    assertNull(bar.lookup(".segmented-control"), platform.toString());
                }
                MobileTheme.setPlatform(MobileOs.IOS);
                lookPlatform(1);
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
            });
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the first tab: a large title without a search, the highlight demos as cards two by three, the other demos as rows
    // under Patterns and what the app is below them, on both platforms
    @Test
    public void theShowcaseHasTheCardsAndThePatterns() throws Exception {
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
                var showcase = showcase(startSampler(393, 852));
                FxTester.runAndWait(() -> {
                    var bar = showcase.getTopAppBar();
                    assertEquals("MobileFX", bar.getTitle(), platform.toString());
                    assertEquals(TopAppBar.TitleSize.LARGE, bar.getTitleSize(), platform.toString());
                    assertNull(bar.getSearch(), platform.toString());
                    assertEquals(List.of("Native Maps", "Native Camera", "Live Charts", "3D Viewer", "Chat", "Photos & Video"),
                            showcase.getContent().lookupAll(".card").stream().map(CatalogTest::cardName).toList());
                    assertEquals(List.of("Demos", "Patterns"), showcase.getContent().lookupAll(".app-section-title")
                            .stream().map(title -> ((Label) title).getText()).toList());
                    var patterns = (ListGroup) showcase.getTop().getChildren().getLast();
                    assertEquals(List.of("Swipe Lists", "Cards & Sheets", "Sign-in Flow", "Hybrid Web View"), titles(patterns));
                    assertEquals(Sampler.ABOUT, patterns.getFooter());
                });
            }
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the second tab: the pages that are neither demos nor checks under their groups, below a search
    @Test
    public void theComponentsTabListsTheRest() throws Exception {
        var catalog = (Catalog) split(startSampler(393, 852)).getList();
        FxTester.runAndWait(() -> {
            assertEquals("Components", catalog.getTopAppBar().getTitle());
            assertEquals("Search components", catalog.search.getPromptText());
            assertSame(catalog.search, catalog.getTopAppBar().getSearch());
            assertEquals(List.of(SamplerPages.CONTROLS, SamplerPages.CONTENT, SamplerPages.NAVIGATION, SamplerPages.STYLES),
                    rows(catalog).getChildren().stream().map(group -> ((ListGroup) group).getHeader()).toList());
            assertEquals(COMPONENTS.stream().map(SamplerPage::getName).toList(), items(rows(catalog)).stream().map(ListItem::getTitle).toList());
        });
    }

    // the cards' drawings kept two columns of cards 386 dp wide on the S20's 360 dp, past the screen's edge (S20 round
    // 93edc7a08)
    @Test
    public void theShowcaseFitsA360dpPhone() throws Exception {
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
                var showcase = showcase(startSampler(360, 800));
                FxTester.runAndWait(() -> {
                    var scroll = (ScrollPane) showcase.getContent();
                    double viewport = scroll.getViewportBounds().getWidth();
                    assertTrue(((Region) scroll.getContent()).getWidth() <= viewport, platform + " " + viewport);
                    for (var card : showcase.getContent().lookupAll(".card")) {
                        var at = card.localToScene(card.getLayoutBounds());
                        assertTrue(at.getMinX() >= 0 && at.getMaxX() <= 360, platform + " " + cardName(card) + " at " + at);
                    }
                });
            }
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the segments below the bar pick the platform and follow it when the look sheet picks one, Android's as Material
    // (App Store guideline 2.3.10)
    @Test
    public void theSegmentsSwitchThePlatformBothWays() throws Exception {
        var showcase = showcase(startSampler(393, 852));
        try {
            FxTester.runAndWait(() -> {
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
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the platform's segment of a look sheet picked, its listeners gone after
    private static void lookPlatform(int index) {
        var sheet = LookMenu.sheet();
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
                    FxTester.useTheme(platform, scheme);
                    var root = startSampler(393, 1300);
                    FxTester.runAndWait(() -> snapshots.write("catalog-" + platform.name().toLowerCase(Locale.ROOT) + "-"
                            + scheme.name().toLowerCase(Locale.ROOT), root));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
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
        var split = split(root);
        var shell = (Shell) root.getContent();
        open(split, "Buttons");
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertSame(split.getDetail(), shell.getCurrentPage(), "pushed on a phone");
            assertEquals("Buttons", shell.getCurrentPage().getTopAppBar().getTitle());
            assertTrue(new Sampler().back(root));
            assertSame(split, shell.getCurrentPage(), "back at the catalog");
            assertTrue(new Sampler().back(root));
            assertEquals("Showcase", shell.getSelectedTab().getName(), "then on the first tab");
            assertFalse(new Sampler().back(root), "the app leaves");
        });
    }

    // a demo opens full screen from its row, back pops inside it, then closes it over the catalog
    @Test
    public void backPopsInsideTheDemoThenClosesIt() throws Exception {
        var root = startSampler(393, 852);
        var split = split(root);
        var shell = (Shell) root.getContent();
        open(split, "Adaptive navigation");
        var demo = openDemo(root);
        var demoRoot = FxTester.runAndWait(demo::getCurrentPage);
        FxTester.runAndWait(() -> {
            assertNotNull(demoRoot.getTopAppBar().lookup(".close-button"), "a way out on iOS");
            assertNotNull(demoRoot.getTopAppBar().lookup(".info-button"), "the intro");
            assertNotNull(demoRoot.getTopAppBar().lookup("." + LookMenu.STYLE_CLASS), "the look");
            demo.push(new Page("Pushed", new Label()));
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(new Sampler().back(root));
            assertSame(demoRoot, demo.getCurrentPage(), "the demo's page went");
            assertTrue(root.isFullScreenShowing(), "the demo stays");
            assertTrue(new Sampler().back(root));
            assertFalse(root.isFullScreenShowing(), "then it closes");
            assertSame(split, shell.getCurrentPage(), "over the catalog");
        });
        FxTester.waitOut(Duration.seconds(1));
        FxTester.runAndWait(() -> assertNull(root.lookup(".full-screen-cover"), "gone after its exit"));
    }

    @Test
    public void theChecksAreUnderSettings() throws Exception {
        var root = startSampler(393, 852);
        var shell = (Shell) root.getContent();
        FxTester.runAndWait(() -> assertFalse(lines(rows((Catalog) split(root).getList())).contains("# Test pages"), "not among the components"));
        var checks = checks(root);
        FxTester.runAndWait(() -> {
            var expected = new ArrayList<String>(List.of("# Test pages"));
            SamplerPages.all().stream().filter(page -> page.getGroup().equals("Test pages"))
                    .forEach(page -> expected.add(page.getName() + " - " + page.getDescription()));
            assertEquals(expected, lines(rows(checks)));
            assertEquals("Test pages", checks.getTopAppBar().getTitle());
        });
        open(checks, "Long list");
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertEquals("Long list", shell.getCurrentPage().getTopAppBar().getTitle(), "pushed over the checks");
            assertTrue(new Sampler().back(root));
            assertSame(checks, shell.getCurrentPage(), "back at the checks");
        });
    }

    /**
     * Stops a demo that runs from its show, the Live Chart, so that it settles. Call on the FX thread.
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
        var root = FxTester.runAndWait(() -> new MobileRoot());
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            sampler.start(root);
            return scene;
        }, width, height);
        FxTester.waitForEvents();
        return root;
    }

    /**
     * The demo's shell once it is up, after a tap on its row
     */
    static Shell openDemo(MobileRoot sampler) throws Exception {
        FxTester.waitOut(Duration.seconds(1));
        return FxTester.runAndWait(() -> (Shell) sampler.lookup(".full-screen-cover .shell"));
    }

    /**
     * The Components tab's root, the catalog beside or below the page, while no page is pushed
     */
    static ListDetailPage split(MobileRoot sampler) {
        select(sampler, "Components");
        return FxTester.runAndWait(() -> (ListDetailPage) ((Shell) sampler.getContent()).getCurrentPage());
    }

    /**
     * The Showcase tab's root
     */
    static Showcase showcase(MobileRoot sampler) {
        select(sampler, "Showcase");
        return FxTester.runAndWait(() -> (Showcase) ((Shell) sampler.getContent()).getCurrentPage());
    }

    private static void select(MobileRoot sampler, String tab) {
        FxTester.runAndWait(() -> {
            if (!((Shell) sampler.getContent()).getSelectedTab().getName().equals(tab)) {
                sampler.lookup("#tab-" + tab.toLowerCase(Locale.ROOT)).executeAccessibleAction(AccessibleAction.FIRE);
            }
        });
        FxTester.waitForEvents();
    }

    /**
     * A tap on the page's row, which pushes the page or takes the place of the one that shows, a demo's row or card on
     * the Showcase
     */
    static void open(ListDetailPage split, String name) {
        if (SamplerPages.all().stream().noneMatch(page -> page.getName().equals(name) && page.getGroup().equals(SamplerPages.DEMOS))) {
            open((Catalog) split.getList(), name);
            return;
        }
        var showcase = showcase((MobileRoot) FxTester.runAndWait(() -> split.getList().<Node>getContent().getScene().getRoot()));
        FxTester.runAndWait(() -> showcase.getTop().lookupAll(".list-item").stream()
                .filter(row -> name.equals(((ListItem) row).getTitle()))
                .findFirst().or(() -> showcase.getTop().lookupAll(".card").stream().filter(card -> name.equals(cardName(card))).findFirst())
                .orElseThrow().fireEvent(new ActionEvent()));
    }

    /**
     * The Settings tab's catalog of the test pages, which its Test pages row pushes
     */
    static Catalog checks(MobileRoot sampler) {
        FxTester.runAndWait(() -> sampler.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> sampler.lookupAll(".list-item").stream()
                .filter(row -> "Test pages".equals(((ListItem) row).getTitle()))
                .findFirst().orElseThrow().fireEvent(new ActionEvent()));
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (Catalog) ((Shell) sampler.getContent()).getCurrentPage());
    }

    /**
     * A tap on the check's row under Settings, which pushes the page
     */
    static void openCheck(MobileRoot sampler, String name) {
        open(checks(sampler), name);
        FxTester.waitForEvents();
    }

    // a page's row, or the search's row of one that a search filters out
    private static void open(Catalog catalog, String name) {
        FxTester.runAndWait(() -> items(rows(catalog)).stream()
                .filter(row -> name.equals(row.getTitle())).findFirst()
                .orElseGet(() -> {
                    catalog.search.setText(name);
                    return items((VBox) ((ScrollPane) catalog.search.getResults()).getContent()).stream()
                            .filter(row -> name.equals(row.getTitle())).findFirst().orElseThrow();
                })
                .fireEvent(new ActionEvent()));
    }

    // in the scroll pane, below the large title and the search bar that the app bar puts above them
    private static VBox rows(Catalog catalog) {
        return (VBox) catalog.getContent().lookup(".list-group").getParent();
    }

    private static final List<SamplerPage> COMPONENTS = SamplerPages.all().stream()
            .filter(page -> !page.getGroup().equals(SamplerPages.DEMOS) && !page.getGroup().equals(SamplerPages.CHECKS)).toList();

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
