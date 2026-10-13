package us.hebi.graalvm.mobile.controls;

import javafx.animation.Timeline;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The navigation rail in place of the tab bar from the medium width on Android, the drawer opened by its
 * button and the edge swipe and closed by the scrim, back and a swipe, the side sheet that a navigation
 * closes, the order of back, the jump under reduced motion and on finishTransitions, the drawer's close as
 * measured on Android, what a screen reader sees, and the back icon of the theme
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ShellNavigationTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void railFromTheMediumWidthOnAndroid() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double width : new double[]{393, 700, 1000}) {
                String what = platform + " at " + width;
                FxPlatform.runAndWait(() -> {
                    var shell = shell(platform, width, true);
                    var expected = width < 600 ? Shell.WidthClass.COMPACT : width < 840 ? Shell.WidthClass.MEDIUM : Shell.WidthClass.EXPANDED;
                    assertEquals(expected, shell.widthClassProperty().get(), what);
                    boolean rail = platform == MobileOs.ANDROID && width >= 600;
                    var railNode = (Region) shell.lookup(".rail");
                    var tabBar = shell.lookup(".tab-bar");
                    var tab = (Region) shell.lookup("#tab-first");
                    var fab = shell.getCurrentPage().getFab();
                    assertEquals(rail, railNode.isVisible(), what);
                    assertEquals(!rail, tabBar.isVisible(), what);
                    assertSame(rail ? railNode.lookup(".items") : tabBar, tab.getParent(), what);
                    assertEquals(platform == MobileOs.ANDROID && !rail, fab.isVisible(), what + " page's FAB");
                    if (rail) {
                        assertEquals(80, railNode.getWidth(), what);
                        assertEquals(56, tab.getHeight(), what);
                        var railFab = railNode.lookup(".fab");
                        assertNotNull(railFab, what);
                        assertEquals("Add", railFab.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                        assertEquals(AccessibleRole.TAB_ITEM, tab.queryAccessibleAttribute(AccessibleAttribute.ROLE));

                        // a phone again, the tabs go back to the bar
                        layOut(shell, 393);
                        assertFalse(railNode.isVisible(), what);
                        assertTrue(tabBar.isVisible(), what);
                        assertSame(tabBar, tab.getParent(), what);
                        assertTrue(fab.isVisible(), what);
                    }
                });
            }
        }
    }

    @Test
    public void drawerByButtonScrimBackAndSwipes() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = shell(platform, 393, true);
                var drawer = drawer(shell);
                var page = shell.getCurrentPage();
                var menu = page.getTopBar().lookup(".icon-button");
                assertEquals("Menu", menu.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                fire(menu);
                assertTrue(drawer.isShowing(), platform.name());
                var panel = drawer.getPanel();
                assertTrue(panel.getWidth() <= 393 - 56 && panel.getWidth() >= 300, platform + " at " + panel.getWidth());
                assertEquals(0, panel.getTranslateX(), 1e-9, "jumps under reduced motion");
                tap(drawer.lookup(".scrim"));
                assertClosed(shell, drawer);

                shell.openDrawer();
                assertTrue(shell.back());
                assertClosed(shell, drawer);
                assertSame(page, shell.getCurrentPage());

                // a swipe towards the start edge on the panel, all the way so it closes also without a speed
                shell.openDrawer();
                var item = drawer.lookup("#drawer-second");
                var start = item.localToScene(100, 10);
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() - 30, start.getY()));
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() - 30 - panel.getWidth(), start.getY()));
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_RELEASED, start.getX() - 30 - panel.getWidth(), start.getY()));
                assertClosed(shell, drawer);
                assertEquals("First", shell.getCurrentTab(), "the item under the finger let go");

                // from the start edge of a tab's first page
                var content = page.getContent();
                double y = content.localToScene(0, 20).getY();
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_PRESSED, 5, y));
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_DRAGGED, 40, y));
                assertTrue(shell.getChildren().contains(drawer));
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_DRAGGED, 200, y));
                assertTrue(panel.getTranslateX() < 0, "follows the finger");
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_RELEASED, 200, y));
                assertTrue(drawer.isShowing());
                assertEquals(0, panel.getTranslateX(), 1e-9);
                drawer.close();

                // not on a pushed page, where iOS swipes back
                shell.push(page("Detail"));
                var detail = shell.getCurrentPage().getContent();
                Event.fireEvent(detail, mouse(MouseEvent.MOUSE_PRESSED, 5, y));
                Event.fireEvent(detail, mouse(MouseEvent.MOUSE_DRAGGED, 200, y));
                Event.fireEvent(detail, mouse(MouseEvent.MOUSE_RELEASED, 200, y));
                assertFalse(shell.getChildren().contains(drawer));
            });
        }
    }

    @Test
    public void edgeSwipeLeavesASliderAlone() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            var slider = new Slider(0, 100, 0);
            StackPane.setAlignment(slider, Pos.TOP_LEFT);
            ((StackPane) shell.getCurrentPage().getContent()).getChildren().add(slider);
            layOut(shell, 393);
            var track = slider.lookup(".track");
            var start = track.localToScene(2, track.getLayoutBounds().getHeight() / 2);
            assertTrue(start.getX() < 20, "in the edge's strip at " + start.getX());
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY(), track));
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() + 40, start.getY(), track));
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() + 100, start.getY(), track));
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_RELEASED, start.getX() + 100, start.getY(), track));
            assertFalse(shell.getChildren().contains(drawer), "no drawer");
            assertTrue(slider.getValue() > 10, "the slider followed to " + slider.getValue());
        });
    }

    @Test
    public void backOrder() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            var pushed = page("Detail");
            shell.push(pushed);

            shell.showSheet(new StackPane(new Label("Sheet")));
            shell.openDrawer();
            assertFalse(shell.isSheetShowing(), "the drawer takes the sheet's place");
            var results = new ArrayList<ButtonType>();
            SceneDialog.message("Delete?", null, ButtonType.OK, ButtonType.CANCEL).show(shell, results::add);
            assertTrue(shell.back());
            assertEquals(ButtonType.CANCEL, results.get(0), "the dialog first");
            assertTrue(drawer.isShowing());
            assertTrue(shell.back());
            assertFalse(drawer.isShowing(), "then the drawer");
            assertSame(pushed, shell.getCurrentPage());

            shell.showSheet(new StackPane(new Label("Sheet")));
            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            assertTrue(shell.back());
            assertFalse(side.isShowing(), "the side sheet over the sheet");
            assertTrue(shell.isSheetShowing());
            assertTrue(shell.back());
            assertFalse(shell.isSheetShowing());
            assertSame(pushed, shell.getCurrentPage());
            assertTrue(shell.back());
            assertNotSame(pushed, shell.getCurrentPage());
        });
    }

    @Test
    public void navigationClosesTheSideSheet() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            shell.push(page("Detail"));
            assertClosed(shell, side);
            side.show(shell);
            shell.replace(page("Next"), true);
            assertClosed(shell, side);
            side.show(shell);
            shell.popToRoot();
            assertClosed(shell, side);
            side.show(shell);
            shell.select("Second");
            assertClosed(shell, side);
        });
    }

    @Test
    public void slidesUnlessReducedMotion() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = shell(platform, 393, true);
                var drawer = drawer(shell);
                var preferences = shell.getScene().getPreferences();
                var panel = drawer.getPanel();
                preferences.setReducedMotion(false);
                shell.openDrawer();
                assertTrue(panel.getTranslateX() < 0, platform + " slides in from the left");
                preferences.setReducedMotion(true);
                shell.openDrawer();
                assertEquals(0, panel.getTranslateX(), 1e-9, platform + " jumps the rest of the way");

                preferences.setReducedMotion(false);
                drawer.close();
                assertFalse(drawer.isShowing());
                assertTrue(shell.getChildren().contains(drawer), platform + " slides out");

                var side = new SideSheet("Filters", new Label("Content"));
                side.show(shell);
                assertFalse(shell.getChildren().contains(drawer), "the side sheet replaced it");
                assertTrue(side.getPanel().getTranslateX() > 0, platform + " slides in from the right");
                assertEquals(393 - side.getPanel().getWidth(), side.getPanel().getLayoutX(), platform + " at the end edge");

                preferences.setReducedMotion(true);
                side.close();
                assertFalse(shell.getChildren().contains(side), platform + " jumps");
            });
        }
    }

    // DrawerLayout as measured on the S20 (findings of the Android survey, part 3): closing decelerates like a
    // released drawer, the last pixel after about 400 ms, where the side sheet keeps Material's accelerating exit
    @Test
    public void androidDrawerClosesAsMeasured() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, false);
            var drawer = drawer(shell);
            shell.openDrawer();
            shell.finishTransitions();
            drawer.close();
            var out = (Timeline) drawer.current;
            assertEquals(512, out.getCycleDuration().toMillis(), "ViewDragHelper's settle over the whole width");
            var curve = out.getKeyFrames().get(0).getValues().iterator().next().getInterpolator();
            double[] millis = {25, 50, 75, 100, 150, 200, 250, 300};
            double[] measured = {0.20, 0.38, 0.53, 0.65, 0.81, 0.91, 0.96, 0.99};
            for (int i = 0; i < millis.length; i++) {
                assertEquals(measured[i], curve.interpolate(0.0, 1.0, millis[i] / 512), 0.025, "of the way after " + millis[i] + " ms");
            }
            // within the last of the 296 dp
            assertEquals(1, curve.interpolate(0.0, 1.0, 400.0 / 512), 1.0 / 296);
            shell.finishTransitions();
            assertFalse(shell.getChildren().contains(drawer));

            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            shell.finishTransitions();
            side.close();
            assertEquals(Motion.SIDE_SHEET_CLOSE, ((Timeline) side.current).getCycleDuration(), "the side sheet");
        });
    }

    @Test
    public void finishTransitionsEndsTheSlides() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = shell(platform, 393, false);
                var drawer = drawer(shell);
                var panel = drawer.getPanel();
                shell.openDrawer();
                assertTrue(panel.getTranslateX() < 0, platform + " on its way in");
                shell.finishTransitions();
                assertEquals(0, panel.getTranslateX(), 1e-9, platform + " in place");
                assertEquals(1, drawer.lookup(".scrim").getOpacity(), 1e-9, platform + " scrim");
                drawer.close();
                assertTrue(shell.getChildren().contains(drawer), platform + " on its way out");
                shell.finishTransitions();
                assertFalse(shell.getChildren().contains(drawer), platform + " gone");

                var side = new SideSheet("Filters", new Label("Content"));
                side.show(shell);
                assertTrue(side.getPanel().getTranslateX() > 0, platform + " side sheet on its way in");
                shell.finishTransitions();
                assertEquals(0, side.getPanel().getTranslateX(), 1e-9, platform + " side sheet in place");
                side.close();
                shell.finishTransitions();
                assertFalse(shell.getChildren().contains(side), platform + " side sheet gone");

                // a popover's fade
                shell.resize(840, 700);
                shell.layout();
                var popover = new Popover(new StackPane(new Label("Content")));
                popover.show(shell, shell.getCurrentPage().getTopBar());
                shell.finishTransitions();
                assertEquals(1, popover.getOpacity(), 1e-9, platform + " popover shows");
                popover.close();
                assertTrue(shell.getChildren().contains(popover), platform + " popover fades out");
                shell.finishTransitions();
                assertFalse(shell.getChildren().contains(popover), platform + " popover gone");
            });
        }
    }

    @Test
    public void accessibility() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            var opened = new AtomicInteger();
            drawer.addItem("Search", Icons.SEARCH, opened::incrementAndGet);
            shell.openDrawer();
            var first = drawer.lookup("#drawer-first");
            var second = drawer.lookup("#drawer-second");
            assertEquals(AccessibleRole.TAB_ITEM, first.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Second", second.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertEquals(true, first.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(false, second.queryAccessibleAttribute(AccessibleAttribute.SELECTED));

            fire(second);
            assertEquals("Second", shell.getCurrentTab());
            assertEquals(true, second.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(false, first.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertFalse(drawer.isShowing());

            shell.openDrawer();
            fire(drawer.lookup("#drawer-search"));
            assertEquals(1, opened.get());

            var scrim = drawer.lookup(".scrim");
            assertNotEquals(AccessibleRole.BUTTON, scrim.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertFalse(scrim.getStyleClass().contains(Gestures.TAPPABLE), "not a touch target");

            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            shell.layout();
            var close = side.lookup(".icon-button");
            assertEquals(AccessibleRole.BUTTON, close.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Close", close.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            fire(close);
            assertFalse(side.isShowing());
        });
    }

    @Test
    public void safeAreaPadsThePanel() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            shell.safeAreaProperty().set(new javafx.geometry.Insets(24, 0, 48, 0));
            shell.openDrawer();
            shell.applyCss();
            shell.layout();
            assertEquals(new javafx.geometry.Insets(24, 0, 48, 0), drawer.getPanel().getPadding());
        });
    }

    @Test
    public void systemSafeAreaWithoutTheShellsOwn() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            shell.openDrawer();
            shell.applyCss();
            shell.layout();
            var none = drawer.getPanel().getPadding();
            var system = new SimpleObjectProperty<>(new javafx.geometry.Insets(24, 0, 48, 0));
            try {
                MobileTheme.setSystemSafeArea(system);
                assertPadding(new javafx.geometry.Insets(24, 0, 48, 0), shell, drawer, "the system's");
                system.set(new javafx.geometry.Insets(0, 24, 0, 24));
                assertPadding(new javafx.geometry.Insets(0, 0, 0, 24), shell, drawer, "follows it, e.g. a rotation");
                shell.safeAreaProperty().set(new javafx.geometry.Insets(30, 0, 40, 0));
                assertPadding(new javafx.geometry.Insets(30, 0, 40, 0), shell, drawer, "the app's wins");
                shell.safeAreaProperty().set(javafx.geometry.Insets.EMPTY);
                assertPadding(none, shell, drawer, "also an empty one");
                shell.safeAreaProperty().set(null);
                assertPadding(new javafx.geometry.Insets(0, 0, 0, 24), shell, drawer, "the system's again");
            } finally {
                MobileTheme.setSystemSafeArea(null);
            }
            assertPadding(none, shell, drawer, "none without either");
        });
    }

    // UIKit's chevron in the iOS theme and Material's arrow in the Android one, also for a shell that is not the
    // scene's root and after the theme of its scene changed
    @Test
    public void backIconFollowsTheTheme() {
        FxPlatform.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, page("First"));
            var root = new StackPane(shell);
            var scene = new Scene(root, 393, 700);
            scene.getPreferences().setReducedMotion(true);
            var pushed = page("Detail");
            shell.push(pushed);
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS, MobileOs.ANDROID}) {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();
                var chevron = pushed.getTopBar().lookup(".navigation .icon-back");
                var arrow = pushed.getTopBar().lookup(".navigation .icon-arrow_back");
                assertNotNull(chevron, platform + " chevron");
                assertNotNull(arrow, platform + " arrow");
                assertEquals(platform == MobileOs.IOS, chevron.isVisible(), platform + " chevron");
                assertEquals(platform == MobileOs.ANDROID, arrow.isVisible(), platform + " arrow");
            }
        });
    }

    private static void assertPadding(javafx.geometry.Insets expected, Shell shell, NavigationDrawer drawer, String message) {
        shell.applyCss();
        shell.layout();
        assertEquals(expected, drawer.getPanel().getPadding(), message);
    }

    private static void assertClosed(Shell shell, SideSheet side) {
        assertFalse(side.isShowing());
        assertFalse(shell.getChildren().contains(side));
    }

    private static NavigationDrawer drawer(Shell shell) {
        var drawer = new NavigationDrawer("Title")
                .addItem("First", Icons.CHECK, () -> shell.select("First"))
                .addItem("Second", Icons.REFRESH, () -> shell.select("Second"));
        drawer.setSelected("First");
        shell.setDrawer(drawer);
        return drawer;
    }

    private static Shell shell(MobileOs platform, double width, boolean reducedMotion) {
        var shell = new Shell();
        var first = page("First");
        first.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        shell.addTab("First", Icons.CHECK, first);
        shell.addTab("Second", Icons.REFRESH, page("Second"));
        var scene = new Scene(shell, width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(reducedMotion);
        layOut(shell, width);
        return shell;
    }

    private static void layOut(Shell shell, double width) {
        shell.applyCss();
        shell.resize(width, 700);
        shell.layout();
        // the chrome that changed with the width class
        shell.applyCss();
        shell.layout();
    }

    private static Page page(String title) {
        var content = new StackPane();
        return new Page(title) {
            @Override
            public Node getContent() {
                return content;
            }
        };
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
        return mouse(type, sceneX, sceneY, null);
    }

    // picked on the node, as the shell's filters see a real press
    private static MouseEvent mouse(EventType<MouseEvent> type, double sceneX, double sceneY, Node picked) {
        return new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                picked == null ? null : new PickResult(picked, sceneX, sceneY));
    }

}
