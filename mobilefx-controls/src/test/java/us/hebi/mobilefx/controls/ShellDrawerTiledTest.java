package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The items of the drawer beside the pages on a wide screen. On Android they are on the wide rail of Compose from the
 * medium width on, because the expanded rail replaces the navigation drawer. On the iPad they are the tab sidebar from
 * 1061 pt. They take the place of the tabs, and the top bar has no menu button. The drawer is modal again if the screen
 * gets narrower or the app opts out. On Android it is then a ModalWideNavigationRail with hideOnCollapse.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class ShellDrawerTiledTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void tilesFromThePlatformsWidth() {
        for (MobileOs platform : PLATFORMS) {
            for (double width : WIDTHS) {
                String what = platform + " at " + width;
                FxTestToolkit.runAndWait(() -> {
                    var shell = shell(platform, width);
                    var drawer = drawer(shell);
                    layOut(shell, width);
                    boolean tiled = tiles(platform, width);
                    boolean android = platform.isAndroid();
                    assertEquals(tiled, shell.isDrawerTiled(), what);
                    assertEquals(tiled, drawer.getPseudoClassStates().contains(TILED), what);
                    assertEquals(tiled && !android, drawer.getParent() == frame(shell), what + " in the frame");
                    assertFalse(drawer.isShowing(), what);
                    assertFalse(shell.isDrawerShowing(), what);
                    var rail = shell.lookup(".rail");
                    var tabBar = shell.lookup(".tab-bar");
                    boolean railShown = android && width >= 600;
                    assertEquals(railShown, rail != null && rail.isVisible(), what + " rail");
                    assertEquals(!tiled && !railShown, tabBar.isVisible(), what + " tab bar");
                    assertEquals(!tiled, shell.getCurrentPage().getTopAppBar().getNavigationIcon() != null, what + " menu button");
                    if (tiled && android) {
                        assertNotNull(rail.lookup("#drawer-first"), what + " the drawer's items on the rail");
                        assertNull(rail.lookup("#tab-first"), what + " in place of the tabs");
                        assertEquals(Nodes.getSceneBounds(rail).getMaxX(), Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), what + " pages beside it");
                    } else if (tiled) {
                        assertEquals(280, drawer.getPanel().getWidth(), what);
                        assertEquals(0, drawer.getPanel().getTranslateX(), what);
                        assertEquals(280, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), what + " pages beside it");
                    }
                });
            }
        }
    }

    @FxTest
    public void tiledDrawerStaysAsItsItemsNavigate() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 1210);
                var drawer = drawer(shell);
                layOut(shell, 1210);
                boolean android = platform.isAndroid();
                var place = drawer.getParent();
                assertSame(android ? null : frame(shell), place, platform + " beside the pages");
                var seen = new ArrayList<Boolean>();
                shell.drawerShowingProperty().addListener((obs, old, value) -> seen.add(value));
                shell.showDrawer();
                drawer.show(shell);
                assertSame(place, drawer.getParent(), platform + " stays");
                assertFalse(drawer.isShowing(), platform.toString());

                var second = (android ? shell.lookup(".rail") : drawer).lookup("#drawer-second");
                fire(second);
                assertEquals("Second", shell.getSelectedTab().getText(), platform + " the item's action");
                assertEquals("Second", drawer.getSelectedItem().getText(), platform.toString());
                assertTrue(second.getPseudoClassStates().contains(SELECTED), platform + " marks it");
                assertSame(place, drawer.getParent(), platform + " after the tap");
                shell.hideDrawer();
                drawer.hide();
                assertSame(place, drawer.getParent(), platform + " after a hide");
                assertTrue(shell.isDrawerTiled(), platform.toString());
                assertEquals(List.of(), seen, platform + " never modal");
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), platform + " the new tab's page");
            });
        }
    }

    @FxTest
    public void modalDrawerTilesAtOnceAndComesBackModal() {
        for (MobileOs platform : PLATFORMS) {
            boolean android = platform.isAndroid();
            double narrow = android ? 500 : 1060;
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, narrow);
                var drawer = drawer(shell);
                layOut(shell, narrow);
                shell.getScene().getPreferences().setReducedMotion(false);
                shell.showDrawer();
                assertTrue(shell.isDrawerShowing(), platform.toString());
                assertNotSame(frame(shell), drawer.getParent(), platform + " on its layer");

                layOut(shell, 1210);
                assertTrue(shell.isDrawerTiled(), platform.toString());
                assertSame(android ? null : frame(shell), drawer.getParent(), platform + " tiled");
                assertFalse(shell.isDrawerShowing(), platform + " no longer modal");
                assertNull(drawer.current, platform + " without motion");
                assertEquals(0, drawer.getPanel().getTranslateX(), platform.toString());
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), platform + " no menu button");

                layOut(shell, narrow);
                assertFalse(shell.isDrawerTiled(), platform.toString());
                assertNull(drawer.getParent(), platform + " modal and hidden");
                assertFalse(drawer.getPseudoClassStates().contains(TILED), platform.toString());
                assertFalse(shell.isDrawerShowing(), platform.toString());
                assertNotNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), platform + " the menu button again");
                if (android) {
                    assertNull(shell.lookup(".rail #drawer-first"), "off the rail");
                }
                shell.getScene().getPreferences().setReducedMotion(true);
                shell.showDrawer();
                assertTrue(drawer.isShowing(), platform + " opens again");
                assertTrue(drawer.lookup(".scrim").isVisible(), platform + " over its scrim");
            });
        }
    }

    @FxTest
    public void optOutStaysModal() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 1210);
                var drawer = drawer(shell);
                shell.setDrawerTileable(false);
                layOut(shell, 1210);
                assertFalse(shell.isDrawerTiled(), platform.toString());
                assertNotNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), platform + " menu button");
                if (platform.isAndroid()) {
                    assertNotNull(shell.lookup(".rail #tab-first"), "the tabs on the rail");
                    assertNull(shell.lookup(".rail #drawer-first"));
                }
                shell.showDrawer();
                assertTrue(shell.isDrawerShowing(), platform.toString());

                shell.setDrawerTileable(true);
                layOut(shell, 1210);
                assertTrue(shell.isDrawerTiled(), platform.toString());
                assertFalse(shell.isDrawerShowing(), platform.toString());
                assertSame(platform.isAndroid() ? null : frame(shell), drawer.getParent(), platform.toString());
            });
        }
    }

    @FxTest
    public void tiledDrawerKeepsOutOfTheSafeArea() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 1210);
                var drawer = drawer(shell);
                var page = shell.getCurrentPage();
                page.setExtendsUnderSystemBars(true);
                shell.safeAreaProperty().set(new Insets(24, 40, 20, 40));
                layOut(shell, 1210);
                assertTrue(shell.isDrawerTiled(), platform.toString());
                if (platform.isAndroid()) {
                    var padding = ((Region) shell.lookup(".rail")).getPadding();
                    assertEquals(24, padding.getTop(), platform.toString());
                    assertEquals(40, padding.getLeft(), platform.toString());
                } else {
                    var padding = drawer.getPanel().getPadding();
                    assertEquals(24, padding.getTop(), platform.toString());
                    assertEquals(20, padding.getBottom(), platform.toString());
                    assertEquals(40, padding.getLeft(), platform.toString());
                }
                assertEquals(0, page.getSafeArea().getLeft(), platform + " the pages' start");
                assertEquals(40, page.getSafeArea().getRight(), platform + " the pages' end");
            });
        }
    }

    // The drawer type of NavigationSuiteScaffold is the expanded rail at the expanded width, which the state of the app
    // expands. Its rows are the items of the drawer with the badge at the icon. The rail has no title, as in Compose,
    // and only one menu button, which collapses it.
    @FxTest
    public void expandedRailWithTheDrawersItems() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            var drawer = drawer(shell);
            drawer.getItems().get(1).setBadge("3");
            shell.setSidebarExpanded(true);
            layOut(shell, 1000);
            var rail = (Region) shell.lookup(".rail");
            assertTrue(shell.isSidebarExpanded());
            assertEquals(220, rail.getWidth(), "the least width for short labels");
            assertNull(shell.getCurrentPage().getTopAppBar().getNavigationIcon(), "no drawer button on the top bar");
            assertEquals(1, shell.lookupAll(".icon-button").stream().filter(Node::isVisible)
                    .filter(button -> button.getStyleClass().contains("icon-button")).count(), "one menu button");
            var menu = (IconButton) rail.lookup(".header > .icon-button");
            assertEquals(Chrome.MENU_OPEN, menu.getIcon());
            assertNull(rail.lookup(".headline"), "no title");
            var first = (Region) rail.lookup("#drawer-first");
            var pill = Nodes.getSceneBounds(first.lookup(".pill"));
            assertEquals(56, pill.getHeight(), "a row");
            assertEquals(20, pill.getMinX() - Nodes.getSceneBounds(rail).getMinX());
            assertTrue(first.getPseudoClassStates().contains(SELECTED), "the drawer's selected item");
            var second = rail.lookup("#drawer-second");
            var count = Nodes.getSceneBounds(second.lookup(".badge-count"));
            var icon = Nodes.getSceneBounds(second.lookup(".icon"));
            assertEquals(icon.getMaxX() - 12, count.getMinX(), 0.01, "the badge at the icon");
            assertEquals(Nodes.getSceneBounds(rail).getMaxX(), Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), "pushes the pages");

            fire(menu);
            layOut(shell, 1000);
            assertFalse(shell.isSidebarExpanded());
            assertEquals(96, rail.getWidth(), "collapsed");
            assertEquals(64, first.getHeight(), "the icon over the label");
            assertEquals(96, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX());

            fire(menu);
            layOut(shell, 1000);
            assertTrue(shell.isSidebarExpanded());
            assertEquals(220, rail.getWidth());
        });
    }

    // The content of the drawer is in the header of the expanded rail, 40 dp above the items. This is the same for a
    // rail beside the pages and over them. The collapsed rail does not show the content, and on a phone it is back in
    // the modal drawer.
    @FxTest
    public void drawerContentInTheExpandedRail() {
        for (double width : new double[]{1000, 700}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.ANDROID, width);
                var drawer = drawer(shell);
                var content = new StackPane();
                content.setId("account");
                content.setPrefSize(100, 48);
                drawer.setContent(content);
                layOut(shell, width);
                var rail = (Region) shell.lookup(".rail");
                assertFalse(shell.isSidebarExpanded());
                assertFalse(isShownIn(content, rail), width + " not collapsed");

                fire(rail.lookup(".header > .icon-button"));
                layOut(shell, width);
                assertTrue(isShownIn(content, rail), width + " expanded");
                var first = Nodes.getSceneBounds(rail.lookup("#drawer-first"));
                assertEquals(40, first.getMinY() - Nodes.getSceneBounds(content).getMaxY(), 0.01, width + " above the items");

                fire(rail.lookup(".header > .icon-button"));
                layOut(shell, width);
                assertFalse(isShownIn(content, rail), width + " collapsed again");

                layOut(shell, 500);
                assertSame(drawer.getBody(), content.getParent(), width + " back in the modal drawer");
                assertSame(content, drawer.getBody().getChildren().getLast(), width + " below the items");
            });
        }
    }

    // The collapsed rail with the items of the drawer at the medium width. Its menu button expands it over the pages.
    @FxTest
    public void mediumRailExpandsOverThePages() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 700);
            var drawer = drawer(shell);
            layOut(shell, 700);
            var rail = (Region) shell.lookup(".rail");
            assertFalse(shell.isSidebarExpanded());
            assertEquals(96, rail.getWidth());
            assertNotNull(rail.lookup("#drawer-second"));
            fire(rail.lookup(".header > .icon-button"));
            layOut(shell, 700);
            assertTrue(rail.getWidth() >= 220, "expanded at " + rail.getWidth());
            assertTrue(rail.getPseudoClassStates().contains(MODAL));
            assertEquals(96, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), "the pages keep their place");
            var scrim = rail.getParent().lookup(".scrim");
            assertTrue(scrim.isVisible());

            fire(rail.lookup("#drawer-second"));
            assertEquals("Second", shell.getSelectedTab().getText());
            assertSame(drawer.getItems().get(1), drawer.getSelectedItem());
            assertTrue(shell.isSidebarExpanded(), "a tap keeps it open as ModalWideNavigationRailSample");
            assertTrue(shell.back());
            assertFalse(shell.isSidebarExpanded());
        });
    }

    // ModalWideNavigationRail with hideOnCollapse on a phone. The menu button of the top bar opens it, and the tab bar
    // stays below. It is as wide as its rows, which start 20 dp from the edge and fit their icon and label. A tap on a
    // row collapses it, as in DismissibleModalWideNavigationRailSample. The scrim and a drag past half of its width
    // also collapse it.
    @FxTest
    public void compactDrawerAsTheDismissibleModalRail() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393);
            var drawer = drawer(shell);
            drawer.getItems().get(1).setBadge("3");
            layOut(shell, 393);
            assertTrue(shell.lookup(".tab-bar").isVisible(), "the tabs stay on the bar");
            assertFalse(shell.lookup(".rail").isVisible());
            shell.getScene().getPreferences().setReducedMotion(false);

            fire(shell.getCurrentPage().getTopAppBar().getNavigationIcon());
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertTrue(drawer.isShowing());
            var panel = drawer.getPanel();
            FxTestToolkit.advance(Duration.millis(32));
            assertTrue(panel.getTranslateX() < 0 && panel.getTranslateX() > -panel.getWidth(), "slides in at " + panel.getTranslateX());
            FxTestToolkit.waitForIdle();
            assertEquals(0, panel.getTranslateX(), 1e-9);
            assertEquals(220, panel.getWidth(), "its least width for short rows");
            assertTrue(drawer.lookup(".scrim").isVisible());
            var first = (Region) drawer.lookup("#drawer-first");
            assertEquals(56, first.getHeight());
            assertEquals(20, Nodes.getSceneBounds(first).getMinX() - Nodes.getSceneBounds(panel).getMinX());
            assertEquals(first.prefWidth(-1), first.getWidth(), "hugs its icon and label");
            var second = drawer.lookup("#drawer-second");
            var count = Nodes.getSceneBounds(second.lookup(".badge-count"));
            assertEquals(Nodes.getSceneBounds(second.lookup(".icon")).getMaxX() - 12, count.getMinX(), 0.01, "the badge at the icon");

            fire(second);
            assertEquals("Second", shell.getSelectedTab().getText());
            FxTestToolkit.waitForIdle();
            assertNull(drawer.getParent(), "a tap collapses it");

            shell.showDrawer();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            FxTestToolkit.waitForIdle();
            tap(drawer.lookup(".scrim"));
            FxTestToolkit.waitForIdle();
            assertNull(drawer.getParent(), "the scrim");

            // a drag that stops short of half the width springs back, one past it collapses
            for (double way : new double[]{0.4, 0.6}) {
                shell.showDrawer();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                FxTestToolkit.waitForIdle();
                var at = Nodes.getSceneBounds(drawer.lookup("#drawer-first"));
                double x = at.getMinX() + 50;
                double y = at.getCenterY();
                var node = drawer.lookup("#drawer-first");
                Event.fireEvent(node, mouse(MouseEvent.MOUSE_PRESSED, x, y));
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(node, mouse(MouseEvent.MOUSE_DRAGGED, x - 20, y));
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(node, mouse(MouseEvent.MOUSE_DRAGGED, x - 20 - way * panel.getWidth(), y));
                FxTestToolkit.advance(Duration.millis(300));
                Event.fireEvent(node, mouse(MouseEvent.MOUSE_RELEASED, x - 20 - way * panel.getWidth(), y));
                FxTestToolkit.waitForIdle();
                assertEquals(way < 0.5, drawer.isShowing(), "a drag of " + way);
                drawer.hide();
                FxTestToolkit.waitForIdle();
            }
        });
    }

    private static boolean isShownIn(Node node, Node parent) {
        for (var at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    private static boolean tiles(MobileOs platform, double width) {
        return platform.isAndroid() ? width >= 600 : width >= 1061;
    }

    private static Node frame(Shell shell) {
        return shell.lookup(".frame");
    }

    private static NavigationDrawer drawer(Shell shell) {
        var drawer = new NavigationDrawer("Title");
        drawer.select(drawer.addItem("First", Icons.CHECK, () -> select(shell, "First")));
        drawer.addItem("Second", Icons.REFRESH, () -> select(shell, "Second"));
        shell.setDrawer(drawer);
        return drawer;
    }

    private static Shell shell(MobileOs platform, double width) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
        shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        return shell;
    }

    private static void layOut(Shell shell, double width) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, 700);
        MobileRoot.of(shell).layout();
        // the chrome that changed with the width
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    // as a tap on the tab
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

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final double[] WIDTHS = {500, 600, 840, 1060, 1061, 1210};
    private static final PseudoClass TILED = PseudoClass.getPseudoClass("tiled");
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass MODAL = PseudoClass.getPseudoClass("modal");

}
