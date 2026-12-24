package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The list is beside its detail at the expanded width, and each pane has a separate bar. On narrower screens the detail
 * is pushed onto the stack. The tests cover the bars in their panes, how the detail moves when the width changes, the
 * order of back, the stack in the detail pane, the safe area and the drawer button of both bars, and the large title
 * that collapses per pane.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class ListDetailPageTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // on Android the search field, the actions, and the contextual color end at the list pane
    @FxTest
    public void androidListBarStaysInItsPane() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var bar = list.getTopAppBar();
            bar.setSearch(new SearchBar());
            bar.getActions().setAll(new IconButton(Icons.CHECK, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }), new IconButton(Icons.ADD, () -> {
            }));
            list.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            layOut(shell, 1000);

            var pane = Nodes.getSceneBounds(paneOf(list));
            assertEquals(ListDetailPage.LIST_WIDTH, pane.getWidth());
            assertEquals(Nodes.getSceneBounds(shell.lookup(".rail")).getMaxX(), pane.getMinX(), "beside the rail");
            assertTrue(Nodes.getSceneBounds(bar.getSearch()).getMaxX() <= pane.getMaxX(), "search field " + Nodes.getSceneBounds(bar.getSearch()));
            assertTrue(Nodes.getSceneBounds(bar.lookup(".actions")).getMaxX() <= pane.getMaxX(), "actions");
            assertEquals(pane.getMaxX(), Nodes.getSceneBounds(bar).getMaxX());
            assertNotNull(shell.lookup(".rail").lookup(".fab"), "the list's FAB on the rail");
            var divider = Nodes.getSceneBounds(shell.lookup(".list-detail-divider"));
            assertEquals(1, divider.getWidth());
            assertEquals(divider.getMaxX(), Nodes.getSceneBounds(paneOf(detail)).getMinX());

            bar.setContextual(true);
            layOut(shell, 1000);
            assertTrue(Nodes.getSceneBounds(bar).getMaxX() <= pane.getMaxX(), "contextual color");
            assertFalse(detail.getTopAppBar().getPseudoClassStates().contains(PseudoClass.getPseudoClass("contextual")));
            assertTrue(Nodes.getSceneBounds(detail.getTopAppBar()).getMinX() > pane.getMaxX());
        });
    }

    // the two-row large title of the list and the small title of the detail, each in the matching pane
    @FxTest
    public void iosTitlesInTheirPanes() {
        FxTestToolkit.runAndWait(() -> {
            var list = new ScrollPage("Devices", TopAppBar.TitleSize.LARGE);
            var detail = new ScrollPage("Module", TopAppBar.TitleSize.SMALL);
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 1000);
            split.showDetail(detail);
            layOut(shell, 1000);

            var listPane = Nodes.getSceneBounds(paneOf(list));
            var detailPane = Nodes.getSceneBounds(paneOf(detail));
            var large = Nodes.getSceneBounds(list.getTopAppBar().getLargeTitle());
            assertTrue(large.getMinX() >= listPane.getMinX() && large.getMaxX() <= listPane.getMaxX(), "large title " + large);
            var title = Nodes.getSceneBounds(detail.getTopAppBar().lookup(".title"));
            assertTrue(title.getMinX() >= detailPane.getMinX(), "detail title " + title);
            assertEquals(detailPane.getCenterX(), title.getCenterX(), 1, "centered in its pane");
            // The small title of the detail is in a row below the tab bar at the top of the iPad. The large title of
            // the list is below the bar of the list.
            var row = Nodes.getSceneBounds(list.getTopAppBar()).getHeight();
            assertEquals(2 * row, Nodes.getSceneBounds(detail.getTopAppBar()).getHeight(), "the title's row");
            assertEquals(Nodes.getSceneBounds(detail.getTopAppBar()).getMinY() + row, title.getMinY(), "the title in it");
            assertTrue(large.getMinY() >= Nodes.getSceneBounds(list.getTopAppBar()).getMaxY(), "below the list's bar");

            // no tab bar at the bottom for the scrollers to run on under
            assertEquals(0, split.getBottomContentInset());
            assertEquals(0, Page.getScrollerInset(list.scroll));
            assertEquals(0, Page.getScrollerInset(detail.scroll));
        });
    }

    @FxTest
    public void compactPushesTheDetail() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var list = new CountingPage("Devices");
                var split = new ListDetailPage(list, new CountingPage(""));
                var shell = shell(platform, split, 393);
                var detail = new CountingPage("Module");
                split.showDetail(detail);
                assertSame(detail, shell.getCurrentPage(), platform.name());
                assertSame(detail, split.getDetail());
                assertTrue(detail.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));
                assertEquals(1, list.hides, "the list under it");

                // a second detail replaces the first one
                var other = new CountingPage("Other");
                split.showDetail(other);
                assertSame(other, shell.getCurrentPage());
                assertSame(other, split.getDetail());
                assertTrue(shell.back());
                assertSame(split, shell.getCurrentPage());
                assertNull(split.getDetail(), "back clears it");

                split.showDetail(detail);
                shell.popToRoot();
                assertSame(split, shell.getCurrentPage());
                assertNull(split.getDetail(), "popToRoot clears it");

                split.showDetail(detail);
                split.clearDetail();
                assertSame(split, shell.getCurrentPage());
                assertNull(split.getDetail());
            });
        }
    }

    @FxTest
    public void listAndPlaceholderHaveTheShell() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var placeholder = new CountingPage("");
            var split = new ListDetailPage(list, placeholder);
            var shell = shell(MobileOs.IOS, split, 393);
            assertSame(shell, list.getShell(), "tab root");
            assertSame(shell, placeholder.getShell(), "tab root");

            var pushedList = new CountingPage("Pushed");
            var pushedPlaceholder = new CountingPage("");
            var pushed = new ListDetailPage(pushedList, pushedPlaceholder);
            shell.push(pushed);
            assertSame(shell, pushedList.getShell());
            assertSame(shell, pushedPlaceholder.getShell());
            shell.back();
            assertNull(pushedList.getShell(), "popped");
            assertNull(pushedPlaceholder.getShell(), "popped");
        });
    }

    // a detail that is replaced by a sibling, e.g. the next module, is still the detail of the page and moves into the
    // pane
    @FxTest
    public void siblingStaysTheDetail() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 393);
            split.showDetail(new CountingPage("First"));
            var second = new CountingPage("Second");
            shell.replace(second, Shell.SlideDirection.NEXT);
            assertSame(second, split.getDetail(), "by the shell's replace");
            var third = new CountingPage("Third");
            split.showDetail(third, Shell.SlideDirection.NEXT);
            assertSame(third, shell.getCurrentPage(), "by showDetail as a replace");
            assertSame(third, split.getDetail());
            assertTrue(third.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));

            layOut(shell, 1000);
            assertSame(split, shell.getCurrentPage());
            assertSame(third, split.getDetail());
            var fourth = new CountingPage("Fourth");
            split.showDetail(fourth, Shell.SlideDirection.PREVIOUS);
            assertSame(split, shell.getCurrentPage(), "in its pane");
            assertNotNull(fourth.getTopAppBar().getScene());
            assertNull(third.getTopAppBar().getScene());
        });
    }

    @FxTest
    public void widthMovesTheDetail() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var placeholder = new CountingPage("");
            var split = new ListDetailPage(list, placeholder);
            var shell = shell(MobileOs.ANDROID, split, 393);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertEquals(1, detail.shows);

            layOut(shell, 1000);
            assertSame(split, shell.getCurrentPage());
            assertSame(detail, split.getDetail());
            assertNull(detail.getTopAppBar().getNavigationIcon(), "no back button beside the list");
            assertNotNull(detail.getTopAppBar().getScene());
            assertNotNull(list.getTopAppBar().getScene());
            assertEquals(2, detail.shows, "shown once in its pane");
            assertEquals(2, list.shows, "beside it");
            assertEquals(0, placeholder.shows);

            // MEDIUM shows one pane like COMPACT
            layOut(shell, 700);
            assertSame(detail, shell.getCurrentPage());
            assertTrue(detail.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));
            assertNull(list.getTopAppBar().getScene());
            assertEquals(3, detail.shows);
            assertEquals(2, list.hides);
            assertTrue(shell.back());
            assertSame(split, shell.getCurrentPage());
            assertNull(split.getDetail());
        });
    }

    // a phone in landscape
    @FxTest
    public void tiledFromMedium() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            split.setTiledFrom(Shell.WidthClass.MEDIUM);
            var shell = shell(MobileOs.ANDROID, split, 700);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertSame(split, shell.getCurrentPage(), "in its pane");
            assertNotNull(detail.getTopAppBar().getScene());
            assertNull(detail.getTopAppBar().getNavigationIcon());

            layOut(shell, 393);
            assertSame(detail, shell.getCurrentPage(), "pushed at COMPACT");

            var other = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var defaultShell = shell(MobileOs.ANDROID, other, 700);
            var pushed = new CountingPage("Module");
            other.showDetail(pushed);
            assertSame(pushed, defaultShell.getCurrentPage(), "pushed at MEDIUM by default");
        });
    }

    @FxTest
    public void tiledFollowsTheWidth() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 852);
            var seen = new ArrayList<Boolean>();
            split.tiledProperty().addListener((obs, old, now) -> seen.add(now));
            assertTrue(split.isTiled());
            layOut(shell, 393);
            assertFalse(split.isTiled());
            layOut(shell, 852);
            assertEquals(List.of(false, true), seen);
        });
    }

    // the iPad splits from 770 pt, so an upright iPad mini at 744 pt shows one pane. Android splits from EXPANDED
    @FxTest
    public void iosTilesFromTheSplitWidth() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 744);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertFalse(split.isTiled(), "744");
            assertSame(detail, shell.getCurrentPage(), "pushed");
            layOut(shell, 800);
            assertEquals(Shell.WidthClass.MEDIUM, shell.getWidthClass());
            assertTrue(split.isTiled(), "800 within MEDIUM");
            assertSame(split, shell.getCurrentPage(), "into its pane");
            layOut(shell, 744);
            assertFalse(split.isTiled(), "back across 770");
            assertSame(detail, shell.getCurrentPage(), "pushed again");
            layOut(shell, 852, 393);
            assertFalse(split.isTiled(), "an iPhone in landscape");
            layOut(shell, 932, 430);
            assertTrue(split.isTiled(), "an iPhone Pro Max in landscape");
            layOut(shell, 852, 430);
            assertFalse(split.isTiled(), "back across 896");
            layOut(shell, 852, 700);
            assertTrue(split.isTiled(), "852 not as a phone");

            var other = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var android = shell(MobileOs.ANDROID, other, 800);
            assertFalse(other.isTiled(), "Android at 800");
            layOut(android, 852, 393);
            assertTrue(other.isTiled(), "Android EXPANDED at 852 in landscape");
        });
    }

    @FxTest
    public void placeholderWithoutContent() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var split = new ListDetailPage(list, new Page(null));
            shell(MobileOs.IOS, split, 852);
            assertTrue(split.isTiled());
            assertNotNull(list.getContent().getScene(), "the list beside an empty pane");
        });
    }

    @FxTest
    public void placeholderWithoutContentTakesChromeChanges() {
        FxTestToolkit.runAndWait(() -> {
            var errors = new ArrayList<Throwable>();
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            thread.setUncaughtExceptionHandler((t, e) -> errors.add(e));
            try {
                var placeholder = new Page(null);
                var split = new ListDetailPage(new CountingPage("Devices"), placeholder);
                var shell = shell(MobileOs.IOS, split, 852);
                assertTrue(split.isTiled());
                SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(24, 0, 34, 0)));
                layOut(shell, 852);
                placeholder.setTopAppBarTransparent(true);
                layOut(shell, 852);
                placeholder.setFab(new FloatingActionButton(Icons.ADD, () -> {
                }));
                layOut(shell, 852);
                assertNotNull(placeholder.getFab().getParent(), "the FAB shows over the empty pane");
            } finally {
                SystemServices.setSystemSafeArea(null);
                thread.setUncaughtExceptionHandler(previous);
            }
            assertEquals(List.of(), errors, "no exception on the FX thread");
        });
    }

    // a large phone in landscape is EXPANDED
    @FxTest
    public void neverTiledWithoutTiledFrom() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 852);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertSame(split, shell.getCurrentPage(), "in its pane at EXPANDED by default");

            split.setTiledFrom(null);
            assertSame(detail, shell.getCurrentPage(), "pushed");
            assertTrue(detail.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));
        });
    }

    @FxTest
    public void tiledFromMovesTheDetail() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 700);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertSame(detail, shell.getCurrentPage());

            split.setTiledFrom(Shell.WidthClass.MEDIUM);
            assertSame(split, shell.getCurrentPage(), "into the pane");
            assertSame(detail, split.getDetail());
            assertNull(detail.getTopAppBar().getNavigationIcon(), "no back button beside the list");
            assertNotNull(list.getTopAppBar().getScene());
            assertEquals(2, detail.shows, "shown once in its pane");

            split.setTiledFrom(Shell.WidthClass.EXPANDED);
            assertSame(detail, shell.getCurrentPage(), "pushed again");
            assertTrue(detail.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));
            assertNull(list.getTopAppBar().getScene());
            assertEquals(3, detail.shows);
            assertTrue(shell.back());
            assertSame(split, shell.getCurrentPage());
            assertNull(split.getDetail());
        });
    }

    @FxTest
    public void tiledReplacedDetailIsRemoved() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            shell(MobileOs.ANDROID, split, 1000);
            var first = new CountingPage("First");
            var second = new CountingPage("Second");
            split.showDetail(first);
            assertEquals(0, first.removed);
            split.showDetail(second);
            assertEquals(1, first.removed);
            assertEquals(0, second.removed);
            split.showDetail(second);
            assertEquals(0, second.removed, "the same detail again");
        });
    }

    @FxTest
    public void panesAreRemovedWithTheShell() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);

            MobileRoot.of(shell).setContent(null);
            assertEquals(1, list.removed);
            assertEquals(1, detail.removed);
        });
    }

    @FxTest
    public void stackedDetailIsRemovedOnce() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 393);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertSame(detail, shell.getCurrentPage());
            assertEquals(0, detail.removed);
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();
            assertEquals(1, detail.removed);
        });
    }

    @FxTest
    public void placeholderWithoutADetail() {
        FxTestToolkit.runAndWait(() -> {
            var placeholder = new CountingPage("");
            var split = new ListDetailPage(new CountingPage("Devices"), placeholder);
            var shell = shell(MobileOs.IOS, split, 1000);
            assertNotNull(placeholder.getTopAppBar().getScene());
            int shows = placeholder.shows;
            assertTrue(shows > 0);

            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertNull(placeholder.getTopAppBar().getScene());
            assertEquals(placeholder.shows, placeholder.hides, "hidden for the detail");
            assertEquals(1, detail.shows);
            assertSame(split, shell.getCurrentPage());

            split.clearDetail();
            assertNotNull(placeholder.getTopAppBar().getScene());
            assertEquals(1, detail.hides);
            assertEquals(shows + 1, placeholder.shows);
        });
    }

    // the detail, the list, the detail beside the list, then the shell
    @FxTest
    public void wideBackOrder() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var root = new CountingPage("Root");
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, root);
            show(shell, MobileOs.ANDROID, 1000, null);
            var split = new ListDetailPage(list, new CountingPage(""));
            shell.push(split);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            detail.consumeBack = true;
            list.consumeBack = true;

            assertTrue(shell.back());
            assertEquals(1, detail.backs);
            assertSame(detail, split.getDetail());
            assertTrue(shell.back());
            assertEquals(1, list.backs);
            assertSame(detail, split.getDetail());
            assertTrue(shell.back());
            assertNull(split.getDetail());
            assertSame(split, shell.getCurrentPage());
            assertTrue(shell.back());
            assertSame(root, shell.getCurrentPage());
        });
    }

    // a step of a flow in the detail pane stays in that pane, same as in the secondary navigation controller of a
    // UISplitViewController
    @FxTest
    public void tiledPushAndReplaceStayInThePane() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 1000);
            var detail = new CountingPage("Email");
            split.showDetail(detail);

            var code = new CountingPage("Code");
            shell.push(code);
            assertSame(split, shell.getCurrentPage(), "in the pane");
            assertSame(detail, split.getDetail());
            assertNotNull(code.getTopAppBar().getScene());
            assertNull(detail.getTopAppBar().getScene());
            assertNotNull(list.getTopAppBar().getScene(), "beside the list");
            assertSame(shell, code.getShell());
            assertTrue(code.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"), "the pane's back");
            assertNull(detail.getTopAppBar().getNavigationIcon());
            assertEquals(1, code.shows);
            assertEquals(1, detail.hides);

            var done = new CountingPage("Done");
            shell.replace(done, Shell.SlideDirection.NEXT);
            assertSame(split, shell.getCurrentPage());
            assertNotNull(done.getTopAppBar().getScene());
            assertNull(code.getTopAppBar().getScene());
            assertNull(code.getShell(), "swapped out");
            assertEquals(1, code.hides);
            assertTrue(done.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));

            assertTrue(shell.back());
            assertSame(split, shell.getCurrentPage());
            assertSame(detail, split.getDetail());
            assertNotNull(detail.getTopAppBar().getScene(), "popped off the pane");
            assertNull(done.getShell());
            assertEquals(2, detail.shows);
            assertTrue(shell.back());
            assertNull(split.getDetail(), "then cleared");

            // with nothing pushed in the pane a replace swaps the detail itself
            split.showDetail(detail);
            var other = new CountingPage("Other");
            shell.replace(other, Shell.SlideDirection.NEXT);
            assertSame(other, split.getDetail());
            assertNull(other.getTopAppBar().getNavigationIcon());
        });
    }

    // pop removes what push added on the pane, first its top page, then the detail, and only then the list-detail page
    @FxTest
    public void tiledPopLeavesThePaneWithoutAsking() {
        FxTestToolkit.runAndWait(() -> {
            var root = new CountingPage("Root");
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, root);
            show(shell, MobileOs.IOS, 1000, null);
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            shell.push(split);
            var detail = new CountingPage("Email");
            split.showDetail(detail);
            var edit = new CountingPage("Edit");
            shell.push(edit);
            edit.consumeBack = true;

            assertTrue(shell.pop());
            assertEquals(0, edit.backs, "not asked");
            assertSame(split, shell.getCurrentPage());
            assertSame(detail, split.getDetail());
            assertNull(edit.getShell(), "off the pane");
            assertNotNull(detail.getTopAppBar().getScene());

            assertTrue(shell.pop());
            assertSame(split, shell.getCurrentPage());
            assertNull(split.getDetail(), "the detail beside the list goes");

            assertTrue(shell.pop());
            assertSame(root, shell.getCurrentPage());
        });
    }

    // a page that comes into the detail pane shows once its content is in the scene, same as on the stack
    @FxTest
    public void paneShowsItsPageInTheScene() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            assertTrue(detail.inSceneOnShow, "showDetail");

            var pushed = new CountingPage("Pushed");
            shell.push(pushed);
            assertTrue(pushed.inSceneOnShow, "push");

            detail.inSceneOnShow = false;
            assertTrue(shell.back());
            assertTrue(detail.inSceneOnShow, "pop");
        });
    }

    @FxTest
    public void showDetailAndPopToRootClearThePane() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            var pushed = new CountingPage("Pushed");
            shell.push(pushed);

            var other = new CountingPage("Other");
            split.showDetail(other);
            assertNotNull(other.getTopAppBar().getScene());
            assertNull(pushed.getTopAppBar().getScene());
            assertNull(pushed.getShell());
            assertTrue(shell.back());
            assertNull(split.getDetail(), "nothing left above it");

            split.showDetail(detail);
            shell.push(pushed);
            shell.popToRoot();
            assertSame(split, shell.getCurrentPage());
            assertSame(detail, split.getDetail());
            assertNotNull(detail.getTopAppBar().getScene(), "back to the detail");
            assertNull(pushed.getShell());
        });
    }

    // a tap on the selected row again goes back to its detail
    @FxTest
    public void showDetailOfTheDetailPopsThePane() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            var pushed = new CountingPage("Pushed");
            shell.push(pushed);

            split.showDetail(detail);
            assertSame(detail, split.getDetail());
            assertNotNull(detail.getTopAppBar().getScene());
            assertNull(pushed.getTopAppBar().getScene());
            assertNull(pushed.getShell());
            assertTrue(shell.back());
            assertNull(split.getDetail(), "nothing left above it");
        });
    }

    @FxTest
    public void replaceWithThePanesTopKeepsItsShell() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 1000);
            split.showDetail(new CountingPage("Email"));
            var code = new CountingPage("Code");
            shell.push(code);

            shell.replace(code, Shell.SlideDirection.NEXT);
            assertSame(shell, code.getShell());
            assertNotNull(code.getTopAppBar().getScene());
        });
    }

    // a list-detail page that leaves the stack takes the pages pushed in its pane with it, its detail stays
    @FxTest
    public void poppedSplitLeavesItsPaneEmpty() {
        FxTestToolkit.runAndWait(() -> {
            var root = new CountingPage("Root");
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, root);
            show(shell, MobileOs.ANDROID, 1000, null);
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            shell.push(split);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            var pushed = new CountingPage("Pushed");
            shell.push(pushed);

            shell.popToRoot();
            assertSame(root, shell.getCurrentPage());
            assertNull(pushed.getShell());
            shell.push(split);
            assertSame(detail, split.getDetail());
            assertNotNull(detail.getTopAppBar().getScene(), "the bare detail");
            assertNull(pushed.getTopAppBar().getScene());
        });
    }

    // Pages pushed in the pane are removed exactly once, no matter if they leave the pane or the stack of the tab. A
    // width change only moves them and does not remove them.
    @FxTest
    public void panePagesAreRemovedOnce() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            var first = new CountingPage("First");
            shell.push(first);
            layOut(shell, 393);
            layOut(shell, 1000);
            assertEquals(0, first.removed, "moved");
            assertTrue(shell.back());
            assertEquals(1, first.removed);

            var second = new CountingPage("Second");
            shell.push(second);
            layOut(shell, 393);
            assertSame(second, shell.getCurrentPage());
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();
            assertEquals(1, second.removed, "from the tab's stack");
            assertEquals(0, detail.removed);

            layOut(shell, 1000);
            var third = new CountingPage("Third");
            shell.push(third);
            layOut(shell, 393);
            shell.popToRoot();
            FxTestToolkit.waitForIdle();
            assertEquals(1, third.removed);
            assertEquals(1, detail.removed, "moved under the page and popped without a view");
        });
    }

    // a page that leaves the pane is removed once its view left the scene, as one that leaves the stack
    @FxTest
    public void panePagesAreRemovedOutOfTheScene() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            var pushed = new CountingPage("Pushed");
            shell.push(pushed);
            assertNotNull(pushed.getContent().getScene());
            assertTrue(shell.back());
            assertEquals(1, pushed.removed);
            assertFalse(pushed.inSceneOnRemoved, "popped in the pane");

            split.showDetail(new CountingPage("Other"));
            assertEquals(1, detail.removed);
            assertFalse(detail.inSceneOnRemoved, "the swapped detail");
        });
    }

    // replacing the page that the pane already shows with itself keeps the page, like pushing it again
    @FxTest
    public void replaceWithThePaneTopKeepsIt() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            split.showDetail(new CountingPage("Module"));
            var pushed = new CountingPage("Pushed");
            shell.push(pushed);
            shell.replace(pushed, Shell.SlideDirection.NEXT);
            assertEquals(0, pushed.removed);
            assertNotNull(pushed.getShell());
            assertNotNull(pushed.getContent().getScene());
        });
    }

    // A detail that a width change moved below a pushed page never got a view on the stack. It still has to be removed
    // together with the shell.
    @FxTest
    public void movedDetailIsRemovedWithTheShell() {
        FxTestToolkit.runAndWait(() -> {
            var split = new ListDetailPage(new CountingPage("Devices"), new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            var pushed = new CountingPage("Pushed");
            shell.push(pushed);
            layOut(shell, 393);
            shell.getScene().setRoot(new StackPane());
            assertEquals(1, pushed.removed);
            assertEquals(1, detail.removed);
        });
    }

    @FxTest
    public void widthMovesThePaneStack() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.ANDROID, split, 1000);
            var detail = new CountingPage("Module");
            split.showDetail(detail);
            var pushed = new CountingPage("Pushed");
            shell.push(pushed);

            layOut(shell, 393);
            assertSame(pushed, shell.getCurrentPage(), "onto the tab's stack");
            assertTrue(detail.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));
            assertNull(list.getTopAppBar().getScene());
            assertEquals(2, pushed.shows);
            assertTrue(shell.back());
            assertSame(detail, shell.getCurrentPage(), "in order");

            // a push above the detail goes onto the stack of the tab as before, and into the pane once tiled
            shell.push(pushed);
            assertSame(pushed, shell.getCurrentPage());
            layOut(shell, 1000);
            assertSame(split, shell.getCurrentPage());
            assertSame(detail, split.getDetail());
            assertNotNull(pushed.getTopAppBar().getScene());
            assertNull(detail.getTopAppBar().getScene());
            assertNull(detail.getTopAppBar().getNavigationIcon(), "the detail's pane has no back for it");
            assertTrue(pushed.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"));
            assertTrue(shell.back());
            assertNotNull(detail.getTopAppBar().getScene());
            assertTrue(shell.back());
            assertNull(split.getDetail());
            assertSame(split, shell.getCurrentPage());
        });
    }

    @FxTest
    public void bothBarsGetTheSafeArea() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var list = new CountingPage("Devices");
                var split = new ListDetailPage(list, new CountingPage(""));
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, split);
                show(shell, platform, 1000, new Insets(40, 0, 20, 0));
                var detail = new CountingPage("Module");
                split.showDetail(detail);
                layOut(shell, 1000);
                assertEquals(40, list.getTopAppBar().getPadding().getTop(), platform.name());
                assertEquals(40, detail.getTopAppBar().getPadding().getTop(), platform.name());

                split.setChromeVisible(false);
                assertFalse(list.getTopAppBar().isVisible());
                assertFalse(detail.getTopAppBar().isVisible());
                split.setChromeVisible(true);
                assertTrue(detail.getTopAppBar().isVisible());
            });
        }
    }

    @FxTest
    public void drawerButtonOnTheListBar() {
        FxTestToolkit.runAndWait(() -> {
            var list = new CountingPage("Devices");
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, split);
            var drawer = new NavigationDrawer("Title");
            drawer.addItem("First", Icons.CHECK, () -> {
            });
            shell.setDrawer(drawer);
            // modal beside the tiled list
            shell.setDrawerTileable(false);
            show(shell, MobileOs.ANDROID, 1000, null);
            assertNotNull(list.getTopAppBar().getNavigationIcon());
            assertTrue(isIn(list.getTopAppBar().getNavigationIcon(), paneOf(list)));
        });
    }

    @FxTest
    public void largeTitleCollapsesPerPane() {
        FxTestToolkit.runAndWait(() -> {
            var list = new ScrollPage("Devices", TopAppBar.TitleSize.LARGE);
            var detail = new ScrollPage("Module", TopAppBar.TitleSize.LARGE);
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 1000);
            split.showDetail(detail);
            layOut(shell, 1000);
            assertTrue(list.getTopAppBar().getLargeTitle().isVisible());
            assertTrue(detail.getTopAppBar().getLargeTitle().isVisible());

            double range = list.scroll.getContent().getLayoutBounds().getHeight() - list.scroll.getViewportBounds().getHeight();
            list.scroll.setVvalue(200 / range);
            shell.layout();
            assertFalse(list.getTopAppBar().getLargeTitle().isVisible(), "collapsed in the list");
            assertTrue(list.getTopAppBar().lookup(".title").isVisible());
            assertTrue(detail.getTopAppBar().getLargeTitle().isVisible(), "still open in the detail");
            assertFalse(detail.getTopAppBar().lookup(".title").isVisible());
        });
    }

    // The fade under the tab bar is separate for each pane, like the edge effect of each scroll view in UIKit. The rows
    // of the grouped list extend under the tab bar, so the list keeps its fade beside a detail that ends above the bar.
    @FxTest
    public void iosListFadeBesideAShortDetail() {
        FxTestToolkit.runAndWait(() -> {
            var list = new ScrollPage("Devices", TopAppBar.TitleSize.SMALL);
            list.scroll.getStyleClass().add(Styles.GROUPED);
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 1000);
            var detail = new Page("Menus", new ScrollPane(new VBox(new Region())));
            split.showDetail(detail);
            layOut(shell, 1000);
            layOut(shell, 1000);

            var fade = fadeOver(shell, Nodes.getSceneBounds(paneOf(list)).getCenterX());
            assertTrue(fade.getPseudoClassStates().contains(CONTENT_UNDER), "the list's rows under the bar");
            assertTrue(fade.getPseudoClassStates().contains(Shell.GROUPED), "the list's background");
            var detailFade = fadeOver(shell, Nodes.getSceneBounds(paneOf(detail)).getCenterX());
            assertFalse(detailFade.getPseudoClassStates().contains(CONTENT_UNDER), "the detail ends above it");
            assertFalse(detailFade.getPseudoClassStates().contains(Shell.GROUPED));
        });
    }

    // the rows of the list never show unfaded under the bar while a detail comes in beside it
    @FxTest
    public void iosListFadeHoldsThroughShowDetail() {
        FxTestToolkit.runAndWait(() -> {
            var list = new ScrollPage("Devices", TopAppBar.TitleSize.SMALL);
            var split = new ListDetailPage(list, new CountingPage(""));
            var shell = shell(MobileOs.IOS, split, 1000);
            layOut(shell, 1000);
            double x = Nodes.getSceneBounds(paneOf(list)).getCenterX();
            assertTrue(fadeOver(shell, x).getOpacity() > 0, "the list's rows under the bar");

            split.showDetail(new ScrollPage("Module", TopAppBar.TitleSize.SMALL));
            for (int pulse = 0; pulse < 3; pulse++) {
                // each pulse runs the CSS pass and the layout, and then the frame
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                assertTrue(fadeOver(shell, x).getOpacity() > 0, "pulse " + pulse);
            }
        });
    }

    // two tabs, whose bar or rail shows
    private static Shell shell(MobileOs platform, Page page, double width) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        shell.addTab("Second", Icons.REFRESH, new CountingPage("Second"));
        return show(shell, platform, width, null);
    }

    private static Shell show(Shell shell, MobileOs platform, double width, Insets safeArea) {
        var scene = new Scene(new MobileRoot(shell), width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(safeArea);
        layOut(shell, width);
        return shell;
    }

    private static void layOut(Shell shell, double width) {
        layOut(shell, width, 700);
    }

    private static void layOut(Shell shell, double width, double height) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, height);
        MobileRoot.of(shell).layout();
        // the chrome that changed with the width class
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    // the view of the pane that holds the bar of the page
    private static Region paneOf(Page page) {
        return (Region) page.getTopAppBar().getParent();
    }

    // the fade of the shell under the tab bar at x
    private static Region fadeOver(Shell shell, double x) {
        return (Region) shell.lookupAll(".edge-fade").stream()
                .filter(fade -> fade.isVisible() && Nodes.getSceneBounds(fade).getMinX() <= x && x < Nodes.getSceneBounds(fade).getMaxX())
                .findFirst().orElseThrow();
    }

    private static boolean isIn(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    private static final PseudoClass CONTENT_UNDER = PseudoClass.getPseudoClass("content-under");

    private static class CountingPage extends Page {

        CountingPage(String title) {
            super(title, new StackPane());
        }

        @Override
        public boolean onBack() {
            backs++;
            boolean consumed = consumeBack;
            consumeBack = false;
            return consumed;
        }

        @Override
        public void onShow() {
            shows++;
            inSceneOnShow = getContent().getScene() != null;
        }

        @Override
        public void onHide() {
            hides++;
        }

        @Override
        public void onRemoved() {
            removed++;
            inSceneOnRemoved = getContent().getScene() != null;
        }

        int shows;
        int removed;
        boolean inSceneOnRemoved;
        int hides;
        int backs;
        boolean inSceneOnShow;
        // once
        boolean consumeBack;

    }

    private static class ScrollPage extends Page {

        ScrollPage(String title, TopAppBar.TitleSize size) {
            super(title);
            getTopAppBar().setTitleSize(size);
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

}
