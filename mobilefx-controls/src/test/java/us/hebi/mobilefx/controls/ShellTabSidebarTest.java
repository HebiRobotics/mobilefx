package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tabs as the tab sidebar of the iPad from 1061 pt: rows in a column beside the pages, in place of the tab bar. A
 * button hides the sidebar, and a button in the tab bar at the top shows it again. At a compact height this button is
 * in the top bar of the first page. The sidebar hides when the width shrinks below 1061 pt, and stays shown or
 * hidden when the width grows past it. In portrait it is over the pages with a scrim below it. A tiled drawer takes its
 * place, and Android keeps its rail.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
public class ShellTabSidebarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void tabsInTheSidebarFromItsWidth() {
        for (double width : new double[]{1000, 1060, 1061, 1100}) {
            String what = "at " + width;
            FxTestToolkit.runAndWait(() -> {
                var shell = sidebar(width);
                layOut(shell, width);
                boolean sidebar = width >= 1061;
                var rail = (Region) shell.lookup(".rail");
                var tabBar = shell.lookup(".tab-bar");
                assertEquals(sidebar, isShown(rail), what + " sidebar");
                assertEquals(!sidebar, tabBar.isVisible(), what + " tab bar");
                assertEquals(sidebar, rail.lookup("#tab-first") != null, what + " the tabs in the sidebar");
                assertEquals(!sidebar, tabBar.lookup("#tab-first") != null, what + " the tabs in the tab bar");
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), what + " no show button");
                if (sidebar) {
                    assertEquals(280, rail.getWidth(), what);
                    assertEquals(280, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), what + " pages beside it");
                    assertTrue(isShown(toggle(shell)), what + " the hide button");
                    var row = (Region) rail.lookup("#tab-first");
                    assertEquals(44, row.getHeight(), what);
                    assertEquals(248, row.getWidth(), what);
                    assertEquals(16, Nodes.getSceneBounds(row).getMinX(), what + " inset");
                    assertEquals(248, ((Region) row.lookup(".pill")).getWidth(), what + " the selection the whole row");
                    assertEquals(44, Nodes.getSceneBounds(rail.lookup("#tab-second")).getMinY() - Nodes.getSceneBounds(row).getMinY(), what + " rows apart");
                }
            });
        }
    }

    @FxTest
    public void toggleHidesAndShowsTheSidebar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            fire(toggle(shell));
            layOut(shell, 1100);
            assertFalse(shell.isSidebarExpanded());
            assertFalse(isShown(shell.lookup(".rail")), "hidden");
            var tabBar = shell.lookup(".tab-bar");
            assertTrue(tabBar.isVisible(), "the tab bar");
            assertNotNull(tabBar.lookup("#tab-first"), "with the tabs");
            assertEquals(0, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), "the pages over the whole width");
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), "the show button in the tab bar at the top");
            var show = showButton(shell);
            assertTrue(isShown(show), "the show button");
            assertEquals(Icons.SHOW_SIDEBAR.getText(), show.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            select(shell, "Second");
            layOut(shell, 1100);
            assertTrue(isShown(showButton(shell)), "also on the next tab");
            var detail = new Page("Detail", new StackPane());
            shell.push(detail);
            assertTrue(detail.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"), "a pushed page's back button");
            shell.back();
            FxTestToolkit.waitForIdle();

            fire(showButton(shell));
            layOut(shell, 1100);
            assertTrue(shell.isSidebarExpanded());
            assertTrue(isShown(shell.lookup(".rail")), "shown again");
            assertFalse(tabBar.isVisible());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), "no show button");
            assertNotNull(shell.lookup(".rail #tab-second"));
        });
    }

    @FxTest
    public void pageWithoutTheTabBarKeepsTheSidebar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            var detail = new Page("Detail", new StackPane());
            detail.setTabBarVisible(false);
            shell.push(detail);
            FxTestToolkit.waitForIdle();
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")), "as hidesBottomBarWhenPushed under UIKit's sidebar");
            assertEquals(280, Nodes.getSceneBounds(detail.getTopAppBar()).getMinX(), "the page beside it");
            assertFalse(shell.lookup(".tab-bar").isVisible());

            fire(toggle(shell));
            layOut(shell, 1100);
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(shell.lookup(".tab-bar").isVisible(), "the tab bar at the top, which UIKit keeps over the page");
        });
    }

    // Beside a page that scrolls under the home indicator the sidebar extends under it as well, but its rows end above.
    // Beside a page that ends above the indicator the whole sidebar ends there too.
    @FxTest
    public void sidebarKeepsOutOfTheHomeIndicator() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", Page.createScrollPane(new VBox())));
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            shell.setSidebarExpanded(true);
            show(shell, MobileOs.IOS, 1100);
            shell.setSafeArea(new Insets(24, 0, 20, 0));
            layOut(shell, 1100);
            var rail = (Region) shell.lookup(".rail");
            assertTrue(isShown(rail));
            assertEquals(700, Nodes.getSceneBounds(rail).getMaxY(), "on under it beside a scroller");
            assertEquals(680, Nodes.getSceneBounds(rail).getMaxY() - rail.getPadding().getBottom(), "its rows above it");

            select(shell, "Second");
            layOut(shell, 1100);
            assertEquals(680, Nodes.getSceneBounds(rail).getMaxY(), "above it beside content that does not scroll");
            assertEquals(680, Nodes.getSceneBounds(rail).getMaxY() - rail.getPadding().getBottom());
        });
    }

    @FxTest
    public void sidebarKeepsOutOfTheHomeIndicatorBesideAPageUnderTheSystemBars() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var page = new Page("First", new StackPane());
            page.setExtendsUnderSystemBars(true);
            shell.addTab("First", Icons.CHECK, page);
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            shell.setSidebarExpanded(true);
            show(shell, MobileOs.IOS, 1100);
            shell.setSafeArea(new Insets(24, 0, 20, 0));
            layOut(shell, 1100);
            var rail = (Region) shell.lookup(".rail");
            assertTrue(isShown(rail));
            assertEquals(700, Nodes.getSceneBounds(rail).getMaxY(), "on under it");
            assertEquals(680, Nodes.getSceneBounds(rail).getMaxY() - rail.getPadding().getBottom(), "its rows above it");
        });
    }

    @FxTest
    public void usersChoiceSurvivesAWidthChangeAcrossIt() {
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            fire(toggle(shell));
            layOut(shell, 1000);
            assertFalse(shell.isSidebarExpanded());
            assertTrue(isShown(showButton(shell)), "the show button for the sidebar over the pages");
            layOut(shell, 1100);
            assertFalse(shell.isSidebarExpanded(), "still hidden, as UIKit keeps it through a rotation");
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(isShown(showButton(shell)), "the show button again");

            fire(showButton(shell));
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")), "shown");
        });
    }

    @FxTest
    public void sidebarOverThePagesInPortrait() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 834);
            layOut(shell, 834);
            var tabBar = (Region) shell.lookup(".tab-bar");
            assertSame(showButton(shell), tabBar.getChildrenUnmodifiable().stream().filter(Node::isManaged).findFirst().orElseThrow(), "the capsule's first item");
            assertTrue(isShown(showButton(shell)));
            assertFalse(isShown(shell.lookup(".rail")));
            double pageWidth = shell.getCurrentPage().getTopAppBar().getWidth();

            fire(showButton(shell));
            layOut(shell, 834);
            assertTrue(shell.isSidebarExpanded());
            var rail = (Region) shell.lookup(".rail");
            assertTrue(isShown(rail), "the sidebar");
            assertEquals(280, rail.getWidth());
            assertEquals(0, Nodes.getSceneBounds(rail).getMinX());
            assertNotNull(rail.lookup("#tab-second"), "with the tabs");
            assertTrue(isShown(toggle(shell)), "the hide button");
            assertTrue(isShown(scrim(shell)), "over a scrim");
            assertEquals(0, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), "the pages stay");
            assertEquals(pageWidth, shell.getCurrentPage().getTopAppBar().getWidth(), "and keep their width");
            assertFalse(tabBar.isVisible(), "no capsule");

            tap(scrim(shell));
            layOut(shell, 834);
            assertFalse(shell.isSidebarExpanded(), "a tap on the scrim closes it");
            assertEquals("First", shell.getSelectedTab().getText());
            assertFalse(isShown(rail));
            assertFalse(isShown(scrim(shell)));
            assertTrue(tabBar.isVisible(), "the capsule again");
            assertSame(showButton(shell), tabBar.getChildrenUnmodifiable().stream().filter(Node::isManaged).findFirst().orElseThrow());
            assertNotNull(tabBar.lookup("#tab-second"));

            fire(showButton(shell));
            layOut(shell, 834);
            fire(shell.lookup(".rail #tab-second"));
            layOut(shell, 834);
            assertEquals("Second", shell.getSelectedTab().getText(), "a row selects its tab");
            assertFalse(shell.isSidebarExpanded(), "and closes it");
            assertTrue(tabBar.isVisible());

            fire(showButton(shell));
            layOut(shell, 834);
            assertTrue(shell.back(), "back closes it");
            layOut(shell, 834);
            assertFalse(shell.isSidebarExpanded());
            assertFalse(isShown(rail));
            assertEquals("Second", shell.getSelectedTab().getText());

            fire(showButton(shell));
            layOut(shell, 834);
            fire(toggle(shell));
            layOut(shell, 834);
            assertFalse(shell.isSidebarExpanded(), "the hide button closes it");
        });
    }

    @FxTest
    public void sidebarOverThePagesSlidesWithMotion() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 834);
            shell.getScene().getPreferences().setReducedMotion(false);
            layOut(shell, 834);
            fire(showButton(shell));
            FxTestToolkit.advance(Duration.millis(32));
            layOut(shell, 834);
            var rail = shell.lookup(".rail");
            assertTrue(isShown(scrim(shell)));
            assertTrue(scrim(shell).getOpacity() > 0 && scrim(shell).getOpacity() < 1, "fading in at " + scrim(shell).getOpacity());
            assertTrue(Nodes.getSceneBounds(rail).getMinX() < 0 && Nodes.getSceneBounds(rail).getMinX() > -280, "sliding in at " + Nodes.getSceneBounds(rail).getMinX());
            FxTestToolkit.waitForIdle();
            layOut(shell, 834);
            assertEquals(0, Nodes.getSceneBounds(rail).getMinX());

            tap(scrim(shell));
            FxTestToolkit.advance(Duration.millis(32));
            layOut(shell, 834);
            assertTrue(isShown(rail), "until it has slid out");
            assertTrue(Nodes.getSceneBounds(rail).getMinX() < 0, "sliding out at " + Nodes.getSceneBounds(rail).getMinX());
            FxTestToolkit.waitForIdle();
            layOut(shell, 834);
            assertFalse(isShown(rail));
            assertFalse(isShown(scrim(shell)));
            assertTrue(shell.lookup(".tab-bar").isVisible());
        });
    }

    @FxTest
    public void sidebarOverThePagesTilesWhenWider() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 834);
            layOut(shell, 834);
            fire(showButton(shell));
            layOut(shell, 834);
            layOut(shell, 1210);
            assertTrue(shell.isSidebarExpanded(), "still shown");
            assertTrue(isShown(shell.lookup(".rail")));
            assertFalse(isShown(scrim(shell)), "beside the pages");
            assertEquals(280, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX());

            layOut(shell, 834);
            assertFalse(shell.isSidebarExpanded(), "the tab bar at the top in portrait");
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(isShown(showButton(shell)));
            assertEquals(0, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX());
        });
    }

    @FxTest
    public void appsOpenSidebarStartsHiddenInPortrait() {
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(834);
            layOut(shell, 834);
            assertFalse(shell.isSidebarExpanded());
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(shell.lookup(".tab-bar").isVisible(), "the capsule");
            assertTrue(isShown(showButton(shell)));
        });
    }

    @FxTest
    public void phoneKeepsTheAppsSidebarFlag() {
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(390);
            layOut(shell, 390);
            assertTrue(shell.isSidebarExpanded(), "no sidebar below the tab bar at the top's width");
            assertFalse(isShown(shell.lookup(".rail")));
        });
    }

    @FxTest
    public void opensCollapsedAsUIKitsAutomaticMode() {
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(1100);
            shell.setSidebarExpandable(false);
            layOut(shell, 1100);
            assertFalse(isShown(shell.lookup(".rail")));
            assertTrue(shell.lookup(".tab-bar").isVisible());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon());
            shell.setSidebarExpandable(true);
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")));
        });
    }

    @FxTest
    public void tiledDrawerTakesItsPlace() {
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(1100);
            var drawer = new NavigationDrawer("Title");
            drawer.addItem("First", Icons.CHECK, () -> {});
            shell.setDrawer(drawer);
            layOut(shell, 1100);
            assertTrue(shell.isDrawerTiled());
            assertFalse(isShown(shell.lookup(".rail")), "no tab sidebar");
            assertFalse(shell.lookup(".tab-bar").isVisible());
            assertSame(shell.lookup(".frame"), drawer.getParent());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon());

            // the menu button of the modal drawer is in the top bar, and the show button is in the tab bar at the top
            shell.setDrawerTileable(false);
            layOut(shell, 1100);
            assertTrue(isShown(shell.lookup(".rail")), "the tab sidebar beside a modal drawer");
            var navigation = shell.getCurrentPage().getTopAppBar().getNavigationIcon();
            assertEquals(Icons.MENU.getText(), navigation.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertTrue(isShown(toggle(shell)), "the hide button");
            layOut(shell, 1100, 500);
            assertFalse(isShown(toggle(shell)), "none at a compact height, where the show button has no place");
        });
    }

    @FxTest
    public void appsNavigationLeavesNoHideButtonAtACompactHeight() {
        FxTestToolkit.runAndWait(() -> {
            var first = new Page("First", new StackPane());
            first.getTopAppBar().setNavigationIcon(new IconButton(Icons.CLOSE, () -> {}));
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
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.ANDROID, width);
                layOut(shell, width);
                var rail = (Region) shell.lookup(".rail");
                assertTrue(isShown(rail), "at " + width);
                assertEquals(96, rail.getWidth(), "collapsed at " + width);
                assertFalse(isShown(toggle(shell)), "no hide button at " + width);
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon());
                shell.setSidebarExpanded(false);
                layOut(shell, width);
                assertTrue(isShown(rail), "the rail stays at " + width);
            });
        }
    }

    @FxTest
    public void rowsSelectAndShowBadges() {
        FxTestToolkit.runAndWait(() -> {
            var shell = sidebar(1100);
            layOut(shell, 1100);
            var second = shell.lookup(".rail #tab-second");
            fire(second);
            layOut(shell, 1100);
            assertEquals("Second", shell.getSelectedTab().getText());
            assertTrue(second.getPseudoClassStates().contains(SELECTED));
            assertFalse(shell.lookup(".rail #tab-first").getPseudoClassStates().contains(SELECTED));
            assertEquals(Boolean.TRUE, second.queryAccessibleAttribute(AccessibleAttribute.SELECTED));

            shell.getSelectedTab().setBadge("3");
            layOut(shell, 1100);
            assertTrue(isShown(second.lookup(".badge-count")), "the badge in the row");
            assertEquals(IconButton.getTextWithBadge("Second", "3"), second.getAccessibleText());
        });
    }

    @FxTest
    public void rowsWholeAfterAMinimizedTabBar() {
        FxTestToolkit.runAndWait(() -> {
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
            // the bar at the bottom, below the width of the one at the top
            show(shell, MobileOs.IOS, 600);
            layOut(shell, 600);
            shell.setSidebarExpanded(true);
            scroll.setVvalue(40 / (rows.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight()));
            layOut(shell, 600);
            FxTestToolkit.waitForIdle();
            var second = shell.lookup("#tab-second");
            assertFalse(second.isVisible(), "the tab bar minimized");

            layOut(shell, 1100);
            FxTestToolkit.waitForIdle();
            assertSame(second, shell.lookup(".rail #tab-second"));
            assertTrue(second.isVisible());
            assertFalse(second.isMouseTransparent(), "takes a tap");
            assertEquals(1, second.lookup(".icon").getOpacity(), "the icon back");
            fire(second);
            assertEquals("Second", shell.getSelectedTab().getText());
        });
    }

    @FxTest
    public void secondTabAddedLaterShowsTheSidebar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            show(shell, MobileOs.IOS, 1100);
            layOut(shell, 1100);
            assertFalse(isShown(shell.lookup(".rail")), "one tab, no sidebar");
            shell.setSidebarExpanded(false);
            layOut(shell, 1100);
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), "nothing to show for one tab");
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
        FxTestToolkit.runAndWait(() -> {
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
            fire(shell.getCurrentPage().getTopAppBar().getNavigationIcon());
            layOut(shell, 1100, 500);
            assertTrue(shell.isSidebarExpanded());
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon());
        });
    }

    // the number of show buttons in the top bar of the current page
    private static int showButtons(Shell shell) {
        return shell.getCurrentPage().getTopAppBar().lookupAll(".sidebar-button").size();
    }

    private static Node toggle(Shell shell) {
        return shell.lookup(".rail .sidebar-toggle");
    }

    // behind the sidebar over the pages
    private static Node scrim(Shell shell) {
        return shell.lookup(".rail-slot > .scrim");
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

    // with the sidebar open, like .tabSidebar of UITabBarController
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

    private static void select(Shell shell, String tab) {
        fire(shell.lookup("#tab-" + tab.toLowerCase()));
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static void tap(Node node) {
        var at = node.localToScene(node.getLayoutBounds().getWidth() - 5, 5);
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_PRESSED, at.getX(), at.getY()));
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_RELEASED, at.getX(), at.getY()));
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double sceneX, double sceneY) {
        return new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null);
    }

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
