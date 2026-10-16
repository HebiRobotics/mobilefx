package us.hebi.mobile.ui.sampler;

import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.EmptyState;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.MobileTheme.Animations;
import us.hebi.mobile.ui.controls.Scrolling;
import us.hebi.mobile.ui.sampler.SamplerPages.SamplerPage;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's pages in their groups: every page of the flat list before them is still a page or shows under
 * its name on the page that took it in, the phone sampler's picker has the groups' names over their pages, and
 * a new page is a new screen to a screen reader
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
        assertEquals(List.of("Controls", "Menus", "Lists and content", "Navigation", "Overlays", "Checks"), List.copyOf(groups));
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
                    var content = page.create();
                    // in a scene, a shell has its tabs' labels once it is styled
                    new Scene(new StackPane(content)).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                    content.applyCss();
                    content.layout();
                    assertTrue(texts(content).contains(former[2]), at + " under " + former[2] + " in " + texts(content));
                }
            }
            assertEquals(SamplerPages.all().stream().map(SamplerPage::getName).toList(), SamplerPages.all().stream()
                    .map(SamplerPage::getName).filter(known::contains).toList(), "a page that the table does not have");
        });
    }

    // Lists' own top bar showed the iOS chevron on Android
    @Test
    public void libraryRowsBackIsThePlatforms() {
        FxPlatform.runAndWait(() -> {
            var lists = SamplerPages.all().stream().filter(page -> page.getName().equals("Lists")).findFirst().orElseThrow();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var content = lists.create();
                new Scene(new StackPane(content)).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                content.applyCss();
                var shown = content.lookupAll(".top-app-bar .icon").stream()
                        .filter(icon -> icon.isVisible() && icon.getStyleClass().contains(platform == MobileOs.IOS ? "icon-back" : "icon-arrow_back"))
                        .count();
                var other = content.lookupAll(".top-app-bar .icon").stream()
                        .filter(icon -> icon.isVisible() && icon.getStyleClass().contains(platform == MobileOs.IOS ? "icon-arrow_back" : "icon-back"))
                        .count();
                assertEquals(1, shown, platform + " its back glyph");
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
            var forms = SamplerPages.all().stream().filter(page -> page.getName().equals("Forms")).findFirst().orElseThrow();
            assertTrue(SamplerPages.refreshes(forms.create()), "Forms");
        });
    }

    @Test
    public void phonePickerShowsTheGroups() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var picker = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                MobileTheme.animationsProperty().set(Animations.OFF);
                return PagePicker.create();
            });
            // MobileSampler's bar in its root, which is the scene's, at an iPhone's size
            FxPlatform.showScene(() -> {
                var bar = new HBox(8, picker);
                bar.setAlignment(Pos.CENTER_LEFT);
                bar.setStyle("-fx-padding: 8 12 8 12");
                var frame = new BorderPane();
                frame.setTop(bar);
                return new Scene(new MobileRoot(frame));
            }, 393, 852);
            FxPlatform.waitForEvents();
            var shown = new ArrayList<Object>();
            FxPlatform.runAndWait(() -> {
                picker.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> shown.add(selected));
                picker.getSelectionModel().select(PagePicker.page(picker, 0));
                assertEquals("Buttons", String.valueOf(picker.getValue()), platform.name());
                picker.show();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var root = MobileRoot.of(picker);
                var titles = root.lookupAll(".scene-menu .label.title").stream().map(title -> ((Label) title).getText()).toList();
                assertEquals(List.of("Controls", "Menus", "Lists and content", "Navigation", "Overlays", "Checks"), titles, platform + " titles");
                // a menu's group line between the groups, none above the first
                assertEquals(titles.size() - 1, root.lookupAll(".scene-menu .separator").size(), platform + " lines");
                assertTrue(sceneY(root.lookup(".scene-menu .separator")) > sceneY(root.lookup(".scene-menu .label.title")), platform + " first line");
                var rows = root.lookupAll(".scene-menu .radio-menu-item").stream().map(row -> ((Label) row.lookup(".label")).getText()).toList();
                assertEquals(SamplerPages.all().stream().map(SamplerPage::getName).toList(), rows, platform + " pages");
                // each title above the first page of its group
                var first = sceneY(root.lookupAll(".scene-menu .radio-menu-item").iterator().next());
                var title = (Label) root.lookup(".scene-menu .label.title");
                assertTrue(sceneY(title) < first && title.getLayoutBounds().getHeight() > 0, platform + " Controls above Buttons");
                // its text where the pages' names start, as a menu's own section title
                var page = (Label) root.lookup(".scene-menu .radio-menu-item").lookup(".label");
                assertEquals(textX(page), textX(title), 0.5, platform + " Controls over Buttons");
                picker.hide();
                picker.getSelectionModel().select(PagePicker.page(picker, 1));
                assertEquals("Text input", String.valueOf(picker.getValue()), platform.name());
                assertEquals(2, shown.size(), platform + " only pages were selected " + shown);
            });
            FxPlatform.waitForEvents();
        }
    }

    // The menu scrolls the current page into its middle: the S20 showed Shell to Sheets above the menu's top
    @Test
    public void phonePickerShowsTheCurrentPage() throws Exception {
        var hidden = new ArrayList<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var picker = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                MobileTheme.animationsProperty().set(Animations.OFF);
                return PagePicker.create();
            });
            // the S20's 360 dp below its system bars, the iPhone's 393 pt
            FxPlatform.showScene(() -> {
                var bar = new HBox(8, picker);
                bar.setAlignment(Pos.CENTER_LEFT);
                bar.setStyle("-fx-padding: 8 12 8 12");
                var frame = new BorderPane();
                frame.setTop(bar);
                return new Scene(new MobileRoot(frame));
            }, platform == MobileOs.IOS ? 393 : 360, platform == MobileOs.IOS ? 852 : 720);
            FxPlatform.waitForEvents();
            for (int i = 0; i < SamplerPages.all().size(); i++) {
                int index = i;
                FxPlatform.runAndWait(() -> {
                    picker.getSelectionModel().select(PagePicker.page(picker, index));
                    picker.show();
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var root = MobileRoot.of(picker);
                    var rows = root.lookup(".scene-menu .menu-rows");
                    var checked = root.lookup(".scene-menu .radio-menu-item:checked");
                    assertEquals(String.valueOf(picker.getValue()), ((Label) checked.lookup(".label")).getText(), platform.name());
                    var visible = rows.localToScene(rows.getLayoutBounds());
                    var row = checked.localToScene(checked.getLayoutBounds());
                    if (row.getMinY() < visible.getMinY() - 0.5) {
                        hidden.add(platform + " " + picker.getValue() + " above");
                    } else if (row.getMaxY() > visible.getMaxY() + 0.5) {
                        hidden.add(platform + " " + picker.getValue() + " below");
                    }
                    picker.hide();
                });
                FxPlatform.waitForEvents();
            }
        }
        assertEquals(List.of(), hidden, "pages outside the menu");
    }

    // The pages swapped under the phone sampler's one root without a pane, so a screen reader sent no new screen and
    // stayed where the finger was. A shell's page in a page is a pane of its own, below the picker's
    @Test
    public void aNewPageIsANewScreen() throws Exception {
        var picker = FxPlatform.runAndWait(PagePicker::create);
        var frame = FxPlatform.runAndWait(() -> new BorderPane());
        var scene = FxPlatform.showScene(() -> {
            frame.setTop(new HBox(8, picker));
            return new Scene(new MobileRoot(frame));
        }, 393, 852);
        var lines = FxPlatform.runAndWait(() -> {
            var root = (MobileRoot) scene.getRoot();
            var sent = new ArrayList<String>();
            Node last = null;
            for (String name : List.of("Buttons", "Forms", "Forms", "Shell", "Buttons")) {
                var page = SamplerPages.all().stream().filter(sample -> sample.getName().equals(name)).findFirst().orElseThrow();
                if (!name.equals(String.valueOf(picker.getValue()))) {
                    picker.setValue(page);
                    frame.setCenter(page.create());
                    root.setContent(SamplerPages.screen(frame, page));
                    root.applyCss();
                    root.layout();
                }
                if (name.equals("Shell")) {
                    assertTrue(frame.getCenter().lookupAll(".page").stream().anyMatch(SamplerPagesTest::isPane), "the shell's page");
                }
                // the bar's picker is the tree's first element
                var pane = paneOf(picker);
                sent.add(pane == null || pane == last ? "" : "pane\t" + pane.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                last = pane;
            }
            return sent;
        });
        assertEquals(List.of("pane\tButtons", "pane\tForms", "", "pane\tShell", "pane\tButtons"), lines, "a line per new page");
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
        FxPlatform.runAndWait(() -> assertEquals(scroll.getViewportBounds().getHeight(), list.getPrefHeight(), "as tall as the viewport"));
    }

    // A page at rest asks for no pulse, a running animation or a layout in every pulse kept the phones pulsing at the
    // display's rate with nothing to draw. Selection's indeterminate progress turns, as the platforms' do. All pages of
    // a platform in one window first, page by page only to name the ones that pulse.
    @Test
    public void settledPagesRest() throws Exception {
        var pulsing = new ArrayList<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            var scene = FxPlatform.showScene(() -> {
                var pages = new VBox();
                for (SamplerPage sample : SamplerPages.all()) {
                    if (!sample.getName().equals("Selection")) {
                        pages.getChildren().add(sample.create());
                    }
                }
                var scroll = new ScrollPane(pages);
                scroll.setFitToWidth(true);
                Scrolling.install(scroll);
                var frame = new BorderPane(scroll);
                frame.setTop(new HBox(8, PagePicker.create(), SettingsMenu.create()));
                return new Scene(new MobileRoot(frame));
            }, 393, 852);
            if (pulsesAtRest(scene) > 5) {
                pulsing.addAll(pulsingPages(platform));
            }
        }
        assertEquals(List.of(), pulsing, "pages that pulse at rest");
    }

    // A page's controls are where they settle from its first frame on (MobileRoot.setContent): iOS's SegmentedControl was
    // 32 px high in it and 34 after, Android's DatePicker 213 px wide and 249 after, and the Popover page's tabs were laid
    // out as the rail's of the tablet-wide shell before it narrowed
    @Test
    public void pagesAreSettledInTheirFirstFrame() throws Exception {
        var jumps = new ArrayList<String>();
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = FxPlatform.runAndWait(() -> new MobileRoot());
            var scene = FxPlatform.showScene(() -> new Scene(root), 393, 852);
            FxPlatform.waitForEvents();
            for (String name : List.of("Selection", "Pickers", "Calendar", "Popover")) {
                var frames = new ArrayList<List<String>>();
                var content = FxPlatform.runAndWait(() -> SamplerPages.all().stream()
                        .filter(page -> page.getName().equals(name)).findFirst().orElseThrow().create());
                Runnable pulsed = () -> frames.add(controls(content));
                FxPlatform.runAndWait(() -> {
                    scene.addPostLayoutPulseListener(pulsed);
                    if (content.lookup(".shell") == null) {
                        var scroll = new ScrollPane(new StackPane(content));
                        scroll.setFitToWidth(true);
                        root.setContent(scroll);
                    } else {
                        root.setContent(content);
                    }
                });
                FxPlatform.waitOut(Duration.millis(300));
                FxPlatform.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
                var settled = FxPlatform.runAndWait(() -> controls(content));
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

    // past the pages' own motion when they show, then the pulses for 300 ms, about 18 with a running animation
    private static int pulsesAtRest(Scene scene) throws Exception {
        FxPlatform.waitOut(Duration.seconds(1));
        var pulses = new AtomicInteger();
        Runnable pulsed = pulses::incrementAndGet;
        FxPlatform.runAndWait(() -> scene.addPostLayoutPulseListener(pulsed));
        Thread.sleep(300);
        FxPlatform.runAndWait(() -> {
            scene.removePostLayoutPulseListener(pulsed);
            scene.getWindow().hide();
        });
        return pulses.get();
    }

    private static List<String> pulsingPages(MobileOs platform) throws Exception {
        var pulsing = new ArrayList<String>();
        for (SamplerPage sample : SamplerPages.all()) {
            if (sample.getName().equals("Selection")) {
                continue;
            }
            // MobileSampler's bar and page in its root, which is the scene's, and its scrolling without the stock bars
            var scene = FxPlatform.showScene(() -> {
                var content = sample.create();
                var frame = new BorderPane(content);
                if (content.lookup(".shell") == null) {
                    var scroll = new ScrollPane(new StackPane(content));
                    scroll.setFitToWidth(true);
                    Scrolling.install(scroll);
                    frame.setCenter(scroll);
                }
                frame.setTop(new HBox(8, PagePicker.create(), SettingsMenu.create()));
                return new Scene(new MobileRoot(SamplerPages.screen(frame, sample)));
            }, 393, 852);
            int pulses = pulsesAtRest(scene);
            // the one after the pause and a focused field's caret steps, where a running animation pulses about 18 times
            if (pulses > 5) {
                pulsing.add(platform + " " + sample.getName() + " " + pulses);
            }
        }
        return pulsing;
    }

    // ScreenReader.paneLine's pane in mobile-platform-jfx, which is not on the desktop's path: the nearest node above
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

    private static double sceneY(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinY();
    }

    private static double textX(Label label) {
        return label.localToScene(label.getLayoutBounds()).getMinX() + label.snappedLeftInset();
    }

    // The flat list before the groups: the page then, the page now, and the heading or the tab that it shows under
    // where another page took it in. A page under its own or a new name has none.
    private static final String[][] FORMER_PAGES = {
            {"Buttons", "Buttons", null},
            {"Text input", "Text input", null},
            {"Selection", "Selection", null},
            {"Values", "Selection", "Values"},
            {"Pickers", "Pickers", null},
            {"Date and time", "Pickers", "Date and time"},
            {"Calendar", "Calendar", null},
            {"Cards", "Cards", null},
            {"Carousel", "Cards", "Carousel"},
            {"Open choice box", "Open choice box", null},
            {"Open menu button", "Open menu button", null},
            {"Open combo box", "Open combo box", null},
            {"Menus at the bottom", "Menus at the bottom", null},
            {"Long menus", "Long menus", null},
            {"Context menu", "Menus", "Context menu"},
            {"Lists", "Lists", null},
            {"Long list", "Long list", null},
            {"Navigation", "Navigation", null},
            {"Overlays", "Overlays", null},
            {"Stacked overlays", "Stacked overlays", null},
            {"Library rows", "Lists", "Library rows"},
            {"List items", "Lists", "List items"},
            // its sheets and its snackbar are the Sheets page
            {"Library forms", "Forms", null},
            {"Library forms", "Sheets", null},
            {"Shell", "Shell", null},
            {"Navigation drawer", "Navigation drawer", null},
            {"Side sheet", "Side sheet", null},
            {"Bottom app bar", "Bars", "Bottom app bar"},
            {"Large title", "Bars", "Large title"},
            {"Medium title scrolled", "Medium title scrolled", null},
            {"Tab bar list", "Tab bar list", null},
            {"Text", "Text", null},
            {"Screen reader", "Screen reader", null},
            {"Keyboard pan", "Keyboard pan", null},
            {"Popover", "Popover", null},
            {"Popover compact", "Popover compact", null},
            {"Photo viewer", "Photo viewer", null},
            {"Sheet detents", "Sheet detents", null},
            {"Wide shell", "Wide shell", null},
            {"Edit menu", "Edit menu", null},
            {"Search", "Search", null},
            {"Open search view", "Open search view", null},
            {"FXML", "FXML", null}};

}
