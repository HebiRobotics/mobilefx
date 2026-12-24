package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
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
 * The tab bar with the option to minimize when the page scrolls. The capsule of UITabBar in iOS 26 shrinks to the icon
 * of the selected tab at the leading edge on a scroll down. It is whole again on a scroll up, at the top, and on a tap.
 * The navigation bar in Material hides with the finger and floats over the end of the page.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class ShellTabBarMinimizeTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void capsuleMinimizesOnScrollDownOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage();
            var shell = phone(MobileOs.IOS, page, true);
            var tabBar = (Region) shell.lookup(".tab-bar");
            var one = (Region) shell.lookup("#tab-one");
            var two = (Region) shell.lookup("#tab-two");
            var whole = fill(tabBar);
            scrollTo(shell, page.scroll, 10);
            assertEquals(whole, fill(tabBar), "not yet");

            scrollTo(shell, page.scroll, 40);
            var minimized = fill(tabBar);
            assertEquals(whole.getMinX(), minimized.getMinX(), 0.5, "at the leading edge");
            assertEquals(whole.getMinY(), minimized.getMinY(), 0.5);
            assertEquals(whole.getHeight(), minimized.getHeight(), 0.5);
            assertEquals(minimized.getHeight(), minimized.getWidth(), 0.5, "as wide as high");
            var selected = fill(one);
            assertEquals(selected.getHeight(), selected.getWidth(), 0.5, "a circle");
            assertEquals(minimized.getCenterX(), selected.getCenterX(), 0.5);
            assertEquals(minimized.getCenterY(), selected.getCenterY(), 0.5);
            var icon = Nodes.getSceneBounds(one.lookup(".icon"));
            assertEquals(selected.getCenterX(), icon.getCenterX(), 1, "the icon in the middle");
            assertEquals(selected.getCenterY(), icon.getCenterY(), 1, "the icon in the middle");
            assertEquals(0, one.lookup(".label").getOpacity());
            assertFalse(two.isVisible(), "only the selected tab");

            // it stays minimized further down, and is whole again once the page scrolls back up by more than a little
            scrollTo(shell, page.scroll, 400);
            assertEquals(minimized, fill(tabBar));
            scrollTo(shell, page.scroll, 370);
            assertEquals(whole, fill(tabBar), "up again");
            assertTrue(two.isVisible());
            assertEquals(1, one.lookup(".label").getOpacity());
            assertEquals(1, two.lookup(".icon").getOpacity());

            // a tap on the minimized one expands it and stays on the tab
            scrollTo(shell, page.scroll, 420);
            assertEquals(minimized, fill(tabBar));
            one.executeAccessibleAction(AccessibleAction.FIRE);
            layOut(shell);
            assertEquals(whole, fill(tabBar), "after the tap");
            assertEquals("One", shell.getSelectedTab().getText());

            // and at the top
            scrollTo(shell, page.scroll, 460);
            assertEquals(minimized, fill(tabBar));
            scrollTo(shell, page.scroll, 0);
            assertEquals(whole, fill(tabBar), "at the top");
        });
    }

    // with motion it moves on a spring, which ends with the bar minimized or whole
    @FxTest
    public void minimizesOnASpring() throws Exception {
        var page = new ScrollPage();
        var shell = FxTestToolkit.runAndWait(() -> shell(page, true));
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new MobileRoot(shell), WIDTH, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return created;
        }, WIDTH, 700);
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
            shell.safeAreaProperty().set(SAFE_AREA);
        });
        FxTestToolkit.waitForEvents();
        var tabBar = FxTestToolkit.runAndWait(() -> (Region) shell.lookup(".tab-bar"));
        double whole = FxTestToolkit.runAndWait(() -> fill(tabBar).getWidth());
        FxTestToolkit.runAndWait(() -> scrollTo(shell, page.scroll, 60));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> {
            var minimized = fill(tabBar);
            return Math.abs(minimized.getWidth() - minimized.getHeight()) < 0.5 && !shell.lookup("#tab-two").isVisible();
        }));
        FxTestToolkit.runAndWait(() -> scrollTo(shell, page.scroll, 20));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> Math.abs(fill(tabBar).getWidth() - whole) < 0.5
                && shell.lookup("#tab-two .label").getOpacity() == 1));
    }

    // after a rotation the tabs expand on the spring to where the whole bar has them at the new width
    @FxTest
    public void expandsToTheNewWidth() {
        var page = new ScrollPage();
        var shell = FxTestToolkit.runAndWait(() -> {
            var created = phone(MobileOs.IOS, page, true);
            MotionScenes.setAnimations(MobileRoot.of(created).getScene(), MobileTheme.Animations.FULL);
            scrollTo(created, page.scroll, 60);
            return created;
        });
        FxTestToolkit.advance(Duration.seconds(1));
        var tabBar = (Region) shell.lookup(".tab-bar");
        var two = (Region) shell.lookup("#tab-two");
        double minimized = FxTestToolkit.runAndWait(() -> {
            MobileRoot.of(shell).resize(WIDTH + 40, HEIGHT);
            layOut(shell);
            double width = fill(tabBar).getWidth();
            scrollTo(shell, page.scroll, 0);
            return width;
        });
        FxTestToolkit.advance(Duration.millis(100));
        var during = FxTestToolkit.runAndWait(() -> {
            layOut(shell);
            return new double[]{fill(tabBar).getWidth(), two.getLayoutX()};
        });
        FxTestToolkit.advance(Duration.seconds(1));
        var whole = FxTestToolkit.runAndWait(() -> {
            layOut(shell);
            return new double[]{fill(tabBar).getWidth(), two.getLayoutX()};
        });
        assertTrue(minimized < during[0] && during[0] < whole[0] - 1, "on its spring");
        assertEquals(whole[1], during[1], 0.5);
    }

    @FxTest
    public void navigationBarHidesWithTheFingerOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage();
            var shell = phone(MobileOs.ANDROID, page, true);
            var bar = (Region) shell.lookup(".tab-bar");
            double height = bar.getHeight();
            assertEquals(HEIGHT, Nodes.getSceneBounds(bar).getMaxY());
            assertEquals(SAFE_AREA.getBottom(), bar.getPadding().getBottom(), "above the gesture area");
            assertEquals(HEIGHT, Nodes.getSceneBounds(page.scroll).getMaxY(), "the page reaches under the bar");
            assertEquals(HEIGHT - height, Nodes.getSceneBounds(page.scroll.lookup(".viewport")).getMaxY(), 0.5, "the content ends above it");

            // [px] scrolled to, how far the bar went down after it
            double[][] steps = {{30, 30}, {400, height}, {380, height - 20}, {500, height}, {0, 0}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                assertEquals(step[1], bar.getTranslateY(), 0.5, "at " + step[0]);
            }

            var settles = ((FingerScroller) page.scroll.getProperties().get(Scrolling.class)).barSettles;
            assertEquals(1, settles.size(), "the bar settles at rest");
            shell.setTabBarMinimizesOnScroll(false);
            assertTrue(settles.isEmpty(), "no longer settled");
        });
    }

    @FxTest
    public void staysByDefault() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var page = new ScrollPage();
                var shell = phone(platform, page, false);
                var bar = (Region) shell.lookup(".tab-bar");
                var whole = fill(bar);
                if (platform.isAndroid()) {
                    assertEquals(Nodes.getSceneBounds(bar).getMinY(), Nodes.getSceneBounds(page.scroll).getMaxY(), "the page ends above the bar");
                }
                scrollTo(shell, page.scroll, 400);
                assertEquals(whole, fill(bar), platform.name());
                assertEquals(0, bar.getTranslateY(), platform.name());
            });
        }
    }

    // Material's FAB above the navigation bar that floats over the end of the page, and a snackbar above the FAB
    @FxTest
    public void fabAboveTheFloatingBarOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage();
            page.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            var shell = phone(MobileOs.ANDROID, page, true);
            var bar = (Region) shell.lookup(".tab-bar");
            var fab = Nodes.getSceneBounds(page.getFab());
            assertEquals(Nodes.getSceneBounds(bar).getMinY() - 16, fab.getMaxY(), 0.5, "16 above the bar");
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            layOut(shell);
            assertEquals(fab.getMinY() - 16, Nodes.getSceneBounds(snackbar.lookup(".bar")).getMaxY(), 0.5, "the snackbar 16 above the FAB");
        });
    }

    // the FAB and the snackbar go down with the bar as it scrolls away, because Scaffold places them by the height of
    // the bar
    @FxTest
    public void fabFollowsTheBarDownOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage();
            page.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            var shell = phone(MobileOs.ANDROID, page, true);
            var bar = (Region) shell.lookup(".tab-bar");
            double height = bar.getHeight();
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            layOut(shell);
            double fabHeight = page.getFab().getHeight();
            // [px] scrolled to, how far the bar went down after it
            double[][] steps = {{0, 0}, {30, 30}, {400, height}, {380, height - 20}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                String at = "at " + step[0];
                assertEquals(step[1], bar.getTranslateY(), 0.5, at);
                double fab = HEIGHT - height + step[1] - 16;
                assertEquals(fab, Nodes.getSceneBounds(page.getFab()).getMaxY(), 0.5, "the FAB 16 above the bar " + at);
                assertEquals(fab - fabHeight - 16, Nodes.getSceneBounds(snackbar.lookup(".bar")).getMaxY(), 0.5, "the snackbar 16 above the FAB " + at);
            }
        });
    }

    // A page that scrolls less than the height of the bar is dragged past its end and released. If less than half of
    // the bar was hidden, it shows fully. Otherwise it hides below the screen, including the padding of the safe area.
    // The FAB stays above the bar. Compose's onPostFling does the same after the stretch (AppBar.kt:2585-2596,
    // Scrollable.kt:720-736).
    @FxTest
    public void showsWholeAtTheEndOfAShortPageOnAndroid() {
        for (double part : new double[]{0.3, 0.7}) {
            var page = new ScrollPage();
            var shell = FxTestToolkit.runAndWait(() -> {
                page.setFab(new FloatingActionButton(Icons.ADD, () -> {
                }));
                var created = phone(MobileOs.ANDROID, page, true, THREE_BUTTONS);
                MotionScenes.setAnimations(MobileRoot.of(created).getScene(), MobileTheme.Animations.FULL);
                return created;
            });
            var bar = (Region) shell.lookup(".tab-bar");
            double height = bar.getHeight();
            double range = Math.round(part * height);
            String at = "scrolls " + range + " of " + height;
            FxTestToolkit.runAndWait(() -> {
                assertEquals(THREE_BUTTONS.getBottom(), bar.getPadding().getBottom());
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
                assertEquals(range, Scrolling.getVerticalOffset(page.scroll), 0.5, at + " at its end");
                assertEquals(range, bar.getTranslateY(), 0.5, at + " part way at the release");
                // held still, so it does not fling
                nanos[0] += 1_000_000_000;
                fire(content, MouseEvent.MOUSE_RELEASED, y - 20 - (range + 100));
            });
            FxTestToolkit.advance(Duration.seconds(1));
            FxTestToolkit.runAndWait(() -> {
                layOut(shell);
                double to = part < 0.5 ? 0 : height;
                assertEquals(to, bar.getTranslateY(), 0.5, at);
                assertEquals(HEIGHT - height + to, Nodes.getSceneBounds(bar).getMinY(), 0.5, at + " shown or below the screen");
                assertEquals(Nodes.getSceneBounds(bar).getMinY() - 16, Nodes.getSceneBounds(page.getFab()).getMaxY(), 0.5, at + " the FAB 16 above the bar");
            });
        }
    }

    // by default the page ends above the bar, and the FAB is above the bar as well
    @FxTest
    public void fabAboveTheBarByDefaultOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage();
            page.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            var shell = phone(MobileOs.ANDROID, page, false);
            var bar = (Region) shell.lookup(".tab-bar");
            assertEquals(Nodes.getSceneBounds(bar).getMinY() - 16, Nodes.getSceneBounds(page.getFab()).getMaxY(), 0.5, "16 above the bar");
        });
    }

    // two tabs on the screen of a phone with its safe area, the first one with the page, under reduced motion
    private static Shell phone(MobileOs platform, Page page, boolean minimizes) {
        return phone(platform, page, minimizes, SAFE_AREA);
    }

    private static Shell phone(MobileOs platform, Page page, boolean minimizes, Insets safeArea) {
        var shell = shell(page, minimizes);
        var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(safeArea);
        for (int i = 0; i < 2; i++) {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).resize(WIDTH, HEIGHT);
            MobileRoot.of(shell).layout();
        }
        return shell;
    }

    private static Shell shell(Page page, boolean minimizes) {
        var shell = new Shell();
        shell.setTabBarMinimizesOnScroll(minimizes);
        shell.addTab("One", Icons.CHECK, page);
        shell.addTab("Two", Icons.REFRESH, new Page("Two", new StackPane()));
        return shell;
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static void scrollTo(Shell shell, ScrollPane scroll, double pixels) {
        scroll.setVvalue(pixels / (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight()));
        layOut(shell);
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // what the topmost fill of its background covers, in the scene
    private static Bounds fill(Region region) {
        var bounds = Nodes.getSceneBounds(region);
        var insets = region.getBackground().getFills().getLast().getInsets();
        return new BoundingBox(bounds.getMinX() + insets.getLeft(), bounds.getMinY() + insets.getTop(),
                bounds.getWidth() - insets.getLeft() - insets.getRight(), bounds.getHeight() - insets.getTop() - insets.getBottom());
    }

    private static class ScrollPage extends Page {

        ScrollPage() {
            super("Modules");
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
    private static final double HEIGHT = 852;
    private static final Insets SAFE_AREA = new Insets(59, 0, 34, 0);
    // Android's with the three-button navigation bar
    private static final Insets THREE_BUTTONS = new Insets(24, 0, 48, 0);

}
