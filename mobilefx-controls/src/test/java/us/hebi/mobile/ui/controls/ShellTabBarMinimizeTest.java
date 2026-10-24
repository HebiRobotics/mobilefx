package us.hebi.mobile.ui.controls;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The shell's tab bar on the page's scroll, opt-in: UITabBar's capsule of iOS 26 shrinks to the selected tab's icon at
 * the leading edge on a scroll down and is whole again on a scroll up, at the top and on a tap, and Material's
 * navigation bar hides with the finger and floats over the end of the page
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class ShellTabBarMinimizeTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void capsuleMinimizesOnScrollDownOnIos() {
        FxPlatform.runAndWait(() -> {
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
            var icon = inScene(one.lookup(".icon"));
            assertEquals(selected.getCenterX(), icon.getCenterX(), 1, "the icon in the middle");
            assertEquals(selected.getCenterY(), icon.getCenterY(), 1, "the icon in the middle");
            assertEquals(0, one.lookup(".label").getOpacity());
            assertFalse(two.isVisible(), "only the selected tab");

            // on down it stays, back up by more than a little it is whole again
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
            assertEquals("One", shell.getSelectedTab().getName());

            // and at the top
            scrollTo(shell, page.scroll, 460);
            assertEquals(minimized, fill(tabBar));
            scrollTo(shell, page.scroll, 0);
            assertEquals(whole, fill(tabBar), "at the top");
        });
    }

    // on its spring with motion, which ends where the bar is minimized or whole
    @TestFx
    public void minimizesOnASpring() throws Exception {
        var page = new ScrollPage();
        var shell = FxPlatform.runAndWait(() -> shell(page, true));
        var scene = FxPlatform.showScene(() -> {
            var created = new Scene(new MobileRoot(shell), WIDTH, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return created;
        }, WIDTH, 700);
        FxPlatform.runAndWait(() -> {
            FxPlatform.setAnimations(scene, MobileTheme.Animations.FULL);
            shell.safeAreaProperty().set(SAFE_AREA);
        });
        FxPlatform.waitForEvents();
        var tabBar = FxPlatform.runAndWait(() -> (Region) shell.lookup(".tab-bar"));
        double whole = FxPlatform.runAndWait(() -> fill(tabBar).getWidth());
        FxPlatform.runAndWait(() -> scrollTo(shell, page.scroll, 60));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> {
            var minimized = fill(tabBar);
            return Math.abs(minimized.getWidth() - minimized.getHeight()) < 0.5 && !shell.lookup("#tab-two").isVisible();
        }));
        FxPlatform.runAndWait(() -> scrollTo(shell, page.scroll, 20));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> Math.abs(fill(tabBar).getWidth() - whole) < 0.5
                && shell.lookup("#tab-two .label").getOpacity() == 1));
    }

    // the tabs where the whole bar at the new width has them, on the spring that expands it after a rotation
    @TestFx
    public void expandsToTheNewWidth() {
        var page = new ScrollPage();
        var shell = FxPlatform.runAndWait(() -> {
            var created = phone(MobileOs.IOS, page, true);
            FxPlatform.setAnimations(MobileRoot.of(created).getScene(), MobileTheme.Animations.FULL);
            scrollTo(created, page.scroll, 60);
            return created;
        });
        FxPlatform.advance(Duration.seconds(1));
        var tabBar = (Region) shell.lookup(".tab-bar");
        var two = (Region) shell.lookup("#tab-two");
        double minimized = FxPlatform.runAndWait(() -> {
            MobileRoot.of(shell).resize(WIDTH + 40, HEIGHT);
            layOut(shell);
            double width = fill(tabBar).getWidth();
            scrollTo(shell, page.scroll, 0);
            return width;
        });
        FxPlatform.advance(Duration.millis(100));
        var during = FxPlatform.runAndWait(() -> {
            layOut(shell);
            return new double[]{fill(tabBar).getWidth(), two.getLayoutX()};
        });
        FxPlatform.advance(Duration.seconds(1));
        var whole = FxPlatform.runAndWait(() -> {
            layOut(shell);
            return new double[]{fill(tabBar).getWidth(), two.getLayoutX()};
        });
        assertTrue(minimized < during[0] && during[0] < whole[0] - 1, "on its spring");
        assertEquals(whole[1], during[1], 0.5);
    }

    @TestFx
    public void navigationBarHidesWithTheFingerOnAndroid() {
        FxPlatform.runAndWait(() -> {
            var page = new ScrollPage();
            var shell = phone(MobileOs.ANDROID, page, true);
            var bar = (Region) shell.lookup(".tab-bar");
            double height = bar.getHeight();
            assertEquals(HEIGHT, inScene(bar).getMaxY());
            assertEquals(SAFE_AREA.getBottom(), bar.getPadding().getBottom(), "above the gesture area");
            assertEquals(HEIGHT, inScene(page.scroll).getMaxY(), "the page reaches under the bar");
            assertEquals(HEIGHT - height, inScene(page.scroll.lookup(".viewport")).getMaxY(), 0.5, "the content ends above it");

            // [px] scrolled to, how far the bar went down after it
            double[][] steps = {{30, 30}, {400, height}, {380, height - 20}, {500, height}, {0, 0}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                assertEquals(step[1], bar.getTranslateY(), 0.5, "at " + step[0]);
            }
        });
    }

    @TestFx
    public void staysByDefault() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var page = new ScrollPage();
                var shell = phone(platform, page, false);
                var bar = (Region) shell.lookup(".tab-bar");
                var whole = fill(bar);
                if (platform == MobileOs.ANDROID) {
                    assertEquals(inScene(bar).getMinY(), inScene(page.scroll).getMaxY(), "the page ends above the bar");
                }
                scrollTo(shell, page.scroll, 400);
                assertEquals(whole, fill(bar), platform.name());
                assertEquals(0, bar.getTranslateY(), platform.name());
            });
        }
    }

    // two tabs, the first with the page, on a phone's screen with its safe area under reduced motion
    private static Shell phone(MobileOs platform, Page page, boolean minimizes) {
        var shell = shell(page, minimizes);
        var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(SAFE_AREA);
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
        shell.addTab("Two", Icons.REFRESH, new Page("Two") {
            @Override
            public Node getContent() {
                return new StackPane();
            }
        });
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

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    // what the topmost fill of its background covers, in the scene
    private static Bounds fill(Region region) {
        var bounds = inScene(region);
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
        }

        @Override
        public Node getContent() {
            return scroll;
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 852;
    private static final Insets SAFE_AREA = new Insets(59, 0, 34, 0);

}
