package us.hebi.mobile.ui.sampler;

import javafx.application.Application;
import javafx.event.ActionEvent;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.EmptyState;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.IconButton;
import us.hebi.mobile.ui.controls.ListDetailPage;
import us.hebi.mobile.ui.controls.ListGroup;
import us.hebi.mobile.ui.controls.ListItem;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.Page;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.sampler.SamplerPages.SamplerPage;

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
            assertEquals(List.of("# Navigation", "Drawer and rail - Navigation drawer, side sheet and navigation rail on a tablet"),
                    lines(matches), "by name");
            catalog.search.setText("tab pane");
            assertEquals(List.of("# Controls", "Selection and pickers - Check box, radio, switch, segments, tab pane, chips, combo box, "
                    + "choice box, spinners, wheels and colors"), lines(matches), "by what it shows");
            catalog.search.setText("TabPane");
            assertEquals(List.of("# Controls", "Selection and pickers - Check box, radio, switch, segments, tab pane, chips, combo box, "
                    + "choice box, spinners, wheels and colors"), lines(matches), "by the class name without the space");
            catalog.search.setText("EmptyState");
            assertEquals(List.of("# Content", "Loading and empty states - Progress bars, indicators, skeletons and empty states"),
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
            assertEquals(List.of("# Navigation", "Drawer and rail - Navigation drawer, side sheet and navigation rail on a tablet"),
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
        open(split, "Shell");
        var demo = openDemo(root);
        var demoRoot = FxPlatform.runAndWait(demo::getCurrentPage);
        FxPlatform.runAndWait(() -> {
            assertNotNull(demoRoot.getTopAppBar().lookup(".close-button"), "a way out on iOS");
            assertNotNull(demoRoot.getTopAppBar().lookup(".info-button"), "the intro");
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
        open(split(root), "Shell");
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
        FxPlatform.runAndWait(() -> assertFalse(lines(rows((Catalog) split(root).getList())).contains("# Checks"), "not among the components"));
        var checks = checks(root);
        FxPlatform.runAndWait(() -> {
            var expected = new ArrayList<String>(List.of("# Checks"));
            SamplerPages.all().stream().filter(page -> page.getGroup().equals("Checks"))
                    .forEach(page -> expected.add(page.getName() + " - " + page.getDescription()));
            assertEquals(expected, lines(rows(checks)));
            assertEquals("Checks", checks.getTopAppBar().getTitle());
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
     * The sampler as MobileFxApplication starts it on the desktop, in a scene of the size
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
     * The Settings tab's catalog of the checks, which its Checks row pushes
     */
    static Catalog checks(MobileRoot sampler) {
        FxPlatform.runAndWait(() -> sampler.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> sampler.lookupAll(".list-item").stream()
                .filter(row -> "Checks".equals(((ListItem) row).getTitle()))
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
