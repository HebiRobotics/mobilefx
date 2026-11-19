package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tabs as the iPad's tab sidebar from 1061 pt: rows in a column beside the pages in place of the tab bar, a button
 * that hides it for the tab bar and one in the tab bar at the top that shows it again, on the first page's top bar at a
 * compact height, shown again after a width change across 1061 pt, a tiled drawer in its place. Android keeps its rail.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
public class ShellTabSidebarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void tabsInTheSidebarFromItsWidth() {
        for (double width : new double[]{1000, 1060, 1061, 1100}) {
            String what = "at " + width;
            FxTester.runAndWait(() -> {
                var shell = sidebar(width);
                layOut(shell, width);
                boolean sidebar = width >= 1061;
                var rail = (Region) shell.lookup(".rail");
                var tabBar = shell.lookup(".tab-bar");
                assertEquals(sidebar, isShown(rail), what + " sidebar");
                assertEquals(!sidebar, tabBar.isVisible(), what + " tab bar");
                assertEquals(sidebar, rail.lookup("#tab-first") != null, what + " the tabs in the sidebar");
                assertEquals(!sidebar, tabBar.lookup("#tab-first") != null, what + " the tabs in the tab bar");
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigation(), what + " no show button");
                if (sidebar) {
                    assertEquals(280, rail.getWidth(), what);
                    assertEquals(280, inScene(shell.getCurrentPage().getTopAppBar()).getMinX(), what + " pages beside it");
                    assertTrue(isShown(toggle(shell)), what + " the hide button");
                    var row = (Region) rail.lookup("#tab-first");
                    assertEquals(44, row.getHeight(), what);
                    assertEquals(248, row.getWidth(), what);
                    assertEquals(16, inScene(row).getMinX(), what + " inset");
                    assertEquals(248, ((Region) row.lookup(".pill")).getWidth(), what + " the selection the whole row");
                    assertEquals(44, inScene(rail.lookup("#tab-second")).getMinY() - inScene(row).getMinY(), what + " rows apart");
                }
            });
        }
    }

    @FxTest
    public void toggleHidesAndShowsTheSidebar() {
        FxTester.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            fire(toggle(shell));
            layOut(shell, 1100);
            assertFalse(shell.isSidebarExpanded());
            assertFalse(isShown(shell.lookup(".rail")), "hidden");
            var tabBar = shell.lookup(".tab-bar");
            assertTrue(tabBar.isVisible(), "the tab bar");
            assertNotNull(tabBar.lookup("#tab-first"), "with the tabs");
            assertEquals(0, inScene(shell.getCurrentPage().getTopAppBar()).getMinX(), "the pages over the whole width");
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigation(), "the show button in the tab bar at the top");
            var show = showButton(shell);
            assertTrue(isShown(show), "the show button");
            assertEquals(Icons.SHOW_SIDEBAR.getText(), show.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            select(shell, "Second");
            layOut(shell, 1100);
            assertTrue(isShown(showButton(shell)), "also on the next tab");
            var detail = new Page("Detail", new StackPane());
            shell.push(detail);
            assertTrue(detail.getTopAppBar().getNavigation().getStyleClass().contains("back-button"), "a pushed page's back button");
            shell.back();
            FxTester.finishTransitions();

            fire(showButton(shell));
            layOut(shell, 1100);
            assertTrue(shell.isSidebarExpanded());
            assertTrue(isShown(shell.lookup(".rail")), "shown again");
            assertFalse(tabBar.isVisible());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigation(), "no show button");
            assertNotNull(shell.lookup(".rail #tab-second"));
        });
    }

    @FxTest
    public void pageWithoutTheTabBarKeepsTheSidebar() {
        FxTester.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            var detail = new Page("Detail", new StackPane());
            detail.setTabBarVisible(false);
            shell.push(detail);
            FxTester.finishTransitions();
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")), "as hidesBottomBarWhenPushed under UIKit's sidebar");
            assertEquals(280, inScene(detail.getTopAppBar()).getMinX(), "the page beside it");
            assertFalse(shell.lookup(".tab-bar").isVisible());

            fire(toggle(shell));
            layOut(shell, 1100);
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(shell.lookup(".tab-bar").isVisible(), "the tab bar at the top, which UIKit keeps over the page");
        });
    }

    @FxTest
    public void usersChoiceSurvivesAWidthChangeAcrossIt() {
        FxTester.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            fire(toggle(shell));
            layOut(shell, 1000);
            assertFalse(shell.isSidebarExpanded());
            assertFalse(isShown(showButton(shell)), "no show button where there is no sidebar");
            layOut(shell, 1100);
            assertFalse(shell.isSidebarExpanded(), "still hidden, as UIKit keeps it through a rotation");
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(isShown(showButton(shell)), "the show button again");

            fire(showButton(shell));
            layOut(shell, 1000);
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")), "and shown stays shown");
        });
    }

    @FxTest
    public void opensCollapsedAsUIKitsAutomaticMode() {
        FxTester.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 1100);
            layOut(shell, 1100);
            assertFalse(shell.isSidebarExpanded());
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(shell.lookup(".tab-bar").isVisible());
            assertTrue(isShown(showButton(shell)), "the show button");
        });
    }

    @FxTest
    public void notExpandableKeepsTheTabBar() {
        FxTester.runAndWait(() -> {
            var shell = sidebar(1100);
            shell.setSidebarExpandable(false);
            layOut(shell, 1100);
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(shell.lookup(".tab-bar").isVisible());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigation());
            shell.setSidebarExpandable(true);
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")));
        });
    }

    @FxTest
    public void tiledDrawerTakesItsPlace() {
        FxTester.runAndWait(() -> {
            var shell = sidebar(1100);
            var drawer = new NavigationDrawer("Title");
            drawer.addItem("First", Icons.CHECK, () -> {});
            shell.setDrawer(drawer);
            layOut(shell, 1100);
            assertTrue(shell.isDrawerTiled());
            assertFalse(isShown(shell.lookup(".rail")), "no tab sidebar");
            assertFalse(shell.lookup(".tab-bar").isVisible());
            assertSame(shell.lookup(".frame"), drawer.getParent());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigation());

            // the modal drawer's menu button takes the top bar's place, the tab bar at the top has the show button
            shell.setTileDrawer(false);
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")), "the tab sidebar beside a modal drawer");
            var navigation = shell.getCurrentPage().getTopAppBar().getNavigation();
            assertEquals(Icons.MENU.getText(), navigation.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertTrue(isShown(toggle(shell)), "the hide button");
            layOut(shell, 1100, 500);
            assertFalse(isShown(toggle(shell)), "none at a compact height, where the show button has no place");
        });
    }

    @FxTest
    public void appsNavigationLeavesNoHideButtonAtACompactHeight() {
        FxTester.runAndWait(() -> {
            var first = new Page("First", new StackPane());
            first.getTopAppBar().setNavigation(new IconButton(Icons.CLOSE, () -> {}));
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, first);
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            shell.setSidebarExpanded(true);
            show(shell, MobileOs.IOS, 1100);
            layOut(shell, 1100);
            assertTrue(isShown(toggle(shell)), "the tab bar at the top has the show button");
            layOut(shell, 1100, 500);
            assertTrue(isShown(shell.lookup(".rail")));
            assertFalse(isShown(toggle(shell)), "the show button would have no place");
            select(shell, "Second");
            layOut(shell, 1100, 500);
            assertTrue(isShown(toggle(shell)), "on a tab whose first page has the place");
        });
    }

    @FxTest
    public void androidKeepsItsRail() {
        for (double width : new double[]{1000, 1100}) {
            FxTester.runAndWait(() -> {
                var shell = shell(MobileOs.ANDROID, width);
                layOut(shell, width);
                var rail = (Region) shell.lookup(".rail");
                assertTrue(isShown(rail), "at " + width);
                assertEquals(96, rail.getWidth(), "collapsed at " + width);
                assertFalse(isShown(toggle(shell)), "no hide button at " + width);
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigation());
                shell.setSidebarExpanded(false);
                layOut(shell, width);
                assertTrue(isShown(rail), "the rail stays at " + width);
            });
        }
    }

    @FxTest
    public void rowsSelectAndShowBadges() {
        FxTester.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            var second = shell.lookup(".rail #tab-second");
            fire(second);
            layOut(shell, 1100);
            assertEquals("Second", shell.getSelectedTab().getName());
            assertTrue(second.getPseudoClassStates().contains(SELECTED));
            assertFalse(shell.lookup(".rail #tab-first").getPseudoClassStates().contains(SELECTED));
            assertEquals(Boolean.TRUE, second.queryAccessibleAttribute(AccessibleAttribute.SELECTED));

            shell.getSelectedTab().setBadge("3");
            layOut(shell, 1100);
            assertTrue(isShown(second.lookup(".badge-count")), "the badge in the row");
            assertEquals(IconButton.withBadge("Second", "3"), second.getAccessibleText());
        });
    }

    @FxTest
    public void rowsWholeAfterAMinimizedTabBar() {
        FxTester.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 30; i++) {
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
            shell.setSidebarExpanded(true);
            // the bar at the bottom, below the width of the one at the top
            show(shell, MobileOs.IOS, 600);
            layOut(shell, 600);
            scroll.setVvalue(40 / (rows.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight()));
            layOut(shell, 600);
            FxTester.finishTransitions();
            var second = shell.lookup("#tab-second");
            assertFalse(second.isVisible(), "the tab bar minimized");

            layOut(shell, 1100);
            FxTester.finishTransitions();
            assertSame(second, shell.lookup(".rail #tab-second"));
            assertTrue(second.isVisible());
            assertFalse(second.isMouseTransparent(), "takes a tap");
            assertEquals(1, second.lookup(".icon").getOpacity(), "the icon back");
            fire(second);
            assertEquals("Second", shell.getSelectedTab().getName());
        });
    }

    @FxTest
    public void secondTabAddedLaterShowsTheSidebar() {
        FxTester.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            show(shell, MobileOs.IOS, 1100);
            layOut(shell, 1100);
            assertFalse(isShown(shell.lookup(".rail")), "one tab, no sidebar");
            shell.setSidebarExpanded(false);
            layOut(shell, 1100);
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigation(), "nothing to show for one tab");
            assertFalse(isShown(showButton(shell)));

            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            layOut(shell, 1100);
            assertTrue(isShown(showButton(shell)), "the show button once the tabs are two");
            assertEquals(0, showButtons(shell), "not on the top bar");
            assertNotNull(shell.lookup(".tab-bar #tab-second"));
            shell.setSidebarExpanded(true);
            layOut(shell, 1100);
            assertNotNull(shell.lookup(".rail #tab-second"));
            assertFalse(isShown(showButton(shell)));
        });
    }

    @FxTest
    public void lazyRootGetsOneShowButtonAtACompactHeight() {
        FxTester.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            shell.addTab("Second", Icons.REFRESH, tab -> new Page("Second", new StackPane()));
            show(shell, MobileOs.IOS, 1100);
            shell.setSidebarExpanded(false);
            layOut(shell, 1100, 500);
            select(shell, "Second");
            layOut(shell, 1100, 500);
            assertEquals("Second", shell.getCurrentPage().getTopAppBar().getTitle());
            assertEquals(1, showButtons(shell), "on the root made now");
            fire(shell.getCurrentPage().getTopAppBar().getNavigation());
            layOut(shell, 1100, 500);
            assertTrue(shell.isSidebarExpanded());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigation());
        });
    }

    // on the current page's top bar
    private static int showButtons(Shell shell) {
        return shell.getCurrentPage().getTopAppBar().lookupAll(".sidebar-button").size();
    }

    private static Node toggle(Shell shell) {
        return shell.lookup(".rail .sidebar-toggle");
    }

    // in the tab bar at the top
    private static Node showButton(Shell shell) {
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

    // with its sidebar open as UITabBarController's .tabSidebar
    private static Shell sidebar(double width) {
        var shell = shell(MobileOs.IOS, width);
        shell.setSidebarExpanded(true);
        return shell;
    }

    private static Shell shell(MobileOs platform, double width) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
        shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
        return show(shell, platform, width);
    }

    // in a scene, not yet laid out
    private static Shell show(Shell shell, MobileOs platform, double width) {
        var scene = new Scene(new MobileRoot(shell), width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        return shell;
    }

    private static void layOut(Shell shell, double width) {
        layOut(shell, width, 700);
    }

    private static void layOut(Shell shell, double width, double height) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, height);
        MobileRoot.of(shell).layout();
        // the chrome that changed with the width
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static void select(Shell shell, String tab) {
        fire(shell.lookup("#tab-" + tab.toLowerCase()));
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
