package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.geometry.Orientation;
import javafx.event.EventTarget;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Back and Escape first hide an open popup of a stock control, the innermost one first, and only then pop the page. A
 * ComboBox or DatePicker opens again on the next tap. An action sheet also closes before the page, and a snackbar is
 * left alone. A page still leaves if its onHide throws. The swipe from the left edge on iOS goes back depending on the
 * speed of the finger samples, with a test clock in the shell.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ShellBackTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // An exception in onHide must not leave the stack popped while the page still shows. The next back would then leave
    // the app.
    @FxTest
    public void pageThatThrowsStillLeaves() throws Exception {
        var first = FxTestToolkit.runAndWait(() -> page(new StackPane()));
        var throwing = FxTestToolkit.runAndWait(() -> new Page("Throwing", new StackPane()) {
            @Override
            public void onHide() {
                throw new IllegalStateException("onHide of the test");
            }
        });
        var shell = createShell();
        FxTestToolkit.runAndWait(() -> {
            var root = shell.getCurrentPage();
            shell.push(first);
            shell.push(throwing);
            assertTrue(shell.back());
            assertSame(first, shell.getCurrentPage(), "the previous page shows");
            assertTrue(shell.back());
            assertSame(root, shell.getCurrentPage(), "a second back as usual");
        });
    }

    @FxTest
    public void popupsBeforeThePage() throws Exception {
        var combo = FxTestToolkit.runAndWait(() -> new ComboBox<String>());
        var choice = FxTestToolkit.runAndWait(() -> new ChoiceBox<String>());
        var menuButton = FxTestToolkit.runAndWait(() -> new MenuButton("Menu", null, new MenuItem("One")));
        var date = FxTestToolkit.runAndWait(() -> new DatePicker());
        var target = FxTestToolkit.runAndWait(() -> new StackPane());
        var menu = FxTestToolkit.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var page = FxTestToolkit.runAndWait(() -> page(new VBox(combo, choice, menuButton, date, target)));
        var shell = createShell();
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void firstTapAfterBackOpens() throws Exception {
        var combo = FxTestToolkit.runAndWait(() -> new ComboBox<String>());
        var date = FxTestToolkit.runAndWait(() -> new DatePicker());
        var page = FxTestToolkit.runAndWait(() -> page(new VBox(combo, date)));
        var shell = createShell();
        FxTestToolkit.runAndWait(() -> {
            combo.getItems().addAll("One", "Two");
            shell.push(page);
        });
        FxTestToolkit.waitForEvents();
        for (ComboBoxBase<?> box : List.of(combo, date)) {
            String name = box.getClass().getSimpleName();
            FxTestToolkit.runAndWait(() -> tap(box));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(box.isShowing(), name + " a tap opens it");
                assertTrue(shell.back());
                assertFalse(box.isShowing(), name);
                tap(box);
                assertTrue(box.isShowing(), name + " the first tap after back");
                box.hide();
            });
            FxTestToolkit.waitForEvents();
        }
    }

    @FxTest
    public void innermostPopupFirst() throws Exception {
        var target = FxTestToolkit.runAndWait(() -> new StackPane());
        var page = FxTestToolkit.runAndWait(() -> page(target));
        var menu = FxTestToolkit.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var inner = FxTestToolkit.runAndWait(() -> new ContextMenu(new MenuItem("Two")));
        var shell = createShell();
        FxTestToolkit.runAndWait(() -> {
            shell.push(page);
            menu.show(target, 10, 10);
        });
        FxTestToolkit.waitForEvents();
        // owned by the popup of the menu, like a submenu
        FxTestToolkit.runAndWait(() -> inner.show(menu.getScene().getRoot(), 20, 20));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(2, showingPopups(shell));
            escape(shell.getScene());
            assertFalse(inner.isShowing());
            assertTrue(menu.isShowing());
            assertTrue(shell.back());
            assertFalse(menu.isShowing());
            assertSame(page, shell.getCurrentPage());
        });
    }

    @FxTest
    public void shellOutOfTheSceneLeavesPopupsAlone() throws Exception {
        var page = FxTestToolkit.runAndWait(() -> page(new StackPane()));
        var menu = FxTestToolkit.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var shell = createShell();
        FxTestToolkit.runAndWait(() -> {
            shell.push(page);
            menu.show(shell.getScene().getWindow(), 10, 10);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            shell.getScene().setRoot(new StackPane());
            assertTrue(menu.isShowing(), "owned by the window");
            Event.fireEvent(menu.getScene(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertSame(page, shell.getCurrentPage());
            menu.hide();
        });
    }

    // the windows of the app must not keep the shell of a replaced scene, because the shell holds all of its pages
    @FxTest
    public void shellOfAReplacedSceneIsCollectable() throws Exception {
        var shell = new WeakReference<>(createShell());
        FxTestToolkit.showScene(() -> new Scene(new StackPane()), 393, 700);
        FxTestToolkit.waitForEvents();
        for (int i = 0; i < 20 && shell.get() != null; i++) {
            System.gc();
        }
        assertNull(shell.get(), "nothing keeps the shell of a replaced scene");
    }

    // e.g. an app that adds its tabs once it loaded
    @FxTest
    public void shellWithoutATab() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), 393, 700);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void actionSheetBeforeThePageSnackbarStays() throws Exception {
        var page = FxTestToolkit.runAndWait(() -> page(new StackPane()));
        var shell = createShell();
        FxTestToolkit.runAndWait(() -> {
            shell.push(page);
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            var actions = new ActionSheet(null, null).addAction("Share", () -> {
            });
            actions.setCentered(true);
            actions.show(shell);
            assertTrue(shell.isSheetShowing());

            assertTrue(shell.back());
            assertFalse(shell.isSheetShowing());
            assertSame(page, shell.getCurrentPage(), "the sheet went first");
            assertTrue(shell.back());
            assertNotSame(page, shell.getCurrentPage());
            assertNotNull(snackbar.getParent(), "Android's snackbar takes no back");
        });
    }

    // The edge swipe in UIKit goes back if the page would coast past half of the width. This is its position plus 0.15
    // s at the speed of the finger.
    @FxTest
    public void edgeSwipeDecidesByTheSpeedOfTheRelease() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            for (double[] release : EDGE_RELEASES) {
                assertEquals(release[2] == 1, swipesBack(release, 1, 0), release[0] + " px/s");
            }
        });
    }

    // JavaFX delivers several touch samples of the screen in one frame, so their handlers run back to back
    @FxTest
    public void queuedDragsSwipeBackAsOneAFrame() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            for (double[] release : EDGE_RELEASES) {
                for (long gapNanos : new long[]{0, 20_000}) {
                    assertEquals(release[2] == 1, swipesBack(release, 3, gapNanos),
                            release[0] + " px/s, three drags a frame, " + gapNanos + " ns apart");
                }
            }
        });
    }

    // without motion the page still follows the finger, like a scroller, and jumps to its end position at the release
    @FxTest
    public void edgeSwipeWithoutMotion() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            for (double[] release : EDGE_RELEASES) {
                assertEquals(release[2] == 1, swipesBack(release, 1, 0, true), release[0] + " px/s");
            }
        });
    }

    @FxTest
    public void edgeSwipeGoesAtTheSpeedOfTheSystemsSamples() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            double[] slow = EDGE_RELEASES[0];
            double[] fast = EDGE_RELEASES[1];
            // a quick release whose drags are all handled with the last one tells the handlers no speed
            assertFalse(swipesBack(fast, (int) fast[1], 0), "by the handlers' times");

            var touch = new TouchSamples[1];
            try {
                SystemServices.setSystemTouchSamples(() -> touch[0]);
                touch[0] = sampled(fast, 0);
                assertTrue(swipesBack(fast, (int) fast[1], 0), "by the system's samples");

                // drags handled 20 us apart look like a flick, the system saw a slow finger
                touch[0] = sampled(slow, 0);
                assertFalse(swipesBack(slow, 3, 20_000), "a slow finger by the system's samples");

                // the handlers see the quick release, the system a finger that rested for 50 ms before it lifted
                touch[0] = sampled(fast, 50_000_000);
                assertFalse(swipesBack(fast, 1, 0), "after a rest");

                // the only sample is from a new touch, so the speed comes from the times of the handlers
                touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                assertTrue(swipesBack(fast, 1, 0), "with another finger down");
            } finally {
                SystemServices.setSystemTouchSamples(null);
            }
        });
    }

    // A row of chips in a ScrollPane with the default bar policies, as tall as its chips. The horizontal bar of the
    // desktop takes its height from the viewport. The row still scrolls sideways, and both bars show only while it
    // moves.
    @FxTest
    public void edgeSwipeOverAChipRowLeavesItsBarsHidden() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            for (boolean explicit : new boolean[]{false, true})
            for (boolean scrolledFirst : new boolean[]{false, true}) {
                for (double[] release : EDGE_RELEASES) {
                    String what = release[0] + " px/s" + (scrolledFirst ? ", scrolled first" : "") + (explicit ? ", explicit" : "");
                    var chips = new HBox(8);
                    for (int i = 0; i < 15; i++) {
                        chips.getChildren().add(new Button("Chip " + i));
                    }
                    var row = new ScrollPane(chips);
                    if (explicit) {
                        // without bars, and installed before the skin exists, like a row of chips in an app
                        row.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                        row.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                        FingerScroller.installHorizontal(row);
                    }
                    var shell = new Shell();
                    shell.addTab("Root", Icons.CHECK, page(new StackPane()));
                    var scene = new Scene(new MobileRoot(shell), 393, 700);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                    layOut(shell);
                    var pushed = page(new VBox(row));
                    shell.push(pushed);
                    FxTestToolkit.waitForIdle();
                    layOut(shell);
                    assertBarsHidden(row, what + ", pushed");

                    var chip = chips.getChildren().getFirst();
                    double y = chip.localToScene(0, 10).getY();
                    long[] nanos = {0};
                    shell.nanoTime = () -> nanos[0];
                    ((FingerScroller) row.getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0];
                    if (scrolledFirst) {
                        // a slow drag to the left that rests before the lift, whose bar is still shown
                        fire(chip, MouseEvent.MOUSE_PRESSED, 200, y);
                        for (int i = 1; i <= 10; i++) {
                            nanos[0] += TOUCH_NANOS;
                            fire(chip, MouseEvent.MOUSE_DRAGGED, 200 - 5 * i, y);
                        }
                        nanos[0] += 100_000_000;
                        fire(chip, MouseEvent.MOUSE_DRAGGED, 150, y);
                        fire(chip, MouseEvent.MOUSE_RELEASED, 150, y);
                        FxTestToolkit.advance(Duration.millis(300));
                        assertTrue(row.getHvalue() > 0, what + ", the row went with the finger");
                        assertEquals(1, horizontalBar(row).getOpacity(), what + ", the bar shows");
                    }

                    int drags = (int) release[1];
                    fire(chip, MouseEvent.MOUSE_PRESSED, finger(release, 0), y);
                    for (int i = 1; i <= drags; i++) {
                        nanos[0] += TOUCH_NANOS;
                        fire(chip, MouseEvent.MOUSE_DRAGGED, finger(release, i), y);
                    }
                    fire(chip, MouseEvent.MOUSE_RELEASED, finger(release, drags), y);
                    FxTestToolkit.waitForIdle();
                    FxTestToolkit.advance(Duration.seconds(2));
                    assertEquals(release[2] == 1, shell.getCurrentPage() != pushed, what);
                    assertBarsHidden(row, what);
                }
            }
        });
    }

    private static void assertBarsHidden(ScrollPane scroll, String what) {
        for (Node node : scroll.lookupAll(".scroll-bar")) {
            assertEquals(0, node.getOpacity(), what + ", " + ((ScrollBar) node).getOrientation());
        }
    }

    private static ScrollBar horizontalBar(ScrollPane scroll) {
        for (Node node : scroll.lookupAll(".scroll-bar")) {
            if (node instanceof ScrollBar bar && bar.getOrientation() == Orientation.HORIZONTAL) {
                return bar;
            }
        }
        throw new AssertionError("no horizontal bar in " + scroll);
    }

    // the shell consumes the release, which would end the bar animation of the stock ScrollPane skin with touch input
    @FxTest
    public void pageRestsAfterASwipeBackThatStays() throws Exception {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        var shell = createShell();
        var content = new Region();
        content.setMinHeight(2000);
        var pushed = page(new ScrollPane(content));
        shell.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        shell.push(pushed);
        FxTestToolkit.waitForIdle();
        long[] nanos = {0};
        shell.nanoTime = () -> nanos[0];
        fire(content, MouseEvent.MOUSE_PRESSED, 5);
        for (double x = 15; x <= 105; x += 10) {
            nanos[0] += TOUCH_NANOS;
            fire(content, MouseEvent.MOUSE_DRAGGED, x);
        }
        nanos[0] += 150_000_000;
        fire(content, MouseEvent.MOUSE_RELEASED, 105);
        FxTestToolkit.waitForIdle(shell.getScene());
        assertSame(pushed, shell.getCurrentPage(), "stays");
    }

    // a swipe that starts on a native view, which the host sends on as mouse events
    @FxTest
    public void nativeViewStartsTheSwipeBackAtTheEdge() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            var view = nativeView();
            var shell = new Shell();
            var rootView = nativeView();
            shell.addTab("Root", Icons.CHECK, page(rootView));
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            layOut(shell);
            assertFalse(SystemServices.canStartSwipe(rootView, 5, EDGE_Y), "at the root page");

            shell.push(page(view));
            FxTestToolkit.waitForIdle();
            layOut(shell);
            assertTrue(SystemServices.canStartSwipe(view, 5, EDGE_Y));
            assertFalse(SystemServices.canStartSwipe(view, 60, EDGE_Y), "away from the edge");
            assertFalse(SystemServices.canStartSwipe(nativeView(), 5, EDGE_Y), "outside of a shell");

            // on Android only the Views scheme opens the drawer by a swipe
            for (var scheme : MobileTheme.AndroidMotion.values()) {
                var androidView = nativeView();
                var android = drawerShell(androidView, MobileOs.ANDROID);
                MotionScenes.setAndroidMotion(android.getScene(), scheme);
                layOut(android);
                assertEquals(scheme == MobileTheme.AndroidMotion.VIEWS,
                        SystemServices.canStartSwipe(androidView, 5, EDGE_Y), scheme.name());
            }
        });
    }

    @FxTest
    public void edgeSwipeOverANativeViewShowsTheDrawer() {
        FxTestToolkit.runAndWait(() -> {
            var view = nativeView();
            var shell = drawerShell(view, MobileOs.IOS);
            layOut(shell);

            assertFalse(SystemServices.canStartSwipe(view, 60, EDGE_Y), "away from the edge");

            shell.showSheet(new StackPane());
            FxTestToolkit.waitForIdle();
            assertFalse(SystemServices.canStartSwipe(view, 5, EDGE_Y), "under a sheet");
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();

            // before its first layout
            shell = drawerShell(view, MobileOs.IOS);
            MobileRoot.of(shell).applyCss();
            long[] nanos = {0};
            shell.getDrawer().nanoTime = () -> nanos[0];
            fire(view, MouseEvent.MOUSE_PRESSED, 5);
            for (double x = 20; x <= 100; x += 10) {
                nanos[0] += TOUCH_NANOS;
                fire(view, MouseEvent.MOUSE_DRAGGED, x);
            }
            fire(view, MouseEvent.MOUSE_RELEASED, 100);
            layOut(shell);
            FxTestToolkit.waitForIdle();
            assertTrue(shell.isDrawerShowing(), "flung before the layout");
            closeDrawer(shell);

            shell.setDrawer(null);
            assertFalse(SystemServices.canStartSwipe(view, 5, EDGE_Y), "without a drawer");
        });
    }

    @FxTest
    public void edgeSwipeOverANativeViewGoesBackBeforeAnInnerDrawer() {
        assumeFalse(Motion.ANDROID, "the swipe is the system's on Android");
        FxTestToolkit.runAndWait(() -> {
            var view = nativeView();
            var inner = new Shell();
            inner.addTab("Inner", Icons.CHECK, page(view));
            inner.setDrawer(new NavigationDrawer("Title"));
            var outer = new Shell();
            outer.addTab("Root", Icons.CHECK, page(new StackPane()));
            var scene = new Scene(new MobileRoot(outer), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            layOut(outer);
            var pushed = page(inner);
            outer.push(pushed);
            FxTestToolkit.waitForIdle();
            layOut(outer);
            long[] nanos = {0};
            outer.nanoTime = () -> nanos[0];

            fire(view, MouseEvent.MOUSE_PRESSED, 5);
            for (double x = 20; x <= 300; x += 10) {
                nanos[0] += TOUCH_NANOS;
                fire(view, MouseEvent.MOUSE_DRAGGED, x);
            }
            nanos[0] += 1_000_000_000L;
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            FxTestToolkit.waitForIdle();
            assertNotSame(pushed, outer.getCurrentPage());
            assertFalse(inner.isDrawerShowing());
        });
    }

    // Each of these cases ends a drawer swipe over a native view. The remaining drags and the release of that swipe
    // then do nothing.
    @FxTest
    public void edgeSwipeOverANativeViewLosesTheDrawer() {
        FxTestToolkit.runAndWait(() -> {
            var view = nativeView();
            var shell = drawerShell(view, MobileOs.IOS);
            var drawer = shell.getDrawer();
            long[] nanos = {0};
            drawer.nanoTime = () -> nanos[0];
            layOut(shell);

            // a new press, because the release never arrived
            swipeDrawer(shell, view, 0.6);
            nanos[0] += 1_000_000_000L;
            fire(view, MouseEvent.MOUSE_PRESSED, 100);
            fire(view, MouseEvent.MOUSE_RELEASED, 100);
            FxTestToolkit.waitForIdle();
            assertEquals(0, drawer.getPanel().getTranslateX(), 0.01, "pressed meanwhile");
            closeDrawer(shell);

            // hidden, and shown again
            swipeDrawer(shell, view, 0.4);
            shell.hideDrawer();
            fire(view, MouseEvent.MOUSE_DRAGGED, 300);
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            FxTestToolkit.waitForIdle();
            assertNull(drawer.getParent(), "hidden");
            swipeDrawer(shell, view, 0.4);
            shell.hideDrawer();
            shell.showDrawer();
            FxTestToolkit.waitForIdle();
            fire(view, MouseEvent.MOUSE_DRAGGED, 20);
            fire(view, MouseEvent.MOUSE_RELEASED, 20);
            FxTestToolkit.waitForIdle();
            assertTrue(shell.isDrawerShowing(), "shown again");
            assertEquals(0, drawer.getPanel().getTranslateX(), 0.01, "shown again");
            closeDrawer(shell);

            // a navigation
            swipeDrawer(shell, view, 0.4);
            shell.push(page(new StackPane()));
            fire(view, MouseEvent.MOUSE_DRAGGED, 300);
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            FxTestToolkit.waitForIdle();
            assertFalse(shell.isDrawerShowing(), "pushed");
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();
            layOut(shell);

            // tiled
            swipeDrawer(shell, view, 0.4);
            MobileRoot.of(shell).resize(1210, 700);
            MobileRoot.of(shell).layout();
            assertTrue(shell.isDrawerTiled());
            fire(view, MouseEvent.MOUSE_DRAGGED, 300);
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            assertFalse(SystemServices.canStartSwipe(view, 285, EDGE_Y), "tiled");
            fire(view, MouseEvent.MOUSE_PRESSED, 5);
            fire(view, MouseEvent.MOUSE_DRAGGED, 300);
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            assertTrue(shell.isDrawerTiled());
            assertFalse(drawer.isShowing());
            layOut(shell);
            assertFalse(shell.isDrawerTiled());

            // replaced or removed, also before it starts
            swipeDrawer(shell, view, 0.4);
            var other = new NavigationDrawer("Other");
            shell.setDrawer(other);
            fire(view, MouseEvent.MOUSE_DRAGGED, 300);
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            assertNull(other.getParent(), "replaced");
            FxTestToolkit.waitForIdle();
            assertNull(drawer.getParent(), "replaced");
            swipeDrawer(shell, view, 0.4);
            shell.setDrawer(null);
            fire(view, MouseEvent.MOUSE_DRAGGED, 300);
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            FxTestToolkit.waitForIdle();
            assertNull(other.getParent(), "removed");
            shell.setDrawer(other);
            fire(view, MouseEvent.MOUSE_PRESSED, 5);
            shell.setDrawer(null);
            fire(view, MouseEvent.MOUSE_DRAGGED, 300);
            fire(view, MouseEvent.MOUSE_RELEASED, 300);
            assertNull(other.getParent(), "removed before it starts");
        });
    }

    private static Shell drawerShell(Node content, MobileOs platform) {
        var shell = new Shell();
        shell.addTab("Root", Icons.CHECK, page(content));
        shell.setDrawer(new NavigationDrawer("Title"));
        var scene = new Scene(new MobileRoot(shell), 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(false);
        return shell;
    }

    // drags the drawer open with mouse events, to a part of its width
    private static void swipeDrawer(Shell shell, Node view, double part) {
        fire(view, MouseEvent.MOUSE_PRESSED, 5);
        fire(view, MouseEvent.MOUSE_DRAGGED, 30);
        layOut(shell);
        double width = shell.getDrawer().getPanel().getWidth();
        fire(view, MouseEvent.MOUSE_DRAGGED, 30 + part * width);
        assertEquals((part - 1) * width, shell.getDrawer().getPanel().getTranslateX(), 0.01, "follows the finger");
    }

    private static void closeDrawer(Shell shell) {
        shell.hideDrawer();
        FxTestToolkit.waitForIdle();
    }

    private static NativeView nativeView() {
        return new NativeView(new NativeView.Peer() {
            @Override
            public void setFrame(double x, double y, double width, double height) {
            }

            @Override
            public void setShown(boolean shown) {
            }

            @Override
            public void setInteractive(boolean interactive) {
            }

            @Override
            public int getId() {
                return 5;
            }

            @Override
            public void close() {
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
        return swipesBack(release, batch, gapNanos, false);
    }

    // without motion: only the scene has reduced motion and MobileTheme sets no level, which counts as Animations.OFF
    private static boolean swipesBack(double[] release, int batch, long gapNanos, boolean withoutMotion) {
        var shell = new Shell();
        shell.addTab("Root", Icons.CHECK, page(new StackPane()));
        var scene = new Scene(new MobileRoot(shell), 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        scene.getPreferences().setReducedMotion(withoutMotion);
        layOut(shell);
        var content = new StackPane();
        var pushed = page(content);
        shell.push(pushed);
        FxTestToolkit.waitForIdle();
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
        if (withoutMotion) {
            assertEquals(back, content.getScene() == null, "landed at the release");
        }
        FxTestToolkit.waitForIdle();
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
     * The samples that the system reports for the finger of {@link #swipesBack}, on a separate clock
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
        fire(target, type, sceneX, EDGE_Y);
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // back hides the popup and keeps the page, the next back pops it
    private static void check(Shell shell, Page page, String name, Runnable show, BooleanSupplier showing, boolean escape) {
        String what = name + (escape ? " escape" : " back");
        FxTestToolkit.runAndWait(() -> shell.push(page));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(showing.getAsBoolean(), what);
            assertEquals(1, showingPopups(shell), what);
            back(shell, escape);
            assertFalse(showing.getAsBoolean(), what);
            assertEquals(0, showingPopups(shell), what);
            assertSame(page, shell.getCurrentPage(), what + " keeps the page");
            back(shell, escape);
            assertNotSame(page, shell.getCurrentPage(), what + " pops the page");
        });
        FxTestToolkit.waitForEvents();
    }

    private static Shell createShell() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        FxTestToolkit.showScene(() -> {
            shell.addTab("Root", Icons.CHECK, page(new StackPane()));
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 393, 700);
        FxTestToolkit.waitForEvents();
        return shell;
    }

    private static Page page(Node content) {
        return new Page("Page", content);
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
                + MobileRoot.of(shell).getLayer(MobileRoot.Layer.MENU).getNodes().stream()
                .filter(overlay -> overlay instanceof BackClosable menu && menu.isShowing()).count();
    }

    // as the keyboard sends it, to the focus owner or the scene
    private static void escape(Scene scene) {
        EventTarget target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene;
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
    }

    // between two drags of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    // the time on the touch clock of the system when the finger went down, which is not the clock of the shell
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // [scene px] of an edge swipe
    private static final double EDGE_Y = 300;
    // [px/s, drags of 8 ms, 1 when it goes back] of fingers that lift 98 and 116 px from where they left the touch
    // slop, which is a quarter and 0.3 of the 393 px. In 0.15 s they would move another 45 and 156 px.
    private static final double[][] EDGE_RELEASES = {{300, 45, 0}, {1040, 15, 1}};

}
