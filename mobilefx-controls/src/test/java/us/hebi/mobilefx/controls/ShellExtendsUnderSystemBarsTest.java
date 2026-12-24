package us.hebi.mobilefx.controls;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page under the system bars takes the whole window, similar to ignoresSafeArea() in SwiftUI. It gets the safe area
 * so it can keep its controls clear of the system bars, and the value follows a rotation. The bars and the FAB of the
 * page stay clear of them, and its scroller starts and ends clear of them. Other pages stay inside the safe area.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class ShellExtendsUnderSystemBarsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void contentTakesTheWholeWindow() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var content = new StackPane();
                var page = barless(content);
                var shell = phone(platform, page);
                assertEquals(INSIDE, Nodes.getSceneBounds(content), platform + " inside the safe area");
                assertEquals(Insets.EMPTY, page.getSafeArea(), platform.toString());

                page.setExtendsUnderSystemBars(true);
                layOut(shell);
                assertEquals(WINDOW, Nodes.getSceneBounds(content), platform + " under the system bars");
                assertEquals(SAFE_AREA, page.getSafeArea(), platform.toString());

                page.setExtendsUnderSystemBars(false);
                layOut(shell);
                assertEquals(INSIDE, Nodes.getSceneBounds(content), platform + " back inside");
                assertEquals(Insets.EMPTY, page.getSafeArea(), platform.toString());
            }
        });
    }

    @FxTest
    public void safeAreaFollowsTheRotation() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var page = barless(content);
            page.setExtendsUnderSystemBars(true);
            var shell = phone(MobileOs.IOS, page);
            var portrait = new Insets(59, 0, 34, 0);
            shell.setSafeArea(portrait);
            MobileRoot.of(shell).resize(HEIGHT, WIDTH);
            layOut(shell);
            layOut(shell);
            assertEquals(portrait, page.getSafeArea());
            assertEquals(new BoundingBox(0, 0, HEIGHT, WIDTH), Nodes.getSceneBounds(content));
        });
    }

    @FxTest
    public void pushedPageUnderTheSystemBarsUntilPopped() {
        FxTestToolkit.runAndWait(() -> {
            var rootContent = new StackPane();
            var root = barless(rootContent);
            var shell = phone(MobileOs.IOS, root);
            var content = new StackPane();
            var pushed = barless(content);
            pushed.setExtendsUnderSystemBars(true);
            shell.push(pushed);
            layOut(shell);
            assertEquals(WINDOW, Nodes.getSceneBounds(content));
            assertEquals(SAFE_AREA, pushed.getSafeArea());

            assertTrue(shell.back());
            layOut(shell);
            assertSame(root, shell.getCurrentPage());
            assertEquals(INSIDE, Nodes.getSceneBounds(rootContent));
        });
    }

    @FxTest
    public void barsKeepOutOfTheCutouts() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var page = new Page("Page", content);
            page.setExtendsUnderSystemBars(true);
            var shell = phone(MobileOs.IOS, page);
            shell.addTab("Two", Icons.CHECK, new Page("Two"));
            layOut(shell);
            assertEquals(WINDOW.getWidth(), Nodes.getSceneBounds(content).getWidth(), "the content under the cutouts");
            assertEquals(0, Nodes.getSceneBounds(content).getMinX());
            var bar = page.getTopAppBar();
            assertEquals(0, Nodes.getSceneBounds(bar).getMinX(), "the bar's background under them");
            assertTrue(bar.getPadding().getLeft() >= 59 && bar.getPadding().getRight() >= 59, bar.getPadding().toString());
            var tabBar = (Region) shell.lookup(".tab-bar");
            assertTrue(tabBar.isVisible());
            assertTrue(tabBar.getPadding().getLeft() >= 59 && tabBar.getPadding().getRight() >= 59, tabBar.getPadding().toString());
            assertTrue(tabBar.getPadding().getBottom() >= 21, "above the home indicator");
            assertEquals(new Insets(0, 59, 0, 59), page.getSafeArea(), "the bars take the top and the bottom");

            page.setExtendsUnderSystemBars(false);
            layOut(shell);
            assertEquals(59, Nodes.getSceneBounds(bar).getMinX(), "inside the safe area");
            assertTrue(bar.getPadding().getLeft() < 59, "the stylesheet's padding");
        });
    }

    @FxTest
    public void scrollerStartsAndEndsClearOfTheSystemBars() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var rows = new VBox();
                for (int i = 0; i < 40; i++) {
                    var row = new Region();
                    row.setPrefHeight(50);
                    rows.getChildren().add(row);
                }
                var scroll = Page.createScrollPane(rows);
                var page = barless(scroll);
                page.setExtendsUnderSystemBars(true);
                var shell = phone(platform, page, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, PORTRAIT);
                String what = platform.toString();
                assertEquals(new BoundingBox(0, 0, PORTRAIT_WIDTH, PORTRAIT_HEIGHT), Nodes.getSceneBounds(scroll), what + " to the window's edges");
                var viewport = scroll.lookup(".viewport");
                assertEquals(PORTRAIT.getTop(), Nodes.getSceneBounds(viewport).getMinY(), what + " starts below the status bar");
                assertEquals(PORTRAIT_HEIGHT - PORTRAIT.getBottom(), Nodes.getSceneBounds(viewport).getMaxY(), what + " ends above the home indicator");
                var shown = viewport.localToScene(viewport.getClip().getBoundsInLocal());
                assertEquals(0, shown.getMinY(), what + " shows on under the status bar");
                assertEquals(PORTRAIT_HEIGHT, shown.getMaxY(), what + " and the home indicator");
                assertEquals(PORTRAIT.getTop(), Nodes.getSceneBounds(rows.getChildren().getFirst()).getMinY(), what + " the first row clear");

                scroll.setVvalue(1);
                layOut(shell);
                assertEquals(PORTRAIT_HEIGHT - PORTRAIT.getBottom(), Nodes.getSceneBounds(rows.getChildren().getLast()).getMaxY(), 0.5, what + " the last row clear");
            }
        });
    }

    @FxTest
    public void fabAboveTheNavigationBar() {
        FxTestToolkit.runAndWait(() -> {
            var page = barless(new StackPane());
            var fab = new FloatingActionButton(Icons.ADD, () -> {
            });
            page.setFab(fab);
            var shell = phone(MobileOs.ANDROID, page, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, PORTRAIT);
            double inside = Nodes.getSceneBounds(fab).getMaxY();
            page.setExtendsUnderSystemBars(true);
            layOut(shell);
            assertEquals(PORTRAIT_HEIGHT - PORTRAIT.getBottom() - Chrome.FAB_MARGIN, Nodes.getSceneBounds(fab).getMaxY(), "above the navigation bar");
            assertEquals(inside, Nodes.getSceneBounds(fab).getMaxY(), "where it was inside the safe area");
        });
    }

    // On iOS a scroller extends under the home indicator on a pushed page without the tab bar, as in UIScrollView, and
    // its last row ends above the indicator. Content that does not scroll and pages in Material end above the
    // indicator.
    @FxTest
    public void pushedScrollerRunsOnUnderTheHomeIndicator() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var shell = phone(platform, new Page("Root", new StackPane()), PORTRAIT_WIDTH, PORTRAIT_HEIGHT, PORTRAIT);
                var rows = new VBox();
                for (int i = 0; i < 40; i++) {
                    var row = new Region();
                    row.setPrefHeight(50);
                    rows.getChildren().add(row);
                }
                var scroll = Page.createScrollPane(rows);
                var pushed = new Page("Pushed", scroll);
                pushed.setTabBarVisible(false);
                shell.push(pushed);
                layOut(shell);
                String what = platform.toString();
                double home = PORTRAIT_HEIGHT - PORTRAIT.getBottom();
                var viewport = scroll.lookup(".viewport");
                var shown = viewport.localToScene(viewport.getClip().getBoundsInLocal());
                assertEquals(platform.isIos() ? PORTRAIT_HEIGHT : home, shown.getMaxY(), what + " shows to the window's bottom on iOS");
                scroll.setVvalue(1);
                layOut(shell);
                assertEquals(home, Nodes.getSceneBounds(rows.getChildren().getLast()).getMaxY(), 0.5, what + " the last row above the home indicator");

                var content = new StackPane();
                var fixed = new Page("Fixed", content);
                fixed.setTabBarVisible(false);
                shell.push(fixed);
                layOut(shell);
                assertEquals(home, Nodes.getSceneBounds(content).getMaxY(), what + " content that does not scroll above it");
                assertEquals(Insets.EMPTY, fixed.getSafeArea(), what);
            }
        });
    }

    // the grouped background extends under the home indicator together with its scroller, as in UITableView
    @FxTest
    public void groupedScrollerBackgroundUnderTheHomeIndicator() {
        FxTestToolkit.runAndWait(() -> {
            var scroll = Page.createGroupedScrollPane(new VBox());
            var page = new Page("Page", scroll);
            page.setTabBarVisible(false);
            var shell = phone(MobileOs.IOS, page, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, PORTRAIT);
            assertEquals(PORTRAIT_HEIGHT, Nodes.getSceneBounds(scroll).getMaxY(), "the scroller on under the home indicator");
            var grouped = scroll.getBackground();

            var plain = Page.createScrollPane(new VBox());
            page.setContent(plain);
            layOut(shell);
            assertNotEquals(grouped, plain.getBackground(), "a plain scroller's background");
        });
    }

    // grouped content that does not scroll ends above the home indicator, and the frame has the same background below
    // it
    @FxTest
    public void groupedPageBackgroundBelowItsEnd() {
        FxTestToolkit.runAndWait(() -> {
            var content = new VBox();
            content.getStyleClass().add(Styles.GROUPED);
            var page = new Page("Page", content);
            page.setTabBarVisible(false);
            var shell = phone(MobileOs.IOS, page, PORTRAIT_WIDTH, PORTRAIT_HEIGHT, PORTRAIT);
            var frame = (Region) shell.lookup(".frame");
            assertEquals(PORTRAIT.getBottom(), frame.getPadding().getBottom(), "the frame keeps the page above the home indicator");
            assertEquals(PORTRAIT_HEIGHT - PORTRAIT.getBottom(), Nodes.getSceneBounds(content).getMaxY());
            assertEquals(content.getBackground(), frame.getBackground(), "in the grouped background");

            page.setContent(new VBox());
            layOut(shell);
            assertNotEquals(content.getBackground(), frame.getBackground(), "a plain page's background");
        });
    }

    // a tab with the page on a phone in landscape with its safe area, under reduced motion, so nothing slides
    private static Shell phone(MobileOs platform, Page page) {
        return phone(platform, page, WIDTH, HEIGHT, SAFE_AREA);
    }

    private static Shell phone(MobileOs platform, Page page, double width, double height, Insets safeArea) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.setSafeArea(safeArea);
        // the chrome that changed with the size of the first layout
        for (int i = 0; i < 2; i++) {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).resize(width, height);
            MobileRoot.of(shell).layout();
        }
        return shell;
    }

    private static void layOut(Shell shell) {
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    // a page without a top app bar and tab bar, e.g. for the picture of a camera
    private static Page barless(Node content) {
        var page = new Page("Page", content);
        page.setTopAppBarVisible(false);
        page.setTabBarVisible(false);
        return page;
    }

    private static final double WIDTH = 852;
    private static final double HEIGHT = 393;
    private static final Insets SAFE_AREA = new Insets(0, 59, 21, 59);
    private static final Bounds WINDOW = new BoundingBox(0, 0, WIDTH, HEIGHT);
    private static final double PORTRAIT_WIDTH = 393;
    private static final double PORTRAIT_HEIGHT = 852;
    private static final Insets PORTRAIT = new Insets(59, 0, 34, 0);
    private static final Bounds INSIDE = new BoundingBox(59, 0, WIDTH - 2 * 59, HEIGHT - 21);

}
