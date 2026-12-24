package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A search bar in the top app bar. On Android it replaces the title in a 64 dp row, similar to AppBarWithSearch in
 * Compose. On iOS it is below the large title, similar to the stacked search bar of UINavigationItem. It is 10 pt below
 * the title and 10 pt above the page (iPhone 14 Pro, iOS 27), scrolls away with the title, and snaps with it at rest.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class TopAppBarSearchTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void inPlaceOfTheTitleOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            for (var size : TopAppBar.TitleSize.values()) {
                var page = new ScrollPage(size);
                shell(MobileOs.ANDROID, page);
                var bar = page.getTopAppBar();
                String of = size.name();
                assertSame(bar, page.search.getParent(), of);
                assertNull(bar.lookup(".title"), of + " no title in the row");
                assertEquals(64, bar.getHeight(), of);
                assertEquals(56, page.search.getHeight() - page.search.snappedTopInset() - page.search.snappedBottomInset(), of);
                // 4 dp above the field, 8 dp from the edge
                assertEquals(4, page.search.localToScene(0, page.search.snappedTopInset()).getY() - bar.localToScene(0, 0).getY(), 0.5, of);
                assertEquals(8, page.search.localToScene(page.search.snappedLeftInset(), 0).getX(), 0.5, of);
                assertFalse(bar.getLargeTitle().isVisible(), of + " no large title either");
            }
        });
    }

    // SearchBarAsTopBarPadding: 8 dp beside the navigation icon and the actions
    @FxTest
    public void besideTheNavigationAndTheActionsOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            var bar = page.getTopAppBar();
            var back = new IconButton(Icons.ARROW_BACK, () -> {
            });
            var more = new IconButton(Icons.MORE, () -> {
            });
            bar.setNavigationIcon(back);
            bar.getActions().setAll(more);
            var shell = shell(MobileOs.ANDROID, page);
            shell.layout();
            double fieldStart = page.search.localToScene(page.search.snappedLeftInset(), 0).getX();
            double fieldEnd = page.search.localToScene(page.search.getWidth() - page.search.snappedRightInset(), 0).getX();
            assertEquals(8, fieldStart - back.localToScene(back.getWidth(), 0).getX(), 0.5);
            assertEquals(8, more.localToScene(0, 0).getX() - fieldEnd, 0.5);
            bar.getActions().clear();
            shell.applyCss();
            shell.layout();
            assertEquals(393 - 8, page.search.localToScene(page.search.getWidth() - page.search.snappedRightInset(), 0).getX(), 0.5);
        });
    }

    @FxTest
    public void stackedBelowTheLargeTitleOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            shell(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            var large = bar.getLargeTitle();
            var column = (VBox) large.getParent();
            var slot = (Region) page.search.getParent();
            assertSame(column, slot.getParent());
            assertEquals(List.of(large, slot, page.rows), column.getChildren());
            assertNotNull(bar.lookup(".title"), "the bar keeps its title");
            double titleBottom = large.localToScene(0, large.getHeight()).getY();
            double field = page.search.localToScene(0, 0).getY();
            assertEquals(10, field - titleBottom, 0.5);
            assertEquals(44, page.search.getHeight());
            assertEquals(10, page.rows.localToScene(0, 0).getY() - field - 44, 0.5);
        });
    }

    // hidesSearchBarWhenScrolling: title and search bar show whole or not at all at rest
    @FxTest
    public void snapsWithTheTitleOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            shell(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            // 52 pt title and the 64 pt search bar
            assertEquals(0, bar.computeRestOffset(40));
            assertEquals(116, bar.computeRestOffset(70));
            assertEquals(200, bar.computeRestOffset(200));
        });
    }

    @FxTest
    public void leftOutBelowASmallTitleOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            shell(MobileOs.IOS, page);
            assertNull(page.search.getScene());
            assertSame(page.rows, page.scroll.getContent());
        });
    }

    @FxTest
    public void scrollsAwayWithTheEnterAlwaysBarOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            page.getTopAppBar().setScrollBehavior(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
            var shell = shell(MobileOs.ANDROID, page);
            double range = page.rows.getHeight() - page.scroll.getViewportBounds().getHeight();
            page.scroll.setVvalue(30 / range);
            shell.layout();
            assertEquals(-30, page.getTopAppBar().getHeightOffset(), 0.5);
            assertEquals(-30, page.search.getTranslateY(), 0.5);
        });
    }

    @FxTest
    public void removedGivesTheTitleBack() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            shell(MobileOs.ANDROID, page);
            var bar = page.getTopAppBar();
            bar.setSearch(null);
            assertNull(page.search.getParent());
            assertNotNull(bar.lookup(".title"));
            assertTrue(bar.getLargeTitle().isManaged());
        });
    }

    // the contextual bar of Material replaces AppBarWithSearch during a selection, and the content of the page does not
    // move
    @FxTest
    public void contextualBarReplacesItOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            for (var size : TopAppBar.TitleSize.values()) {
                var page = new ScrollPage(size);
                var shell = shell(MobileOs.ANDROID, page);
                var bar = page.getTopAppBar();
                String of = size.name();
                double rows = page.rows.localToScene(0, 0).getY();

                bar.setTitle("1 selected");
                bar.setContextual(true);
                shell.applyCss();
                shell.layout();
                assertNull(page.search.getParent(), of + " no search bar");
                var title = (Label) bar.lookup(".title");
                assertNotNull(title, of + " the title in the row");
                assertTrue(title.isVisible(), of);
                assertEquals(1, title.getOpacity(), of);
                assertFalse(bar.getLargeTitle().isVisible(), of + " no large title");
                assertEquals(rows, page.rows.localToScene(0, 0).getY(), 0.5, of + " the content stays");

                bar.setContextual(false);
                shell.applyCss();
                shell.layout();
                assertSame(bar, page.search.getParent(), of + " the search bar back");
                assertNull(bar.lookup(".title"), of);
            }
        });
    }

    // the edit mode of UIKit leaves the search controller of the navigation item where it is
    @FxTest
    public void staysBelowTheTitleInSelectionOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            var large = bar.getLargeTitle();
            var column = (VBox) large.getParent();
            bar.setContextual(true);
            shell.applyCss();
            shell.layout();
            assertEquals(List.of(large, page.search.getParent(), page.rows), column.getChildren());
            assertTrue(large.isVisible());
        });
    }

    // hidden with the large title under a transparent bar, and shown again with it
    @FxTest
    public void hiddenWhileTransparentOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            page.setTopAppBarTransparent(true);
            var shell = shell(MobileOs.IOS, page);
            var slot = (Region) page.search.getParent();
            assertFalse(slot.isVisible());
            assertFalse(slot.isManaged());
            assertEquals(0, page.rows.localToScene(0, 0).getY(), 0.5, "the content from the top");

            page.setTopAppBarTransparent(false);
            shell.applyCss();
            shell.layout();
            assertTrue(slot.isVisible());
            assertTrue(slot.isManaged());
            assertTrue(page.getTopAppBar().getLargeTitle().isVisible());
        });
    }

    private static Shell shell(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        // the second pass applies the paddings of the shell and the Material bar, which need the scene (see
        // Shell.applyChrome)
        root.applyCss();
        root.layout();
        return shell;
    }

    private static class ScrollPage extends Page {

        ScrollPage(TopAppBar.TitleSize size) {
            super("Modules");
            getTopAppBar().setTitleSize(size);
            getTopAppBar().setSearch(search);
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
            setContent(scroll);
        }

        final SearchBar search = new SearchBar();
        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

}
