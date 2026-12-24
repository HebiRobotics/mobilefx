package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.controls.ScrollingSkinsTest.cell;
import static us.hebi.mobilefx.controls.ScrollingSkinsTest.list;

/**
 * The large title above the list of a page collapses into the bar before the rows scroll, same as above the content of
 * a ScrollPane
 *
 * @author Florian Enner
 * @since 15 Dec 2026
 */
public class LargeTitleListTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void collapsesIntoTheBar() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                double height = platform.isIos() ? 52 : 56;
                var page = new ListPage();
                var shell = shell(platform, page, true);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                var title = (Label) bar.lookup(".title");
                assertEquals(height, large.getHeight(), platform.name());
                assertTrue(large.isVisible());
                assertEquals(0, title.getOpacity());

                // 10 px of slop, then 100
                drag(cell(page.list, 3), 400, 290, shell);
                assertEquals(100, offset(page.list), 0.5, platform.name());
                assertFalse(large.isVisible());
                assertEquals(1, title.getOpacity(), 0.02);

                drag(cell(page.list, 3), 300, 410, shell);
                assertEquals(0, offset(page.list), 0.5, platform.name());
                assertTrue(large.isVisible());
                assertEquals(height, large.getHeight());
                assertEquals(0, title.getOpacity(), 0.02);
            }
        });
    }

    // same as the large title of a UINavigationBar, which follows a new contentScrollView of the navigation item
    @FxTest
    public void followsThePagesNewScroller() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var page = new ListPage();
                var shell = shell(platform, page, true);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                var title = (Label) bar.lookup(".title");
                var empty = new StackPane(new Label("No modules"));

                page.setContent(empty);
                shell.layout();
                assertCleared(page.list);
                assertFalse(large.isVisible(), platform + " list to pane");
                assertTrue(title.isVisible());
                assertEquals(1, title.getOpacity(), platform.name());

                page.setContent(page.list);
                shell.layout();
                assertTrue(isIn(large, page.list), platform + " pane to list");
                assertEquals(0, title.getOpacity());

                var other = list(50);
                page.setContent(other);
                shell.layout();
                assertCleared(page.list);
                assertTrue(isIn(large, other), platform + " list to list");
                assertTrue(large.isVisible());
                assertEquals(0, title.getOpacity());
                drag(cell(other, 3), 400, 290, shell);
                assertEquals(1, title.getOpacity(), 0.02, platform + " collapsed over the other list");

                var rows = new VBox();
                for (int i = 0; i < 30; i++) {
                    var row = new Region();
                    row.setPrefHeight(60);
                    rows.getChildren().add(row);
                }
                var scroll = new ScrollPane(rows);
                scroll.setFitToWidth(true);
                page.setContent(scroll);
                shell.layout();
                assertCleared(other);
                assertTrue(isIn(large, scroll), platform + " list to scroll pane");
                assertTrue(large.isVisible());
                assertEquals(0, title.getOpacity());
                scroll.setVvalue(100 / (rows.getHeight() - scroll.getViewportBounds().getHeight()));
                shell.layout();
                assertEquals(1, title.getOpacity(), 0.02, platform + " collapsed over the scroll pane");

                page.setContent(empty);
                shell.layout();
                assertSame(rows, scroll.getContent(), platform + " scroll pane to pane");
                assertNull(VBox.getVgrow(rows));
                assertFalse(large.isVisible());
                assertEquals(1, title.getOpacity());
            }
        });
    }

    @FxTest
    public void followsTheNewScrollerWhilePartlyCollapsed() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var page = new ListPage();
                var shell = shell(platform, page, true);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                var title = (Label) bar.lookup(".title");

                // held by the finger 40 px up, past where the bar title starts to fade
                press(cell(page.list, 3), 400, 350, shell);
                assertEquals(40, offset(page.list), 0.5, platform.name());
                assertTrue(title.getOpacity() > 0 && title.getOpacity() < 1, platform + " partly at " + title.getOpacity());

                var other = list(50);
                page.setContent(other);
                shell.layout();
                assertCleared(page.list);
                assertEquals(0, ((ScrollingListViewSkin<?>) page.list.getSkin()).getCollapse(), platform.name());
                assertTrue(isIn(large, other), platform + " list to list");
                assertEquals(0, offset(other), 0.5);
                assertTrue(large.isVisible());
                assertEquals(0, title.getOpacity(), platform + " at the other list's top");

                press(cell(other, 3), 400, 350, shell);
                page.setContent(new StackPane());
                shell.layout();
                assertCleared(other);
                assertFalse(large.isVisible());
                assertEquals(1, title.getOpacity(), platform + " list to pane");
            }
        });
    }

    // in UIKit the search bar is below the large title, so both move to the next list together
    @FxTest
    public void takesTheSearchBarAlongOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ListPage();
            var search = new SearchBar();
            page.getTopAppBar().setSearch(search);
            var shell = shell(MobileOs.IOS, page, true);
            assertTrue(isIn(search, page.list));

            var other = list(50);
            page.setContent(other);
            shell.layout();
            assertFalse(isIn(search, page.list));
            assertTrue(isIn(search, other), "list to list");

            page.setContent(new StackPane());
            shell.layout();
            assertFalse(isIn(search, other), "list to pane");

            page.setContent(page.list);
            shell.layout();
            assertTrue(isIn(search, page.list), "pane to list");
            assertTrue(search.isVisible());
        });
    }

    @FxTest
    public void reopensWithTheRowsAtTheirTop() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var page = new ListPage();
                var shell = shell(platform, page, true);
                var large = page.getTopAppBar().getLargeTitle();
                var title = (Label) page.getTopAppBar().lookup(".title");

                drag(cell(page.list, 3), 400, 290, shell);
                assertEquals(1, title.getOpacity(), 0.02, platform.name());
                page.list.scrollTo(0);
                shell.layout();
                assertTrue(large.isVisible(), platform.name());
                assertEquals(0, title.getOpacity(), platform.name());

                page.list.scrollTo(20);
                shell.layout();
                assertFalse(large.isVisible(), platform.name());
                assertEquals(1, title.getOpacity(), 0.02, platform.name());
                page.list.getItems().clear();
                shell.layout();
                assertTrue(large.isVisible(), platform.name());
                assertEquals(0, title.getOpacity(), platform.name());
            }
        });
    }

    @FxTest
    public void followsAJumpBeforeThePageShows() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var page = new ListPage();
                page.list.scrollTo(20);
                var shell = shell(platform, page, true);
                shell.layout();
                assertFalse(page.getTopAppBar().getLargeTitle().isVisible(), platform.name());
                assertNotNull(cell(page.list, 20), platform.name());

                var few = new ListPage();
                few.list.getItems().remove(3, 50);
                few.list.scrollTo(2);
                shell = shell(platform, few, true);
                shell.layout();
                assertTrue(few.getTopAppBar().getLargeTitle().isVisible(), platform + " rows that fit");
                assertEquals(0, offset(few.list), 0.5, platform.name());
            }
        });
    }

    @FxTest
    public void jumpEndsTheSnap() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var page = FxTestToolkit.runAndWait(ListPage::new);
            var shell = FxTestToolkit.runAndWait(() -> shell(platform, page, false));
            FxTestToolkit.runAndWait(shell::applyCss);
            var row = FxTestToolkit.runAndWait(() -> cell(page.list, 3));
            double y = FxTestToolkit.runAndWait(() -> {
                double start = row.localToScene(0, 10).getY();
                press(row, start, start - 30, shell);
                return start;
            });
            FxTestToolkit.advance(Duration.millis(150));
            FxTestToolkit.runAndWait(() -> {
                ScrollingSkinsTest.fire(row, MouseEvent.MOUSE_RELEASED, y - 30);
                page.list.scrollTo(49);
                shell.layout();
                FxTestToolkit.waitForIdle();
                shell.layout();
                assertNotNull(cell(page.list, 49), platform + " at the last row");
                assertFalse(page.getTopAppBar().getLargeTitle().isVisible(), platform.name());
            });
        }
    }

    // whole or not at all after a release without a fling
    @FxTest
    public void snapsOpenOrShutAtRest() {
        // [px] how far the finger drags up, and where the list rests. The first step past the slop does not scroll.
        double[][] ios = {{30, 0}, {40, 52}, {70, 60}};
        double[][] android = {{30, 0}, {40, 56}, {70, 60}};
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double[] drag : platform.isIos() ? ios : android) {
                var page = FxTestToolkit.runAndWait(ListPage::new);
                var shell = FxTestToolkit.runAndWait(() -> shell(platform, page, false));
                FxTestToolkit.runAndWait(shell::applyCss);
                var row = FxTestToolkit.runAndWait(() -> cell(page.list, 3));
                double y = FxTestToolkit.runAndWait(() -> {
                    double start = row.localToScene(0, 10).getY();
                    press(row, start, start - drag[0], shell);
                    assertEquals(drag[0] - 10, offset(page.list), 0.5, platform + " under the finger");
                    return start;
                });
                // held still, so it does not fling
                FxTestToolkit.advance(Duration.millis(150));
                FxTestToolkit.runAndWait(() -> {
                    ScrollingSkinsTest.fire(row, MouseEvent.MOUSE_RELEASED, y - drag[0]);
                    FxTestToolkit.waitForIdle();
                    shell.layout();
                    var bar = page.getTopAppBar();
                    assertEquals(drag[1], offset(page.list), 0.5, platform + " at rest after " + drag[0]);
                    assertEquals(drag[1] < 52, bar.getLargeTitle().isVisible(), platform + " large title after " + drag[0]);
                    assertEquals(drag[1] < 52 ? 0 : 1, bar.lookup(".title").getOpacity(), 0.02, platform + " bar title after " + drag[0]);
                });
            }
        }
    }

    private static Shell shell(MobileOs platform, Page page, boolean reducedMotion) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(reducedMotion);
        root.applyCss();
        root.layout();
        return shell;
    }

    // the same finger as in ScrollingListHeaderTest, with a layout after each step
    private static void drag(Node target, double fromY, double toY, Shell shell) {
        press(target, fromY, toY, shell);
        ScrollingSkinsTest.fire(target, MouseEvent.MOUSE_RELEASED, toY);
        shell.layout();
    }

    private static void press(Node target, double fromY, double toY, Shell shell) {
        ScrollingSkinsTest.fire(target, MouseEvent.MOUSE_PRESSED, fromY);
        double step = Math.signum(toY - fromY) * 10;
        for (double y = fromY + step; Math.abs(y - fromY) <= Math.abs(toY - fromY); y += step) {
            ScrollingSkinsTest.fire(target, MouseEvent.MOUSE_DRAGGED, y);
            shell.layout();
        }
    }

    // the large title, its listeners, and its rest callback left the list. The list shows without a header.
    private static void assertCleared(ListView<?> list) {
        var skin = (ScrollingListViewSkin<?>) list.getSkin();
        assertNull(skin.getHeader());
        assertTrue(list.lookupAll(".large-title").isEmpty());
    }

    private static boolean isIn(Node node, Node parent) {
        for (var at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    // [px] of the header and the rows scrolled away
    private static double offset(ListView<?> list) {
        var skin = (ScrollingListViewSkin<?>) list.getSkin();
        return skin.getCollapse() + skin.getFlow().getScrollOffset();
    }

    private static class ListPage extends Page {

        ListPage() {
            super("Modules");
            getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            setContent(list);
        }

        final ListView<String> list = list(50);

    }

}
