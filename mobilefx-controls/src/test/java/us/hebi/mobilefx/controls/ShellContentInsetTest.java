package us.hebi.mobilefx.controls;

import javafx.collections.FXCollections;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page's ScrollPane or ListView runs on under UITabBar's capsule and UIToolbar's discs to the shell's bottom
 * and rests its end above them, also on a pushed page. Other content, an iPhone in landscape, hidden bars and
 * Material's bars leave the page as it was, and the keyboard over the bar takes the inset.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class ShellContentInsetTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void columnAtItsWidth() {
        FxTester.runAndWait(() -> {
            var row = new Label("Row");
            var page = new Page("Page");
            page.setContent(page.column(row));
            assertEquals(720, row.getMaxWidth(), "readable on a tablet");
            page.setColumnWidth(600);
            assertEquals(600, row.getMaxWidth());
        });
    }

    @FxTest
    public void scrollPaneRunsOnUnderTheCapsule() {
        FxTester.runAndWait(() -> {
            var rows = rows(40);
            var scroll = new ScrollPane(rows);
            var page = page(scroll);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page);
            double capsuleTop = Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY();
            assertEquals(HEIGHT - 21 - 62, capsuleTop);
            assertEquals(HEIGHT - capsuleTop, page.getContentInset());
            assertEquals(HEIGHT, Nodes.sceneBounds(scroll).getMaxY(), "to the shell's bottom");
            var viewport = scroll.lookup(".viewport");
            assertEquals(capsuleTop, Nodes.sceneBounds(viewport).getMaxY(), "the room that scrolls");
            assertEquals(HEIGHT, viewport.localToScene(viewport.getClip().getLayoutBounds()).getMaxY(), "rows show under the capsule");
            assertEquals(capsuleTop, Nodes.sceneBounds(bar(scroll)).getMaxY(), "the indicator ends above it");

            // a finger takes the content to its end
            for (int i = 0; i < 6; i++) {
                drag(rows, 600, 100);
            }
            assertEquals(1, scroll.getVvalue());
            assertEquals(capsuleTop, Nodes.sceneBounds(rows.getChildren().getLast()).getMaxY(), 0.5, "the last row rests above the capsule");
        });
    }

    @FxTest
    public void listViewRunsOnUnderTheCapsule() {
        FxTester.runAndWait(() -> {
            var list = list(100);
            var page = page(list);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page);
            double capsuleTop = Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY();
            assertEquals(HEIGHT, Nodes.sceneBounds(list).getMaxY(), "to the shell's bottom");
            assertEquals(capsuleTop, Nodes.sceneBounds(list.lookup(".virtual-flow")).getMaxY(), "the room that scrolls");
            // with JavaFX's touch input the flow shows and places its bar only from a press on
            if (FxTester.isTouch()) {
                fire(cells(list).getFirst(), MouseEvent.MOUSE_PRESSED, 100);
                layOut(shell);
                fire(cells(list).getFirst(), MouseEvent.MOUSE_RELEASED, 100);
            }
            assertEquals(capsuleTop, Nodes.sceneBounds(bar(list)).getMaxY(), "the indicator ends above it");
            assertRowsFollow(cells(list), 0);
            var clip = list.lookup(".clipped-container");
            assertEquals(HEIGHT, clip.localToScene(clip.getClip().getLayoutBounds()).getMaxY());

            // they move with the rows above them
            var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
            flow.scrollPixels(130);
            layOut(shell);
            var first = cells(list).getFirst();
            assertEquals(Nodes.sceneBounds(flow).getMinY() - 130, Nodes.sceneBounds(first).getMinY() - first.getIndex() * first.getHeight(), 0.5);
            assertRowsFollow(cells(list), first.getIndex());

            list.scrollTo(99);
            layOut(shell);
            var cells = cells(list);
            assertEquals(99, cells.getLast().getIndex());
            assertEquals(capsuleTop, Nodes.sceneBounds(cells.getLast()).getMaxY(), 0.5, "the last row rests above the capsule");

            // back up, the rows under the capsule come back
            list.scrollTo(0);
            layOut(shell);
            assertTrue(Nodes.sceneBounds(cells(list).getLast()).getMaxY() >= HEIGHT);
        });
    }

    // UIKit's scroll edge effect: a fade over the page and under the capsule, from 40 pt above it to the bottom, that
    // shows while rows run on under the capsule and takes no touch
    @FxTest
    public void edgeFadeShowsWhileContentRunsUnderTheBar() {
        FxTester.runAndWait(() -> {
            var scroll = new ScrollPane(rows(40));
            var list = list(100);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page(scroll), page(list));
            var fade = shell.lookup(".edge-fade");
            var tabBar = shell.lookup(".tab-bar");
            var layers = fade.getParent().getChildrenUnmodifiable();
            assertTrue(layers.indexOf(shell.lookup(".pages")) < layers.indexOf(fade), "over the pages");
            assertTrue(layers.indexOf(fade) < layers.indexOf(tabBar.getParent()), "under the bar");
            assertTrue(fade.isMouseTransparent());
            assertEquals(HEIGHT, Nodes.sceneBounds(fade).getMaxY());
            assertEquals(Nodes.sceneBounds(tabBar).getMinY() - Chrome.EDGE_FADE_REACH, Nodes.sceneBounds(fade).getMinY());
            // styled in the pulse after the layout that measured the rows
            layOut(shell);
            assertTrue(fade.getOpacity() > 0, "rows under the capsule");
            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(0, fade.getOpacity(), "the last row above it");

            shell.lookup("#tab-two").executeAccessibleAction(AccessibleAction.FIRE);
            layOutList(shell);
            assertTrue(fade.getOpacity() > 0, "the list's rows under the capsule");
            list.scrollTo(99);
            layOutList(shell);
            assertEquals(0, fade.getOpacity(), "the list's end above it");

            // rows that end above the capsule
            shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page(new ScrollPane(rows(3))));
            layOut(shell);
            assertEquals(0, shell.lookup(".edge-fade").getOpacity());
        });
    }

    // the same fade below the top bar, 40 pt over the top of the content, while rows run on above it
    @FxTest
    public void topEdgeFadeShowsWhileContentRunsUnderTheTopBar() {
        FxTester.runAndWait(() -> {
            var scroll = new ScrollPane(rows(40));
            var list = list(100);
            var first = page(scroll);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, first, page(list));
            var bar = first.getTopAppBar();
            var fade = bar.getEdgeFade();
            var layers = fade.getParent().getChildrenUnmodifiable();
            assertTrue(layers.indexOf(scroll) < layers.indexOf(fade), "over the content");
            assertTrue(fade.isMouseTransparent());
            assertEquals(Nodes.sceneBounds(bar).getMaxY(), Nodes.sceneBounds(fade).getMinY());
            assertEquals(Chrome.EDGE_FADE_REACH, fade.getHeight());
            layOut(shell);
            assertEquals(0, fade.getOpacity(), "at rest at the top");
            scroll.setVvalue(0.5);
            layOut(shell);
            assertTrue(fade.getOpacity() > 0, "rows under the bar");
            scroll.setVvalue(0);
            layOut(shell);
            assertEquals(0, fade.getOpacity(), "back at the top");

            shell.lookup("#tab-two").executeAccessibleAction(AccessibleAction.FIRE);
            layOutList(shell);
            var listFade = shell.getCurrentPage().getTopAppBar().getEdgeFade();
            assertEquals(0, listFade.getOpacity(), "the list at its top");
            list.scrollTo(50);
            layOutList(shell);
            assertTrue(listFade.getOpacity() > 0, "the list's rows under the bar");
        });
    }

    // Material's bars are opaque surfaces below the page
    @FxTest
    public void noEdgeFadeOnMaterial() {
        FxTester.runAndWait(() -> {
            var shell = phone(MobileOs.ANDROID, WIDTH, HEIGHT, page(new ScrollPane(rows(40))));
            var fade = (Region) shell.lookup(".edge-fade");
            assertEquals(0, fade.getHeight());
            assertTrue(fade.getBackground() == null || fade.getBackground().getFills().isEmpty());
        });
    }

    // a page whose content has the style class grouped gives its bar and the fade :grouped, a plain page takes it off
    @FxTest
    public void groupedPageGroupsTheBarAndTheFade() {
        FxTester.runAndWait(() -> {
            var content = new ScrollPane(rows(40));
            content.getStyleClass().add("grouped");
            var grouped = page(content);
            var plain = page(new ScrollPane(rows(40)));
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, grouped, plain);
            var fade = shell.lookup(".edge-fade");
            assertTrue(grouped.getTopAppBar().getPseudoClassStates().contains(Shell.GROUPED));
            assertTrue(fade.getPseudoClassStates().contains(Shell.GROUPED));
            assertTrue(grouped.getTopAppBar().getEdgeFade().getPseudoClassStates().contains(Shell.GROUPED));

            shell.lookup("#tab-two").executeAccessibleAction(AccessibleAction.FIRE);
            assertFalse(plain.getTopAppBar().getPseudoClassStates().contains(Shell.GROUPED));
            assertFalse(fade.getPseudoClassStates().contains(Shell.GROUPED), "off on the plain page");

            shell.lookup("#tab-one").executeAccessibleAction(AccessibleAction.FIRE);
            assertTrue(fade.getPseudoClassStates().contains(Shell.GROUPED), "on again");
            shell.push(page(new ScrollPane(rows(3))));
            assertFalse(fade.getPseudoClassStates().contains(Shell.GROUPED), "off on a pushed plain page");
        });
    }

    // the grouped ScrollPane of a PullToRefresh groups them like a bare one
    @FxTest
    public void groupedPageInPullToRefresh() {
        FxTester.runAndWait(() -> {
            var page = page(new PullToRefresh(Page.groupedScrollPane(rows(40)), () -> false));
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page, page(new ScrollPane(rows(40))));
            assertTrue(page.getTopAppBar().getPseudoClassStates().contains(Shell.GROUPED));
            assertTrue(shell.lookup(".edge-fade").getPseudoClassStates().contains(Shell.GROUPED));
        });
    }

    // the ScrollPane of a PullToRefresh takes the inset like a bare one
    @FxTest
    public void pullToRefreshRunsOnUnderTheCapsule() {
        FxTester.runAndWait(() -> {
            var rows = rows(40);
            var scroll = new ScrollPane(rows);
            var pull = new PullToRefresh(scroll, () -> false);
            var page = page(pull);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page);
            double capsuleTop = Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY();
            assertEquals(HEIGHT - capsuleTop, page.getContentInset());
            assertEquals(HEIGHT, Nodes.sceneBounds(scroll).getMaxY(), "to the shell's bottom");
            assertEquals(capsuleTop, Nodes.sceneBounds(scroll.lookup(".viewport")).getMaxY(), "the room that scrolls");
            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(capsuleTop, Nodes.sceneBounds(rows.getChildren().getLast()).getMaxY(), 0.5, "the last row rests above the capsule");
        });
    }

    @FxTest
    public void pushedPageAndToolbar() {
        FxTester.runAndWait(() -> {
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page(new ScrollPane(rows(40))));
            var rows = rows(40);
            var scroll = new ScrollPane(rows);
            shell.push(page(scroll));
            layOut(shell);
            double capsuleTop = Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY();
            assertEquals(HEIGHT, Nodes.sceneBounds(scroll).getMaxY(), "pushed, under the capsule");
            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(capsuleTop, Nodes.sceneBounds(rows.getChildren().getLast()).getMaxY(), 0.5);

            // UIToolbar's discs float over the page's end like the capsule
            var toolbarRows = rows(40);
            var toolbarScroll = new ScrollPane(toolbarRows);
            var toolbarPage = page(toolbarScroll);
            var toolbar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }));
            toolbarPage.setBottomBar(toolbar);
            shell.push(toolbarPage);
            layOut(shell);
            assertNull(shell.lookup(".tab-bar"));
            assertEquals(HEIGHT, Nodes.sceneBounds(toolbar).getMaxY());
            assertEquals(toolbar.getHeight(), toolbarPage.getContentInset());
            assertEquals(HEIGHT, Nodes.sceneBounds(toolbarScroll).getMaxY(), "under the discs");
            toolbarScroll.setVvalue(1);
            layOut(shell);
            assertEquals(Nodes.sceneBounds(toolbar).getMinY(), Nodes.sceneBounds(toolbarRows.getChildren().getLast()).getMaxY(), 0.5, "the last row rests above the bar's row");

            // back on the page before, which kept its inset
            shell.back();
            layOut(shell);
            assertEquals(capsuleTop, Nodes.sceneBounds(rows.getChildren().getLast()).getMaxY(), 0.5);
        });
    }

    @FxTest
    public void otherPagesKeepTheirLayout() {
        FxTester.runAndWait(() -> {
            // content that does not scroll ends above the capsule
            var content = new StackPane();
            var plain = page(content);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, plain);
            double capsuleTop = Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY();
            assertEquals(capsuleTop, Nodes.sceneBounds(content).getMaxY());
            assertEquals(HEIGHT, Nodes.sceneBounds(shell.lookup(".pages")).getMaxY());

            // hidden bars leave the page above the home indicator
            var scroll = new ScrollPane(rows(40));
            var page = page(scroll);
            shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page);
            page.setChromeVisible(false);
            layOut(shell);
            assertEquals(0, page.getContentInset());
            assertEquals(HEIGHT - 34, Nodes.sceneBounds(scroll).getMaxY());
            assertEquals(HEIGHT - 34, Nodes.sceneBounds(scroll.lookup(".viewport")).getMaxY());
            page.setChromeVisible(true);
            layOut(shell);
            assertEquals(HEIGHT - capsuleTop, page.getContentInset());

            // an iPhone in landscape keeps the page above its bar from edge to edge
            scroll = new ScrollPane(rows(40));
            page = page(scroll);
            shell = phone(MobileOs.IOS, HEIGHT, WIDTH, new Insets(0, 59, 21, 59), page);
            assertEquals(0, page.getContentInset());
            assertEquals(Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY(), Nodes.sceneBounds(scroll).getMaxY());
        });
    }

    @FxTest
    public void materialBarsStayBelowThePage() {
        FxTester.runAndWait(() -> {
            var rows = rows(40);
            var scroll = new ScrollPane(rows);
            var list = list(100);
            var listPage = page(list);
            var page = page(scroll);
            var shell = phone(MobileOs.ANDROID, WIDTH, HEIGHT, page, listPage);
            var tabBar = shell.lookup(".tab-bar");
            assertEquals(HEIGHT, Nodes.sceneBounds(tabBar).getMaxY());
            var border = ((Region) tabBar).getBorder();
            assertTrue(border == null || border.getStrokes().isEmpty(), "no line over Material's navigation bar");
            assertEquals(0, page.getContentInset());
            assertEquals(Nodes.sceneBounds(tabBar).getMinY(), Nodes.sceneBounds(scroll).getMaxY(), "the page ends above the bar");
            var viewport = scroll.lookup(".viewport");
            assertEquals(Nodes.sceneBounds(viewport), viewport.localToScene(viewport.getClip().getLayoutBounds()));
            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(Nodes.sceneBounds(tabBar).getMinY(), Nodes.sceneBounds(rows.getChildren().getLast()).getMaxY(), 0.5);

            shell.lookup("#tab-two").executeAccessibleAction(AccessibleAction.FIRE);
            layOut(shell);
            assertEquals(0, listPage.getContentInset());
            assertEquals(Insets.EMPTY, list.getInsets(), "no frame of its own over the bar's line");
            assertEquals(Nodes.sceneBounds(tabBar).getMinY(), Nodes.sceneBounds(list).getMaxY());
            assertEquals(Nodes.sceneBounds(list).getMaxY() - list.snappedBottomInset(), Nodes.sceneBounds(list.lookup(".virtual-flow")).getMaxY());
            var cells = cells(list);
            assertTrue(Nodes.sceneBounds(cells.getLast()).getMinY() < Nodes.sceneBounds(tabBar).getMinY(), "no rows below the list");
            var clip = list.lookup(".clipped-container");
            assertEquals(Nodes.sceneBounds(clip), clip.localToScene(clip.getClip().getLayoutBounds()));

            var toolbarScroll = new ScrollPane(rows(40));
            var toolbarPage = page(toolbarScroll);
            var toolbar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }));
            toolbarPage.setBottomBar(toolbar);
            shell.push(toolbarPage);
            layOut(shell);
            assertEquals(0, toolbarPage.getContentInset());
            assertEquals(Nodes.sceneBounds(toolbar).getMinY(), Nodes.sceneBounds(toolbarScroll).getMaxY());
        });
    }

    // Material's lists pad their end clear of the FAB over them: the rows run on under it and the last one ends a
    // margin above it, while the page keeps its size. iOS has the FAB in its bar.
    @FxTest
    public void scrollerEndsAboveTheFab() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                var rows = rows(40);
                var scroll = new ScrollPane(rows);
                var page = page(scroll);
                var fab = new FloatingActionButton(Icons.ADD, () -> {
                });
                page.setFab(fab);
                var shell = phone(platform, WIDTH, HEIGHT, page);
                double pageEnd = Nodes.sceneBounds(scroll).getMaxY();
                scroll.setVvalue(1);
                layOut(shell);
                double last = Nodes.sceneBounds(rows.getChildren().getLast()).getMaxY();
                if (platform == MobileOs.ANDROID) {
                    assertEquals(Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY(), pageEnd, "the page keeps its size");
                    assertEquals(Nodes.sceneBounds(fab).getMinY() - Chrome.FAB_MARGIN, last, 0.5, "the last row above the FAB");
                } else {
                    assertFalse(fab.isVisible());
                    assertEquals(page.getContentInset(), Page.contentInset(scroll), "nothing for a FAB in the bar");
                }
            }
        });
    }

    // the keyboard covers the capsule, so the page ends at the keyboard and comes back to rest above the capsule
    @FxTest
    public void keyboardTakesTheInset() {
        FxTester.runAndWait(() -> {
            var fields = new VBox(8);
            for (int i = 0; i < 30; i++) {
                fields.getChildren().add(new TextField("Field " + i));
            }
            var scroll = new ScrollPane(fields);
            scroll.setFitToWidth(true);
            var page = page(scroll);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page);
            double capsuleTop = Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY();
            var last = fields.getChildren().getLast();
            last.requestFocus();
            assertSame(last, shell.getScene().getFocusOwner());

            MobileRoot.of(shell).applyKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(0, page.getContentInset());
            assertEquals(HEIGHT - KEYBOARD, Nodes.sceneBounds(scroll.lookup(".viewport")).getMaxY(), 0.5, "the page ends at the keyboard");
            assertTrue(Nodes.sceneBounds(last).getMaxY() <= HEIGHT - KEYBOARD, "above the keyboard at " + Nodes.sceneBounds(last));

            // lower than the capsule, which still covers the rest
            MobileRoot.of(shell).applyKeyboard(50, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(HEIGHT - capsuleTop - 50, page.getContentInset());
            assertEquals(capsuleTop, Nodes.sceneBounds(scroll.lookup(".viewport")).getMaxY(), 0.5);

            MobileRoot.of(shell).applyKeyboard(0, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(HEIGHT - capsuleTop, page.getContentInset());
            assertEquals(HEIGHT, Nodes.sceneBounds(scroll).getMaxY());
            assertEquals(capsuleTop, Nodes.sceneBounds(last).getMaxY(), 0.5, "at its end above the capsule");
        });
    }

    // UITabBar's capsule takes the taps on its tabs, the 21 pt beside and below it belong to the page that shows there
    @FxTest
    public void pressBesideTheCapsuleGoesToThePage() {
        FxTester.runAndWait(() -> {
            var rows = rows(40);
            var scroll = new ScrollPane(rows);
            // as wide as the page, so there is a row under each press
            scroll.setFitToWidth(true);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page(scroll), page(new StackPane()));
            var tabBar = (Region) shell.lookup(".tab-bar");
            double middle = Nodes.sceneBounds(tabBar).getMinY() + (tabBar.getHeight() - 21) / 2;
            assertTrue(isIn(pressed(shell, 10, middle), rows), "a row before the capsule");
            assertTrue(isIn(pressed(shell, WIDTH - 10, middle), rows), "a row after it");
            assertTrue(isIn(pressed(shell, WIDTH / 2, HEIGHT - 10), rows), "a row below it");
            double rim = tabBar.getBackground().getFills().getLast().getInsets().getLeft() + 1;
            assertSame(tabBar, pressed(shell, rim, middle), "the capsule before its first tab");

            // a tab over its whole target
            var tab = shell.lookup("#tab-two");
            var target = Nodes.sceneBounds(tab);
            assertTrue(isIn(pressed(shell, target.getMinX() + 1, target.getMinY() + 1), tab));
            assertTrue(isIn(pressed(shell, target.getMaxX() - 1, target.getMaxY() - 1), tab));
            assertEquals("Two", shell.getSelectedTab().getName(), "a tap selects it");
        });
    }

    // UIToolbar's discs take the taps, the rest of the bar's row belongs to the page that shows there. Material's
    // bar is a surface and takes them all.
    @FxTest
    public void pressBesideTheToolbarDiscsGoesToThePage() {
        FxTester.runAndWait(() -> {
            var rows = rows(40);
            var scroll = new ScrollPane(rows);
            // as wide as the page, so there is a row under each press
            scroll.setFitToWidth(true);
            var page = page(scroll);
            var first = new IconButton(Icons.SEARCH, () -> {
            });
            var toolbar = new BottomAppBar(first, new IconButton(Icons.REFRESH, () -> {
            }));
            page.setBottomBar(toolbar);
            var shell = phone(MobileOs.IOS, WIDTH, HEIGHT, page);
            var disc = Nodes.sceneBounds(first);
            assertEquals(HEIGHT, Nodes.sceneBounds(toolbar).getMaxY());
            assertTrue(disc.getMaxX() < 196 && disc.getMinY() < 800 && disc.getMaxY() > 800 && disc.getMaxY() < 849, "the first disc at " + disc);
            assertTrue(isIn(pressed(shell, 5, 800), rows), "a row before the first disc");
            assertTrue(isIn(pressed(shell, 196, 800), rows), "a row between the discs");
            assertTrue(isIn(pressed(shell, 196, 849), rows), "a row below them");
            assertTrue(isIn(pressed(shell, disc.getMinX() + 1, disc.getCenterY()), first), "the disc from its rim on");
            assertTrue(isIn(pressed(shell, disc.getCenterX(), disc.getMaxY() - 1), first));
        });
        FxTester.runAndWait(() -> {
            var scroll = new ScrollPane(rows(40));
            scroll.setFitToWidth(true);
            var page = page(scroll);
            var toolbar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }));
            page.setBottomBar(toolbar);
            var shell = phone(MobileOs.ANDROID, WIDTH, HEIGHT, page);
            var bar = Nodes.sceneBounds(toolbar);
            assertEquals(64 + 34, bar.getHeight(), "the row over the safe area");
            for (double x : new double[]{1, WIDTH / 2, WIDTH - 1}) {
                for (double y : new double[]{bar.getMinY() + 1, bar.getMinY() + 32, bar.getMinY() + 63}) {
                    assertTrue(isIn(pressed(shell, x, y), toolbar), "the bar at " + x + ", " + y);
                }
            }
        });
    }

    private static Shell phone(MobileOs platform, double width, double height, Page... pages) {
        return phone(platform, width, height, new Insets(59, 0, 34, 0), pages);
    }

    // a tab per page on a phone's screen with its safe area, under reduced motion, so nothing bounces or slides
    private static Shell phone(MobileOs platform, double width, double height, Insets safeArea, Page... pages) {
        var shell = new Shell();
        String[] names = {"One", "Two"};
        for (int i = 0; i < pages.length; i++) {
            shell.addTab(names[i], Icons.CHECK, pages[i]);
        }
        // a second tab, whose bar shows
        if (pages.length == 1) {
            shell.addTab("Two", Icons.CHECK, page(new StackPane()));
        }
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(safeArea);
        // the chrome that changed with the height of the first layout
        for (int i = 0; i < 2; i++) {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).resize(width, height);
            MobileRoot.of(shell).layout();
        }
        return shell;
    }

    private static void layOut(Shell shell) {
        FxTester.layoutPulse(shell.getScene());
    }

    // a list lays its cells out over two layouts, the fade's style follows in the next pulse
    private static void layOutList(Shell shell) {
        for (int i = 0; i < 3; i++) {
            layOut(shell);
        }
    }

    private static Page page(Node content) {
        return new Page("Page", content);
    }

    private static VBox rows(int count) {
        var rows = new VBox();
        for (int i = 0; i < count; i++) {
            var row = new Region();
            row.setPrefHeight(50);
            rows.getChildren().add(row);
        }
        return rows;
    }

    private static ListView<String> list(int rows) {
        return new ListView<>(FXCollections.observableArrayList(IntStream.range(0, rows).mapToObj(i -> "Row " + i).toList()));
    }

    // each row once, one below the other down to the shell's bottom
    private static void assertRowsFollow(List<ListCell<?>> cells, int first) {
        assertEquals(IntStream.range(first, first + cells.size()).boxed().toList(), cells.stream().map(ListCell::getIndex).toList());
        for (int i = 1; i < cells.size(); i++) {
            assertEquals(Nodes.sceneBounds(cells.get(i - 1)).getMaxY(), Nodes.sceneBounds(cells.get(i)).getMinY(), 0.5, "row " + (first + i) + " follows");
            assertEquals("Row " + (first + i), cells.get(i).getText());
        }
        assertTrue(Nodes.sceneBounds(cells.getLast()).getMaxY() >= HEIGHT, "rows show under the capsule down to " + Nodes.sceneBounds(cells.getLast()));
    }

    // the showing rows from the top
    private static List<ListCell<?>> cells(ListView<?> list) {
        return list.lookupAll(".list-cell").stream()
                .filter(node -> node.isVisible() && node.getParent() != null && node.getParent().getStyleClass().contains("sheet"))
                .<ListCell<?>>map(node -> (ListCell<?>) node)
                .filter(cell -> cell.getIndex() >= 0 && !cell.isEmpty())
                .sorted((a, b) -> Double.compare(Nodes.sceneBounds(a).getMinY(), Nodes.sceneBounds(b).getMinY()))
                .toList();
    }

    private static ScrollBar bar(Node scroller) {
        return scroller.lookupAll(".scroll-bar").stream()
                .map(ScrollBar.class::cast)
                .filter(bar -> bar.getOrientation() == Orientation.VERTICAL && bar.getParent() != null)
                .findFirst().orElseThrow();
    }

    // the node that a tap at the scene's point goes to, picked by the scene as from a touch
    private static Node pressed(Shell shell, double x, double y) {
        return Touch.tap(shell.getScene(), x, y);
    }

    private static boolean isIn(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    // a finger from one scene height to the other, past the slop
    private static void drag(Node target, double fromY, double toY) {
        fire(target, MouseEvent.MOUSE_PRESSED, fromY);
        double step = Math.signum(toY - fromY) * 10;
        for (double y = fromY + step; Math.abs(y - fromY) <= Math.abs(toY - fromY); y += step) {
            fire(target, MouseEvent.MOUSE_DRAGGED, y);
        }
        fire(target, MouseEvent.MOUSE_RELEASED, toY);
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double y) {
        Event.fireEvent(target, new MouseEvent(type, 150, y, 150, y, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 852;
    private static final double KEYBOARD = 300;

}
