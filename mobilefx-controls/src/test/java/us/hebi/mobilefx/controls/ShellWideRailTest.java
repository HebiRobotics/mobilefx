package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Material's rail as WideNavigationRail in Compose. It is 96 dp wide when collapsed, with a menu button that expands it
 * into rows. The rows are beside the pages at the expanded width. At the medium width they are over the pages on a
 * scrim, and the scrim, Escape, and back collapse them. The app keeps the expanded state across resizes. iOS has no
 * rail.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
public class ShellWideRailTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void collapsedRail() {
        for (double width : new double[]{700, 1000}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.ANDROID, width);
                var rail = rail(shell);
                assertTrue(rail.isVisible(), "at " + width);
                assertEquals(96, rail.getWidth(), "at " + width);
                var menu = menu(shell);
                assertTrue(menu.isVisible());
                assertEquals(24, Nodes.getSceneBounds(menu).getMinX() - Nodes.getSceneBounds(rail).getMinX(), "as NavigationRailSamples.kt's");
                assertEquals(44, Nodes.getSceneBounds(menu).getMinY() - Nodes.getSceneBounds(rail).getMinY());
                var first = Nodes.getSceneBounds(tab(shell, "First"));
                var second = Nodes.getSceneBounds(tab(shell, "Second"));
                assertEquals(64, first.getHeight());
                assertEquals(4, second.getMinY() - first.getMaxY());
                var fab = Nodes.getSceneBounds(rail.lookup(".fab"));
                assertEquals(40, first.getMinY() - fab.getMaxY(), "below the header");
                assertEquals(Nodes.getSceneBounds(rail.lookup("#tab-first .pill")).getMinY(), first.getMinY(), "the indicator at the item's top");
            });
        }
    }

    @FxTest
    public void menuButtonExpandsTheRailBesideThePages() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            var rail = rail(shell);
            var menu = menu(shell);
            fire(menu);
            assertTrue(shell.isSidebarExpanded());
            layOut(shell, 1000);
            assertEquals(Chrome.MENU_OPEN, menu.getIcon());
            assertEquals(220, rail.getWidth(), "the least width for short labels");
            assertEquals(Nodes.getSceneBounds(rail).getMaxX(), Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX(), "pushes the pages");
            var tab = tab(shell, "First");
            var pill = Nodes.getSceneBounds(tab.lookup(".pill"));
            var icon = Nodes.getSceneBounds(tab.lookup(".icon"));
            var label = Nodes.getSceneBounds(tab.lookup(".label"));
            assertEquals(56, tab.getHeight());
            assertEquals(56, pill.getHeight());
            assertEquals(20, pill.getMinX() - Nodes.getSceneBounds(rail).getMinX());
            assertEquals(16, icon.getMinX() - pill.getMinX());
            assertEquals(8, label.getMinX() - icon.getMaxX(), 0.5, "the label beside the icon");
            assertEquals(16, pill.getMaxX() - label.getMaxX(), 1, "the indicator around both, its width snapped");
            assertEquals(1, tab.lookup(".label").getOpacity());
            assertEquals(0, Nodes.getSceneBounds(tab(shell, "Second")).getMinY() - Nodes.getSceneBounds(tab).getMaxY(), "no gap between the rows");
            assertTrue(tab.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("icon-start")));

            fire(menu);
            layOut(shell, 1000);
            assertFalse(shell.isSidebarExpanded());
            assertEquals(Icons.MENU, menu.getIcon());
            assertEquals(96, rail.getWidth());
            assertEquals(64, tab.getHeight());
        });
    }

    @FxTest
    public void expandsOnTheSpringsWithMotion() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            shell.getScene().getPreferences().setReducedMotion(false);
            var rail = rail(shell);
            fire(menu(shell));
            FxTestToolkit.advance(Duration.millis(64));
            layOut(shell, 1000);
            assertTrue(rail.getWidth() > 96 && rail.getWidth() < 220, "on its way at " + rail.getWidth());
            FxTestToolkit.waitForIdle();
            layOut(shell, 1000);
            assertEquals(220, rail.getWidth());
        });
    }

    @FxTest
    public void modalOverThePagesAtTheMediumWidth() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 700);
            var rail = rail(shell);
            var bar = shell.getCurrentPage().getTopAppBar();
            fire(menu(shell));
            layOut(shell, 700);
            assertTrue(rail.getWidth() >= 220, "expanded at " + rail.getWidth());
            assertEquals(96, Nodes.getSceneBounds(bar).getMinX(), "the pages keep their place");
            assertTrue(rail.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("modal")));
            var scrim = rail.getParent().lookup(".scrim");
            assertTrue(scrim.isVisible());
            assertTrue(Nodes.getSceneBounds(scrim).contains(Nodes.getSceneBounds(bar)), "the scrim over the pages");
            assertEquals(-1, rail.getParent().getViewOrder(), "in front of the pages and the bars in the frame");

            // a tab keeps it open as ModalWideNavigationRailSample
            fire(tab(shell, "Second"));
            assertEquals("Second", shell.getSelectedTab().getText());
            assertTrue(shell.isSidebarExpanded());

            tap(scrim);
            assertFalse(shell.isSidebarExpanded(), "the scrim's tap");
            layOut(shell, 700);
            assertEquals(96, rail.getWidth());
            assertFalse(scrim.isVisible());

            shell.setSidebarExpanded(true);
            Event.fireEvent(shell.getScene(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertFalse(shell.isSidebarExpanded(), "Escape");

            shell.setSidebarExpanded(true);
            assertTrue(shell.back());
            assertFalse(shell.isSidebarExpanded(), "back");
            assertEquals("Second", shell.getSelectedTab().getText(), "the back went only to the rail");
        });
    }

    @FxTest
    public void modalFadesItsScrimWithMotion() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 700);
            shell.getScene().getPreferences().setReducedMotion(false);
            var scrim = rail(shell).getParent().lookup(".scrim");
            fire(menu(shell));
            assertTrue(scrim.isVisible());
            FxTestToolkit.advance(Duration.millis(32));
            assertTrue(scrim.getOpacity() > 0 && scrim.getOpacity() < 1, "on its way at " + scrim.getOpacity());
            FxTestToolkit.waitForIdle();
            assertEquals(1, scrim.getOpacity());

            fire(menu(shell));
            FxTestToolkit.advance(Duration.millis(32));
            assertTrue(scrim.isVisible(), "until it has collapsed");
            FxTestToolkit.waitForIdle();
            assertFalse(scrim.isVisible());
            assertEquals(0, rail(shell).getParent().getViewOrder());
        });
    }

    @FxTest
    public void notExpandableHidesTheMenuButton() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            shell.setSidebarExpandable(false);
            layOut(shell, 1000);
            assertFalse(menu(shell).isVisible());
            var fab = Nodes.getSceneBounds(rail(shell).lookup(".fab"));
            assertEquals(44, fab.getMinY() - Nodes.getSceneBounds(rail(shell)).getMinY(), "the FAB at the header's top");
        });
    }

    // The expanded state belongs to the app, like WideNavigationRailState. A resize keeps it, and a hidden rail comes
    // back in the same state.
    @FxTest
    public void expandedStaysTheAppsAcrossResizes() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            shell.setSidebarExpanded(true);
            layOut(shell, 1000);
            assertEquals(220, rail(shell).getWidth());
            layOut(shell, 700);
            assertTrue(shell.isSidebarExpanded(), "into the medium width");
            assertTrue(rail(shell).getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("modal")));
            assertTrue(rail(shell).getParent().lookup(".scrim").isVisible());

            layOut(shell, 500);
            assertFalse(rail(shell).isVisible());
            assertTrue(shell.isSidebarExpanded(), "while the rail hides");
            assertFalse(rail(shell).getParent().lookup(".scrim").isVisible(), "nothing over the pages");
            assertFalse(shell.back(), "no rail to collapse");

            layOut(shell, 1000);
            assertEquals(220, rail(shell).getWidth(), "as it was");
        });
    }

    @FxTest
    public void boundExpandedSurvivesResizes() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            shell.sidebarExpandedProperty().bind(new SimpleBooleanProperty(true));
            layOut(shell, 700);
            assertEquals(Shell.WidthClass.MEDIUM, shell.getWidthClass());
            layOut(shell, 1000);
            assertEquals(Shell.WidthClass.EXPANDED, shell.getWidthClass());
            assertEquals(220, rail(shell).getWidth());
        });
    }

    // the fixed rail of the Play Store is always collapsed, and the expanded state of the app stays as it is
    @FxTest
    public void notExpandableStaysCollapsed() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            shell.setSidebarExpanded(true);
            layOut(shell, 1000);
            shell.setSidebarExpandable(false);
            layOut(shell, 1000);
            assertEquals(96, rail(shell).getWidth());
            assertTrue(shell.isSidebarExpanded(), "not written");
            assertFalse(menu(shell).isVisible());

            layOut(shell, 700);
            assertFalse(rail(shell).getParent().lookup(".scrim").isVisible(), "no modal rail");
            assertFalse(shell.back(), "nothing for back to collapse");

            shell.setSidebarExpandable(true);
            layOut(shell, 1000);
            assertEquals(220, rail(shell).getWidth());
        });
    }

    // the scrim covers the frame also when only its width changes within the medium width
    @FxTest
    public void modalScrimFollowsTheFrame() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 700);
            fire(menu(shell));
            layOut(shell, 700);
            var scrim = rail(shell).getParent().lookup(".scrim");
            layOut(shell, 800);
            assertEquals(800, Nodes.getSceneBounds(scrim).getWidth());
            assertTrue(Nodes.getSceneBounds(scrim).contains(Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar())));
        });
    }

    // the width of a row is always measured in Label Large, so the target width does not change halfway
    @FxTest
    public void rowWidthInTheRowsStyle() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            var tab = shell.addTab("Robot configuration and settings", Icons.REFRESH, new Page("Second", new StackPane()));
            show(shell, MobileOs.ANDROID, 1000);
            double collapsed = tab.computeRowWidth();
            shell.setSidebarExpanded(true);
            layOut(shell, 1000);
            assertEquals(tab.computeRowWidth(), collapsed);
            assertTrue(rail(shell).getWidth() > 220, "a label wide enough to widen the rail");
        });
    }

    @FxTest
    public void startsExpanded() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
            shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            shell.setSidebarExpanded(true);
            show(shell, MobileOs.ANDROID, 1000);
            assertTrue(shell.isSidebarExpanded(), "as NavigationSuiteScaffold's expanded type");
            assertEquals(220, rail(shell).getWidth());
        });
    }

    @FxTest
    public void badgeStaysAtTheIcon() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 1000);
            shell.getTabs().get(1).setBadge("3");
            for (boolean expanded : new boolean[]{false, true}) {
                shell.setSidebarExpanded(expanded);
                layOut(shell, 1000);
                var second = tab(shell, "Second");
                var count = Nodes.getSceneBounds(second.lookup(".badge-count"));
                var icon = Nodes.getSceneBounds(second.lookup(".icon"));
                assertEquals(icon.getMaxX() - 12, count.getMinX(), 0.01, "expanded " + expanded);
                assertEquals(icon.getMinY() + 14, count.getMaxY(), 0.01, "expanded " + expanded);
            }
        });
    }

    // a phone in landscape, e.g. 862 x 388 dp, shows the bar, as NavigationSuiteScaffold does at a compact height
    @FxTest
    public void noRailAtACompactHeight() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 862);
            layOut(shell, 862, 388);
            assertEquals(Shell.WidthClass.EXPANDED, shell.getWidthClass());
            assertFalse(rail(shell).isVisible());
            assertTrue(shell.lookup(".tab-bar").isVisible());
            assertSame(shell.lookup(".tab-bar"), tab(shell, "First").getParent());
            shell.setSidebarExpanded(true);
            layOut(shell, 862, 388);
            assertFalse(rail(shell).isVisible(), "neither expanded");

            layOut(shell, 862, 480);
            assertTrue(rail(shell).isVisible(), "from the medium height on");
            assertFalse(shell.lookup(".tab-bar").isVisible());
        });
    }

    // ShortNavigationBarMedium of NavigationSuiteScaffold at a compact height. It is 64 dp high, with the icon and then
    // the label in the middle of each item, and a 40 dp high indicator around both. A phone in portrait keeps the icon
    // over the label.
    @FxTest
    public void barItemsInRowsAtACompactHeight() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 862);
            layOut(shell, 862, 388);
            var bar = Nodes.getSceneBounds(shell.lookup(".tab-bar"));
            var item = Nodes.getSceneBounds(tab(shell, "First"));
            var pill = Nodes.getSceneBounds(tab(shell, "First").lookup(".pill"));
            var icon = Nodes.getSceneBounds(tab(shell, "First").lookup(".icon"));
            var label = Nodes.getSceneBounds(tab(shell, "First").lookup(".label"));
            assertEquals(64, bar.getHeight());
            assertEquals(862 / 2.0, item.getWidth(), 0.5, "of equal weight");
            assertEquals(40, pill.getHeight());
            assertEquals(item.getCenterY(), pill.getCenterY(), 0.5);
            assertEquals(item.getCenterX(), pill.getCenterX(), 1, "in the middle of the item");
            assertEquals(16, icon.getMinX() - pill.getMinX());
            assertEquals(4, label.getMinX() - icon.getMaxX(), 0.5);
            assertEquals(16, pill.getMaxX() - label.getMaxX(), 1);
            assertEquals(1, tab(shell, "Second").lookup(".label").getOpacity(), "every label shows");

            layOut(shell, 393, 852);
            assertEquals(32, Nodes.getSceneBounds(tab(shell, "First").lookup(".pill")).getHeight(), "the icon over the label again");
        });
    }

    // the rows of the expanded rail and of the short bar request no more frames at rest
    @FxTest
    public void rowsRequestNoFramesWhenIdle() throws Exception {
        for (double[] size : new double[][]{{1000, HEIGHT}, {862, 388}}) {
            var shell = FxTestToolkit.runAndWait(() -> {
                var created = new Shell();
                created.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
                created.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
                created.setSidebarExpanded(true);
                return created;
            });
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(new MobileRoot(shell), size[0], size[1]);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                return scene;
            }, size[0], size[1]);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(tab(shell, "First").getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("icon-start")),
                        size[0] + " in a row");
                FxTestToolkit.waitForIdle();
            });
        }
    }

    @FxTest
    public void iosShowsNoRail() {
        FxTestToolkit.runAndWait(() -> {
            // below the tab bar at the top, whose sidebar shows over the pages
            var shell = shell(MobileOs.IOS, 680);
            shell.setSidebarExpanded(true);
            layOut(shell, 680);
            assertFalse(rail(shell).isVisible());
            assertTrue(shell.lookup(".tab-bar").isVisible());
            assertSame(shell.lookup(".tab-bar"), tab(shell, "First").getParent());
        });
    }

    private static Shell shell(MobileOs platform, double width) {
        var shell = new Shell();
        var first = new Page("First", new StackPane());
        first.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        shell.addTab("First", Icons.CHECK, first);
        shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
        return show(shell, platform, width);
    }

    private static Shell show(Shell shell, MobileOs platform, double width) {
        var scene = new Scene(new MobileRoot(shell), width, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        layOut(shell, width);
        return shell;
    }

    private static void layOut(Shell shell, double width) {
        layOut(shell, width, HEIGHT);
    }

    private static void layOut(Shell shell, double width, double height) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, height);
        MobileRoot.of(shell).layout();
        // the chrome that changed with the width
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static Region rail(Shell shell) {
        return (Region) shell.lookup(".rail");
    }

    private static IconButton menu(Shell shell) {
        return (IconButton) shell.lookup(".rail > .header > .icon-button");
    }

    private static Region tab(Shell shell, String name) {
        return (Region) shell.lookup("#tab-" + name.toLowerCase());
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

    private static final double HEIGHT = 700;

}
