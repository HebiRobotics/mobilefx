package us.hebi.mobile.ui.controls;

import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Back and Escape hide an open popup of a stock control before they pop the page, the innermost
 * first, leave a ComboBox or DatePicker that opens on the next tap, close an action sheet before the page, and leave a snackbar alone.
 * iOS's swipe from the left edge goes back by the speed of the finger's samples, with the shell's clock the test's.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ShellBackTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void popupsBeforeThePage() throws Exception {
        var combo = FxPlatform.runAndWait(() -> new ComboBox<String>());
        var choice = FxPlatform.runAndWait(() -> new ChoiceBox<String>());
        var menuButton = FxPlatform.runAndWait(() -> new MenuButton("Menu", null, new MenuItem("One")));
        var date = FxPlatform.runAndWait(() -> new DatePicker());
        var target = FxPlatform.runAndWait(() -> new StackPane());
        var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var page = FxPlatform.runAndWait(() -> page(new VBox(combo, choice, menuButton, date, target)));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            combo.getItems().addAll("One", "Two");
            choice.getItems().addAll("One", "Two");
        });
        for (boolean escape : new boolean[]{false, true}) {
            check(shell, page, "ComboBox", combo::show, combo::isShowing, escape);
            check(shell, page, "ChoiceBox", choice::show, choice::isShowing, escape);
            check(shell, page, "MenuButton", menuButton::show, menuButton::isShowing, escape);
            check(shell, page, "DatePicker", date::show, date::isShowing, escape);
            check(shell, page, "ContextMenu", () -> menu.show(target, 10, 10), menu::isShowing, escape);
        }
    }

    @Test
    public void firstTapAfterBackOpens() throws Exception {
        var combo = FxPlatform.runAndWait(() -> new ComboBox<String>());
        var date = FxPlatform.runAndWait(() -> new DatePicker());
        var page = FxPlatform.runAndWait(() -> page(new VBox(combo, date)));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            combo.getItems().addAll("One", "Two");
            shell.push(page);
        });
        FxPlatform.waitForEvents();
        for (ComboBoxBase<?> box : List.of(combo, date)) {
            String name = box.getClass().getSimpleName();
            FxPlatform.runAndWait(() -> tap(box));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertTrue(box.isShowing(), name + " a tap opens it");
                assertTrue(shell.back());
                assertFalse(box.isShowing(), name);
                tap(box);
                assertTrue(box.isShowing(), name + " the first tap after back");
                box.hide();
            });
            FxPlatform.waitForEvents();
        }
    }

    @Test
    public void innermostPopupFirst() throws Exception {
        var target = FxPlatform.runAndWait(() -> new StackPane());
        var page = FxPlatform.runAndWait(() -> page(target));
        var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var inner = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("Two")));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            shell.push(page);
            menu.show(target, 10, 10);
        });
        FxPlatform.waitForEvents();
        // owned by the menu's popup, as a submenu is
        FxPlatform.runAndWait(() -> inner.show(menu.getScene().getRoot(), 20, 20));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(2, showingPopups(shell));
            escape(shell.getScene());
            assertFalse(inner.isShowing());
            assertTrue(menu.isShowing());
            assertTrue(shell.back());
            assertFalse(menu.isShowing());
            assertSame(page, shell.getCurrentPage());
        });
    }

    @Test
    public void shellOutOfTheSceneLeavesPopupsAlone() throws Exception {
        var page = FxPlatform.runAndWait(() -> page(new StackPane()));
        var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            shell.push(page);
            menu.show(shell.getScene().getWindow(), 10, 10);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            shell.getScene().setRoot(new StackPane());
            assertTrue(menu.isShowing(), "owned by the window");
            Event.fireEvent(menu.getScene(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertSame(page, shell.getCurrentPage());
            menu.hide();
        });
    }

    // e.g. an app that adds its tabs once it loaded
    @Test
    public void shellWithoutATab() throws Exception {
        var shell = FxPlatform.runAndWait(Shell::new);
        var scene = FxPlatform.showScene(() -> new Scene(new MobileRoot(shell)), 393, 700);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            shell.setDrawer(new NavigationDrawer());
            assertFalse(shell.back());
            back(shell, true);
            var pages = shell.lookup(".pages");
            var edge = pages.localToScene(4, EDGE_Y);
            Event.fireEvent(pages, new MouseEvent(MouseEvent.MOUSE_PRESSED, edge.getX(), edge.getY(), edge.getX(), edge.getY(),
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
            assertNull(shell.getCurrentPage());
            assertSame(scene, shell.getScene());
        });
    }

    @Test
    public void actionSheetBeforeThePageSnackbarStays() throws Exception {
        var page = FxPlatform.runAndWait(() -> page(new StackPane()));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            shell.push(page);
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            new ActionSheet(null, null).action("Share", () -> {
            }).showCentered(shell);
            assertTrue(shell.isSheetShowing());

            assertTrue(shell.back());
            assertFalse(shell.isSheetShowing());
            assertSame(page, shell.getCurrentPage(), "the sheet went first");
            assertTrue(shell.back());
            assertNotSame(page, shell.getCurrentPage());
            assertNotNull(snackbar.getParent(), "Android's snackbar takes no back");
        });
    }

    // UIKit's edge swipe goes back when the page would coast past half: where it is plus 0.15 s at the finger's speed
    @Test
    public void edgeSwipeDecidesByTheSpeedOfTheRelease() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxPlatform.runAndWait(() -> {
            for (double[] release : EDGE_RELEASES) {
                assertEquals(release[2] == 1, swipesBack(release, 1, 0), release[0] + " px/s");
            }
        });
    }

    // JavaFX hands on several of the screen's samples in one frame, whose handlers then run back to back
    @Test
    public void queuedDragsSwipeBackAsOneAFrame() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxPlatform.runAndWait(() -> {
            for (double[] release : EDGE_RELEASES) {
                for (long gapNanos : new long[]{0, 20_000}) {
                    assertEquals(release[2] == 1, swipesBack(release, 3, gapNanos),
                            release[0] + " px/s, three drags a frame, " + gapNanos + " ns apart");
                }
            }
        });
    }

    @Test
    public void edgeSwipeGoesAtTheSpeedOfTheSystemsSamples() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxPlatform.runAndWait(() -> {
            double[] slow = EDGE_RELEASES[0];
            double[] fast = EDGE_RELEASES[1];
            // a quick release whose drags are all handled with the last one tells the handlers no speed
            assertFalse(swipesBack(fast, (int) fast[1], 0), "by the handlers' times");

            var touch = new TouchSamples[1];
            try {
                MobileTheme.setSystemTouch(() -> touch[0]);
                touch[0] = sampled(fast, 0);
                assertTrue(swipesBack(fast, (int) fast[1], 0), "by the system's samples");

                // drags handled 20 us apart look like a flick, the system saw a slow finger
                touch[0] = sampled(slow, 0);
                assertFalse(swipesBack(slow, 3, 20_000), "a slow finger by the system's samples");

                // the handlers see the quick release, the system a finger that rested for 50 ms before it lifted
                touch[0] = sampled(fast, 50_000_000);
                assertFalse(swipesBack(fast, 1, 0), "after a rest");

                // a finger that went down since is not the one of this release, which leaves the handlers' times
                touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                assertTrue(swipesBack(fast, 1, 0), "with another finger down");
            } finally {
                MobileTheme.setSystemTouch(null);
            }
        });
    }

    /**
     * Presses the left edge of a pushed page and drags to the right at a steady speed, which the screen reports
     * every 8 ms, then lifts with the last drag
     *
     * @param release  [px/s, drags of 8 ms] of the finger
     * @param batch    drags that the shell handles together, when the last of them happens
     * @param gapNanos between the drags of a batch
     * @return whether the page is popped
     */
    private static boolean swipesBack(double[] release, int batch, long gapNanos) {
        var shell = new Shell();
        shell.addTab("Root", Icons.CHECK, page(new StackPane()));
        var scene = new Scene(new MobileRoot(shell), 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        // the swipe is a motion, there is none under reduced motion
        scene.getPreferences().setReducedMotion(false);
        layOut(shell);
        var content = new StackPane();
        var pushed = page(content);
        shell.push(pushed);
        shell.finishTransitions();
        layOut(shell);
        long[] nanos = {0};
        shell.nanoTime = () -> nanos[0];
        int drags = (int) release[1];
        fire(content, MouseEvent.MOUSE_PRESSED, finger(release, 0));
        for (int i = 1; i <= drags; i++) {
            int last = Math.min(drags, (i + batch - 1) / batch * batch);
            nanos[0] = last * TOUCH_NANOS - (last - i) * gapNanos;
            fire(content, MouseEvent.MOUSE_DRAGGED, finger(release, i));
        }
        nanos[0] += gapNanos;
        fire(content, MouseEvent.MOUSE_RELEASED, finger(release, drags));
        boolean back = shell.getCurrentPage() != pushed;
        shell.finishTransitions();
        return back;
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(393, 700);
        MobileRoot.of(shell).layout();
    }

    // [scene px] where the finger of a swipe is after a number of drags
    private static double finger(double[] release, int drags) {
        return 5 + release[0] * drags * TOUCH_NANOS * 1E-9;
    }

    /**
     * The system's samples of the finger of {@link #swipesBack}, on a clock of their own
     *
     * @param restNanos between its last move and its lift
     */
    private static TouchSamples sampled(double[] release, long restNanos) {
        int drags = (int) release[1];
        long[] nanos = new long[drags + 1];
        double[] x = new double[drags + 1];
        double[] y = new double[drags + 1];
        for (int i = 0; i <= drags; i++) {
            nanos[i] = UPTIME_NANOS + i * TOUCH_NANOS;
            x[i] = finger(release, i);
            y[i] = EDGE_Y;
        }
        return new TouchSamples(nanos[drags] + restNanos, nanos, x, y);
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double sceneX) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, EDGE_Y, sceneX, EDGE_Y, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // back hides the popup and keeps the page, the next back pops it
    private static void check(Shell shell, Page page, String name, Runnable show, BooleanSupplier showing, boolean escape) {
        String what = name + (escape ? " escape" : " back");
        FxPlatform.runAndWait(() -> shell.push(page));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(showing.getAsBoolean(), what);
            assertEquals(1, showingPopups(shell), what);
            back(shell, escape);
            assertFalse(showing.getAsBoolean(), what);
            assertEquals(0, showingPopups(shell), what);
            assertSame(page, shell.getCurrentPage(), what + " keeps the page");
            back(shell, escape);
            assertNotSame(page, shell.getCurrentPage(), what + " pops the page");
        });
        FxPlatform.waitForEvents();
    }

    private static Shell show() throws Exception {
        var shell = FxPlatform.runAndWait(Shell::new);
        FxPlatform.showScene(() -> {
            shell.addTab("Root", Icons.CHECK, page(new StackPane()));
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 393, 700);
        FxPlatform.waitForEvents();
        return shell;
    }

    private static Page page(Node content) {
        return new Page("Page") {
            @Override
            public Node getContent() {
                return content;
            }
        };
    }

    private static void back(Shell shell, boolean escape) {
        if (escape) {
            escape(shell.getScene());
        } else {
            assertTrue(shell.back());
        }
    }

    // on the arrow as Android's glass synthesizes it, no exit after the finger lifts
    private static void tap(ComboBoxBase<?> box) {
        var arrow = box.lookup(".arrow-button");
        var center = arrow.localToScene(arrow.getLayoutBounds().getCenterX(), arrow.getLayoutBounds().getCenterY());
        for (var type : List.of(MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            boolean down = type == MouseEvent.MOUSE_PRESSED;
            Event.fireEvent(arrow, new MouseEvent(type, center.getX(), center.getY(), center.getX(), center.getY(),
                    type == MouseEvent.MOUSE_ENTERED ? MouseButton.NONE : MouseButton.PRIMARY, 1,
                    false, false, false, false, down, false, false, true, false, false, null));
        }
    }

    // the stock popups' windows and the menus in the scene
    private static long showingPopups(Shell shell) {
        return Window.getWindows().stream().filter(window -> window instanceof PopupWindow).count()
                + MobileRoot.of(shell).getLayer(MobileRoot.Layer.MENU).children().stream()
                .filter(overlay -> overlay instanceof Overlay menu && menu.isShowing()).count();
    }

    // as the keyboard sends it, to the focus owner or the scene
    private static void escape(Scene scene) {
        EventTarget target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene;
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
    }

    // between two drags of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    // the system's clock for touches when the finger went down, which is not the shell's
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // [scene px] of an edge swipe
    private static final double EDGE_Y = 300;
    // [px/s, drags of 8 ms, 1 when it goes back] of fingers that lift 98 and 116 px, a quarter and 0.3 of the 393 px,
    // from where they left the touch slop: 0.15 s on take them 45 and 156 px farther
    private static final double[][] EDGE_RELEASES = {{300, 45, 0}, {1040, 15, 1}};

}
