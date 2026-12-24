package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.css.PseudoClass;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Pulses;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pages of the sampler in their groups. Every page of the former flat list is still a page or shows under its name
 * on another page. A screen reader announces each new page as a new screen.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public class SamplesTest {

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
    public void groupsInOrderWithTheChecksLast() {
        var groups = new LinkedHashSet<String>();
        String last = null;
        for (SamplerPage page : Samples.getAll()) {
            assertTrue(page.getGroup().equals(last) || groups.add(page.getGroup()), page + " apart from its group " + page.getGroup());
            last = page.getGroup();
        }
        assertEquals(List.of("Controls", "Lists and content", "Navigation and overlays", "Styles", "Demos", "Test pages"), List.copyOf(groups));
        assertEquals(Samples.getAll().size(), Samples.getAll().stream().map(SamplerPage::getName).distinct().count(), "a name once");
    }

    @Test
    public void noFormerPageIsLost() {
        FxTestToolkit.runAndWait(() -> {
            var known = new LinkedHashSet<String>();
            for (String[] former : FORMER_PAGES) {
                String at = former[0] + " on " + former[1];
                var page = Samples.getAll().stream().filter(sample -> sample.getName().equals(former[1])).findFirst()
                        .orElseThrow(() -> new AssertionError("no page for " + at));
                known.add(page.getName());
                if (former[2] != null) {
                    var root = new MobileRoot(page.createContent());
                    // the labels of the tabs only exist once the shell is styled in a scene
                    var scene = new Scene(root);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                    scene.getPreferences().setReducedMotion(true);
                    Region content = page.isDemo() ? page.openDemo(root.getContent()) : (Region) root.getContent();
                    content.applyCss();
                    content.layout();
                    assertTrue(texts(content).contains(former[2]), at + " under " + former[2] + " in " + texts(content));
                }
            }
            assertEquals(Samples.getAll().stream().map(SamplerPage::getName).toList(), Samples.getAll().stream()
                    .map(SamplerPage::getName).filter(known::contains).toList(), "a page that the table does not have");
        });
    }

    // Library rows' own top bar showed the iOS chevron on Android
    @Test
    public void libraryRowsBackIsThePlatforms() {
        FxTestToolkit.runAndWait(() -> {
            var rows = Samples.getAll().stream().filter(page -> page.getName().equals("Top app bars")).findFirst().orElseThrow();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var content = rows.createContent();
                new Scene(new StackPane(content)).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                content.applyCss();
                var shown = content.lookupAll(".top-app-bar .icon").stream()
                        .filter(icon -> icon.isVisible() && icon.getStyleClass().contains(platform.isIos() ? "icon-back" : "icon-arrow_back"))
                        .count();
                var other = content.lookupAll(".top-app-bar .icon").stream()
                        .filter(icon -> icon.isVisible() && icon.getStyleClass().contains(platform.isIos() ? "icon-arrow_back" : "icon-back"))
                        .count();
                assertEquals(2, shown, platform + " its back glyph in the two bars with one");
                assertEquals(0, other, platform + " the other one");
            }
        });
    }

    // Forms' empty state said "pull to refresh" on a page that the phone sampler gave no pull
    @Test
    public void aPageThatSaysPullToRefreshRefreshes() {
        FxTestToolkit.runAndWait(() -> {
            for (SamplerPage page : Samples.getAll()) {
                var content = page.createContent();
                if (content.lookupAll(".empty-state").stream().anyMatch(empty -> ((EmptyState) empty).getText().contains("pull to refresh"))) {
                    assertTrue(Samples.hasPullToRefresh(content), page.getName());
                }
            }
            var lists = Samples.getAll().stream().filter(page -> page.getName().equals("Lists")).findFirst().orElseThrow();
            assertTrue(Samples.hasPullToRefresh(lists.createContent()), "Lists");
        });
    }

    // Each page has to be a new screen for a screen reader. The phone sampler swapped the pages in one root without a
    // pane, so the screen reader got no new screen and stayed where the finger was. The page of a demo is a separate
    // pane over the one of the sampler.
    @FxTest
    public void aNewPageIsANewScreen() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        var root = CatalogPageTest.startSampler(393, 852);
        var shell = (Shell) root.getContent();
        var showcase = FxTestToolkit.runAndWait(() -> (ListDetailPage) shell.getCurrentPage());
        CatalogPageTest.open(showcase, "Adaptive Navigation");
        FxTestToolkit.waitForEvents();
        var demo = CatalogPageTest.openDemo(root);
        FxTestToolkit.runAndWait(() -> {
            var demoPane = paneOf(demo.getCurrentPage().getTopAppBar());
            assertEquals("Options", demoPane.queryAccessibleAttribute(AccessibleAttribute.TEXT), "the demo's page");
            root.hideFullScreen(demo);
        });
        var split = CatalogPageTest.components(root);
        var sent = new ArrayList<String>();
        Node last = null;
        String shown = null;
        for (String name : List.of("Buttons", "Text fields", "Text fields", "Buttons")) {
            if (!name.equals(shown)) {
                CatalogPageTest.open(split, name);
                shown = name;
                FxTestToolkit.waitForEvents();
            }
            var page = FxTestToolkit.runAndWait(shell::getCurrentPage);
            // the bar of the page is the first element of the tree
            var pane = FxTestToolkit.runAndWait(() -> paneOf(page.getTopAppBar()));
            sent.add(pane == null || pane == last ? "" : "pane	" + FxTestToolkit.runAndWait(() -> pane.queryAccessibleAttribute(AccessibleAttribute.TEXT)));
            last = pane;
        }
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.SYSTEM));
        assertEquals(List.of("pane	Buttons", "pane	Text fields", "", "pane	Buttons"), sent, "a line per new page");
    }

    // The long list requested a layout in every pulse in the scroll pane of the phone sampler, which kept the
    // Android 16 phone at 60 pulses/s
    @Test
    public void longListRestsInThePhoneSamplersScroll() throws Exception {
        var list = FxTestToolkit.runAndWait(() -> Samples.getAll().stream().filter(page -> page.getName().equals("Long list"))
                .findFirst().orElseThrow().createContent());
        var scroll = FxTestToolkit.runAndWait(() -> new ScrollPane(new StackPane(list)));
        var scene = FxTestToolkit.showScene(() -> {
            scroll.setFitToWidth(true);
            return new Scene(new MobileRoot(scroll));
        }, 393, 852);
        FxTestToolkit.waitForEvents();
        var layouts = new AtomicInteger();
        FxTestToolkit.runAndWait(() -> scene.getRoot().needsLayoutProperty().addListener((obs, old, needs) -> {
            if (needs) {
                layouts.incrementAndGet();
            }
        }));
        FxTestToolkit.waitForEvents();
        assertEquals(0, layouts.get(), "layouts requested at rest");
        FxTestToolkit.runAndWait(() -> assertEquals(scroll.getViewportBounds().getHeight(), list.getHeight(), "as tall as the viewport"));
    }

    // The close button of a demo stays in the bar of an iPhone when the bar also has the button of the drawer. It used
    // to go into the overflow after the actions of the page.
    @Test
    public void aDrawerDemosCloseStaysInTheBar() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 852);
        var shell = FxTestToolkit.runAndWait(() -> demo("Adaptive Navigation").openDemo(root.getContent()));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            // as narrow as the bar of a page with actions of its own
            shell.getCurrentPage().getTopAppBar().setMaxActions(2);
            options(shell).getLast().getSegments().get(1).fire();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertNotNull(shell.getDrawer(), "the drawer");
            var bar = shell.getCurrentPage().getTopAppBar();
            var close = bar.getActions().stream().filter(action -> action.getStyleClass().contains("close-button"))
                    .findFirst().orElseThrow();
            assertTrue(close.isVisible(), "in the bar, not in the overflow");
            assertTrue(bar.getActions().stream().anyMatch(action -> !action.isVisible()), "an action in the overflow");
            scene.getWindow().hide();
        });
    }

    // On a phone the demo closes at the start of the bar like every other demo, and has no option for the width. In a
    // wide window the close button makes room for the sidebar button. The menu button of a drawer takes the start until
    // the drawer is removed
    @Test
    public void adaptiveNavigationClosesAtTheStartOnAPhone() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 852);
        var shell = FxTestToolkit.runAndWait(() -> demo("Adaptive Navigation").openDemo(root.getContent()));
        FxTestToolkit.waitForEvents();
        var bar = FxTestToolkit.runAndWait(() -> shell.getCurrentPage().getTopAppBar());
        FxTestToolkit.runAndWait(() -> {
            assertTrue(isClose(bar.getNavigationIcon()), "at the start");
            assertTrue(bar.getActions().stream().noneMatch(SamplesTest::isClose), "not among the actions");
            assertEquals(1, options(shell).size(), "the drawer's option only");
            options(shell).getLast().getSegments().get(1).fire();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(isClose(bar.getNavigationIcon()), "the drawer's menu button");
            assertTrue(isClose(bar.getActions().getFirst()), "among the actions");
            options(shell).getLast().getSegments().getFirst().fire();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(isClose(bar.getNavigationIcon()), "back at the start");
            assertTrue(bar.getActions().stream().noneMatch(SamplesTest::isClose), "once");
            scene.getWindow().setWidth(1210);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(isClose(bar.getNavigationIcon()), "the start is the sidebar's");
            assertTrue(isClose(bar.getActions().getFirst()), "among the actions of a wide shell");
            assertEquals(2, options(shell).size(), "the width's option too");
            scene.getWindow().hide();
        });
    }

    private static boolean isClose(Node node) {
        return node != null && node.getStyleClass().contains("close-button");
    }

    // Android's Large title is smaller than its Title 1, and iOS's Subheadline is smaller than its Body
    @Test
    public void typographyIsSortedBySize() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                FxTestToolkit.runAndWait(() -> {
                    var page = TypographyPage.create();
                    new Scene(new StackPane(page)).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    page.applyCss();
                    // the text styles above the Material only header
                    var samples = page.getChildrenUnmodifiable().stream().takeWhile(node -> node instanceof VBox)
                            .filter(Node::isManaged).map(step -> (Label) ((VBox) step).getChildren().getFirst()).toList();
                    assertEquals(11, samples.stream().map(Label::getText).distinct().count(), platform + " styles");
                    assertEquals(11, samples.size(), platform + " each once");
                    var sizes = samples.stream().map(sample -> sample.getFont().getSize()).toList();
                    assertEquals(sizes.stream().sorted(Comparator.reverseOrder()).toList(), sizes, platform + " by size");
                });
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // The options of Adaptive navigation narrow the shell to a phone with the tab bar, or to a tablet with the rail in
    // Material and the tab bar at the top on the iPad. They also show the drawer as modal or beside the pages.
    @Test
    public void adaptiveNavigationsOptionsChangeTheShell() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
            var scene = FxTestToolkit.showScene(() -> new Scene(root), 1210, 834);
            var shell = FxTestToolkit.runAndWait(() -> demo("Adaptive Navigation").openDemo(root.getContent()));
            FxTestToolkit.waitForEvents();
            var options = FxTestToolkit.runAndWait(() -> options(shell));
            var width = options.getFirst().getSegments();
            var drawer = options.getLast().getSegments();
            FxTestToolkit.runAndWait(() -> {
                assertNull(shell.getDrawer(), platform + " tabs only");
                assertFalse(shell.lookupAll(".rail .tab").isEmpty(), platform + " the sidebar or the rail on a desktop");
                width.get(0).fire();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(Samples.PHONE_WIDTH, shell.getWidth(), platform + " a phone's width");
                assertEquals(Shell.WidthClass.COMPACT, shell.getWidthClass(), platform + " a phone");
                assertTrue(shell.lookupAll(".rail .tab").isEmpty(), platform + " the tab bar on a phone");
                width.get(1).fire();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(Samples.TABLET_WIDTH, shell.getWidth(), platform + " a tablet's width");
                if (platform.isAndroid()) {
                    assertFalse(shell.lookupAll(".rail .tab").isEmpty(), platform + " the rail on a tablet");
                } else {
                    assertTrue(shell.getPseudoClassStates().contains(PseudoClass.getPseudoClass("top-tabs")),
                            platform + " the tab bar at the top on a tablet");
                }
                width.get(2).fire();
                drawer.get(1).fire();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertNotNull(shell.getDrawer(), platform + " the drawer");
                assertFalse(shell.isDrawerTiled(), platform + " modal");
                drawer.get(2).fire();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(shell.isDrawerTiled(), platform + " beside the pages");
                drawer.get(0).fire();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertNull(shell.getDrawer(), platform + " off again");
                scene.getWindow().hide();
            });
        }
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
    }

    // the width and drawer options on the first tab of Adaptive Navigation
    private static List<SegmentedControl> options(Shell shell) {
        return shell.lookupAll(".segmented-control").stream().map(SegmentedControl.class::cast).toList();
    }

    // The info of a demo starts with the description, without the preview from the catalog. Below it are Show layers
    // for a demo with native views, and the frame counter. A pattern opens it with the info button in the bar.
    @Test
    public void aDemosInfoShowsItsDescriptionAndToggles() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 852);
        for (String name : List.of("Photos & Video", "Chat", "Native Maps")) {
            var page = demo(name);
            var shell = FxTestToolkit.runAndWait(() -> page.isPattern() ? new Shell(page.createPattern()) : page.openDemo(root.getContent()));
            if (page.isPattern()) {
                FxTestToolkit.runAndWait(() -> root.setContent(shell));
            }
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                if (page.isPattern()) {
                    ((IconButton) shell.getCurrentPage().getTopAppBar().getActions().getLast()).fire();
                } else {
                    DemoButtons.showInfo(shell);
                }
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var sheet = root.lookupAll(".bottom-sheet").stream().filter(node -> ((BottomSheet) node).isShowing())
                        .findFirst().orElseThrow();
                var intro = ((VBox) ((ScrollPane) sheet.lookup(".sheet-list")).getContent()).getChildren();
                assertEquals(page.getDescription(), ((Label) intro.get(0)).getText(), name);
                var rows = intro.subList(1, intro.size()).stream()
                        .flatMap(group -> group.lookupAll(".list-item").stream())
                        .map(row -> ((ListItem) row).getTitle()).toList();
                assertEquals(name.equals("Chat") ? List.of("Frame counter") : List.of("Show layers", "Frame counter"), rows, name);
                ((BottomSheet) sheet).hide();
                FxTestToolkit.waitForIdle();
                if (page.isDemo()) {
                    root.hideFullScreen(shell);
                }
            });
            FxTestToolkit.waitForEvents();
        }
        FxTestToolkit.runAndWait(() -> scene.getWindow().hide());
    }

    // Show layers in the intro of Maps outlines the map, which is the native view under the JavaFX search bar and
    // toolbars. Turning it off removes the outlines.
    @Test
    public void mapsShowsItsLayers() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 852);
        var shell = FxTestToolkit.runAndWait(() -> demo("Native Maps").openDemo(root.getContent()));
        FxTestToolkit.waitForEvents();
        var toggle = FxTestToolkit.runAndWait(() -> {
            shell.lookupAll(".maps .icon-button").stream()
                    .filter(node -> ((IconButton) node).getIcon() == Icons.SETTINGS)
                    .findFirst().orElseThrow().executeAccessibleAction(AccessibleAction.FIRE);
            FxTestToolkit.waitForIdle();
            return (Switch) root.lookup(".bottom-sheet .switch");
        });
        FxTestToolkit.runAndWait(toggle::fire);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(isShowingLayers(shell), "the overlay");
            var map = shell.lookup(".native-view");
            var outline = shell.lookup(".layers-native-view");
            assertNotNull(outline, "the map's outline");
            assertEquals(Nodes.getSceneBounds(map), Nodes.getSceneBounds(outline), "around the map");
            // the search bar and the toolbars each in an outline just outside them
            var outlines = shell.lookupAll(".layers-surface").stream().filter(Node::isVisible).map(Nodes::getSceneBounds).toList();
            var surfaces = new ArrayList<>(shell.lookupAll(".search-bar"));
            surfaces.addAll(shell.lookupAll(".floating-toolbar"));
            surfaces.removeIf(surface -> {
                for (var at = surface; at != null; at = at.getParent()) {
                    if (!at.isVisible()) {
                        return true;
                    }
                }
                return false;
            });
            assertEquals(3, surfaces.size(), "the search bar, the zoom and the buttons below it");
            assertEquals(surfaces.size(), outlines.size());
            for (var surface : surfaces) {
                var bounds = Nodes.getSceneBounds(surface);
                // room for the stroke of 2 px and for a skin that draws a fraction of a pixel past the control
                assertTrue(outlines.stream().anyMatch(around -> around.contains(bounds.getCenterX(), bounds.getCenterY())
                        && around.getMinX() >= bounds.getMinX() - 3 && around.getMaxX() <= bounds.getMaxX() + 3
                        && around.getMinY() >= bounds.getMinY() - 3 && around.getMaxY() <= bounds.getMaxY() + 3), surface + " " + bounds + " in " + outlines);
            }
            toggle.fire();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(isShowingLayers(shell), "off");
            assertNull(shell.lookup(".layers-native-view"), "no outline");
            assertNull(shell.lookup(".layers-surface"), "nothing left of them");
            scene.getWindow().hide();
        });
    }

    // The outline of a rotated surface rotates with it. The level of the camera had an upright box over the tilted
    // horizon.
    @Test
    public void aTurnedSurfacesOutlineTurnsWithIt() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        var line = FxTestToolkit.runAndWait(() -> {
            var region = new Region();
            region.setStyle("-fx-background-color: white; -fx-min-width: 110px; -fx-min-height: 2px;");
            region.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            region.setRotate(30);
            var level = new StackPane(region);
            level.getStyleClass().add("level");
            return region;
        });
        var shell = FxTestToolkit.runAndWait(() -> new Shell(new Page("Level", line.getParent())));
        var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        var layers = FxTestToolkit.runAndWait(() -> new LayerOutlines(shell, List.of("level")).showingProperty());
        FxTestToolkit.runAndWait(() -> layers.set(true));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var outline = (Rectangle) shell.lookup(".layers-surface");
            assertTrue(outline.isVisible());
            var transform = line.getLocalToSceneTransform();
            var along = outline.getLocalToSceneTransform();
            // the ends and the middle of the hairline, where the middle of the outline runs
            double middle = outline.getY() + outline.getHeight() / 2;
            assertEquals(1, middle, 0.01, "along the line");
            for (double x : new double[]{0, 55, 110}) {
                var expected = transform.transform(x, 1);
                var actual = along.transform(x, middle);
                assertEquals(expected.getX(), actual.getX(), 0.01, "x at " + x);
                assertEquals(expected.getY(), actual.getY(), 0.01, "y at " + x);
            }
            layers.set(false);
            scene.getWindow().hide();
        });
    }

    // On the phones, the last rows of the intro were cut off, although the sheet had room for them. The sheet has to
    // show the whole intro unless it is at the largest size, and a finger has to reach the last row. This covers every
    // demo on both phones, and the camera and Maps also in landscape.
    @FxTest
    public void everyRowOfADemosIntroCanBeReached() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                boolean ios = platform.isIos();
                for (SamplerPage demo : Samples.getAll().stream()
                        .filter(page -> page.isDemo() && !page.getGroup().equals("Test pages")).toList()) {
                    double width = ios ? 393 : 360;
                    double height = ios ? 852 : 800;
                    reachIntro(demo, width, height, ios ? new Insets(59, 0, 34, 0) : new Insets(24, 0, 48, 0));
                    if (demo.getName().equals("Native Camera") || demo.getName().equals("Native Maps")) {
                        reachIntro(demo, height, width, ios ? new Insets(0, 59, 21, 59) : new Insets(24, 48, 0, 24));
                    }
                }
            }
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemSafeArea(null));
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static void reachIntro(SamplerPage demo, double width, double height, Insets safeArea) throws Exception {
        String what = demo + " on " + MobileTheme.getPlatform() + " at " + width + " x " + height;
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(safeArea)));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxTestToolkit.showScene(() -> {
            var shown = new Scene(root);
            SamplerFonts.install(shown);
            return shown;
        }, width, height);
        var shell = FxTestToolkit.runAndWait(() -> demo.openDemo(root.getContent()));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> DemoButtons.showInfo(shell));
        FxTestToolkit.waitFor(Duration.seconds(1));
        var list = FxTestToolkit.runAndWait(() -> {
            var sheet = root.lookupAll(".bottom-sheet").stream()
                    .filter(node -> ((BottomSheet) node).isShowing() && node.lookup(".sheet-list") != null)
                    .reduce((first, last) -> last).orElseThrow(() -> new AssertionError(what + " no intro"));
            var scroll = (ScrollPane) sheet.lookup(".sheet-list");
            var intro = (Region) scroll.getContent();
            assertTrue(intro.getHeight() <= scroll.getViewportBounds().getHeight() || Nodes.getSceneBounds(sheet).getHeight() > 0.85 * height,
                    what + " the intro of " + intro.getHeight() + " px in a sheet of " + Nodes.getSceneBounds(sheet));
            return scroll;
        });
        // up the list from its start side, beside the switches, until it ends
        for (int i = 0; i < 8 && FxTestToolkit.runAndWait(() -> list.getVvalue() < list.getVmax()); i++) {
            FxTestToolkit.runAndWait(() -> {
                var at = Nodes.getSceneBounds(list);
                var from = new Point2D(at.getMinX() + 32, at.getMaxY() - 16);
                FakeTouch.swipe(scene, from, new Point2D(from.getX(), at.getMinY() + 16), Duration.millis(500));
            });
            FxTestToolkit.waitFor(Duration.seconds(1));
        }
        FxTestToolkit.runAndWait(() -> {
            var groups = ((Region) list.getContent()).getChildrenUnmodifiable();
            // the last row, or the description if no group follows it
            var last = Nodes.getSceneBounds(groups.getLast() instanceof ListGroup group ? group.getRows().getLast() : groups.getLast());
            var shown = Nodes.getSceneBounds(list);
            assertTrue(last.getMinY() >= shown.getMinY() && last.getMaxY() <= shown.getMaxY(),
                    what + " the last row at " + last + " in the list at " + shown);
            assertTrue(shown.getMaxY() <= height - safeArea.getBottom(), what + " above the system's bar");
            scene.getWindow().hide();
        });
    }

    // the layers' overlay over the shell
    private static boolean isShowingLayers(Shell shell) {
        return shell.getChildren().stream().anyMatch(child -> child.getStyleClass().contains("layers"));
    }

    private static SamplerPage demo(String name) {
        return Samples.getAll().stream().filter(page -> page.getName().equals(name)).findFirst().orElseThrow();
    }

    // A plain list in UIKit has the cap of the first header 39.0 pt below the controls of the bar. On the Lists and
    // Dialogs pages it was 6.3 pt below them (on the iPhone). The band is now 32 px below the bar on iOS, and a header
    // after rows is as before.
    @Test
    public void firstHeaderSitsBelowTheBar() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = CatalogPageTest.startSampler(393, 852);
            var split = CatalogPageTest.components(root);
            var shell = (Shell) root.getContent();
            for (String name : List.of("Lists", "Dialogs and snackbars")) {
                CatalogPageTest.open(split, name);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    var bar = page.getTopAppBar();
                    double below = Nodes.getSceneBounds(bar).getMaxY();
                    var headers = page.getContent().lookupAll(".list-header").stream().map(Region.class::cast).toList();
                    var first = headers.getFirst();
                    assertEquals(platform.isIos() ? 32 : 0, first.localToScene(0, first.snappedTopInset()).getY() - below, 0.5,
                            platform + " " + name);
                    assertEquals(platform.isIos() ? 22 : 0, headers.get(1).snappedTopInset(), 0.5, platform + " " + name + " after rows");
                });
            }
        }
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.SYSTEM));
    }

    // A page at rest must not request pulses. A running animation or a layout in every pulse kept the phones pulsing at
    // the display rate with nothing to draw. The exceptions are the progress page, where the indeterminate progress and
    // the skeletons move as on the platforms, and the Lottie page, where the visible scene loops. There is one test per
    // platform and page. It opens the page from the catalog, and then a demo over the sampler.
    @TestFactory
    @ExtendWith(FxTest.FxThreadExtension.class)
    public List<DynamicTest> settledPagesRest() {
        var tests = new ArrayList<DynamicTest>();
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            for (SamplerPage sample : Samples.getAll()) {
                if (!ANIMATED.contains(sample.getName())) {
                    tests.add(DynamicTest.dynamicTest(platform + " " + sample.getName(),
                            () -> assertEquals(List.of(), pulsingPage(platform, sample), "pulses at rest")));
                }
            }
        }
        return tests;
    }

    // The controls of a page have to be in their final place in the first frame (MobileRoot.setContent). The
    // SegmentedControl on iOS used to be 32 px high in the first frame and 34 px after it, and the DatePicker on
    // Android 213 px and then 249 px wide. The tabs of the Popover page were laid out for the rail of a tablet, before
    // the shell became narrow. A demo is opened over the sampler.
    @FxTest
    public void pagesAreSettledInTheirFirstFrame() throws Exception {
        var jumps = new ArrayList<String>();
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = FxTestToolkit.runAndWait(() -> new MobileRoot());
            var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 852);
            FxTestToolkit.waitForEvents();
            for (String name : List.of("Selection", "Pickers", "Sliders and joysticks", "Progress and empty states", "Date and time", "Popover compact")) {
                var frames = new ArrayList<List<String>>();
                var sample = Samples.getAll().stream().filter(page -> page.getName().equals(name)).findFirst().orElseThrow();
                var shown = new Node[1];
                Runnable pulsed = () -> frames.add(controls(shown[0]));
                FxTestToolkit.runAndWait(() -> {
                    if (sample.isDemo()) {
                        root.setContent(new StackPane());
                        shown[0] = sample.openDemo(root.getContent());
                    } else {
                        shown[0] = sample.createContent();
                        var scroll = new ScrollPane(new StackPane(shown[0]));
                        scroll.setFitToWidth(true);
                        root.setContent(scroll);
                    }
                    scene.addPostLayoutPulseListener(pulsed);
                });
                FxTestToolkit.waitFor(Duration.millis(300));
                FxTestToolkit.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
                var settled = FxTestToolkit.runAndWait(() -> controls(shown[0]));
                if (shown[0] instanceof Shell demo) {
                    FxTestToolkit.runAndWait(() -> root.hideFullScreen(demo));
                }
                if (!frames.getFirst().equals(settled)) {
                    var first = new ArrayList<>(frames.getFirst());
                    first.removeAll(settled);
                    jumps.add(platform + " " + name + " " + first);
                }
            }
            FxTestToolkit.runAndWait(() -> scene.getWindow().hide());
        }
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.SYSTEM));
        assertEquals(List.of(), jumps, "controls that moved after the first frame");
    }

    // the position and size of every control on the screen
    private static List<String> controls(Node content) {
        var lines = new ArrayList<String>();
        for (Node node : content.lookupAll("*")) {
            if (node instanceof Control control && control.isVisible()) {
                lines.add(control.getClass().getSimpleName() + control.getStyleClass() + " " + Nodes.getSceneBounds(control));
            }
        }
        return lines;
    }

    private static final Set<String> ANIMATED = Set.of("Progress and empty states", "Lottie Animations");

    // Waits until the motion of a new page is over, and then counts the pulses for 300 ms. A running animation has
    // about 18.
    private static int pulsesAtRest(Scene scene) throws Exception {
        FxTestToolkit.waitFor(Duration.seconds(1));
        int pulses = Pulses.countPulses(scene, Duration.millis(300));
        FxTestToolkit.runAndWait(() -> scene.getWindow().hide());
        return pulses;
    }

    private static List<String> pulsingPage(MobileOs platform, SamplerPage sample) throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
        var pulsing = new ArrayList<String>();
        // opened from its catalog
        var root = CatalogPageTest.startSampler(393, 852);
        if (sample.getGroup().equals(Samples.CHECKS)) {
            CatalogPageTest.openCheck(root, sample.getName());
        } else {
            CatalogPageTest.open(CatalogPageTest.components(root), sample.getName());
        }
        int pulses = pulsesAtRest(root.getScene());
        // allows the pulse after the pause and the caret of a focused field, while a running animation has about 18
        // pulses
        if (pulses > 5) {
            pulsing.add("catalog " + pulses);
        }
        if (sample.isDemo()) {
            var sampler = CatalogPageTest.startSampler(393, 852);
            FxTestToolkit.runAndWait(() -> sample.openDemo(sampler.getContent()));
            pulses = pulsesAtRest(sampler.getScene());
            if (pulses > 5) {
                pulsing.add("demo " + pulses);
            }
        }
        return pulsing;
    }

    // The nearest pane around the node, or the node itself, with the role description "pane". This is the same as in
    // ScreenReader.describePane, which is package-private in mobilefx-host.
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

    // The flat list before the groups. Each row has the former page, the current page, and the heading or tab of the
    // former page on the current page. The heading is null if there is none to check, such as for a page that still
    // exists under the old or a new name.
    private static final String[][] FORMER_PAGES = {
            {"Buttons", "Buttons", null},
            {"Text input", "Text fields", null},
            {"Selection", "Selection", null},
            {"Values", "Sliders and joysticks", "Slider"},
            {"Values", "Progress and empty states", "Progress bars"},
            {"Joystick", "Sliders and joysticks", "Joystick"},
            {"Keyboard", "On-screen keyboard", null},
            {"Keyboard", "Keyboard layouts", null},
            {"Keyboard looks", "Keyboard looks", null},
            {"Placeholders", "Progress and empty states", "Skeletons"},
            {"Pickers", "Pickers", null},
            {"Pickers", "Picker variants", "Spinner"},
            {"Date and time", "Date and time", null},
            {"Calendar", "Date and time pickers", "Years 2024 to 2028"},
            {"Cards", "Cards and sections", null},
            {"Carousel", "Carousels", null},
            {"Open choice box", "Open choice box", null},
            {"Open menu button", "Open menu button", null},
            {"Open combo box", "Open combo box", null},
            {"Menus at the bottom", "Menus at the bottom", null},
            {"Long menus", "Long menus", null},
            {"Menus", "Dialogs and snackbars", "Menus"},
            {"Context menu", "Dialogs and snackbars", "Context menu"},
            {"Lists", "Lists", null},
            {"Long list", "Long list", null},
            {"Pull stack from end", "Pull stack from end", null},
            {"Navigation", "Selection", "TabPane"},
            {"Overlays", "Dialogs and snackbars", null},
            {"Overlays", "Dialog layouts", "Scene dialogs"},
            {"Stacked overlays", "Stacked overlays", null},
            {"Library rows", "Top app bars", "Title and actions"},
            {"Library rows", "Lists", "Swipe and reorder"},
            {"List items", "List variants", "List items"},
            {"Sections", "Cards and sections", "Titled panes"},
            {"Avatars", "Avatars and tags", "Sizes and initials"},
            // its sheets and its snackbar are on the dialogs page, its empty state on the progress page
            {"Library forms", "Text fields", "FormField"},
            {"Library forms", "Dialogs and snackbars", "Sheets"},
            {"Library forms", "Progress and empty states", "Empty states"},
            {"Shell", "Shell navigation", null},
            {"Navigation drawer", "Adaptive Navigation", null},
            {"Side sheet", "Stacked overlays", null},
            // the pages of the bottom app bar and of the search are pushed from the tab with the large title
            {"Bottom app bar", "Shell navigation", "Large title"},
            {"Large title", "Shell navigation", "Large title"},
            {"Medium title scrolled", "Medium title scrolled", null},
            {"Tab bar list", "Tab bar list", null},
            {"Text", "Text rendering", null},
            {"Screen reader", "Screen reader", null},
            {"Keyboard pan", "Keyboard pan", null},
            {"Popover", "Dialogs and snackbars", "Detents and popover"},
            {"Popover compact", "Popover compact", null},
            {"Photo viewer", "Photos & Video", null},
            {"Sheet detents", "Dialogs and snackbars", "Detents and popover"},
            {"Wide shell", "Adaptive Navigation", null},
            {"Tablet chrome", "Adaptive Navigation", null},
            {"Tablet tabs", "Adaptive Navigation", null},
            {"Edit menu", "Edit menu", null},
            {"Search", "Shell navigation", "Large title"},
            {"Open search view", "Open search view", null},
            {"FXML", "FXML", null},
            // pages since the groups
            {"Tabs and pages", "Adaptive Navigation", null},
            {"Sheets and popovers", "Dialogs and snackbars", "Detents and popover"},
            {"Input masks", "Input masks", null},
            {"Typography", "Typography", null},
            {"Color", "Color", null},
            {"Icons", "Icons", null},
            {"Chat", "Chat", null},
            {"Sign in", "Sign-in Flow", null},
            {"Alerts", "Alerts Inbox", null},
            {"Shop", "Product Catalog", null},
            {"Teleop", "Native Camera", null},
            {"Maps", "Native Maps", null},
            {"PID controller", "Live Charts", null},
            {"3D viewer", "3D Viewer", null},
            {"Gallery", "Photos & Video", null},
            {"Tips", "Dialogs and snackbars", "Tooltips and tips"},
            {"Emoji", "Text rendering", "Common emoji"},
            {"Tags in rows", "Avatars and tags", "Tags in rows"},
            {"Scrolling", "Scroll panes", null},
            {"Dialog over the keyboard", "Focus and keyboard", null},
            {"Rows and fields", "Bars, rows, and fields", null},
            {"Custom content in a sheet", "Dialogs and snackbars", "Custom content in a sheet"},
            {"List rows with controls", "Lists", "Disclosure and switch"},
            {"Orientation lock", "Orientation lock", "Push a landscape page with the screen on"},
            {"Native Web View", "Hybrid Web View", null},
            {"Native Video", "Photos & Video", "Videos"},
            {"Web checks", "Web checks", null},
            {"Gesture checks", "Gesture checks", "No gesture yet"},
            {"Web browse", "Web browse", null},
            {"Wakeup latency", "Wakeup latency", null},
            {"Robot Teleop", "Robot Teleop", null},
            {"Onboarding", "Onboarding", null},
            {"Loading & Offline", "Loading & Offline", null},
            {"Lottie", "Lottie Animations", null},
            {"Platform Services", "Platform Services", null}};
}
