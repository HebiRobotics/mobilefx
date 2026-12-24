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
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The floating toolbar of a page over the bottom center of the content, on Android 16 dp above the end. EXIT_ALWAYS
 * works like exitAlwaysScrollBehavior in Compose: the toolbar and its FAB move down 1:1 with the page until they are
 * below the end of the content, come back 1:1 on any scroll up, and always end up fully shown or hidden. PINNED
 * toolbars and all toolbars on iOS stay in place.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class FloatingToolbarScrollTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void placedBottomCenter() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                var page = new ScrollPage(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
                phone(platform, page);
                var toolbar = page.toolbar;
                var area = (Region) toolbar.getParent();
                assertSame(area, page.scroll.getParent(), platform + " over the content");
                assertEquals(WIDTH / 2, Nodes.getSceneBounds(toolbar).getCenterX(), 0.5, platform + " centered");
                // in UIKit it reaches into the area of the home indicator, and the content scrolls on below it
                double above = platform.isIos() ? SAFE_BOTTOM - Chrome.IOS_TOOLBAR_INTO_SAFE_AREA : 16;
                assertEquals(Nodes.getSceneBounds(area).getMaxY() - above, Nodes.getSceneBounds(toolbar).getMaxY(), 0.5, platform + " above the end");
                assertTrue(area.getChildrenUnmodifiable().indexOf(toolbar) > area.getChildrenUnmodifiable().indexOf(page.scroll), platform + " over it");
            }

            // above a bottom bar in place of the tab bar
            var page = new ScrollPage(FloatingToolbar.ScrollBehavior.PINNED);
            page.setBottomAppBar(new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            })));
            phone(MobileOs.ANDROID, page);
            assertEquals(Nodes.getSceneBounds(page.getBottomAppBar()).getMinY() - 16, Nodes.getSceneBounds(page.toolbar).getMaxY(), 0.5);
        });
    }

    // above a tab bar that floats over the end of the page, as on iOS, and on Android if the bar minimizes
    @FxTest
    public void aboveAFloatingTabBar() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var page = new ScrollPage(FloatingToolbar.ScrollBehavior.PINNED);
                var shell = new Shell();
                shell.setTabBarMinimizesOnScroll(platform.isAndroid());
                shell.addTab("One", Icons.CHECK, page);
                shell.addTab("Two", Icons.REFRESH, new Page("Two", new VBox()));
                show(platform, shell);
                var tabBar = (Region) shell.lookup(".tab-bar");
                assertTrue(tabBar.isVisible(), platform + " shows the tab bar");
                assertEquals(Nodes.getSceneBounds(tabBar).getMinY() - 16, Nodes.getSceneBounds(page.toolbar).getMaxY(), 0.5, platform + " 16 above the tab bar");
            }
        });
    }

    // On Android a pinned toolbar and a snackbar above it go down as the tab bar scrolls away. On iOS the toolbar stays
    // above the capsule, which minimizes in place.
    @FxTest
    public void followsTheTabBarDown() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                var page = new ScrollPage(FloatingToolbar.ScrollBehavior.PINNED);
                var shell = new Shell();
                shell.setTabBarMinimizesOnScroll(true);
                shell.addTab("One", Icons.CHECK, page);
                shell.addTab("Two", Icons.REFRESH, new Page("Two", new VBox()));
                show(platform, shell);
                var tabBar = (Region) shell.lookup(".tab-bar");
                double atRest = Nodes.getSceneBounds(tabBar).getMinY() - 16;
                double height = platform.isAndroid() ? tabBar.getHeight() : 0;
                var snackbar = new Snackbar("Saved");
                snackbar.show(shell);
                layOut(shell);
                double toolbarHeight = page.toolbar.getHeight();
                // [px] scrolled to, how far the toolbar went down with Android's bar
                double[][] steps = {{0, 0}, {30, Math.min(30, height)}, {400, height}};
                for (double[] step : steps) {
                    scrollTo(shell, page.scroll, step[0]);
                    String at = platform + " at " + step[0];
                    double toolbar = atRest + step[1];
                    assertEquals(toolbar, Nodes.getSceneBounds(page.toolbar).getMaxY(), 0.5, at);
                    if (platform.isAndroid()) {
                        assertEquals(toolbar - toolbarHeight - 16, Nodes.getSceneBounds(snackbar.lookup(".bar")).getMaxY(), 0.5, "the snackbar " + at);
                    }
                }
            }
        });
    }

    // a pinned toolbar goes down with the bottom bar of Android as the bar exits on scroll
    @FxTest
    public void followsTheBottomBarDown() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(FloatingToolbar.ScrollBehavior.PINNED);
            var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }));
            bar.setScrollBehavior(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            page.setBottomAppBar(bar);
            var shell = phone(MobileOs.ANDROID, page);
            double atRest = Nodes.getSceneBounds(bar).getMinY() - 16;
            double height = bar.getHeight();
            // [px] scrolled to, how far the toolbar went down with the bar
            double[][] steps = {{0, 0}, {30, Math.min(30, height)}, {400, height}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                assertEquals(atRest + step[1], Nodes.getSceneBounds(page.toolbar).getMaxY(), 0.5, "at " + step[0]);
            }
        });
    }

    @FxTest
    public void exitsOnScrollDownAndReturnsOnScrollUp() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var toolbar = page.toolbar;
            double top = Nodes.getSceneBounds(toolbar).getMinY();
            double end = Nodes.getSceneBounds((Region) toolbar.getParent()).getMaxY();
            double d = end - top;
            assertEquals(toolbar.getHeight() + 16, d, 0.5, "its height and the screen offset");

            // [px] scrolled to, and the offset of the toolbar after it. Scrolling down hides it and scrolling up shows
            // it at once, wherever the page is.
            double[][] steps = {{30, -30}, {400, -d}, {380, 20 - d}, {500, -d}, {450, 50 - d}, {300, 0}, {340, -40}, {0, 0}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                String at = "at " + step[0];
                assertEquals(step[1], toolbar.getHeightOffset(), 0.5, at);
                assertEquals(top - step[1], Nodes.getSceneBounds(toolbar).getMinY(), 0.5, "the toolbar's top " + at);
                assertEquals(Nodes.getSceneBounds(toolbar).getMaxX(), Nodes.getSceneBounds(page.fab).getMaxX(), 0.5, "its FAB along " + at);
                assertEquals(Nodes.getSceneBounds(toolbar).getCenterY(), Nodes.getSceneBounds(page.fab).getCenterY(), 0.5, "its FAB along " + at);
            }
        });
    }

    // If a finger lifts while the toolbar is part way, the toolbar snaps to the nearer end on DefaultEffects
    // (FloatingToolbar.kt:725). Without motion this happens at once.
    @FxTest
    public void snapsToTheNearerEndOnLift() {
        FxTestToolkit.runAndWait(() -> {
            for (boolean motion : new boolean[]{true, false}) {
                for (boolean hides : new boolean[]{false, true}) {
                    var page = new ScrollPage(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
                    var shell = phone(MobileOs.ANDROID, page);
                    shell.getScene().getPreferences().setReducedMotion(!motion);
                    var toolbar = page.toolbar;
                    double d = toolbar.getHeight() + 16;
                    double from = hides ? -0.6 * d : -0.3 * d;
                    double to = hides ? -d : 0;
                    releaseAt(shell, page, from);
                    String at = "motion " + motion + " at " + from;
                    double offset = Scrolling.getVerticalOffset(page.scroll);
                    if (motion) {
                        assertEquals(Animation.Status.RUNNING, toolbar.exitSnap.getStatus(), at);
                        var spring = Motion.Token.DEFAULT_EFFECTS.getSpring(MobileTheme.AndroidMotion.STANDARD, false);
                        toolbar.exitSnap.jumpTo(Duration.seconds(0.05));
                        double expected = Math.max(-d, Math.min(0, to + spring.computeDisplacement(from - to, 0, 0.05)));
                        assertEquals(expected, toolbar.getHeightOffset(), 0.5, at + " on its way");
                        toolbar.exitSnap.jumpTo(toolbar.exitSnap.getTotalDuration());
                    } else {
                        assertNotEquals(Animation.Status.RUNNING, toolbar.exitSnap.getStatus(), at);
                    }
                    layOut(shell);
                    assertEquals(to, toolbar.getHeightOffset(), 0.5, at + " the toolbar");
                    assertEquals(offset, Scrolling.getVerticalOffset(page.scroll), 0.5, at + " the content stays");
                }
            }
        });
    }

    @FxTest
    public void pinnedAndIosStay() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                var behavior = platform.isAndroid() ? FloatingToolbar.ScrollBehavior.PINNED : FloatingToolbar.ScrollBehavior.EXIT_ALWAYS;
                var page = new ScrollPage(behavior);
                var shell = phone(platform, page);
                double top = Nodes.getSceneBounds(page.toolbar).getMinY();
                for (double pixels : new double[]{30, 400, 380}) {
                    scrollTo(shell, page.scroll, pixels);
                    String at = platform + " " + behavior + " at " + pixels;
                    assertEquals(0, page.toolbar.getHeightOffset(), at);
                    assertEquals(top, Nodes.getSceneBounds(page.toolbar).getMinY(), at);
                }
            }
        });
    }

    // a snackbar stays 16 above the toolbar as it goes down, like above a FAB
    @FxTest
    public void snackbarAboveIt() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            for (double pixels : new double[]{0, 30}) {
                scrollTo(shell, page.scroll, pixels);
                assertEquals(Nodes.getSceneBounds(page.toolbar).getMinY() - 16, Nodes.getSceneBounds(snackbar.lookup(".bar")).getMaxY(), 0.5, "at " + pixels);
            }
        });
    }

    // a snackbar above a pinned toolbar, over a bottom bar that has scrolled away
    @FxTest
    public void snackbarAboveItOverAnExitingBar() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(FloatingToolbar.ScrollBehavior.PINNED);
            var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }));
            bar.setScrollBehavior(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
            page.setBottomAppBar(bar);
            var shell = phone(MobileOs.ANDROID, page);
            scrollTo(shell, page.scroll, 400);
            assertEquals(-bar.getHeight(), bar.getHeightOffset(), 0.5, "the bar is gone");
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            layOut(shell);
            assertEquals(Nodes.getSceneBounds(page.toolbar).getMinY() - 16, Nodes.getSceneBounds(snackbar.lookup(".bar")).getMaxY(), 0.5);
        });
    }

    // A toolbar that is removed while it is scrolled out leaves the shell and gets its position back. A new toolbar
    // takes over, and the page only snaps the new one, as long as it is EXIT_ALWAYS.
    @FxTest
    public void removedFromThePage() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
            var shell = phone(MobileOs.ANDROID, page);
            var toolbar = page.toolbar;
            var settles = ((FingerScroller) page.scroll.getProperties().get(Scrolling.class)).barSettles;
            assertEquals(Set.of(toolbar), settles.keySet());
            double top = Nodes.getSceneBounds(toolbar).getMinY();
            scrollTo(shell, page.scroll, 400);
            assertTrue(toolbar.getHeightOffset() < 0);
            page.setFloatingToolbar(null);
            layOut(shell);
            assertNull(toolbar.getParent());
            assertNull(toolbar.getScene());
            assertTrue(settles.isEmpty(), "no longer settled");
            assertEquals(0, toolbar.getTranslateY(), 0);
            assertEquals(0, toolbar.getHeightOffset(), 0);
            scrollTo(shell, page.scroll, 300);
            assertEquals(0, toolbar.getHeightOffset(), 0, "no longer follows");

            var other = new FloatingToolbar(new IconButton(Icons.EDIT, () -> {
            }));
            other.setScrollBehavior(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
            page.setFloatingToolbar(other);
            layOut(shell);
            assertSame(page.scroll.getParent(), other.getParent());
            scrollTo(shell, page.scroll, 330);
            assertEquals(-30, other.getHeightOffset(), 0.5, "the new one follows");
            assertTrue(top < Nodes.getSceneBounds(other).getMinY());
            assertEquals(Set.of(other), settles.keySet());
            other.setScrollBehavior(FloatingToolbar.ScrollBehavior.PINNED);
            assertTrue(settles.isEmpty(), "a pinned one is not settled");
        });
    }

    // A new toolbar replaces the old one below a docked sheet without rebuilding the view of the page. The next pulse
    // styles it.
    @FxTest
    public void swappedInPlace() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(FloatingToolbar.ScrollBehavior.PINNED);
            var sheet = new BottomSheet("Details");
            page.setBottomSheet(sheet);
            var shell = phone(MobileOs.ANDROID, page);
            var area = (StackPane) page.scroll.getParent();
            var dock = ModalSheet.of(sheet);
            assertEquals(List.of(page.scroll, page.toolbar), area.getChildren());
            assertEquals(dock, area.getParent().getChildrenUnmodifiable().getLast(), "the sheet over the area");
            var other = new FloatingToolbar(new IconButton(Icons.EDIT, () -> {
            }));
            page.setFloatingToolbar(other);
            assertNull(page.toolbar.getParent());
            assertEquals(List.of(page.scroll, other), area.getChildren(), "in its place");
            assertSame(dock, ModalSheet.of(sheet), "the sheet stays docked");
            assertNull(other.getSkin(), "styled in the pulse");
            layOut(shell);
            assertEquals(WIDTH / 2, Nodes.getSceneBounds(other).getCenterX(), 0.5, "centered");
            assertEquals(Nodes.getSceneBounds(area).getMaxY() - 16, Nodes.getSceneBounds(other).getMaxY(), 0.5, "16 above the end");
        });
    }

    // From 400 px down, a finger drags the page back up until the toolbar is at the offset, holds still and lifts, with
    // the scroller on a test clock
    private static void releaseAt(Shell shell, ScrollPage page, double heightOffset) {
        var scrolling = (FingerScroller) page.scroll.getProperties().get(Scrolling.class);
        long[] nanos = {0};
        scrolling.nanoTime = () -> nanos[0];
        scrollTo(shell, page.scroll, 400);
        var row = page.rows.getChildren().get(8);
        double y = Nodes.getSceneBounds(row).getMinY() + 10;
        fire(row, MouseEvent.MOUSE_PRESSED, y);
        // past the slop first
        fire(row, MouseEvent.MOUSE_DRAGGED, y + 20);
        layOut(shell);
        double start = Scrolling.getVerticalOffset(page.scroll);
        double down = heightOffset - page.toolbar.getHeightOffset();
        for (int i = 1; i <= 4; i++) {
            nanos[0] += 16_000_000;
            fire(row, MouseEvent.MOUSE_DRAGGED, y + 20 + down * i / 4);
            layOut(shell);
        }
        assertEquals(start - down, Scrolling.getVerticalOffset(page.scroll), 0.5, "under the finger");
        assertEquals(heightOffset, page.toolbar.getHeightOffset(), 0.5, "the toolbar at the release");
        // held still, so it does not fling
        nanos[0] += 1_000_000_000;
        fire(row, MouseEvent.MOUSE_RELEASED, y + 20 + down);
    }

    // a tab with the page on a phone screen, below the status bar and above the gesture area, under reduced motion
    private static Shell phone(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
        return show(platform, shell);
    }

    private static Shell show(MobileOs platform, Shell shell) {
        var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(STATUS_BAR, 0, SAFE_BOTTOM, 0));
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

    private static class ScrollPage extends Page {

        ScrollPage(FloatingToolbar.ScrollBehavior behavior) {
            super("Notes");
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
            toolbar.setFab(fab);
            toolbar.setScrollBehavior(behavior);
            setFloatingToolbar(toolbar);
            setContent(scroll);
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);
        final FloatingActionButton fab = new FloatingActionButton(Icons.ADD, () -> {
        });
        final FloatingToolbar toolbar = new FloatingToolbar(new IconButton(Icons.EDIT, () -> {
        }), new IconButton(Icons.SHARE, () -> {
        }), new IconButton(Icons.DELETE, () -> {
        }));

    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 700;
    private static final double STATUS_BAR = 26;
    private static final double SAFE_BOTTOM = 24;

}
