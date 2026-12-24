package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * The tab bar under a pushed page that hides it. On iOS it fades out in place as in UITabBarController, and is hidden
 * after the fade. It is back at once on a pop and at the start of a swipe back, and fades out again if the swipe is
 * canceled. A page that the tab bar shows over keeps its insets. On Android and without motion it hides at once.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class ShellTabBarFadeTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // measured on iOS 27 as 1.00 until about 90 ms, 0.41 at 150, 0.12 at 230, 0.02 at 330 and 0 from about 400 ms
    @FxTest
    public void pushFadesItOutInPlaceOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, false);
            var tabBar = tabBar(shell);
            double y = tabBar.localToScene(0, 0).getY();
            var pushed = new FullScreenPage();
            shell.push(pushed);
            layOut(shell);
            assertTrue(tabBar.isVisible());
            assertEquals(1, tabBar.getOpacity());
            assertEquals(0, pushed.getBottomContentInset(), "the pushed page goes to the end without the bar");

            frames(5);
            assertEquals(1, tabBar.getOpacity(), 0.001, "at 83 ms");
            frames(4);
            assertEquals(0.41, tabBar.getOpacity(), 0.03, "at 150 ms");
            frames(5);
            assertEquals(0.12, tabBar.getOpacity(), 0.03, "at 233 ms");
            frames(6);
            assertEquals(0.02, tabBar.getOpacity(), 0.02, "at 333 ms");
            layOut(shell);
            assertTrue(tabBar.isVisible(), "still there while it fades");
            assertEquals(y, tabBar.localToScene(0, 0).getY(), 0.01, "in place");

            frames(4);
            assertFalse(tabBar.isVisible(), "hidden at 400 ms");
            assertEquals(1, tabBar.getOpacity());
        });
    }

    @FxTest
    public void pushHidesItAtOnceOnAndroidAndWithoutMotion() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (boolean withoutMotion : new boolean[]{false, true}) {
                    if (platform.isIos() && !withoutMotion) {
                        continue;
                    }
                    String what = platform + (withoutMotion ? " without motion" : "");
                    var shell = shell(platform, withoutMotion);
                    shell.push(new FullScreenPage());
                    assertFalse(tabBar(shell).isVisible(), what);
                }
            }
        });
    }

    // the bar is back at full opacity at once, even in the middle of the fade
    @FxTest
    public void popShowsItAtOnce() {
        FxTestToolkit.runAndWait(() -> {
            for (boolean halfWay : new boolean[]{false, true}) {
                var shell = shell(MobileOs.IOS, false);
                var tabBar = tabBar(shell);
                shell.push(new FullScreenPage());
                if (halfWay) {
                    frames(9);
                    assertTrue(tabBar.getOpacity() < 1);
                } else {
                    FxTestToolkit.waitForIdle();
                    assertFalse(tabBar.isVisible());
                }
                assertTrue(shell.back());
                assertTrue(tabBar.isVisible(), "half way " + halfWay);
                assertEquals(1, tabBar.getOpacity(), "half way " + halfWay);
                FxTestToolkit.waitForIdle();
                assertTrue(tabBar.isVisible(), "half way " + halfWay);
                assertEquals(1, tabBar.getOpacity(), "half way " + halfWay);
            }
        });
    }

    // The bar is fully visible from the start of the swipe, independent of the progress of the finger. It stays if the
    // swipe completes, and fades out again if the swipe is canceled.
    @FxTest
    public void swipeBackShowsItAtTheStart() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            for (boolean completes : new boolean[]{false, true}) {
                String what = completes ? "completed" : "cancelled";
                var shell = shell(MobileOs.IOS, false);
                var tabBar = tabBar(shell);
                var pushed = new FullScreenPage();
                shell.push(pushed);
                FxTestToolkit.waitForIdle();
                layOut(shell);
                assertFalse(tabBar.isVisible());

                long[] nanos = {0};
                shell.nanoTime = () -> nanos[0];
                var content = pushed.getContent();
                fire(content, MouseEvent.MOUSE_PRESSED, 5);
                nanos[0] += TOUCH_NANOS;
                fire(content, MouseEvent.MOUSE_DRAGGED, 40);
                assertSame(pushed, shell.getCurrentPage(), what);
                assertTrue(tabBar.isVisible(), what + ", at the start");
                assertEquals(1, tabBar.getOpacity(), what + ", at the start");
                nanos[0] += TOUCH_NANOS;
                double end = completes ? 300 : 60;
                fire(content, MouseEvent.MOUSE_DRAGGED, end);
                assertEquals(1, tabBar.getOpacity(), what + ", during the drag");

                // the finger rests before the lift, so only the position of the page decides
                nanos[0] += 200_000_000;
                fire(content, MouseEvent.MOUSE_RELEASED, end);
                assertEquals(completes, shell.getCurrentPage() != pushed, what);
                if (completes) {
                    FxTestToolkit.waitForIdle();
                    assertTrue(tabBar.isVisible(), what);
                    assertEquals(1, tabBar.getOpacity(), what);
                } else {
                    frames(9);
                    assertEquals(0.41, tabBar.getOpacity(), 0.03, what + ", fades as after a push");
                    FxTestToolkit.waitForIdle();
                    assertFalse(tabBar.isVisible(), what);
                }
            }
        });
    }

    // The page under the finger stays clear of the home indicator while the tab bar shows over it, also after the
    // release. The page below ends above the tab bar.
    @FxTest
    public void swipeBackKeepsThePagesInsets() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            for (boolean scrolls : new boolean[]{false, true}) {
                for (boolean completes : new boolean[]{false, true}) {
                    String what = (scrolls ? "scrolls, " : "does not scroll, ") + (completes ? "completed" : "cancelled");
                    var shell = shell(MobileOs.IOS, false);
                    shell.setSafeArea(new Insets(59, 0, HOME, 0));
                    var below = row();
                    var root = shell.getCurrentPage();
                    root.setContent(Page.createScrollPane(below));
                    layOut(shell);
                    ((ScrollPane) root.getContent()).setVvalue(1);
                    layOut(shell);
                    double belowEnd = end(below);
                    double tabBarY = tabBar(shell).localToScene(0, 0).getY();

                    var row = row();
                    var fixed = new StackPane();
                    fixed.getStyleClass().add(Styles.GROUPED);
                    var content = scrolls ? Page.createScrollPane(row) : fixed;
                    var last = scrolls ? row : fixed;
                    var pushed = new Page("Pushed", content);
                    pushed.setTabBarVisible(false);
                    shell.push(pushed);
                    layOut(shell);
                    if (scrolls) {
                        ((ScrollPane) content).setVvalue(1);
                        layOut(shell);
                    }
                    assertEquals(700 - HOME, end(last), 0.5, what + ", as the tab bar fades out");
                    FxTestToolkit.waitForIdle();
                    layOut(shell);
                    assertEquals(700 - HOME, end(last), 0.5, what + ", at rest");
                    var safeArea = pushed.getSafeArea();

                    long[] nanos = {0};
                    shell.nanoTime = () -> nanos[0];
                    fire(content, MouseEvent.MOUSE_PRESSED, 5);
                    nanos[0] += TOUCH_NANOS;
                    fire(content, MouseEvent.MOUSE_DRAGGED, 40);
                    nanos[0] += TOUCH_NANOS;
                    double x = completes ? 300 : 60;
                    fire(content, MouseEvent.MOUSE_DRAGGED, x);
                    layOut(shell);
                    assertTrue(tabBar(shell).isVisible(), what);
                    assertEquals(tabBarY, tabBar(shell).localToScene(0, 0).getY(), 0.01, what + ", the tab bar in its place");
                    assertEquals(700 - HOME, end(last), 0.5, what + ", under the finger");
                    assertEquals(safeArea, pushed.getSafeArea(), what);
                    assertEquals(belowEnd, end(below), 0.5, what + ", the page below");
                    if (!scrolls) {
                        assertEquals(fixed.getBackground(), ((Region) fixed.getParent().getParent()).getBackground(), what + ", its background below it");
                    }

                    // the finger rested before the release, so the position of the page decides
                    nanos[0] += 200_000_000;
                    fire(content, MouseEvent.MOUSE_RELEASED, x);
                    assertEquals(completes, shell.getCurrentPage() != pushed, what);
                    frames(4);
                    layOut(shell);
                    assertEquals(700 - HOME, end(last), 0.5, what + ", on its way");
                    assertEquals(belowEnd, end(below), 0.5, what + ", the page below on its way");
                    FxTestToolkit.waitForIdle();
                    layOut(shell);
                    assertEquals(completes ? belowEnd : 700 - HOME, end(completes ? below : last), 0.5, what + ", at the end");
                    assertEquals(completes, tabBar(shell).isVisible(), what);
                }
            }
        });
    }

    // frames of 1/60 s
    private static void frames(int count) {
        for (int i = 0; i < count; i++) {
            FxTestToolkit.advance(Duration.millis(16));
        }
    }

    // without motion: only the scene has reduced motion and MobileTheme sets no level, which counts as Animations.OFF
    private static Shell shell(MobileOs platform, boolean withoutMotion) {
        var shell = new Shell();
        shell.addTab("Root", Icons.CHECK, tab -> new Page("Root", new StackPane()));
        shell.addTab("Other", Icons.CHECK, tab -> new Page("Other", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(withoutMotion);
        layOut(shell);
        assertTrue(tabBar(shell).isVisible());
        return shell;
    }

    // taller than the window
    private static Region row() {
        var row = new Region();
        row.setMinHeight(2000);
        return row;
    }

    private static double end(Node node) {
        return Nodes.getSceneBounds(node).getMaxY();
    }

    private static Region tabBar(Shell shell) {
        return (Region) shell.lookup(".tab-bar");
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(393, 700);
        MobileRoot.of(shell).layout();
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double sceneX) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, 300, sceneX, 300, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static class FullScreenPage extends Page {

        FullScreenPage() {
            super("Full screen", new StackPane());
            setTabBarVisible(false);
        }

    }

    private static final long TOUCH_NANOS = 8_000_000;
    private static final double HOME = 34;

}
