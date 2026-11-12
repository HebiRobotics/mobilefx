package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.event.ActionEvent;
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
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FxPlatform;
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
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's catalog: a section per group over a row per page, a search that keeps the matching rows under their
 * sections, a tap that shows the page, a demo that opens full screen from its page, and the checks in a catalog of
 * their own under Settings
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public class CatalogTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> Application.setUserAgentStylesheet(null));
    }

    @Test
    public void aSectionPerGroupOverItsPages() {
        FxPlatform.runAndWait(() -> {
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
        FxPlatform.runAndWait(() -> {
            var catalog = new Catalog("Components", SamplerPages.all());
            var matches = (VBox) ((ScrollPane) catalog.search.getResults()).getContent();
            catalog.search.setText("DRAWER");
            assertEquals(List.of("# Navigation", "Drawer and rail - Drawer, side sheet, rail on tablets"),
                    lines(matches), "by name");
            catalog.search.setText("segments");
            assertEquals(List.of("# Controls", "Selection - Check box, radio, switch, segments, chips"), lines(matches), "by what it shows");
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
        FxPlatform.runAndWait(() -> {
            catalog.search.setExpanded(true);
            catalog.search.setText("drawer");
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(Sampler.systemBack(root));
            assertFalse(catalog.search.isExpanded());
            assertEquals("drawer", catalog.search.getText());
            assertEquals(List.of("# Navigation", "Drawer and rail - Drawer, side sheet, rail on tablets"),
                    lines(rows(catalog)));
            catalog.search.setText("");
            long components = SamplerPages.all().stream().filter(page -> !page.getGroup().equals(SamplerPages.CHECKS)).count();
            assertEquals(components, items(rows(catalog)).size(), "all again once it is cleared");
        });
    }

    // iOS Settings' rounded square, Material's circle, switched with the platform, and the same in the search results
    @Test
    public void everyRowLeadsWithItsTileInThePlatformsLook() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (Catalog) split(root).getList();
        try {
            FxPlatform.runAndWait(() -> {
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
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the platform's switch was only on the pages, as two phones without a word
    @Test
    public void theCatalogsBarSwitchesThePlatform() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (Catalog) split(root).getList();
        try {
            FxPlatform.runAndWait(() -> {
                var bar = catalog.getTopAppBar();
                MobileTheme.setPlatform(MobileOs.IOS);
                var platforms = (SegmentedControl) bar.getTitleGraphic();
                assertEquals(List.of("iOS", "Android"), platforms.getSegments().stream().map(ToggleButton::getText).toList());
                assertInstanceOf(IconButton.class, bar.getActions().getLast(), "light or dark at the end");
                assertEquals(0, platforms.getSelectedIndex());
                platforms.select(1);
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
                // below Android's search bar, which needs the bar's width
                assertNull(bar.getTitleGraphic(), "out of Android's bar");
                var row = (SegmentedControl) catalog.getContent().lookupAll(".segmented-control").stream()
                        .filter(control -> control != platforms).findFirst().orElseThrow();
                assertTrue(row.getParent().isVisible(), "in a row of its own");
                assertEquals(1, row.getSelectedIndex());
                MobileTheme.setPlatform(MobileOs.IOS);
                assertEquals(0, platforms.getSelectedIndex(), "as Settings set it");
                assertSame(platforms, bar.getTitleGraphic(), "back in the bar's center");
            });
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // what the app is, below the last group and not among the search's results
    @Test
    public void theFooterSaysWhatTheAppIs() throws Exception {
        var root = startSampler(393, 852);
        var catalog = (Catalog) split(root).getList();
        FxPlatform.runAndWait(() -> {
            var groups = rows(catalog).getChildren();
            var last = ((ListGroup) groups.getLast()).getChildren().getLast();
            assertEquals(Sampler.ABOUT, ((Label) last).getText());
            catalog.search.setText("drawer");
            var matches = (VBox) ((ScrollPane) catalog.search.getResults()).getContent();
            assertTrue(matches.lookupAll(".label").stream().noneMatch(label -> Sampler.ABOUT.equals(((Label) label).getText())));
            catalog.search.setText("");
        });
    }

    @Test
    public void aTapShowsThePageAndBackLeavesIt() throws Exception {
        var root = startSampler(393, 852);
        var split = split(root);
        var shell = (Shell) root.getContent();
        open(split, "Buttons");
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertSame(split.getDetail(), shell.getCurrentPage(), "pushed on a phone");
            assertEquals("Buttons", shell.getCurrentPage().getTopAppBar().getTitle());
            assertTrue(Sampler.systemBack(root));
            assertSame(split, shell.getCurrentPage(), "back at the catalog");
            assertFalse(Sampler.systemBack(root), "the app leaves");
        });
    }

    // a demo opens full screen from its row, back pops inside it, then closes it over the catalog
    @Test
    public void backPopsInsideTheDemoThenClosesIt() throws Exception {
        var root = startSampler(393, 852);
        var split = split(root);
        var shell = (Shell) root.getContent();
        open(split, "Tabs and pages");
        var demo = openDemo(root);
        var demoRoot = FxPlatform.runAndWait(demo::getCurrentPage);
        FxPlatform.runAndWait(() -> {
            assertNotNull(demoRoot.getTopAppBar().lookup(".close-button"), "a way out on iOS");
            assertNotNull(demoRoot.getTopAppBar().lookup(".info-button"), "the intro");
            assertTrue(demoRoot.getTopAppBar().getActions().stream().anyMatch(action -> action instanceof Button button
                    && button.getText().equals(MobileTheme.getPlatform() == MobileOs.IOS ? "iOS" : "Android")), "the platform");
            demo.push(new Page("Pushed", new Label()));
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(Sampler.systemBack(root));
            assertSame(demoRoot, demo.getCurrentPage(), "the demo's page went");
            assertTrue(root.isFullScreenShowing(), "the demo stays");
            assertTrue(Sampler.systemBack(root));
            assertFalse(root.isFullScreenShowing(), "then it closes");
            assertSame(split, shell.getCurrentPage(), "over the catalog");
        });
        FxPlatform.waitOut(Duration.seconds(1));
        FxPlatform.runAndWait(() -> assertNull(root.lookup(".full-screen-cover"), "gone after its exit"));
    }

    // the FAB's action in iOS's top bar shows something (iPhone round db7250fc)
    @Test
    public void theShellDemosAddShowsASnackbar() throws Exception {
        var root = startSampler(393, 852);
        open(split(root), "Tabs and pages");
        var demo = openDemo(root);
        FxPlatform.runAndWait(() -> {
            var add = (IconButton) demo.getCurrentPage().getTopAppBar().lookup(".fab-action");
            assertNull(root.lookup(".snackbar"));
            add.fire();
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertNotNull(root.lookup(".snackbar")));
    }

    @Test
    public void theChecksAreUnderSettings() throws Exception {
        var root = startSampler(393, 852);
        var shell = (Shell) root.getContent();
        FxPlatform.runAndWait(() -> assertFalse(lines(rows((Catalog) split(root).getList())).contains("# Test pages"), "not among the components"));
        var checks = checks(root);
        FxPlatform.runAndWait(() -> {
            var expected = new ArrayList<String>(List.of("# Test pages"));
            SamplerPages.all().stream().filter(page -> page.getGroup().equals("Test pages"))
                    .forEach(page -> expected.add(page.getName() + " - " + page.getDescription()));
            assertEquals(expected, lines(rows(checks)));
            assertEquals("Test pages", checks.getTopAppBar().getTitle());
        });
        open(checks, "Long list");
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals("Long list", shell.getCurrentPage().getTopAppBar().getTitle(), "pushed over the checks");
            assertTrue(Sampler.systemBack(root));
            assertSame(checks, shell.getCurrentPage(), "back at the checks");
        });
    }

    /**
     * The sampler as HostApplication starts it on the desktop, in a scene of the size
     */
    static MobileRoot startSampler(double width, double height) throws Exception {
        var root = FxPlatform.runAndWait(() -> new MobileRoot());
        FxPlatform.showScene(() -> {
            var scene = new Scene(root);
            new Sampler().start(root);
            return scene;
        }, width, height);
        FxPlatform.waitForEvents();
        return root;
    }

    /**
     * The demo's shell once it is up, after a tap on its row
     */
    static Shell openDemo(MobileRoot sampler) throws Exception {
        FxPlatform.waitOut(Duration.seconds(1));
        return FxPlatform.runAndWait(() -> (Shell) sampler.lookup(".full-screen-cover .shell"));
    }

    /**
     * The tab's root, the catalog beside or below the page, while no page is pushed
     */
    static ListDetailPage split(MobileRoot sampler) {
        return FxPlatform.runAndWait(() -> (ListDetailPage) ((Shell) sampler.getContent()).getCurrentPage());
    }

    /**
     * A tap on the page's row, which pushes the page or takes the place of the one that shows
     */
    static void open(ListDetailPage split, String name) {
        open((Catalog) split.getList(), name);
    }

    /**
     * The Settings tab's catalog of the test pages, which its Test pages row pushes
     */
    static Catalog checks(MobileRoot sampler) {
        FxPlatform.runAndWait(() -> sampler.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> sampler.lookupAll(".list-item").stream()
                .filter(row -> "Test pages".equals(((ListItem) row).getTitle()))
                .findFirst().orElseThrow().fireEvent(new ActionEvent()));
        FxPlatform.waitForEvents();
        return FxPlatform.runAndWait(() -> (Catalog) ((Shell) sampler.getContent()).getCurrentPage());
    }

    /**
     * A tap on the check's row under Settings, which pushes the page
     */
    static void openCheck(MobileRoot sampler, String name) {
        open(checks(sampler), name);
        FxPlatform.waitForEvents();
    }

    private static void open(Catalog catalog, String name) {
        FxPlatform.runAndWait(() -> items(rows(catalog)).stream()
                .filter(row -> name.equals(row.getTitle()))
                .findFirst().orElseThrow().fireEvent(new ActionEvent()));
    }

    // in the scroll pane, below the large title and the search bar that the app bar puts above them
    private static VBox rows(Catalog catalog) {
        return (VBox) catalog.getContent().lookup(".list-group").getParent();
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
