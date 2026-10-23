package us.hebi.mobile.ui.sampler;

import javafx.application.Application;
import javafx.event.ActionEvent;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.EmptyState;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.ListDetailPage;
import us.hebi.mobile.ui.controls.ListItem;
import us.hebi.mobile.ui.controls.ListSection;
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
 * sections, a tap that shows the page, and the checks in a catalog of their own under Settings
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
            assertEquals(List.of("# Navigation", "Navigation drawer - Navigation drawer over a shell"), lines(matches), "by name");
            catalog.search.setText("pagination");
            assertEquals(List.of("# Navigation", "Navigation - Tab pane and pagination"), lines(matches), "by what it shows");
            catalog.search.setText("nothing like this");
            assertEquals(List.of(), lines(matches));
            assertInstanceOf(EmptyState.class, matches.getChildren().getFirst(), "none");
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

    @Test
    public void backPopsTheDemosPageBeforeTheSamplersPage() throws Exception {
        var root = startSampler(393, 852);
        var split = split(root);
        var shell = (Shell) root.getContent();
        open(split, "Shell");
        FxPlatform.waitForEvents();
        var demo = FxPlatform.runAndWait(() -> (Shell) shell.getCurrentPage().getContent().lookup(".shell"));
        var demoRoot = FxPlatform.runAndWait(demo::getCurrentPage);
        FxPlatform.runAndWait(() -> demo.push(new Page("Pushed", new Label())));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(Sampler.systemBack(root));
            assertSame(demoRoot, demo.getCurrentPage(), "the demo's page went");
            assertEquals("Shell", shell.getCurrentPage().getTopAppBar().getTitle(), "the sampler's stays");
        });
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
        open(checks, "Keyboard pan");
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals("Keyboard pan", shell.getCurrentPage().getTopAppBar().getTitle(), "pushed over the checks");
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
        FxPlatform.runAndWait(() -> rows(catalog).getChildren().stream()
                .filter(row -> row instanceof ListItem item && name.equals(item.getTitle()))
                .findFirst().orElseThrow().fireEvent(new ActionEvent()));
    }

    // in the scroll pane, below the large title and the search bar that the app bar puts above them
    private static VBox rows(Catalog catalog) {
        return (VBox) catalog.getContent().lookup(".list-item").getParent();
    }

    // a section's title after a #, a row's title and subtitle
    private static List<String> lines(VBox rows) {
        var lines = new ArrayList<String>();
        for (Node node : rows.getChildren()) {
            if (node instanceof ListSection section) {
                lines.add("# " + section.getText());
            } else if (node instanceof ListItem row) {
                lines.add(row.getTitle() + " - " + row.getSubtitle());
            }
        }
        return lines;
    }

}
