package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.TestFx;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's pages in their groups: every page of the flat list before them is still a page or shows under
 * its name on the page that took it in, and a new page is a new screen to a screen reader
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public class SamplerPagesTest {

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
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void groupsInOrderWithTheChecksLast() {
        var groups = new LinkedHashSet<String>();
        String last = null;
        for (SamplerPage page : SamplerPages.all()) {
            assertTrue(page.getGroup().equals(last) || groups.add(page.getGroup()), page + " apart from its group " + page.getGroup());
            last = page.getGroup();
        }
        assertEquals(List.of("Controls", "Lists and content", "Navigation", "Dialogs and sheets", "Styles", "Demos", "Test pages"), List.copyOf(groups));
        assertEquals(SamplerPages.all().size(), SamplerPages.all().stream().map(SamplerPage::getName).distinct().count(), "a name once");
    }

    @Test
    public void noFormerPageIsLost() {
        FxPlatform.runAndWait(() -> {
            var known = new LinkedHashSet<String>();
            for (String[] former : FORMER_PAGES) {
                String at = former[0] + " on " + former[1];
                var page = SamplerPages.all().stream().filter(sample -> sample.getName().equals(former[1])).findFirst()
                        .orElseThrow(() -> new AssertionError("no page for " + at));
                known.add(page.getName());
                if (former[2] != null) {
                    var root = new MobileRoot(page.create());
                    // in a scene, a shell has its tabs' labels once it is styled
                    var scene = new Scene(root);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                    scene.getPreferences().setReducedMotion(true);
                    Region content = page.isDemo() ? page.openDemo(root.getContent()) : (Region) root.getContent();
                    content.applyCss();
                    content.layout();
                    assertTrue(texts(content).contains(former[2]), at + " under " + former[2] + " in " + texts(content));
                }
            }
            assertEquals(SamplerPages.all().stream().map(SamplerPage::getName).toList(), SamplerPages.all().stream()
                    .map(SamplerPage::getName).filter(known::contains).toList(), "a page that the table does not have");
        });
    }

    // Library rows' own top bar showed the iOS chevron on Android
    @Test
    public void libraryRowsBackIsThePlatforms() {
        FxPlatform.runAndWait(() -> {
            var rows = SamplerPages.all().stream().filter(page -> page.getName().equals("Top app bars")).findFirst().orElseThrow();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var content = rows.create();
                new Scene(new StackPane(content)).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                content.applyCss();
                var shown = content.lookupAll(".top-app-bar .icon").stream()
                        .filter(icon -> icon.isVisible() && icon.getStyleClass().contains(platform == MobileOs.IOS ? "icon-back" : "icon-arrow_back"))
                        .count();
                var other = content.lookupAll(".top-app-bar .icon").stream()
                        .filter(icon -> icon.isVisible() && icon.getStyleClass().contains(platform == MobileOs.IOS ? "icon-arrow_back" : "icon-back"))
                        .count();
                assertEquals(2, shown, platform + " its back glyph in the two bars with one");
                assertEquals(0, other, platform + " the other one");
            }
        });
    }

    // Forms' empty state said "pull to refresh" on a page that the phone sampler gave no pull
    @Test
    public void aPageThatSaysPullToRefreshRefreshes() {
        FxPlatform.runAndWait(() -> {
            for (SamplerPage page : SamplerPages.all()) {
                var content = page.create();
                if (content.lookupAll(".empty-state").stream().anyMatch(empty -> ((EmptyState) empty).getText().contains("pull to refresh"))) {
                    assertTrue(SamplerPages.refreshes(content), page.getName());
                }
            }
            var lists = SamplerPages.all().stream().filter(page -> page.getName().equals("Lists")).findFirst().orElseThrow();
            assertTrue(SamplerPages.refreshes(lists.create()), "Lists");
        });
    }

    // The pages swapped under the phone sampler's one root without a pane, so a screen reader sent no new screen and
    // stayed where the finger was. A demo's page is a pane of its own over the sampler's
    @Test
    public void aNewPageIsANewScreen() throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        var root = CatalogTest.startSampler(393, 852);
        var split = CatalogTest.split(root);
        var shell = (Shell) root.getContent();
        var sent = new ArrayList<String>();
        Node last = null;
        String shown = null;
        for (String name : List.of("Tabs and pages", "Buttons", "Text fields", "Text fields", "Buttons")) {
            if (!name.equals(shown)) {
                CatalogTest.open(split, name);
                shown = name;
                FxPlatform.waitForEvents();
            }
            var page = FxPlatform.runAndWait(shell::getCurrentPage);
            if (name.equals("Tabs and pages")) {
                var demo = CatalogTest.openDemo(root);
                FxPlatform.runAndWait(() -> {
                    var demoPane = paneOf(demo.getCurrentPage().getTopAppBar());
                    assertEquals("Robots", demoPane.queryAccessibleAttribute(AccessibleAttribute.TEXT), "the demo's page");
                    root.hideFullScreen(demo);
                });
                continue;
            }
            // the page's bar is the tree's first element
            var pane = FxPlatform.runAndWait(() -> paneOf(page.getTopAppBar()));
            sent.add(pane == null || pane == last ? "" : "pane	" + FxPlatform.runAndWait(() -> pane.queryAccessibleAttribute(AccessibleAttribute.TEXT)));
            last = pane;
        }
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.SYSTEM));
        assertEquals(List.of("pane	Buttons", "pane	Text fields", "", "pane	Buttons"), sent, "a line per new page");
    }

    // The long list laid itself out in every pulse in the phone sampler's scroll pane, which kept the Android 16 phone at 60 pulses/s
    @Test
    public void longListRestsInThePhoneSamplersScroll() throws Exception {
        var list = FxPlatform.runAndWait(() -> SamplerPages.all().stream().filter(page -> page.getName().equals("Long list"))
                .findFirst().orElseThrow().create());
        var scroll = FxPlatform.runAndWait(() -> new ScrollPane(new StackPane(list)));
        var scene = FxPlatform.showScene(() -> {
            scroll.setFitToWidth(true);
            return new Scene(new MobileRoot(scroll));
        }, 393, 852);
        FxPlatform.waitForEvents();
        var layouts = new AtomicInteger();
        FxPlatform.runAndWait(() -> scene.getRoot().needsLayoutProperty().addListener((obs, old, needs) -> {
            if (needs) {
                layouts.incrementAndGet();
            }
        }));
        FxPlatform.waitForEvents();
        assertEquals(0, layouts.get(), "layouts requested at rest");
        FxPlatform.runAndWait(() -> assertEquals(scroll.getViewportBounds().getHeight(), list.getHeight(), "as tall as the viewport"));
    }

    // the close button of a demo whose bar has the drawer's button stays in the bar of an iPhone, it had gone into the
    // overflow after the page's own actions, and the swipe from the edge opens the drawer there
    @Test
    public void aDrawerDemosCloseStaysInTheBar() throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        var root = FxPlatform.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxPlatform.showScene(() -> new Scene(root), 393, 852);
        var sample = SamplerPages.all().stream().filter(page -> page.getName().equals("Drawer and rail")).findFirst().orElseThrow();
        var shell = FxPlatform.runAndWait(() -> sample.openDemo(root.getContent()));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var bar = shell.getCurrentPage().getTopAppBar();
            var close = bar.getActions().stream().filter(action -> action.getStyleClass().contains("close-button"))
                    .findFirst().orElseThrow();
            assertTrue(close.isVisible(), "in the bar, not in the overflow");
            assertTrue(bar.getActions().stream().anyMatch(action -> !action.isVisible()), "an action in the overflow");
            scene.getWindow().hide();
        });
    }

    // UIKit's plain list puts the first header's cap 39.0 pt below the bar's controls, ours sat 6.3 pt below on the
    // Lists and Dialogs pages (iPhone r258): the band 32 px below the bar on iOS, the header after rows as before
    @Test
    public void firstHeaderSitsBelowTheBar() throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = CatalogTest.startSampler(393, 852);
            var split = CatalogTest.split(root);
            var shell = (Shell) root.getContent();
            for (String name : List.of("Lists", "Dialogs and snackbars")) {
                CatalogTest.open(split, name);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    var bar = page.getTopAppBar();
                    double below = bar.localToScene(bar.getLayoutBounds()).getMaxY();
                    var headers = page.getContent().lookupAll(".list-header").stream().map(Region.class::cast).toList();
                    var first = headers.getFirst();
                    assertEquals(platform == MobileOs.IOS ? 32 : 0, first.localToScene(0, first.snappedTopInset()).getY() - below, 0.5,
                            platform + " " + name);
                    assertEquals(platform == MobileOs.IOS ? 22 : 0, headers.get(1).snappedTopInset(), 0.5, platform + " " + name + " after rows");
                });
            }
        }
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.SYSTEM));
    }

    // A page at rest asks for no pulse, a running animation or a layout in every pulse kept the phones pulsing at the
    // display's rate with nothing to draw. The loading page's indeterminate progress turns and its skeleton shimmers, as
    // the platforms' do. All pages of a platform in one window first, page by page only to name the ones that pulse,
    // then each demo open over the sampler.
    @TestFx
    public void settledPagesRest() throws Exception {
        var pulsing = new ArrayList<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            // as one page that the sampler's catalog opened
            var root = CatalogTest.startSampler(393, 852);
            var split = CatalogTest.split(root);
            FxPlatform.runAndWait(() -> {
                var pages = new VBox();
                for (SamplerPage sample : SamplerPages.all()) {
                    if (!ANIMATED.contains(sample.getName())) {
                        pages.getChildren().add(sample.create());
                    }
                }
                var scroll = new ScrollPane(pages);
                scroll.setFitToWidth(true);
                split.showDetail(new Page("All", scroll));
            });
            if (pulsesAtRest(root.getScene()) > 5) {
                pulsing.addAll(pulsingPages(platform));
            }
            for (SamplerPage sample : SamplerPages.all()) {
                if (sample.isDemo()) {
                    var sampler = CatalogTest.startSampler(393, 852);
                    FxPlatform.runAndWait(() -> sample.openDemo(sampler.getContent()));
                    int pulses = pulsesAtRest(sampler.getScene());
                    if (pulses > 5) {
                        pulsing.add(platform + " " + sample.getName() + " demo " + pulses);
                    }
                }
            }
        }
        assertEquals(List.of(), pulsing, "pages that pulse at rest");
    }

    // A page's controls are where they settle from its first frame on (MobileRoot.setContent): iOS's SegmentedControl was
    // 32 px high in it and 34 after, Android's DatePicker 213 px wide and 249 after, and the Popover page's tabs were laid
    // out as the rail's of the tablet-wide shell before it narrowed. A demo opened over the sampler.
    @Test
    public void pagesAreSettledInTheirFirstFrame() throws Exception {
        var jumps = new ArrayList<String>();
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = FxPlatform.runAndWait(() -> new MobileRoot());
            var scene = FxPlatform.showScene(() -> new Scene(root), 393, 852);
            FxPlatform.waitForEvents();
            for (String name : List.of("Selection", "Pickers", "Sliders and joysticks", "Progress and empty states", "Date and time", "Sheets and popovers")) {
                var frames = new ArrayList<List<String>>();
                var sample = SamplerPages.all().stream().filter(page -> page.getName().equals(name)).findFirst().orElseThrow();
                var shown = new Node[1];
                Runnable pulsed = () -> frames.add(controls(shown[0]));
                FxPlatform.runAndWait(() -> {
                    if (sample.isDemo()) {
                        root.setContent(new StackPane());
                        shown[0] = sample.openDemo(root.getContent());
                    } else {
                        shown[0] = sample.create();
                        var scroll = new ScrollPane(new StackPane(shown[0]));
                        scroll.setFitToWidth(true);
                        root.setContent(scroll);
                    }
                    scene.addPostLayoutPulseListener(pulsed);
                });
                FxPlatform.waitOut(Duration.millis(300));
                FxPlatform.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
                var settled = FxPlatform.runAndWait(() -> controls(shown[0]));
                if (shown[0] instanceof Shell demo) {
                    FxPlatform.runAndWait(() -> root.hideFullScreen(demo));
                }
                if (!frames.getFirst().equals(settled)) {
                    var first = new ArrayList<>(frames.getFirst());
                    first.removeAll(settled);
                    jumps.add(platform + " " + name + " " + first);
                }
            }
            FxPlatform.runAndWait(() -> scene.getWindow().hide());
        }
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.SYSTEM));
        assertEquals(List.of(), jumps, "controls that moved after the first frame");
    }

    // every control's place and size on the screen
    private static List<String> controls(Node content) {
        var lines = new ArrayList<String>();
        for (Node node : content.lookupAll("*")) {
            if (node instanceof Control control && control.isVisible()) {
                lines.add(control.getClass().getSimpleName() + control.getStyleClass() + " " + control.localToScene(control.getLayoutBounds()));
            }
        }
        return lines;
    }

    private static final Set<String> ANIMATED = Set.of("Progress and empty states");

    // past the pages' own motion when they show, then the pulses for 300 ms, about 18 with a running animation
    private static int pulsesAtRest(Scene scene) throws Exception {
        FxPlatform.waitOut(Duration.seconds(1));
        int pulses = FxPlatform.countPulses(scene, Duration.millis(300));
        FxPlatform.runAndWait(() -> scene.getWindow().hide());
        return pulses;
    }

    private static List<String> pulsingPages(MobileOs platform) throws Exception {
        var pulsing = new ArrayList<String>();
        for (SamplerPage sample : SamplerPages.all()) {
            if (ANIMATED.contains(sample.getName())) {
                continue;
            }
            // opened from its catalog
            var root = CatalogTest.startSampler(393, 852);
            if (sample.getGroup().equals(SamplerPages.CHECKS)) {
                CatalogTest.openCheck(root, sample.getName());
            } else {
                CatalogTest.open(CatalogTest.split(root), sample.getName());
            }
            int pulses = pulsesAtRest(root.getScene());
            // the one after the pause and a focused field's caret steps, where a running animation pulses about 18 times
            if (pulses > 5) {
                pulsing.add(platform + " " + sample.getName() + " " + pulses);
            }
        }
        return pulsing;
    }

    // ScreenReader.paneLine's pane, package-private in mobilefx-host: the nearest node above
    // with the role description "pane"
    private static Node paneOf(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (isPane(parent)) {
                return parent;
            }
        }
        return null;
    }

    private static boolean isPane(Node node) {
        return "pane".equals(node.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION));
    }

    private static List<String> texts(Node content) {
        return content.lookupAll(".label").stream().map(label -> ((Label) label).getText()).toList();
    }

    // The flat list before the groups: the page then, the page now, and the heading or the tab that it shows under
    // where another page took it in. A page under its own or a new name has none.
    private static final String[][] FORMER_PAGES = {
            {"Buttons", "Buttons", null},
            {"Text input", "Text fields", null},
            {"Selection", "Selection", null},
            {"Values", "Sliders and joysticks", "Slider"},
            {"Values", "Progress and empty states", "ProgressBar"},
            {"Joystick", "Sliders and joysticks", "Joystick"},
            {"Placeholders", "Progress and empty states", "Skeleton"},
            {"Pickers", "Pickers", null},
            {"Pickers", "Picker variants", "Spinner"},
            {"Date and time", "Date and time", null},
            {"Calendar", "Date and time pickers", "CalendarView, 2024 to 2028"},
            {"Cards", "Cards and sections", null},
            {"Carousel", "Carousels", null},
            {"Open choice box", "Open choice box", null},
            {"Open menu button", "Open menu button", null},
            {"Open combo box", "Open combo box", null},
            {"Menus at the bottom", "Menus at the bottom", null},
            {"Long menus", "Long menus", null},
            {"Menus", "Menus", null},
            {"Context menu", "Menus", "ContextMenu of a control"},
            {"Lists", "Lists", null},
            {"Long list", "Long list", null},
            {"Navigation", "Selection", "TabPane"},
            {"Overlays", "Dialogs and snackbars", null},
            {"Overlays", "Dialog layouts", "SceneDialog"},
            {"Stacked overlays", "Stacked overlays", null},
            {"Library rows", "Top app bars", "Title and actions"},
            {"Library rows", "Lists", "Swipe and reorder"},
            {"List items", "List variants", "List items"},
            {"Sections", "Cards and sections", "TitledPane"},
            {"Avatars", "Avatars and tags", "Avatar, small, medium, large and initials colored by name"},
            // its sheets and its snackbar are on the dialogs page, its empty state on the progress page
            {"Library forms", "Text fields", "FormField"},
            {"Library forms", "Dialogs and snackbars", "Sheets"},
            {"Library forms", "Progress and empty states", "EmptyState"},
            {"Shell", "Shell navigation", null},
            {"Navigation drawer", "Drawer and rail", null},
            {"Side sheet", "Drawer and rail", "Modules"},
            // the bottom app bar's and the search's pages are pushed from the large title's tab
            {"Bottom app bar", "Shell navigation", "Large title"},
            {"Large title", "Shell navigation", "Large title"},
            {"Medium title scrolled", "Medium title scrolled", null},
            {"Tab bar list", "Tab bar list", null},
            {"Text", "Text rendering", null},
            {"Screen reader", "Screen reader", null},
            {"Keyboard pan", "Keyboard pan", null},
            {"Popover", "Sheets and popovers", null},
            {"Popover compact", "Popover compact", null},
            {"Photo viewer", "Photos", null},
            {"Sheet detents", "Sheets and popovers", "Sheet with two detents"},
            {"Wide shell", "Drawer and rail", null},
            {"Edit menu", "Edit menu", null},
            {"Search", "Shell navigation", "Large title"},
            {"Open search view", "Open search view", null},
            {"FXML", "FXML", null},
            // pages since the groups
            {"Tabs and pages", "Tabs and pages", null},
            {"Input masks", "Input masks", null},
            {"Typography", "Typography", null},
            {"Color", "Color", null},
            {"Icons", "Icons", null},
            {"Chat", "Chat", null},
            {"Emoji", "Text rendering", "Common emoji"},
            {"Tags in rows", "Avatars and tags", "Tags in rows"},
            {"Scrolling", "Scroll panes", null},
            {"Dialog over the keyboard", "Focus and keyboard", null},
            {"Rows and fields", "Bars, rows and fields", null},
            {"Custom content in a sheet", "Dialogs and snackbars", "Custom content in a sheet"},
            {"List rows with controls", "Lists", "Disclosure and switch"},
            {"Orientation lock", "Orientation lock", "Push a landscape page with the screen on"}};
}
