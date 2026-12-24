package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The exitAlways bottom app bar of Material 3. The whole bar, including the FAB and the padding of the safe area, moves
 * down 1:1 as the page scrolls down, and comes back 1:1 on any scroll up. After the gesture it is either fully shown or
 * hidden. The page extends into the room that the bar leaves. Bars with the pinned default and on iOS do not move.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public class BottomAppBarExitAlwaysTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void followsTheScrollOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getBottomAppBar();
            double height = bar.getHeight();
            assertTrue(height > 24, "the row over the safe area's padding");
            assertEquals(HEIGHT, Nodes.getSceneBounds(bar).getMaxY());
            assertEquals(HEIGHT, Nodes.getSceneBounds(page.scroll).getMaxY(), "the page reaches under the bar");
            double viewportEnd = Nodes.getSceneBounds(page.scroll.lookup(".viewport")).getMaxY();
            assertEquals(HEIGHT - height - page.fab.getHeight() - 2 * 16, viewportEnd, 0.5, "the content ends above the bar and the FAB");
            double fabTop = Nodes.getSceneBounds(page.fab).getMinY();
            assertEquals(HEIGHT - height - 16, Nodes.getSceneBounds(page.fab).getMaxY(), "the FAB above the bar");
            double viewportTop = Nodes.getSceneBounds(page.scroll.lookup(".viewport")).getMinY();

            // [px] the scroll position and the bar offset after it. Scrolling down hides the bar, and scrolling up
            // shows it immediately at any position of the page.
            double h = height;
            double[][] steps = {{30, -30}, {400, -h}, {380, 20 - h}, {370, 30 - h}, {500, -h}, {450, 50 - h},
                    {300, 0}, {340, -40}, {10, 0}, {0, 0}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                double offset = step[1];
                String at = "at " + step[0];
                assertEquals(offset, bar.getHeightOffset(), 0.5, at);
                assertEquals(fabTop - offset, Nodes.getSceneBounds(page.fab).getMinY(), 0.5, "the FAB goes with the bar " + at);
                assertEquals(HEIGHT - height - offset, bar.localToScene(bar.getClip() == null
                        ? bar.getLayoutBounds() : bar.getClip().getLayoutBounds()).getMinY(), 0.5, "the bar's top " + at);
                var viewport = page.scroll.lookup(".viewport");
                assertEquals(HEIGHT, viewport.localToScene(viewport.getClip().getLayoutBounds()).getMaxY(), 0.5,
                        "the content shows on under the bar " + at);
                assertEquals(viewportTop - step[0], Nodes.getSceneBounds(page.rows).getMinY(), 0.5, "the rows " + at);
                if (offset < 0) {
                    assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, HEIGHT - height + 2), page.rows), "a touch in the room the bar left " + at);
                } else {
                    assertNull(bar.getClip(), at);
                }
            }
        });
    }

    @FxTest
    public void followsTheFingerOneToOne() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getBottomAppBar();
            var row = page.rows.getChildren().get(5);
            double y = Nodes.getSceneBounds(row).getMinY() + 10;
            fire(row, MouseEvent.MOUSE_PRESSED, y);
            // past the slop first, the steps after it each scroll the page as far as the finger moves
            fire(row, MouseEvent.MOUSE_DRAGGED, y - 20);
            layOut(shell);
            double start = bar.getHeightOffset();
            double rowTop = Nodes.getSceneBounds(row).getMinY();
            for (int i = 1; i <= 5; i++) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y - 20 - 10 * i);
                layOut(shell);
                assertEquals(rowTop - 10 * i, Nodes.getSceneBounds(row).getMinY(), 0.5, "the row under the finger at step " + i);
                assertEquals(start - 10 * i, bar.getHeightOffset(), 0.5, "the bar at step " + i);
            }
            // back down, the bar comes back with the finger at once
            for (int i = 4; i >= 2; i--) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y - 20 - 10 * i);
                layOut(shell);
                assertEquals(rowTop - 10 * i, Nodes.getSceneBounds(row).getMinY(), 0.5, "the row back at step " + i);
            }
            assertEquals(start - 20, bar.getHeightOffset(), 0.5, "the bar back with it");
        });
    }

    // A bar that is released part way moves alone to the nearer end, on the fast spatial spring of the scheme. The
    // Views scheme uses the spring of the standard scheme. Without motion the bar jumps to the end.
    @FxTest
    public void snapsToTheNearerEndAtRest() {
        FxTestToolkit.runAndWait(() -> {
            for (var scheme : new String[]{"standard", "views", "off"}) {
                for (boolean hides : new boolean[]{false, true}) {
                    var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
                    page.scroll.setStyle("-mobile-motion-scheme: " + (scheme.equals("views") ? "views" : "standard") + ";");
                    var shell = phone(MobileOs.ANDROID, page);
                    shell.getScene().getPreferences().setReducedMotion(scheme.equals("off"));
                    var bar = page.getBottomAppBar();
                    double height = bar.getHeight();
                    double from = hides ? -0.6 * height : -0.3 * height;
                    double to = hides ? -height : 0;
                    releaseAt(shell, page, from);
                    String at = scheme + " at " + from;
                    double offset = Scrolling.getVerticalOffset(page.scroll);
                    if (scheme.equals("off")) {
                        assertNotEquals(Animation.Status.RUNNING, bar.barSnap.getStatus(), at);
                    } else {
                        assertEquals(Animation.Status.RUNNING, bar.barSnap.getStatus(), at);
                        var spring = Motion.Token.FAST_SPATIAL.getSpring(MobileTheme.AndroidMotion.STANDARD, false);
                        bar.barSnap.jumpTo(Duration.seconds(0.05));
                        double expected = Math.max(-height, Math.min(0, to + spring.computeDisplacement(from - to, 0, 0.05)));
                        assertEquals(expected, bar.getHeightOffset(), 0.5, at + " on its way");
                        bar.barSnap.jumpTo(bar.barSnap.getTotalDuration());
                    }
                    layOut(shell);
                    assertEquals(to, bar.getHeightOffset(), 0.5, at + " the bar");
                    assertEquals(offset, Scrolling.getVerticalOffset(page.scroll), 0.5, at + " the content stays");
                }
            }
        });
    }

    // The bar moves alone. A fling carries it as far as the spline goes for the speed, and then it snaps to the nearer
    // end. Without motion it jumps there at once. A scroll of the content takes the bar over again.
    @FxTest
    public void barMovesAloneAfterAFling() {
        FxTestToolkit.runAndWait(() -> {
            for (double velocity : new double[]{0.5, 300, -300, 3000}) {
                for (boolean motion : new boolean[]{true, false}) {
                    var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
                    var shell = phone(MobileOs.ANDROID, page);
                    shell.getScene().getPreferences().setReducedMotion(!motion);
                    var bar = page.getBottomAppBar();
                    double height = bar.getHeight();
                    scrollTo(shell, page.scroll, 400);
                    scrollTo(shell, page.scroll, 400 - height + 40);
                    assertEquals(-40, bar.getHeightOffset(), 0.5);
                    String at = velocity + " px/s with motion " + motion;
                    bar.settle(velocity);
                    double flung = Math.abs(velocity) <= 1 ? -40
                            : Math.max(-height, Math.min(0, -40 - Motion.SCROLL_SPLINE.computeDistance(velocity)));
                    if (motion && Math.abs(velocity) > 1) {
                        assertEquals(Animation.Status.RUNNING, bar.barFling.getStatus(), at);
                        bar.barFling.jumpTo(bar.barFling.getTotalDuration());
                        assertEquals(flung, bar.getHeightOffset(), 0.5, at + " after the fling");
                    }
                    double to = flung == 0 || flung == -height ? flung : flung > -height / 2 ? 0 : -height;
                    if (motion && flung != to) {
                        assertEquals(Animation.Status.RUNNING, bar.barSnap.getStatus(), at);
                        bar.barSnap.jumpTo(bar.barSnap.getTotalDuration());
                    }
                    assertEquals(to, bar.getHeightOffset(), 0.5, at);
                    assertEquals(400 - height + 40, Scrolling.getVerticalOffset(page.scroll), 0.5, at + " the content stays");
                }
            }
            var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            shell.getScene().getPreferences().setReducedMotion(false);
            var bar = page.getBottomAppBar();
            scrollTo(shell, page.scroll, 30);
            bar.settle(0.5);
            assertEquals(Animation.Status.RUNNING, bar.barSnap.getStatus());
            scrollTo(shell, page.scroll, 35);
            assertNotEquals(Animation.Status.RUNNING, bar.barSnap.getStatus(), "the scroll takes the bar over");
            assertEquals(-35, bar.getHeightOffset(), 0.5);
        });
    }

    // The bar is fully shown again near the end of the page here, so the end stops the fling while the bar is part way.
    // The bar takes over the remaining speed, goes on alone, and stops hidden.
    @FxTest
    public void takesOnAFlingThatTheEndStopped() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            shell.getScene().getPreferences().setReducedMotion(false);
            var bar = page.getBottomAppBar();
            scrollTo(shell, page.scroll, range(page.scroll));
            scrollTo(shell, page.scroll, range(page.scroll) - 70);
            assertEquals(70 - bar.getHeight(), bar.getHeightOffset(), 0.5);
            bar.settle(0);
            bar.barSnap.jumpTo(bar.barSnap.getTotalDuration());
            assertEquals(0, bar.getHeightOffset(), 0.5, "less than half hidden of " + bar.getHeight());
            var scrolling = (FingerScroller) page.scroll.getProperties().get(Scrolling.class);
            scrolling.fling.start(3000);
            for (int i = 1; i <= 100 && scrolling.fling.getStatus() == Animation.Status.RUNNING; i++) {
                scrolling.fling.interpolate(i / 100.0);
            }
            layOut(shell);
            double end = Scrolling.getVerticalOffset(page.scroll);
            assertEquals(range(page.scroll), end, 0.5, "the content at its end");
            assertEquals(-70, bar.getHeightOffset(), 0.5, "the bar with the content up to there");
            assertEquals(Animation.Status.RUNNING, bar.barFling.getStatus(), "the bar goes on");
            bar.barFling.jumpTo(bar.barFling.getTotalDuration());
            layOut(shell);
            assertEquals(-bar.getHeight(), bar.getHeightOffset(), 0.5);
            assertEquals(end, Scrolling.getVerticalOffset(page.scroll), 0.5, "the content stays");
        });
    }

    // A page that scrolls less than the height of the bar is dragged past its end and released. The bar and its FAB
    // then end fully shown or hidden, as in Compose's onPostFling after the stretch (AppBar.kt:2585-2596,
    // Scrollable.kt:720-736).
    @FxTest
    public void endsFullyShownOrHiddenAtTheEndOfAShortPage() {
        FxTestToolkit.runAndWait(() -> {
            for (double part : new double[]{0.3, 0.7}) {
                var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
                var shell = phone(MobileOs.ANDROID, page);
                shell.getScene().getPreferences().setReducedMotion(false);
                var bar = page.getBottomAppBar();
                double height = bar.getHeight();
                double fabTop = Nodes.getSceneBounds(page.fab).getMinY();
                double range = Math.round(part * height);
                var content = new Region();
                content.setPrefHeight(page.scroll.getViewportBounds().getHeight() + range);
                page.rows.getChildren().setAll(content);
                layOut(shell);

                var scrolling = (FingerScroller) page.scroll.getProperties().get(Scrolling.class);
                long[] nanos = {0};
                scrolling.nanoTime = () -> nanos[0];
                double y = Nodes.getSceneBounds(content).getMinY() + 100;
                fire(content, MouseEvent.MOUSE_PRESSED, y);
                // past the slop first, then on past the end into the stretch
                fire(content, MouseEvent.MOUSE_DRAGGED, y - 20);
                for (int i = 1; i <= 8; i++) {
                    nanos[0] += 16_000_000;
                    fire(content, MouseEvent.MOUSE_DRAGGED, y - 20 - (range + 100) * i / 8);
                    layOut(shell);
                }
                String at = "scrolls " + range + " of " + height;
                assertEquals(-range, bar.getHeightOffset(), 0.5, at + " part way at the release");
                // held still, so it does not fling
                nanos[0] += 1_000_000_000;
                fire(content, MouseEvent.MOUSE_RELEASED, y - 20 - (range + 100));
                assertEquals(Animation.Status.RUNNING, bar.barSnap.getStatus(), at);
                bar.barSnap.jumpTo(bar.barSnap.getTotalDuration());
                layOut(shell);
                double to = part < 0.5 ? 0 : -height;
                assertEquals(to, bar.getHeightOffset(), 0.5, at);
                assertEquals(fabTop - to, Nodes.getSceneBounds(page.fab).getMinY(), 0.5, at + " the FAB goes with the bar");
            }
        });
    }

    // the page ends above a bar with the pinned default, and the toolbar on iOS stays in place
    @FxTest
    public void pinnedAndIosStay() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                for (var behavior : BottomAppBar.ScrollBehavior.values()) {
                    if (platform.isAndroid() && behavior == BottomAppBar.ScrollBehavior.EXIT_ALWAYS) {
                        continue;
                    }
                    var page = new ScrollPage(behavior);
                    var shell = phone(platform, page);
                    var bar = page.getBottomAppBar();
                    String what = platform + " " + behavior;
                    double barTop = Nodes.getSceneBounds(bar).getMinY();
                    double pageEnd = Nodes.getSceneBounds(page.scroll).getMaxY();
                    double inset = page.getBottomContentInset();
                    if (platform.isAndroid()) {
                        assertEquals(barTop, pageEnd, what + " the page ends above the bar");
                        assertEquals(0, inset, what);
                    }
                    for (double pixels : new double[]{30, 400, 380}) {
                        scrollTo(shell, page.scroll, pixels);
                        String at = what + " at " + pixels;
                        assertEquals(0, bar.getHeightOffset(), at);
                        assertNull(bar.getClip(), at);
                        assertEquals(barTop, Nodes.getSceneBounds(bar).getMinY(), at);
                        assertEquals(pageEnd, Nodes.getSceneBounds(page.scroll).getMaxY(), at);
                        assertEquals(inset, page.getBottomContentInset(), at);
                    }
                }
            }
        });
    }

    // a hidden bar goes back in place below the page when it becomes pinned, and follows the scroll again after that
    @FxTest
    public void behaviorChangesInPlace() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getBottomAppBar();
            var settles = ((FingerScroller) page.scroll.getProperties().get(Scrolling.class)).barSettles;
            scrollTo(shell, page.scroll, 400);
            assertEquals(-bar.getHeight(), bar.getHeightOffset());
            bar.setScrollBehavior(BottomAppBar.ScrollBehavior.PINNED);
            layOut(shell);
            assertTrue(settles.isEmpty(), "a pinned one is not settled");
            assertEquals(0, bar.getHeightOffset());
            assertNull(bar.getClip());
            assertEquals(Nodes.getSceneBounds(bar).getMinY(), Nodes.getSceneBounds(page.scroll).getMaxY(), "the page ends above the bar");
            assertEquals(0, page.getBottomContentInset());
            bar.setScrollBehavior(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            layOut(shell);
            assertEquals(HEIGHT, Nodes.getSceneBounds(page.scroll).getMaxY(), "the page under the bar again");
            scrollTo(shell, page.scroll, 420);
            assertEquals(-20, bar.getHeightOffset(), 0.5);
            assertEquals(Set.of(bar), settles.keySet());
        });
    }

    // From 400 px down, a finger drags the page back up until the bar is at the offset, holds still and lifts, with
    // the scroller on a test clock
    private static void releaseAt(Shell shell, ScrollPage page, double heightOffset) {
        var scrolling = (FingerScroller) page.scroll.getProperties().get(Scrolling.class);
        long[] nanos = {0};
        scrolling.nanoTime = () -> nanos[0];
        scrollTo(shell, page.scroll, 400);
        var bar = page.getBottomAppBar();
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
    }

    // the snackbar stays 16 above the FAB while the FAB goes down with the bar, since Scaffold places both by the
    // height of the bar (Scaffold.kt:234-253)
    @FxTest
    public void snackbarGoesWithTheBar() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            for (double pixels : new double[]{0, 30, 400}) {
                scrollTo(shell, page.scroll, pixels);
                assertEquals(Nodes.getSceneBounds(page.fab).getMinY() - 16, Nodes.getSceneBounds(snackbar.lookup(".bar")).getMaxY(), 0.5, "at " + pixels);
            }
        });
    }

    // A FAB that is swapped in while the bar is hidden takes the place of the old one. The bar no longer moves the old
    // FAB, and once the bar is removed, it moves no FAB at all.
    @FxTest
    public void fabSwappedAndBarRemovedWhileOut() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var bar = page.getBottomAppBar();
            scrollTo(shell, page.scroll, 400);
            assertEquals(-bar.getHeight(), bar.getHeightOffset(), 0.5, "the bar out");
            double out = Nodes.getSceneBounds(page.fab).getMaxY();
            var other = new FloatingActionButton(Icons.REFRESH, () -> {
            });
            page.setFab(other);
            layOut(shell);
            assertEquals(0, page.fab.getTranslateY(), "the old one");
            assertEquals(out, Nodes.getSceneBounds(other).getMaxY(), 0.5, "where the old one was");

            page.setBottomAppBar(null);
            layOut(shell);
            assertTrue(((FingerScroller) page.scroll.getProperties().get(Scrolling.class)).barSettles.isEmpty(), "no longer settled");
            assertEquals(0, other.getTranslateY());
            assertEquals(HEIGHT - 24 - 16, Nodes.getSceneBounds(other).getMaxY(), 0.5, "16 above the page's end");
        });
    }

    // a tab with the page on a phone screen, below the status bar and above the gesture area, under reduced motion
    private static Shell phone(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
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
        scroll.setVvalue(pixels / range(scroll));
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

        ScrollPage(BottomAppBar.ScrollBehavior behavior) {
            super("Recordings");
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
            var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }));
            bar.setScrollBehavior(behavior);
            setBottomAppBar(bar);
            setFab(fab);
            setContent(scroll);
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);
        final FloatingActionButton fab = new FloatingActionButton(Icons.ADD, () -> {
        });

    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 700;
    private static final double STATUS_BAR = 26;

}
