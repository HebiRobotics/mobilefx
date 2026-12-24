package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tabs as the floating tab bar at the top of the iPad, from the regular width on while the tab sidebar is hidden.
 * It is a capsule as wide as its items, centered at the top of the safe area. Tabs that do not fit are split into pages
 * behind chevrons. The button that shows the sidebar is in the bar where the sidebar can show, and badges are beside
 * the label of their tab. The title of a pushed page is in a row below the bar, and the title of a first page is
 * hidden. The buttons of the top bars are beside the tab bar in the same row, and taps beside it go to the top bar. A
 * page without a top bar starts below that row. The tab bar also stays over a page that hides it, and above a page with
 * a bottom bar. The pages continue under the home indicator at the bottom. Below the regular width, on the iPhone, at a
 * compact height, and on Android the tab bar does not move to the top.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
public class ShellTopTabBarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void capsuleAtTheTopFromTheRegularWidth() {
        for (double width : new double[]{690, 834, 1210}) {
            String what = "at " + width;
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.IOS, width, 834);
                layOut(shell, width, 834);
                var tabBar = (Region) shell.lookup(".tab-bar");
                assertTrue(shell.getPseudoClassStates().contains(TOP_TABS), what);
                assertTrue(isShown(tabBar), what);
                assertNull(((BorderPane) shell.lookup(".frame")).getBottom(), what + " no bar at the bottom");
                var capsule = Nodes.getSceneBounds(tabBar);
                assertEquals(SAFE_TOP, capsule.getMinY(), what + " at the safe area's top");
                assertEquals(44, capsule.getHeight(), what);
                assertEquals(width / 2, capsule.getCenterX(), 0.5, what + " centered");
                assertEquals(tabBar.prefWidth(-1), capsule.getWidth(), 0.5, what + " as wide as its items");
                var first = (Region) tabBar.lookup("#tab-first");
                assertEquals(36, first.getHeight(), what);
                assertEquals(capsule.getMinY() + 4, Nodes.getSceneBounds(first).getMinY(), what);
                assertFalse(isShown(first.lookup(".pill")), what + " no icon");
                assertEquals(Nodes.getSceneBounds(first).getMaxX(), Nodes.getSceneBounds(tabBar.lookup("#tab-second")).getMinX(), 0.5, what + " side by side");
                assertEquals(0, shell.getCurrentPage().getBottomContentInset(), what + " no inset for a tab bar");
                assertEquals(834 - 20, Nodes.getSceneBounds(shell.getCurrentPage().getContent()).getMaxY(), what + " the content above the home indicator");
            });
        }
    }

    @FxTest
    public void bottomBarBelowTheRegularWidth() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 689, 834);
            layOut(shell, 689, 834);
            var tabBar = (Region) shell.lookup(".tab-bar");
            assertFalse(shell.getPseudoClassStates().contains(TOP_TABS));
            assertEquals(834, Nodes.getSceneBounds(tabBar).getMaxY(), "at the bottom");
            assertEquals(689, tabBar.getWidth(), "across the width");
            assertTrue(isShown(tabBar.lookup("#tab-first .pill")), "with the icons");

            layOut(shell, 834, 834);
            assertEquals(SAFE_TOP, Nodes.getSceneBounds(tabBar).getMinY(), "at the top from the regular width");
            layOut(shell, 689, 834);
            assertEquals(834, Nodes.getSceneBounds(tabBar).getMaxY(), "and back");
            assertEquals(689, tabBar.getWidth());
        });
    }

    @FxTest
    public void showButtonWhereTheSidebarCanShow() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 834, 834);
            layOut(shell, 834, 834);
            assertTrue(isShown(show(shell)), "for the sidebar over the pages below its width");

            layOut(shell, 1210, 834);
            var tabBar = (Region) shell.lookup(".tab-bar");
            var show = (Region) show(shell);
            assertTrue(isShown(show));
            assertSame(show, tabBar.getChildrenUnmodifiable().stream().filter(Node::isManaged).findFirst().orElseThrow(), "the first item");
            assertEquals(56, show.getWidth());
            assertEquals(36, show.getHeight());
            assertEquals(Nodes.getSceneBounds(show).getMaxX(), Nodes.getSceneBounds(tabBar.lookup("#tab-first")).getMinX(), 0.5);
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), "in place of the top bar's");
            assertEquals(0, shell.getCurrentPage().getTopAppBar().lookupAll(".sidebar-button").size());

            fire(show);
            layOut(shell, 1210, 834);
            assertTrue(shell.isSidebarExpanded());
            assertTrue(isShown(shell.lookup(".rail")), "the sidebar");
            assertFalse(shell.getPseudoClassStates().contains(TOP_TABS));
            assertFalse(isShown(tabBar), "in place of the tab bar");
            assertTrue(isShown(shell.lookup(".rail .sidebar-toggle")), "with its hide button");

            fire(shell.lookup(".rail .sidebar-toggle"));
            layOut(shell, 1210, 834);
            assertTrue(isShown(tabBar), "the tab bar at the top again");
            assertSame(tabBar, shell.lookup("#tab-first").getParent());
            assertTrue(isShown(show));
        });
    }

    @FxTest
    public void titleInARowBelow() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("", new StackPane()));
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            show(shell, MobileOs.IOS, 1210, 834);
            layOut(shell, 1210, 834);
            var root = shell.getCurrentPage().getTopAppBar();
            assertEquals(SAFE_TOP + ROW, root.getHeight(), "an untitled page keeps the one row");

            var detail = new Page("Detail", new StackPane());
            shell.push(detail);
            FxTestToolkit.waitForIdle();
            layOut(shell, 1210, 834);
            var bar = detail.getTopAppBar();
            assertEquals(SAFE_TOP + 2 * ROW, bar.getHeight(), "the title's row below");
            var title = Nodes.getSceneBounds(bar.lookup(".title"));
            assertEquals(SAFE_TOP + ROW, title.getMinY(), "below the tab bar");
            assertEquals(605, title.getCenterX(), 0.5, "centered on the bar");
            var capsule = Nodes.getSceneBounds(shell.lookup(".tab-bar"));
            assertTrue(Nodes.getSceneBounds(bar.getNavigationIcon()).getMaxX() <= capsule.getMinX(), "the back button beside the tab bar");
            var back = Nodes.getSceneBounds(bar.getNavigationIcon());
            assertTrue(back.getMinY() >= SAFE_TOP && back.getMaxY() <= SAFE_TOP + ROW, "in its row");

            select(shell, "Second");
            layOut(shell, 1210, 834);
            var second = shell.getCurrentPage().getTopAppBar();
            assertEquals(SAFE_TOP + ROW, second.getHeight(), "a titled first page keeps the one row");
            assertFalse(isShown(second.lookup(".title")), "without its title, as UIKit's");

            layOut(shell, 400, 834);
            assertEquals(SAFE_TOP + ROW, shell.getCurrentPage().getTopAppBar().getHeight(), "one row below the regular width");
        });
    }

    // a title with a subtitle and a graphic is in a row below the tab bar, as high as the row of a bar with a subtitle
    @FxTest
    public void subtitledTitleInARowBelowClearOfTheTabBar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("", new StackPane()));
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            show(shell, MobileOs.IOS, 1210, 834);
            var detail = new Page("Chat", new StackPane());
            detail.getTopAppBar().setTitleGraphic(new Avatar("HEBI Support"));
            detail.getTopAppBar().setSubtitle("Online");
            shell.push(detail);
            FxTestToolkit.waitForIdle();
            layOut(shell, 1210, 834);
            var bar = detail.getTopAppBar();
            var capsule = Nodes.getSceneBounds(shell.lookup(".tab-bar"));
            var title = Nodes.getSceneBounds(bar.lookup(".title"));
            assertTrue(title.getMinY() >= capsule.getMaxY(), "title at " + title + " below the tab bar at " + capsule);
            assertTrue(title.getMaxY() <= Nodes.getSceneBounds(bar).getMaxY(), "within the bar");
        });
    }

    @FxTest
    public void keptOverAPageThatHidesTheTabBar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 834, 834);
            shell.getScene().getPreferences().setReducedMotion(false);
            layOut(shell, 834, 834);
            var detail = new Page("Detail", new StackPane());
            detail.setTabBarVisible(false);
            shell.push(detail);
            FxTestToolkit.waitForIdle();
            layOut(shell, 834, 834);
            var tabBar = shell.lookup(".tab-bar");
            assertTrue(isShown(tabBar), "as UIKit keeps it");
            assertEquals(1, tabBar.getOpacity(), "not faded out");
            assertEquals(SAFE_TOP, Nodes.getSceneBounds(tabBar).getMinY());
            assertEquals(0, detail.getBottomContentInset());

            shell.back();
            FxTestToolkit.waitForIdle();
            layOut(shell, 834, 834);
            assertTrue(isShown(tabBar));
            assertEquals(1, tabBar.getOpacity());
        });
    }

    @FxTest
    public void badgeBesideTheLabel() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            var second = shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            second.setBadge("3");
            show(shell, MobileOs.IOS, 834, 834);
            layOut(shell, 834, 834);
            var tabBar = shell.lookup(".tab-bar");
            var badge = tabBar.lookup("#tab-second .badge-count");
            assertTrue(isShown(badge), "shown without the icon's pill");
            var label = Nodes.getSceneBounds(tabBar.lookup("#tab-second .label"));
            var at = Nodes.getSceneBounds(badge);
            assertEquals(label.getMaxX(), at.getMinX(), 0.5, "beside the label");
            assertEquals(label.getMinY(), at.getCenterY(), 0.5, "at its top");
            assertEquals(44, Nodes.getSceneBounds(tabBar).getHeight(), "the capsule's height");

            layOut(shell, 689, 834);
            assertTrue(isShown(tabBar.lookup("#tab-second .pill .badge-count")), "at the icon in the bar at the bottom");
        });
    }

    @FxTest
    public void tabsPageWhereTheyDoNotFit() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var tabs = new ArrayList<Shell.Tab>();
            for (int i = 1; i <= 10; i++) {
                tabs.add(shell.addTab("Library " + i, Icons.CHECK, new Page("Library " + i, new StackPane())));
            }
            show(shell, MobileOs.IOS, 1210, 834);
            layOut(shell, 1210, 834);
            var tabBar = (Region) shell.lookup(".tab-bar");
            var previous = tabBar.lookup(".tab-page");
            var next = tabBar.lookupAll(".tab-page").stream().filter(pager -> pager != previous).findFirst().orElseThrow();
            assertEquals(Messages.get("tabs.next.ios"), next.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertEquals(Messages.get("tabs.previous.ios"), previous.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            var first = shownTabs(tabs);
            assertTrue(first.size() > 1 && first.size() < 10, "a page of " + first.size());
            assertSame(tabs.getFirst().button, first.getFirst());
            double width = 0;
            for (var tab : first) {
                assertEquals(((Region) tab).prefWidth(-1), ((Region) tab).getWidth(), 0.5, "at its width");
                width += ((Region) tab).getWidth();
            }
            assertTrue(width <= 436, "within the item area: " + width);
            var after = (Region) tabs.get(first.size()).button;
            assertTrue(width + after.prefWidth(-1) > 436, "the next tab would not fit whole");
            assertTrue(isShown(show(shell)), "the show button");
            assertEquals(Nodes.getSceneBounds(show(shell)).getMaxX(), Nodes.getSceneBounds(first.getFirst()).getMinX(), 0.5, "first, then the tabs");
            assertFalse(isShown(previous), "no way back on the first page");
            assertTrue(isShown(next));
            var at = Nodes.getSceneBounds(next);
            assertEquals(26.5, at.getWidth(), 0.5, "on whole pixels");
            assertEquals(36, at.getHeight());
            assertEquals(Nodes.getSceneBounds(first.getLast()).getMaxX(), at.getMinX(), 0.5, "after the page's tabs");
            assertEquals(Nodes.getSceneBounds(tabBar).getMaxX() - 4, at.getMaxX(), 0.5, "at the end");

            fire(next);
            layOut(shell, 1210, 834);
            var second = shownTabs(tabs);
            assertSame(after, second.getFirst(), "the next page");
            assertTrue(isShown(previous));
            assertEquals(26.5, Nodes.getSceneBounds(previous).getWidth(), 0.5);
            assertEquals(Nodes.getSceneBounds(show(shell)).getMaxX(), Nodes.getSceneBounds(previous).getMinX(), 0.5, "after the show button");
            assertEquals(Nodes.getSceneBounds(previous).getMaxX(), Nodes.getSceneBounds(second.getFirst()).getMinX(), 0.5, "before the tabs");
            assertEquals(605, Nodes.getSceneBounds(tabBar).getCenterX(), 0.5, "centered as wide as its items");

            fire(previous);
            layOut(shell, 1210, 834);
            assertEquals(first, shownTabs(tabs), "back");
            fire(next);
            layOut(shell, 1210, 834);
            shell.select(tabs.get(1));
            FxTestToolkit.waitForIdle();
            layOut(shell, 1210, 834);
            assertEquals(first, shownTabs(tabs), "the selected tab's page after a selection from elsewhere");
            shell.select(tabs.getLast());
            FxTestToolkit.waitForIdle();
            layOut(shell, 1210, 834);
            assertTrue(shownTabs(tabs).contains(tabs.getLast().button));
        });
    }

    @FxTest
    public void barButtonsBesideTheTabBar() {
        FxTestToolkit.runAndWait(() -> {
            var first = new Page("First", new StackPane());
            for (var icon : new Icons[]{Icons.CHECK, Icons.REFRESH, Icons.CLOSE, Icons.MENU}) {
                first.getTopAppBar().getActions().add(new IconButton(icon, () -> {}));
            }
            var shell = shell(first, "Second", "Third", "Fourth", "Fifth");
            show(shell, MobileOs.IOS, 690, 834);
            layOut(shell, 690, 834);
            var capsule = Nodes.getSceneBounds(shell.lookup(".tab-bar"));
            var bar = first.getTopAppBar();
            var shown = bar.getActions().stream().filter(ShellTopTabBarTest::isShown).toList();
            assertTrue(shown.size() < 4, "the others in the overflow menu: " + shown.size());
            assertTrue(isShown(bar.lookup(".overflow")));
            for (var button : shown) {
                assertTrue(Nodes.getSceneBounds(button).getMinX() >= capsule.getMaxX(), "an action beside the tab bar " + Nodes.getSceneBounds(button));
            }
            assertTrue(Nodes.getSceneBounds(bar.lookup(".overflow")).getMinX() >= capsule.getMaxX(), "the overflow button beside it");
            assertTrue(Nodes.getSceneBounds(bar.lookup(".overflow")).getMaxX() <= 690);

            shell.push(new Page("Detail", new StackPane()));
            FxTestToolkit.waitForIdle();
            layOut(shell, 690, 834);
            var back = Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar().getNavigationIcon());
            assertTrue(back.getMaxX() <= capsule.getMinX(), "the back button before it " + back);
        });
    }

    @FxTest
    public void tiledPanesKeepTheirButtonsBesideTheTabBar() {
        FxTestToolkit.runAndWait(() -> {
            var list = new Page("List", new StackPane());
            list.getTopAppBar().getActions().addAll(new IconButton(Icons.CHECK, () -> {}), new IconButton(Icons.REFRESH, () -> {}));
            var split = new ListDetailPage(list, new Page("", new StackPane()));
            var shell = shell(split, "Second", "Third", "Fourth");
            show(shell, MobileOs.IOS, 840, 834);
            var detail = new Page("Detail", new StackPane());
            detail.getTopAppBar().setNavigationIcon(new IconButton(Icons.CLOSE, () -> {}));
            detail.getTopAppBar().getActions().add(new IconButton(Icons.MENU, () -> {}));
            split.showDetail(detail);
            layOut(shell, 840, 834);
            layOut(shell, 840, 834);
            var capsule = Nodes.getSceneBounds(shell.lookup(".tab-bar"));
            var listBar = Nodes.getSceneBounds(list.getTopAppBar());
            assertTrue(capsule.getMinX() < listBar.getMaxX() && capsule.getMaxX() > listBar.getMaxX(), "over the list bar's end " + capsule);
            for (var button : list.getTopAppBar().getActions()) {
                if (isShown(button)) {
                    var at = Nodes.getSceneBounds(button);
                    assertTrue(at.getMaxX() <= capsule.getMinX(), "the list's action before the tab bar " + at);
                }
            }
            assertTrue(list.getTopAppBar().getActions().stream().anyMatch(ShellTopTabBarTest::isShown), "an action left");
            var close = Nodes.getSceneBounds(detail.getTopAppBar().getNavigationIcon());
            assertTrue(close.getMinX() >= capsule.getMaxX(), "the detail's navigation beyond it " + close);
            var menu = Nodes.getSceneBounds(detail.getTopAppBar().getActions().getFirst());
            assertTrue(menu.getMinX() >= close.getMaxX() && menu.getMaxX() <= 840, "the detail's action after it " + menu);
        });
    }

    @FxTest
    public void collapsedTitleHidesUnderTheTabBar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 1210, 834);
            layOut(shell, 1210, 834);
            var rows = new VBox();
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var detail = new Page("Detail", scroll);
            detail.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            shell.push(detail);
            FxTestToolkit.waitForIdle();
            layOut(shell, 1210, 834);
            double range = rows.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
            scroll.setVvalue(200 / range);
            layOut(shell, 1210, 834);
            assertFalse(detail.getTopAppBar().getLargeTitle().isVisible(), "collapsed");
            assertFalse(detail.getTopAppBar().lookup(".title").isVisible(), "the bar's title under the tab bar");
        });
    }

    @FxTest
    public void contentBelowTheRowWithoutATopBar() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var first = new Page("First", content);
            first.setTopAppBarVisible(false);
            var shell = shell(first, "Second");
            show(shell, MobileOs.IOS, 834, 834);
            layOut(shell, 834, 834);
            assertEquals(SAFE_TOP + ROW, Nodes.getSceneBounds(content).getMinY(), "below the tab bar's row, as UIKit's safe area");

            layOut(shell, 600, 834);
            assertEquals(SAFE_TOP, Nodes.getSceneBounds(content).getMinY(), "below the status bar with the tab bar at the bottom");
        });
    }

    @FxTest
    public void tapBesideTheTabBarReachesTheTopBar() {
        FxTestToolkit.runAndWait(() -> {
            var first = new Page("First", new StackPane());
            var action = new IconButton(Icons.CHECK, () -> {});
            first.getTopAppBar().getActions().add(action);
            var shell = shell(first, "Second");
            show(shell, MobileOs.IOS, 834, 834);
            layOut(shell, 834, 834);
            var at = Nodes.getSceneBounds(action);
            assertTrue(at.getMinX() >= Nodes.getSceneBounds(shell.lookup(".tab-bar")).getMaxX(), "beside the tab bar");
            assertTrue(at.getMinY() >= SAFE_TOP && at.getMaxY() <= SAFE_TOP + ROW, "in its row");
            var root = shell.getScene().getRoot();
            assertTrue(isIn(pick(root, at.getCenterX(), at.getCenterY()), action), "through the tab bar's layer");
            var capsule = Nodes.getSceneBounds(shell.lookup(".tab-bar"));
            assertTrue(isIn(pick(root, capsule.getCenterX(), capsule.getCenterY()), shell.lookup(".tab-bar")), "the capsule its own");
        });
    }

    @FxTest
    public void bottomBarBelowTheTabBarAtTheTop() {
        FxTestToolkit.runAndWait(() -> {
            var first = new Page("First", new StackPane());
            var bottomBar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {}));
            first.setBottomAppBar(bottomBar);
            var shell = shell(first, "Second");
            show(shell, MobileOs.IOS, 834, 834);
            layOut(shell, 834, 834);
            assertTrue(shell.getPseudoClassStates().contains(TOP_TABS));
            var tabBar = shell.lookup(".tab-bar");
            assertTrue(isShown(tabBar), "the tab bar");
            assertEquals(SAFE_TOP, Nodes.getSceneBounds(tabBar).getMinY(), "at the top");
            assertTrue(isShown(bottomBar), "the bottom bar");
            assertEquals(834, Nodes.getSceneBounds(bottomBar).getMaxY(), "at the bottom");
            assertSame(tabBar, ((BorderPane) tabBar.getParent()).getTop(), "the tab bar in the top slot");
            assertSame(bottomBar, ((BorderPane) bottomBar.getParent()).getBottom(), "the bottom bar in the bottom slot");
            assertTrue(first.getBottomContentInset() > 0, "the page's end under the bottom bar");
        });
    }

    // The backgrounds of a list and its detail page reach the bottom of the window, and the content ends above the home
    // indicator. The same as beside the sidebar.
    @FxTest
    public void panesRunOnUnderTheHomeIndicator() {
        FxTestToolkit.runAndWait(() -> {
            for (boolean scrolls : new boolean[]{true, false}) {
                String what = scrolls ? "beside a scroller" : "beside content that does not scroll";
                var row = new Region();
                row.setMinHeight(2000);
                var scroll = Page.createGroupedScrollPane(row);
                var list = new Page("List", scroll);
                var content = scrolls ? Page.createScrollPane(new VBox()) : new StackPane();
                var shell = shell(MobileOs.IOS, 1210, 834);
                layOut(shell, 1210, 834);
                shell.push(new ListDetailPage(list, new Page("Detail", content)));
                FxTestToolkit.waitForIdle();
                layOut(shell, 1210, 834);
                scroll.setVvalue(1);
                layOut(shell, 1210, 834);
                for (Node pane : new Node[]{scroll, content}) {
                    assertEquals(834, Nodes.getSceneBounds(pane.getParent().getParent()).getMaxY(), what);
                }
                assertEquals(scroll.getBackground(), ((Region) scroll.getParent().getParent()).getBackground(), what + " in the list's background");
                assertEquals(814, Nodes.getSceneBounds(row).getMaxY(), 0.5, what + " the list's end");
                var bar = scroll.lookupAll(".scroll-bar").stream().map(ScrollBar.class::cast)
                        .filter(candidate -> candidate.getOrientation() == Orientation.VERTICAL).findFirst().orElseThrow();
                assertTrue(Nodes.getSceneBounds(bar.lookup(".thumb")).getMaxY() <= 814, what + " its scroll bar " + Nodes.getSceneBounds(bar.lookup(".thumb")));
                assertEquals(scrolls ? 834 : 814, Nodes.getSceneBounds(content).getMaxY(), what);
            }
        });
    }

    @FxTest
    public void barsOverThePageKeepOutOfTheHomeIndicator() {
        FxTestToolkit.runAndWait(() -> {
            for (boolean scrolls : new boolean[]{true, false}) {
                String what = scrolls ? "over a scroller" : "over content that does not scroll";
                var first = new Page("First", scrolls ? Page.createScrollPane(new VBox()) : new StackPane());
                var shell = shell(first, "Second");
                show(shell, MobileOs.IOS, 1210, 834);
                layOut(shell, 1210, 834);
                var snackbar = new Snackbar("Saved");
                snackbar.setStyle("-mobile-snackbar-side: bottom");
                snackbar.show(shell);
                layOut(shell, 1210, 834);
                assertEquals(814 - 8, Nodes.getSceneBounds(snackbar.getBar()).getMaxY(), 0.5, what + " a snackbar");

                var toolbar = new FloatingToolbar(new IconButton(Icons.SEARCH, () -> {}));
                first.setFloatingToolbar(toolbar);
                layOut(shell, 1210, 834);
                var at = Nodes.getSceneBounds(toolbar);
                assertEquals(scrolls ? 834 - 16 : 814 - 16, at.getMaxY(), 0.5, what + " a floating toolbar");
                assertEquals(at.getMinY() - 8, Nodes.getSceneBounds(snackbar.getBar()).getMaxY(), 0.5, what + " a snackbar above it");
                snackbar.hide();
            }
        });
    }

    @FxTest
    public void sidebarOverThePagesKeepsOutOfTheHomeIndicator() {
        FxTestToolkit.runAndWait(() -> {
            for (boolean scrolls : new boolean[]{true, false}) {
                String what = scrolls ? "over a scroller" : "over content that does not scroll";
                var shell = shell(new Page("First", scrolls ? Page.createScrollPane(new VBox()) : new StackPane()), "Second");
                show(shell, MobileOs.IOS, 834, 834);
                layOut(shell, 834, 834);
                shell.setSidebarExpanded(true);
                layOut(shell, 834, 834);
                var rail = (Region) shell.lookup(".rail");
                assertTrue(isShown(rail), what);
                assertEquals(834, Nodes.getSceneBounds(rail).getMaxY(), what);
                assertEquals(814, Nodes.getSceneBounds(rail).getMaxY() - rail.getPadding().getBottom(), what + " its rows");
            }
        });
    }

    @FxTest
    public void iPhoneKeepsTheBottomBar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            show(shell, MobileOs.IOS, 393, 852, new Insets(59, 0, 34, 0));
            layOut(shell, 393, 852);
            assertFalse(shell.getPseudoClassStates().contains(TOP_TABS));
            var tabBar = (Region) shell.lookup(".tab-bar");
            assertTrue(isShown(tabBar));
            assertEquals(852, Nodes.getSceneBounds(tabBar).getMaxY(), "at the bottom, over the home indicator");
            assertEquals(393, tabBar.getWidth(), "across the width");
            assertTrue(isShown(tabBar.lookup("#tab-first .pill")), "with the icons");
            assertEquals(59, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinY() + shell.getCurrentPage().getTopAppBar().snappedTopInset(),
                    "the top bar's row below the status bar");
            assertTrue(shell.getCurrentPage().getBottomContentInset() > 0, "the page's end under the bar");
        });
    }

    @FxTest
    public void doesNotMinimizeOnScroll() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", scroll));
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            shell.setTabBarMinimizesOnScroll(true);
            show(shell, MobileOs.IOS, 834, 834);
            layOut(shell, 834, 834);
            double width = shell.lookup(".tab-bar").getLayoutBounds().getWidth();
            scroll.setVvalue(0.5);
            layOut(shell, 834, 834);
            FxTestToolkit.waitForIdle();
            layOut(shell, 834, 834);
            assertTrue(isShown(shell.lookup("#tab-second")));
            assertEquals(width, shell.lookup(".tab-bar").getLayoutBounds().getWidth());
        });
    }

    @FxTest
    public void compactHeightKeepsTheBottomBar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 1210, 500);
            layOut(shell, 1210, 500);
            var tabBar = (Region) shell.lookup(".tab-bar");
            assertFalse(shell.getPseudoClassStates().contains(TOP_TABS));
            assertEquals(500, Nodes.getSceneBounds(tabBar).getMaxY(), "at the bottom");
            assertEquals(1210, tabBar.getWidth());
            assertFalse(isShown(show(shell)));
            assertEquals(1, shell.getCurrentPage().getTopAppBar().lookupAll(".sidebar-button").size(), "the top bar's show button");
        });
    }

    @FxTest
    public void androidKeepsItsBars() {
        for (double width : new double[]{400, 834}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.ANDROID, width, 834);
                layOut(shell, width, 834);
                assertFalse(shell.getPseudoClassStates().contains(TOP_TABS), "at " + width);
                var tabBar = (Region) shell.lookup(".tab-bar");
                if (width == 400) {
                    assertTrue(isShown(tabBar));
                    assertEquals(834, Nodes.getSceneBounds(tabBar).getMaxY(), "at the bottom");
                    assertEquals(400, tabBar.getWidth());
                } else {
                    assertTrue(isShown(shell.lookup(".rail")), "the rail");
                    assertFalse(isShown(tabBar));
                }
            });
        }
    }

    private static Node show(Shell shell) {
        return shell.lookup(".tab-bar > .sidebar-toggle");
    }

    private static boolean isShown(Node node) {
        for (var at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        return node != null;
    }

    private static Shell shell(MobileOs platform, double width, double height) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
        shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
        return show(shell, platform, width, height);
    }

    // The topmost node that a tap at a point of the scene reaches. Children come before their parent, as in Region, and
    // a region with pickOnBounds false is only hit where it draws.
    private static Node pick(Node node, double x, double y) {
        if (!node.isVisible() || node.isMouseTransparent()) {
            return null;
        }
        if (node instanceof Parent parent) {
            var children = parent.getChildrenUnmodifiable();
            for (int i = children.size() - 1; i >= 0; i--) {
                var picked = pick(children.get(i), x, y);
                if (picked != null) {
                    return picked;
                }
            }
        }
        return node.contains(node.sceneToLocal(x, y)) ? node : null;
    }

    private static boolean isIn(Node node, Node ancestor) {
        for (var at = node; at != null; at = at.getParent()) {
            if (at == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static List<Node> shownTabs(List<Shell.Tab> tabs) {
        return tabs.stream().<Node>map(tab -> tab.button).filter(ShellTopTabBarTest::isShown).toList();
    }

    // the given page in the first tab, and more tabs with empty pages
    private static Shell shell(Page first, String... others) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, first);
        for (String other : others) {
            shell.addTab(other, Icons.REFRESH, new Page(other, new StackPane()));
        }
        return shell;
    }

    // in a scene with the safe area of an iPad, with the sidebar hidden, not laid out yet
    private static Shell show(Shell shell, MobileOs platform, double width, double height) {
        return show(shell, platform, width, height, new Insets(SAFE_TOP, 0, 20, 0));
    }

    private static Shell show(Shell shell, MobileOs platform, double width, double height, Insets safeArea) {
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(safeArea);
        shell.setSidebarExpanded(false);
        return shell;
    }

    private static void layOut(Shell shell, double width, double height) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, height);
        MobileRoot.of(shell).layout();
        // the chrome that changed with the size
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static void select(Shell shell, String tab) {
        fire(shell.lookup("#tab-" + tab.toLowerCase()));
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static final PseudoClass TOP_TABS = PseudoClass.getPseudoClass("top-tabs");
    private static final double SAFE_TOP = 32;
    // the height of the iOS bar row in the library
    private static final double ROW = 44;

}
