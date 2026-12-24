package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.css.PseudoClass;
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
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The enterAlways top app bar of Material 3. The row of the bar hides 1:1 as the page scrolls down, and shows again 1:1
 * on any scroll up, even far from the top. The padding of the safe area stays. The top of the content follows the row,
 * and pulling the page past its top does not move the row. Bars with the pinned default and on iOS stay in place.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class TopAppBarEnterAlwaysTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void followsTheScrollOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getTopAppBar();
            var title = bar.lookup(".title");
            assertEquals(STATUS_BAR + 64, bar.getHeight(), "the row under the status bar");
            double titleTop = Nodes.getSceneBounds(title).getMinY();
            double viewportTop = Nodes.getSceneBounds(page.scroll.lookup(".viewport")).getMinY();
            assertEquals(STATUS_BAR + 64, viewportTop);

            // [px] the scroll position and the bar offset after it. Scrolling down hides the bar, and scrolling up
            // shows it immediately at any position of the page.
            double[][] steps = {{30, -30}, {64, -64}, {400, -64}, {380, -44}, {370, -34}, {500, -64}, {450, -14},
                    {420, 0}, {300, 0}, {340, -40}, {10, 0}, {0, 0}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                double offset = step[1];
                String at = "at " + step[0];
                assertEquals(offset, bar.getHeightOffset(), 0.5, at);
                assertEquals(titleTop + offset, Nodes.getSceneBounds(title).getMinY(), 0.5, "the title goes with the row " + at);
                assertEquals(STATUS_BAR + 64 + offset, bar.localToScene(bar.getClip() == null
                        ? bar.getLayoutBounds() : bar.getClip().getLayoutBounds()).getMaxY(), 0.5, "the bar's end " + at);
                var viewport = page.scroll.lookup(".viewport");
                assertEquals(viewportTop + offset, viewport.localToScene(viewport.getClip().getLayoutBounds()).getMinY(), 0.5,
                        "the content shows from the bar's end " + at);
                // the rows stay where the scroll puts them, the bar slides over them
                assertEquals(viewportTop - step[0], Nodes.getSceneBounds(page.rows).getMinY(), 0.5, "the rows " + at);
                if (offset < 0) {
                    assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, viewportTop + offset + 2), page.rows), "a touch in the room the row left " + at);
                    var clip = title.getClip();
                    assertNotNull(clip, at);
                    assertEquals(STATUS_BAR, title.localToScene(clip.getLayoutBounds()).getMinY(), 0.5, "the title under the status bar " + at);
                } else {
                    assertNull(bar.getClip(), at);
                    assertNull(title.getClip(), at);
                }
            }
        });
    }

    @FxTest
    public void followsTheFingerOneToOne() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getTopAppBar();
            var row = page.rows.getChildren().get(5);
            double y = Nodes.getSceneBounds(row).getMinY() + 10;
            fire(row, MouseEvent.MOUSE_PRESSED, y);
            // past the slop first, the steps after it each scroll the page as far as the finger moves
            fire(row, MouseEvent.MOUSE_DRAGGED, y - 20);
            double start = Scrolling.getVerticalOffset(page.scroll);
            double rowTop = Nodes.getSceneBounds(row).getMinY();
            for (int i = 1; i <= 5; i++) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y - 20 - 10 * i);
                layOut(shell);
                assertEquals(rowTop - 10 * i, Nodes.getSceneBounds(row).getMinY(), 0.5, "the row under the finger at step " + i);
                assertEquals(Math.max(-64, -(start + 10 * i)), bar.getHeightOffset(), 0.5, "the bar at step " + i);
            }
            // back down, the bar comes back with the finger at once
            for (int i = 4; i >= 2; i--) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y - 20 - 10 * i);
                layOut(shell);
                assertEquals(rowTop - 10 * i, Nodes.getSceneBounds(row).getMinY(), 0.5, "the row back at step " + i);
            }
            assertEquals(-(start + 20), bar.getHeightOffset(), 0.5, "the bar back with it");
        });
    }

    @FxTest
    public void pullPastTheTopLeavesTheBar() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var row = page.rows.getChildren().get(3);
            double y = Nodes.getSceneBounds(row).getMinY() + 10;
            fire(row, MouseEvent.MOUSE_PRESSED, y);
            for (int i = 1; i <= 10; i++) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y + 15 * i);
                layOut(shell);
                assertEquals(0, page.getTopAppBar().getHeightOffset(), "pulled at step " + i);
            }
            fire(row, MouseEvent.MOUSE_RELEASED, y + 150);
            FxTestToolkit.waitForIdle();
            assertEquals(0, page.getTopAppBar().getHeightOffset());
        });
    }

    @FxTest
    public void pinnedAndIosStay() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                for (var behavior : TopAppBar.ScrollBehavior.values()) {
                    if (platform.isAndroid() && behavior == TopAppBar.ScrollBehavior.ENTER_ALWAYS) {
                        continue;
                    }
                    var page = new ScrollPage(behavior);
                    var shell = phone(platform, page);
                    var bar = page.getTopAppBar();
                    double barEnd = Nodes.getSceneBounds(bar).getMaxY();
                    double titleTop = Nodes.getSceneBounds(bar.lookup(".title")).getMinY();
                    for (double pixels : new double[]{30, 400, 380}) {
                        scrollTo(shell, page.scroll, pixels);
                        String at = platform + " " + behavior + " at " + pixels;
                        assertEquals(0, bar.getHeightOffset(), at);
                        assertNull(bar.getClip(), at);
                        assertEquals(barEnd, Nodes.getSceneBounds(bar).getMaxY(), at);
                        assertEquals(titleTop, Nodes.getSceneBounds(bar.lookup(".title")).getMinY(), at);
                        var viewport = page.scroll.lookup(".viewport");
                        assertEquals(Nodes.getSceneBounds(viewport).getMinY(), viewport.localToScene(viewport.getClip().getLayoutBounds()).getMinY(), 0.5, at);
                    }
                }
            }
        });
    }

    // a hidden bar goes back in place when it becomes pinned, and follows the scroll again after that
    @FxTest
    public void behaviorChangesInPlace() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getTopAppBar();
            scrollTo(shell, page.scroll, 400);
            assertEquals(-64, bar.getHeightOffset());
            bar.setScrollBehavior(TopAppBar.ScrollBehavior.PINNED);
            assertEquals(0, bar.getHeightOffset());
            assertNull(bar.getClip());
            var viewport = page.scroll.lookup(".viewport");
            assertEquals(Nodes.getSceneBounds(viewport).getMinY(), viewport.localToScene(viewport.getClip().getLayoutBounds()).getMinY(), 0.5);
            bar.setScrollBehavior(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            scrollTo(shell, page.scroll, 420);
            assertEquals(-20, bar.getHeightOffset(), 0.5);
        });
    }

    // a transparent bar stays in place like its large title, and follows the scroll again once it has a background
    @FxTest
    public void transparentStays() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getTopAppBar();
            scrollTo(shell, page.scroll, 400);
            assertEquals(-64, bar.getHeightOffset());
            page.setTopAppBarTransparent(true);
            layOut(shell);
            assertEquals(0, bar.getHeightOffset(), "back in place");
            assertNull(bar.getClip());
            scrollTo(shell, page.scroll, 500);
            assertEquals(0, bar.getHeightOffset());
            assertEquals(500, bar.computeRestOffset(500), "nothing to settle");
            page.setTopAppBarTransparent(false);
            layOut(shell);
            // the vvalue of the page stays the same when the viewport shrinks to the area below the bar
            scrollTo(shell, page.scroll, Scrolling.getVerticalOffset(page.scroll) + 20);
            assertEquals(-20, bar.getHeightOffset(), 0.5);
        });
    }

    // A bar that is released part way moves to its nearer end, and the page moves with it 1:1. Both start from rest on
    // the effects spring of the scheme. The Views scheme moves like AppBarLayout in Views, and without motion both jump
    // to the end.
    @FxTest
    public void snapsToTheNearerEndAtRest() {
        FxTestToolkit.runAndWait(() -> {
            for (var scheme : new String[]{"standard", "views", "off"}) {
                // [px] the offset of the bar at the release and at rest, [ms] in Views (distance / 90 px + 1) * 150
                for (double[] snap : new double[][]{{-20, 0, 183}, {-40, -64, 190}}) {
                    var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
                    page.scroll.setStyle("-mobile-motion-scheme: " + (scheme.equals("views") ? "views" : "standard") + ";");
                    var shell = phone(MobileOs.ANDROID, page);
                    shell.getScene().getPreferences().setReducedMotion(scheme.equals("off"));
                    var bar = page.getTopAppBar();
                    var scrolling = releaseAt(shell, page, snap[0]);
                    String at = scheme + " at " + snap[0];
                    double to = Scrolling.getVerticalOffset(page.scroll) + snap[0] - snap[1];
                    if (scheme.equals("off")) {
                        assertNotEquals(Animation.Status.RUNNING, scrolling.settle.getStatus(), at);
                        to = Scrolling.getVerticalOffset(page.scroll);
                    } else {
                        assertEquals(Animation.Status.RUNNING, scrolling.settle.getStatus(), at);
                        double from = Scrolling.getVerticalOffset(page.scroll);
                        double expected;
                        if (scheme.equals("views")) {
                            assertEquals(snap[2], scrolling.settle.getCycleDuration().toMillis(), at + " Views' time");
                            // DecelerateInterpolator
                            double t = 50 / snap[2];
                            expected = (to - from) * (1 - (1 - t) * (1 - t));
                        } else {
                            var spring = Motion.Token.DEFAULT_EFFECTS.getSpring(MobileTheme.AndroidMotion.STANDARD, false);
                            expected = to - from + spring.computeDisplacement(from - to, 0, 0.05);
                        }
                        scrolling.settle.jumpTo(Duration.seconds(0.05));
                        layOut(shell);
                        double moved = Scrolling.getVerticalOffset(page.scroll) - from;
                        assertEquals(expected, moved, 0.5, at + " on its way");
                        assertEquals(snap[0] - moved, bar.getHeightOffset(), 0.5, at + " the bar with the page");
                    }
                    FxTestToolkit.waitForIdle();
                    layOut(shell);
                    assertEquals(to, Scrolling.getVerticalOffset(page.scroll), 0.5, at + " the page");
                    assertEquals(snap[1], bar.getHeightOffset(), 0.5, at + " the bar");
                }
            }
        });
    }

    // a bar at an end, a pinned bar, and a bar on iOS stay where the release left them, even with full motion
    @FxTest
    public void staysAtAnEndAfterTheRelease() {
        FxTestToolkit.runAndWait(() -> {
            for (double heightOffset : new double[]{0, -64}) {
                var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
                var shell = phone(MobileOs.ANDROID, page);
                shell.getScene().getPreferences().setReducedMotion(false);
                var scrolling = releaseAt(shell, page, heightOffset);
                assertNotEquals(Animation.Status.RUNNING, scrolling.settle.getStatus(), "at " + heightOffset);
                double offset = Scrolling.getVerticalOffset(page.scroll);
                FxTestToolkit.waitForIdle();
                layOut(shell);
                assertEquals(heightOffset, page.getTopAppBar().getHeightOffset(), 0.5);
                assertEquals(offset, Scrolling.getVerticalOffset(page.scroll), 0.5);
            }
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                var behavior = platform.isAndroid() ? TopAppBar.ScrollBehavior.PINNED : TopAppBar.ScrollBehavior.ENTER_ALWAYS;
                var page = new ScrollPage(behavior);
                var shell = phone(platform, page);
                shell.getScene().getPreferences().setReducedMotion(false);
                var scrolling = releaseAt(shell, page, 0);
                assertNotEquals(Animation.Status.RUNNING, scrolling.settle.getStatus(), platform + " " + behavior);
                double offset = Scrolling.getVerticalOffset(page.scroll);
                FxTestToolkit.waitForIdle();
                layOut(shell);
                assertEquals(0, page.getTopAppBar().getHeightOffset());
                assertEquals(offset, Scrolling.getVerticalOffset(page.scroll), 0.5);
            }
        });
    }

    // From 400 px down, a finger drags the page back up until the bar is at the offset (0 where it does not follow),
    // holds still and lifts, with the scroller on a test clock
    private static FingerScroller releaseAt(Shell shell, ScrollPage page, double heightOffset) {
        var scrolling = (FingerScroller) page.scroll.getProperties().get(Scrolling.class);
        long[] nanos = {0};
        scrolling.nanoTime = () -> nanos[0];
        scrollTo(shell, page.scroll, 400);
        var bar = page.getTopAppBar();
        var row = page.rows.getChildren().get(8);
        double y = Nodes.getSceneBounds(row).getMinY() + 10;
        fire(row, MouseEvent.MOUSE_PRESSED, y);
        // past the slop first
        fire(row, MouseEvent.MOUSE_DRAGGED, y + 20);
        layOut(shell);
        double start = Scrolling.getVerticalOffset(page.scroll);
        double down = heightOffset - bar.getHeightOffset();
        for (int i = 1; i <= 4; i++) {
            nanos[0] += 16_000_000;
            fire(row, MouseEvent.MOUSE_DRAGGED, y + 20 + down * i / 4);
            layOut(shell);
        }
        assertEquals(start - down, Scrolling.getVerticalOffset(page.scroll), 0.5, "under the finger");
        assertEquals(heightOffset, bar.getHeightOffset(), 0.5, "the bar at the release");
        // held still, so it does not fling
        nanos[0] += 1_000_000_000;
        fire(row, MouseEvent.MOUSE_RELEASED, y + 20 + down);
        return scrolling;
    }

    // :scrolled, for the container color in Material, is set once content is under the bar. This is the same for every
    // scroll behavior, and also while the bar is scrolled away.
    @FxTest
    public void setsScrolledWhileContentIsUnderTheBar() {
        FxTestToolkit.runAndWait(() -> {
            var scrolled = PseudoClass.getPseudoClass("scrolled");
            for (var behavior : TopAppBar.ScrollBehavior.values()) {
                var page = new ScrollPage(behavior);
                var shell = phone(MobileOs.ANDROID, page);
                var bar = page.getTopAppBar();
                assertFalse(bar.getPseudoClassStates().contains(scrolled), behavior + " at the top");
                // [px] scrolled to, 1 if the bar is :scrolled
                double[][] steps = {{0.5, 0}, {10, 1}, {400, 1}, {0.5, 0}, {0, 0}};
                for (double[] step : steps) {
                    scrollTo(shell, page.scroll, step[0]);
                    assertEquals(step[1] == 1, bar.getPseudoClassStates().contains(scrolled), behavior + " at " + step[0]);
                }
            }
        });
    }

    // The window grew taller here, so the end of the page stops the fling while the bar is part way. The bar takes over
    // the remaining speed, goes on alone over the content, and stops hidden.
    @FxTest
    public void takesOnAFlingThatTheEndStopped() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            shell.getScene().getPreferences().setReducedMotion(false);
            var bar = page.getTopAppBar();
            scrollTo(shell, page.scroll, range(page.scroll));
            scrollTo(shell, page.scroll, range(page.scroll) - 40);
            assertEquals(-24, bar.getHeightOffset(), 0.5);
            MobileRoot.of(shell).resize(WIDTH, HEIGHT + 200);
            layOut(shell);
            double left = range(page.scroll) - Scrolling.getVerticalOffset(page.scroll);
            assertTrue(left > 0 && 24 + left < 64, "the bar can not hide on the way to the end, " + left + " px left");
            var scrolling = (FingerScroller) page.scroll.getProperties().get(Scrolling.class);
            scrolling.fling.start(3000);
            for (int i = 1; i <= 100 && scrolling.fling.getStatus() == Animation.Status.RUNNING; i++) {
                scrolling.fling.interpolate(i / 100.0);
            }
            layOut(shell);
            double end = Scrolling.getVerticalOffset(page.scroll);
            assertEquals(range(page.scroll), end, 0.5, "the content at its end");
            assertEquals(-24 - left, bar.getHeightOffset(), 0.5, "the bar with the content up to there");
            assertEquals(Animation.Status.RUNNING, bar.barFling.getStatus(), "the bar goes on");
            bar.barFling.jumpTo(bar.barFling.getTotalDuration());
            layOut(shell);
            assertEquals(-64, bar.getHeightOffset(), 0.5);
            assertEquals(end, Scrolling.getVerticalOffset(page.scroll), 0.5, "the content stays");
            assertNotEquals(Animation.Status.RUNNING, bar.barSnap.getStatus());
        });
    }

    // The bar moves alone. A fling carries it as far as the spline goes for the speed, and then it snaps to the nearer
    // end from rest. Without motion it jumps there at once. A scroll of the content takes the bar over again.
    @FxTest
    public void barMovesAloneAfterAFling() {
        FxTestToolkit.runAndWait(() -> {
            for (double velocity : new double[]{0.5, 300, -300, 3000}) {
                for (boolean motion : new boolean[]{true, false}) {
                    var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
                    var shell = phone(MobileOs.ANDROID, page);
                    shell.getScene().getPreferences().setReducedMotion(!motion);
                    var bar = page.getTopAppBar();
                    scrollTo(shell, page.scroll, 400);
                    scrollTo(shell, page.scroll, 370);
                    String at = velocity + " px/s with motion " + motion;
                    bar.settle(velocity);
                    double flung = Math.abs(velocity) <= 1 ? -34
                            : Math.max(-64, Math.min(0, -34 - Motion.SCROLL_SPLINE.computeDistance(velocity)));
                    if (motion && Math.abs(velocity) > 1) {
                        assertEquals(Animation.Status.RUNNING, bar.barFling.getStatus(), at);
                        bar.barFling.jumpTo(bar.barFling.getTotalDuration());
                        assertEquals(flung, bar.getHeightOffset(), 0.5, at + " after the fling");
                    }
                    double to = flung == 0 || flung == -64 ? flung : flung > -32 ? 0 : -64;
                    if (motion && flung != to) {
                        assertEquals(Animation.Status.RUNNING, bar.barSnap.getStatus(), at);
                        bar.barSnap.jumpTo(bar.barSnap.getTotalDuration());
                    }
                    assertEquals(to, bar.getHeightOffset(), 0.5, at);
                    assertEquals(370, Scrolling.getVerticalOffset(page.scroll), 0.5, at + " the content stays");
                }
            }
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            shell.getScene().getPreferences().setReducedMotion(false);
            var bar = page.getTopAppBar();
            scrollTo(shell, page.scroll, 400);
            scrollTo(shell, page.scroll, 370);
            bar.settle(0.5);
            assertEquals(Animation.Status.RUNNING, bar.barSnap.getStatus());
            scrollTo(shell, page.scroll, 375);
            assertNotEquals(Animation.Status.RUNNING, bar.barSnap.getStatus(), "the scroll takes the bar over");
            assertEquals(-39, bar.getHeightOffset(), 0.5);
        });
    }

    // AppBarLayout in Views snaps in (distance / height + 1) * 150 ms, at most 600 ms, also when the bar moves alone
    @FxTest
    public void snapsInViewsTimeWithTheViewsScheme() {
        FxTestToolkit.runAndWait(() -> {
            assertEquals(150, Motion.computeTopAppBarSnapDuration(0, 90).toMillis());
            assertEquals(300, Motion.computeTopAppBarSnapDuration(90, 90).toMillis());
            assertEquals(600, Motion.computeTopAppBarSnapDuration(270, 90).toMillis(), "the cap");
            assertEquals(600, Motion.computeTopAppBarSnapDuration(400, 90).toMillis(), "the cap");

            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            page.scroll.setStyle("-mobile-motion-scheme: views;");
            var shell = phone(MobileOs.ANDROID, page);
            shell.getScene().getPreferences().setReducedMotion(false);
            var bar = page.getTopAppBar();
            scrollTo(shell, page.scroll, 400);
            scrollTo(shell, page.scroll, 370);
            bar.settle(0.5);
            assertEquals(Animation.Status.RUNNING, bar.barSnap.getStatus());
            // 30 px of the 90 px bar
            assertEquals(200, bar.barSnap.getCycleDuration().toMillis());
            bar.barSnap.jumpTo(Duration.millis(50));
            assertEquals(-34 - 30 * (1 - 0.75 * 0.75), bar.getHeightOffset(), 0.5, "DecelerateInterpolator");
            bar.barSnap.jumpTo(bar.barSnap.getTotalDuration());
            assertEquals(-64, bar.getHeightOffset(), 0.5);
            assertEquals(370, Scrolling.getVerticalOffset(page.scroll), 0.5, "the content stays");
        });
    }

    // A snackbar at the top stays 16 below the bar while the bar scrolls away and comes back. The test skips the CSS
    // pass of the root, because it would restyle the safe area of the bars and lay the shell out by itself.
    @FxTest
    public void snackbarAtTheTopGoesWithTheBar() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var snackbar = new Snackbar("Saved");
            snackbar.setStyle("-mobile-snackbar-side: top");
            snackbar.show(shell);
            // [px] the scroll position and the bar offset after it
            double[][] steps = {{0, 0}, {30, -30}, {400, -64}, {380, -44}, {0, 0}};
            for (double[] step : steps) {
                page.scroll.setVvalue(step[0] / range(page.scroll));
                MobileRoot.of(shell).layout();
                assertEquals(step[1], page.getTopAppBar().getHeightOffset(), 0.5, "at " + step[0]);
                assertEquals(STATUS_BAR + 64 + step[1] + 16, Nodes.getSceneBounds(snackbar.getBar()).getMinY(), 0.5, "at " + step[0]);
            }
            snackbar.hide();
        });
    }

    // a tab with the page on a phone screen, below the status bar and under reduced motion
    private static Shell phone(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
        // a second tab, so the tab bar is visible
        shell.addTab("Two", Icons.REFRESH, new Page("Two", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(STATUS_BAR, 0, 24, 0));
        for (int i = 0; i < 2; i++) {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).resize(WIDTH, HEIGHT);
            MobileRoot.of(shell).layout();
        }
        return shell;
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static void scrollTo(Shell shell, ScrollPane scroll, double pixels) {
        double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        scroll.setVvalue(pixels / range);
        layOut(shell);
    }

    private static double range(ScrollPane scroll) {
        return scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static boolean isIn(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    private static class ScrollPage extends Page {

        ScrollPage(TopAppBar.ScrollBehavior behavior) {
            super("Modules");
            getTopAppBar().setScrollBehavior(behavior);
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
            setContent(scroll);
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 700;
    private static final double STATUS_BAR = 26;

}
