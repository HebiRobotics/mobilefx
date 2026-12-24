package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * With the skins of the themes, a stock ScrollPane and ListView scroll by the finger like a Shell page and go past an
 * edge like the platform of the theme. A tap on a list cell selects the cell even if the finger moved a little.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ScrollingSkinsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void scrollPaneScrollsByFinger() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = new ScrollPane(rows(40));
                scroll.setPrefSize(300, 400);
                layOut(platform, scroll);
                assertInstanceOf(ScrollingScrollPaneSkin.class, scroll.getSkin(), platform.toString());
                drag(scroll.getContent(), 300, 100);
                assertTrue(Scrolling.getVerticalOffset(scroll) > 150, platform + " scrolled " + Scrolling.getVerticalOffset(scroll));
            }
        });
    }

    // The viewport of the stock skin is cached. The cache is off while the pane is held above the hole of a native
    // view, even if the suspension started before the skin existed.
    @FxTest
    public void viewportUncachedWhileCachesAreSuspended() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var view = new Region();
            var scroll = new ScrollPane(new VBox(view));
            var early = new ScrollPane(rows(4));
            var earlyHeld = CacheSuspension.suspendCaches(early);
            layOut(MobileOs.ANDROID, scroll, early);
            assertFalse(((ScrollingScrollPaneSkin) early.getSkin()).findViewport().isCache(), "held before the skin");
            var viewport = ((ScrollingScrollPaneSkin) scroll.getSkin()).findViewport();
            assertTrue(viewport.isCache(), "the desktop's, as the stock skin");

            var held = CacheSuspension.suspendCaches(view);
            assertEquals(List.of(scroll), held);
            assertFalse(viewport.isCache(), "held");
            var second = CacheSuspension.suspendCaches(view);
            CacheSuspension.resumeCaches(held);
            assertFalse(viewport.isCache(), "one hold left");
            CacheSuspension.resumeCaches(second);
            assertTrue(viewport.isCache(), "released");
            CacheSuspension.resumeCaches(earlyHeld);
            assertTrue(((ScrollingScrollPaneSkin) early.getSkin()).findViewport().isCache());
        });
    }

    @FxTest
    public void scrollPaneKeepsItsOwnScrolling() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var sheet = new ScrollPane(rows(40));
            var installed = FingerScroller.install(sheet);
            var chips = new ScrollPane(new Region());
            chips.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            var area = new TextArea("text");
            layOut(MobileOs.IOS, sheet, chips, area);
            assertSame(installed, FingerScroller.install(sheet), "the sheet's, with its pull");
            var own = chips.getProperties().get(Scrolling.class);
            assertNotNull(own);
            assertSame(own, FingerScroller.installHorizontal(chips), "sideways without a vertical bar");
            var inArea = (ScrollPane) area.lookup(".scroll-pane");
            assertInstanceOf(ScrollingScrollPaneSkin.class, inArea.getSkin());
            assertInstanceOf(FingerScroller.class, inArea.getProperties().get(Scrolling.class), "a UITextView's text scrolls");
        });
    }

    // for custom drag scrolling, claimed before the skin exists or after the pane already scrolled by finger
    @FxTest
    public void paneThatClaimsItsDragsGetsNoScrolling() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var before = new ScrollPane(rows(40));
                Scrolling.claimDrags(before);
                var after = new ScrollPane(rows(40));
                var plain = new ScrollPane(rows(40));
                for (var scroll : List.of(before, after, plain)) {
                    scroll.setPrefSize(300, 400);
                }
                layOut(platform, before, after, plain);
                drag(after.getContent(), 300, 200);
                assertTrue(Scrolling.getVerticalOffset(after) > 50, platform + " scrolled " + Scrolling.getVerticalOffset(after));
                Scrolling.claimDrags(after);
                after.setVvalue(0);

                for (var scroll : List.of(before, after, plain)) {
                    var what = platform + (scroll == before ? " before" : scroll == after ? " after" : " plain");
                    assertInstanceOf(ScrollingScrollPaneSkin.class, scroll.getSkin(), what);
                    assertEquals(scroll == plain, scroll.getProperties().get(Scrolling.class) instanceof FingerScroller, what);
                    drag(scroll.getContent(), 300, 100);
                    // with JavaFX's touch input the stock skin pans by itself
                    if (scroll == plain || !FxTestToolkit.isTouch()) {
                        assertEquals(scroll == plain, Scrolling.getVerticalOffset(scroll) > 150, what + " scrolled " + Scrolling.getVerticalOffset(scroll));
                    }
                }
            }
        });
    }

    // in every motion of the theme (-mobile-motion and -mobile-motion-scheme), also if it changes at runtime like in
    // the sampler
    @FxTest
    public void textAreaScrollsOnEveryMotion() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var area = new TextArea("text");
            var root = layOut(MobileOs.ANDROID, area);
            // the first pass creates the skin of the area, so the CSS of the inner pane needs a second one
            root.applyCss();
            var inArea = (ScrollPane) area.lookup(".scroll-pane");
            assertInstanceOf(FingerScroller.class, inArea.getProperties().get(Scrolling.class), "a Compose text field's text scrolls");
            MotionScenes.setAndroidMotion(root.getScene(), MobileTheme.AndroidMotion.VIEWS);
            root.applyCss();
            assertInstanceOf(FingerScroller.class, inArea.getProperties().get(Scrolling.class), "Android's Views scheme");
            root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            root.applyCss();
            assertSame(inArea, area.lookup(".scroll-pane"), "the same skin");
            assertInstanceOf(FingerScroller.class, inArea.getProperties().get(Scrolling.class), "iOS");
            root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.applyCss();
            assertInstanceOf(FingerScroller.class, inArea.getProperties().get(Scrolling.class), "Android's Views scheme again");
            MotionScenes.setAndroidMotion(root.getScene(), MobileTheme.AndroidMotion.EXPRESSIVE);
            root.applyCss();
            assertInstanceOf(FingerScroller.class, inArea.getProperties().get(Scrolling.class), "Compose's expressive");
        });
    }

    // a strip or a plot in a page, with the bar policies a ScrollPane comes with
    @FxTest
    public void paneThatOverflowsSidewaysScrollsSidewaysInAPage() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var wide = new Region();
                wide.setPrefSize(1000, 50);
                var strip = new ScrollPane(wide);
                // with room for the scroll bar on the desktop
                strip.setPrefHeight(100);
                var page = new ScrollPane(new VBox(strip, rows(40)));
                page.setFitToWidth(true);
                page.setPrefSize(300, 400);
                layOut(platform, page);

                var from = new Point2D(250, 50);
                fire(wide, MouseEvent.MOUSE_PRESSED, from, 0);
                for (double x = 240; x >= 100; x -= 10) {
                    fire(wide, MouseEvent.MOUSE_DRAGGED, new Point2D(x, 50), 0);
                }
                double hvalue = strip.getHvalue();
                assertTrue(hvalue > 0, platform + " the strip goes with the finger");
                assertEquals(0, Scrolling.getVerticalOffset(page), platform + " the page stays");
                fire(wide, MouseEvent.MOUSE_RELEASED, new Point2D(100, 50), 0);

                fire(wide, MouseEvent.MOUSE_PRESSED, from, 0);
                for (double dy = -10; dy >= -200; dy -= 10) {
                    fire(wide, MouseEvent.MOUSE_DRAGGED, from, dy);
                }
                assertTrue(Scrolling.getVerticalOffset(page) > 150, platform + " up and down is the page's, scrolled " + Scrolling.getVerticalOffset(page));
                assertEquals(hvalue, strip.getHvalue(), platform + " the strip stays");
                fire(wide, MouseEvent.MOUSE_RELEASED, from, -200);
            }
        });
    }

    // a two-line row has a fractional height, so the next cell must not cover the divider above it
    @FxTest
    public void nextRowDoesNotCoverTheDividerAboveIt() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var list = new ListView<Node>(FXCollections.observableArrayList(IntStream.range(0, 5)
                    .mapToObj(i -> (Node) new ListItem("Row " + i, "Subtitle " + i)).toList()));
            list.setPrefSize(300, 600);
            layOut(MobileOs.IOS, list);
            for (int i = 0; i < 4; i++) {
                Region divider = (Region) row(list, i).lookup(".divider");
                assertTrue(divider.isVisible(), "row " + i);
                double bottom = divider.localToScene(divider.getLayoutBounds()).getMaxY();
                ListCell<?> next = cell(list, i + 1);
                assertTrue(bottom <= next.localToScene(next.getLayoutBounds()).getMinY(), "row " + i);
            }
        });
    }

    // a row of chips without bars
    @FxTest
    public void paneWithoutBarsScrollsTheWayItOverflows() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var chips = new HBox();
                for (int i = 0; i < 10; i++) {
                    var chip = new Region();
                    chip.setPrefSize(100, 50);
                    chips.getChildren().add(chip);
                }
                var strip = new ScrollPane(chips);
                strip.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                strip.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                strip.setPrefSize(300, 50);
                layOut(platform, strip);
                fire(chips, MouseEvent.MOUSE_PRESSED, new Point2D(250, 25), 0);
                for (double x = 240; x >= 100; x -= 10) {
                    fire(chips, MouseEvent.MOUSE_DRAGGED, new Point2D(x, 25), 0);
                }
                fire(chips, MouseEvent.MOUSE_RELEASED, new Point2D(100, 25), 0);
                assertTrue(strip.getHvalue() > 0, platform + " sideways");

                var page = new ScrollPane(rows(40));
                page.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                page.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                page.setPrefSize(300, 400);
                layOut(platform, page);
                drag(page.getContent(), 300, 100);
                assertTrue(Scrolling.getVerticalOffset(page) > 150, platform + " down, scrolled " + Scrolling.getVerticalOffset(page));
            }
        });
    }

    @FxTest
    public void listViewScrollsByFinger() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(100);
                layOut(platform, list);
                assertInstanceOf(ScrollingListViewSkin.class, list.getSkin(), platform.toString());
                var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
                assertFalse(flow.isPannable(), "the finger is FingerScroller's");
                drag(cell(list, 5), 300, 100);
                assertTrue(flow.getPosition() > 0, platform + " at " + flow.getPosition());
                assertEquals(-1, list.getSelectionModel().getSelectedIndex(), "a drag is no tap");
                list.applyCss();
                list.layout();
                assertTrue(cell(list, 0) == null, platform + " the first row scrolled out");
            }
        });
    }

    // Only counts scrolls by the user. The app and the flow also change the position, but do not count.
    @FxTest
    public void onUserScrollFiresOnlyForTheUser() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(100);
                layOut(platform, list);
                var skin = (ScrollingListViewSkin<?>) list.getSkin();
                var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
                int[] told = new int[1];
                skin.setOnUserScroll(event -> told[0]++);
                drag(cell(list, 5), 300, 100);
                assertTrue(told[0] > 0, platform + " a finger");

                told[0] = 0;
                flow.scrollPixels(100);
                list.scrollTo(50);
                list.getItems().add(0, "Row");
                list.applyCss();
                list.layout();
                assertEquals(0, told[0], platform + " the app and the layout");

                Event.fireEvent(flow, new ScrollEvent(ScrollEvent.SCROLL, 150, 300, 150, 300, false, false, false, false,
                        false, false, 0, -40, 0, -40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                        ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
                assertEquals(1, told[0], platform + " a wheel");
                flow.scrollPixels(-100);
                assertEquals(1, told[0], platform + " the app after a wheel");
            }
        });
    }

    // e.g. a chat that loads older messages at its top, as LazyColumn keeps its first visible item by its key
    @FxTest
    public void olderRowsLeaveTheRowsInViewWhereTheyAre() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var missed = new ArrayList<String>();
            for (MobileOs platform : PLATFORMS) {
                for (boolean stackFromEnd : new boolean[]{false, true}) {
                    var list = list(100);
                    list.setCellFactory(view -> new ListCell<>() {
                        @Override
                        protected void updateItem(String row, boolean empty) {
                            super.updateItem(row, empty);
                            setText(row);
                            setPrefHeight(empty ? USE_COMPUTED_SIZE : 30 + (row.hashCode() & 0x7fffffff) % 90);
                        }
                    });
                    Scrolling.setStackFromEnd(list, stackFromEnd);
                    var root = layOut(platform, list);
                    var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                    flow.scrollPixels(stackFromEnd ? -1500 : 1500);
                    root.layout();
                    String where = platform + (stackFromEnd ? " from the end" : "");
                    var top = flow.getFirstVisibleCell();
                    while (top.getLayoutY() < 0) {
                        top = flow.getVisibleCell(top.getIndex() + 1);
                    }
                    Object item = top.getItem();
                    double y = top.localToScene(0, 0).getY();

                    var older = IntStream.range(0, 20).mapToObj(i -> "Older " + i).toList();
                    list.getItems().addAll(0, older);
                    root.layout();
                    var moved = cell(list, list.getItems().indexOf(item));
                    if (moved == null) {
                        missed.add(where + " " + item + " out of view, row " + flow.getFirstVisibleCell().getItem() + " at the top");
                    } else if (Math.abs(moved.localToScene(0, 0).getY() - y) > 0.5) {
                        missed.add(where + " " + item + " moved by " + (moved.localToScene(0, 0).getY() - y));
                    }
                }
            }
            assertEquals(List.of(), missed);
        });
    }

    // e.g. a feed that a refresh adds its newest rows to
    @FxTest
    public void listAtItsTopShowsARowAddedThere() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(100);
                var root = layOut(platform, list);
                var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                list.getItems().add(0, "Newest");
                root.layout();
                assertEquals("Newest", flow.getFirstVisibleCell().getItem(), platform + " at the top");
            }
        });
    }

    // e.g. a log whose lines repeat, which an equal line further up must not pull to
    @FxTest
    public void rowAddedBelowLeavesRepeatedRowsInView() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = repeated(1000);
                var root = layOut(platform, list);
                var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                list.scrollTo(500);
                root.layout();
                int first = shown(flow).getIndex();
                list.getItems().add("Line 0");
                root.layout();
                assertEquals(first, shown(flow).getIndex(), platform.toString());
            }
        });
    }

    @FxTest
    public void olderRowsEqualToRowsInViewLeaveThemInView() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = repeated(1000);
                var root = layOut(platform, list);
                var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                list.scrollTo(500);
                root.layout();
                Object item = shown(flow).getItem();
                list.getItems().addAll(0, IntStream.range(0, 20).mapToObj(i -> "Line " + i % 10).toList());
                root.layout();
                assertSame(item, shown(flow).getItem(), platform.toString());
                assertEquals(520, shown(flow).getIndex(), platform.toString());
            }
        });
    }

    // e.g. enum values or cached numbers, one instance in many rows
    @FxTest
    public void rowsOfOneInstanceStayInView() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var line = "Line";
                var rows = Collections.nCopies(1000, line);
                assertEquals(520, topAfter(platform, rows, items -> items.addAll(0, Collections.nCopies(20, line))), platform + " prepended");
                assertEquals(500, topAfter(platform, rows, items -> items.setAll(Collections.nCopies(1000, line))), platform + " set anew");
            }
        });
    }

    @FxTest
    public void topRowFollowsTheChange() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var rows = IntStream.range(0, 1000).mapToObj(i -> "Row " + i).toList();
                assertEquals(520, topAfter(platform, rows, items -> {
                    var older = new ArrayList<>(IntStream.range(0, 20).mapToObj(i -> "Older " + i).toList());
                    older.addAll(items);
                    items.setAll(older);
                }), platform + " set anew with older rows");
                assertEquals(500, topAfter(platform, rows, items -> items.setAll(IntStream.range(0, 1000).mapToObj(i -> "Other " + i).toList())),
                        platform + " set anew without the row, as the stock skin");
                var sorted = rows.stream().sorted(Comparator.reverseOrder()).toList();
                assertEquals(sorted.indexOf("Row 500"), topAfter(platform, rows, items -> items.sort(Comparator.reverseOrder())),
                        platform + " sorted");
                var above = new ArrayList<>(rows.subList(0, 10));
                above.addAll(rows.subList(100, 110));
                assertEquals(480, topAfter(platform, rows, items -> items.removeAll(above)), platform + " rows above removed");
            }
        });
    }

    @FxTest
    public void shortListLeavesTheDragToThePage() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(3);
                var scroll = new ScrollPane(new VBox(list, rows(20)));
                scroll.setPrefSize(300, 400);
                layOut(platform, scroll);
                drag(cell(list, 1), 300, 100);
                assertTrue(Scrolling.getVerticalOffset(scroll) > 150, platform + " scrolled " + Scrolling.getVerticalOffset(scroll));
                assertTrue(list.lookup(".sheet").getTransforms().stream()
                        .allMatch(transform -> transform instanceof Translate shift && shift.getY() == 0), platform + " the list stayed");
            }
        });
    }

    // A drag on a nested scroller that is at its end moves the page, as known from UIKit and Android. If both are at
    // the end, the page goes past it on an iPhone and the list on the S20 (both measured). In Compose the list keeps
    // the drag and hands the rest to the page, also while it moves back to its end. It only goes past the end if the
    // page can't move either. The Views scheme on Android does the same.
    @FxTest
    public void nestedScrollerAtItsEndLeavesTheDragToThePage() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var schemes = platform.isAndroid()
                        ? List.of(MobileTheme.AndroidMotion.VIEWS, MobileTheme.AndroidMotion.STANDARD)
                        : List.of(MobileTheme.AndroidMotion.STANDARD);
                for (var scheme : schemes) {
                    for (boolean asList : new boolean[]{false, true}) {
                        var what = platform + " " + scheme + (asList ? " list" : " pane");
                        boolean compose = platform.isAndroid();

                        var nested = new Nested(platform, scheme, asList, false);
                        nested.press();
                        nested.moveTo(100);
                        assertTrue(nested.pageAt() < nested.pageStart - 50, what + " at its start, the finger goes down: the page goes, at " + nested.pageAt());
                        assertEquals(0, nested.innerAt(), what + " stays at its start");
                        assertFalse(nested.isPastAnEdge(), what + " stays inside its edges");
                        nested.release();

                        nested = new Nested(platform, scheme, asList, false);
                        nested.press();
                        nested.moveTo(-100);
                        assertTrue(nested.innerAt() > 0, what + " at its start, the finger goes up: it scrolls");
                        assertEquals(nested.pageStart, nested.pageAt(), what + " the page stays");
                        nested.release();

                        nested = new Nested(platform, scheme, asList, true);
                        nested.press();
                        nested.moveTo(-100);
                        assertTrue(nested.pageAt() > nested.pageStart + 50, what + " at its end, the finger goes up: the page goes, at " + nested.pageAt());
                        assertEquals(nested.innerStart, nested.innerAt(), what + " stays at its end");
                        assertFalse(nested.isPastAnEdge(), what + " stays inside its edges");
                        nested.release();

                        nested = new Nested(platform, scheme, asList, true);
                        nested.press();
                        nested.moveTo(100);
                        assertTrue(nested.innerAt() < nested.innerStart, what + " at its end, the finger goes down: it scrolls");
                        assertEquals(nested.pageStart, nested.pageAt(), what + " the page stays");
                        nested.release();

                        // the drag is not handed over during the gesture on iOS
                        nested = new Nested(platform, scheme, asList, true);
                        nested.press();
                        nested.moveTo(40);
                        nested.moveTo(-100);
                        assertEquals(nested.innerStart, nested.innerAt(), what + " back at its end");
                        if (compose) {
                            assertFalse(nested.isPastAnEdge(), what + " inside its edges");
                            assertTrue(nested.pageAt() > nested.pageStart + 50, what + " the page takes the rest, at " + nested.pageAt());
                        } else {
                            assertTrue(nested.isPastAnEdge(), what + " goes on past its end");
                            assertEquals(nested.pageStart, nested.pageAt(), what + " the page stays for the whole drag");
                        }
                        nested.release();

                        nested = new Nested(platform, scheme, asList, true);
                        nested.page.setVvalue(nested.page.getVmax());
                        nested.page.layout();
                        nested.press();
                        nested.moveTo(-100);
                        assertEquals(nested.page.getVmax(), nested.page.getVvalue(), what + " the page stays at its end");
                        if (platform.isIos()) {
                            assertFalse(nested.isPastAnEdge(), what + " stays inside its edges in a page that is at its own");
                            assertTrue(shift(nested.page.getContent()) != 0, what + " the page goes past its end");
                        } else {
                            assertTrue(nested.isPastAnEdge(), what + " goes past its end in a page that is at its own");
                            assertEquals(1, stretch(nested.page.getContent()), what + " the page does not");
                        }
                        nested.release();
                    }
                }
            }
        });
    }

    // a pane or a list of 200 px in a page that can scroll both ways, and a finger on it
    private static final class Nested {

        Nested(MobileOs platform, MobileTheme.AndroidMotion scheme, boolean asList, boolean atEnd) {
            inner = asList ? list(100) : new ScrollPane(rows(40));
            inner.setMinHeight(200);
            inner.setMaxHeight(200);
            page = new ScrollPane(new VBox(rows(4), inner, rows(20)));
            page.setFitToWidth(true);
            page.setPrefSize(300, 400);
            var root = layOut(platform, page);
            MotionScenes.setAndroidMotion(root.getScene(), scheme);
            page.setVvalue(0.1);
            if (atEnd && inner instanceof ScrollPane pane) {
                pane.setVvalue(pane.getVmax());
            } else if (atEnd) {
                ((VirtualFlow<?>) inner.lookup(".virtual-flow")).setPosition(1);
            }
            // the first pass creates the skins, so the CSS of the panes needs a second one
            root.applyCss();
            root.layout();
            target = inner instanceof ScrollPane pane
                    ? ((VBox) pane.getContent()).getChildren().getFirst()
                    : inner.lookupAll(".list-cell").stream().filter(cell -> cell.isVisible() && !((ListCell<?>) cell).isEmpty()).findFirst().orElseThrow();
            pageStart = pageAt();
            innerStart = innerAt();
        }

        double pageAt() {
            return Scrolling.getVerticalOffset(page);
        }

        double innerAt() {
            return inner instanceof ScrollPane pane ? pane.getVvalue() : ((VirtualFlow<?>) inner.lookup(".virtual-flow")).getPosition();
        }

        boolean isPastAnEdge() {
            var content = inner instanceof ScrollPane pane ? pane.getContent() : inner.lookup(".sheet");
            return stretch(content) > 1 || shift(content) != 0;
        }

        void press() {
            fire(target, MouseEvent.MOUSE_PRESSED, PRESS_Y);
        }

        /**
         * @param dy [px] of the finger from where it pressed, positive downward
         */
        void moveTo(double dy) {
            for (double step = Math.signum(dy - this.dy) * 10; this.dy != dy; ) {
                this.dy += step;
                fire(target, MouseEvent.MOUSE_DRAGGED, PRESS_Y + this.dy);
            }
        }

        void release() {
            fire(target, MouseEvent.MOUSE_RELEASED, PRESS_Y + dy);
        }

        final ScrollPane page;
        final Region inner;
        final Node target;
        final double pageStart;
        final double innerStart;
        private double dy;

        private static final double PRESS_Y = 300;

    }

    @FxTest
    public void listViewBouncesPastTheTop() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var list = list(100);
            layOut(MobileOs.IOS, list);
            var sheet = list.lookup(".sheet");
            var first = cell(list, 0);
            fire(first, MouseEvent.MOUSE_PRESSED, 100);
            for (double y = 110; y <= 200; y += 10) {
                fire(first, MouseEvent.MOUSE_DRAGGED, y);
            }
            // pulled 100 px minus the slop, the content follows by the rubber band of the iOS theme
            double shown = sheet.getTransforms().stream()
                    .filter(Translate.class::isInstance)
                    .mapToDouble(transform -> ((Translate) transform).getY())
                    .sum();
            assertTrue(shown > 0 && shown < 100 - Gestures.TOUCH_SLOP, "past the top by " + shown);
            assertEquals(0, ((VirtualFlow<?>) list.lookup(".virtual-flow")).getPosition(), 0);
            fire(first, MouseEvent.MOUSE_RELEASED, 200);
        });
    }

    // The overscroll depends on the theme and not on the system: a stretch for Android and a rubber band for iOS. If
    // the theme of a scene changes, the next gesture uses the new one. A pane that does not overflow only moves in the
    // iOS theme.
    @FxTest
    public void overscrollFollowsTheTheme() throws Exception {
        var scroll = FxTestToolkit.runAndWait(() -> new ScrollPane(rows(40)));
        var list = FxTestToolkit.runAndWait(() -> list(100));
        var small = FxTestToolkit.runAndWait(() -> new ScrollPane(rows(2)));
        var scene = FxTestToolkit.showScene(() -> {
            for (Region region : List.of(scroll, list, small)) {
                region.setMinHeight(200);
                region.setMaxHeight(200);
            }
            var created = new Scene(new VBox(scroll, list, small), 300, 600);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            created.getPreferences().setReducedMotion(false);
            return created;
        }, 300, 600);
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform)));
            FxTestToolkit.waitForEvents();
            boolean stretches = platform.isAndroid();
            var contents = FxTestToolkit.runAndWait(() -> List.of(scroll.getContent(), list.lookup(".sheet"), small.getContent()));
            FxTestToolkit.runAndWait(() -> {
                for (Node content : contents) {
                    var what = platform + " " + List.of("pane", "list", "short pane").get(contents.indexOf(content));
                    var target = content == contents.get(1) ? cell(list, 0) : ((VBox) content).getChildren().getFirst();
                    fire(target, MouseEvent.MOUSE_PRESSED, 100);
                    for (double y = 110; y <= 200; y += 10) {
                        fire(target, MouseEvent.MOUSE_DRAGGED, y);
                    }
                    boolean overflows = content != contents.get(2);
                    assertEquals(stretches && overflows, stretch(content) > 1, what + " stretched by " + stretch(content));
                    assertEquals(!stretches, shift(content) > 0, what + " shifted by " + shift(content));
                    fire(target, MouseEvent.MOUSE_RELEASED, 200);
                }
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> contents.stream()
                    .allMatch(content -> stretch(content) == 1 && shift(content) == 0)));
        }
    }

    @FxTest
    public void listCellsAreTouchTargets() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(10);
                layOut(platform, list);
                // the row of a UITableView on iOS 27, and the minimum target in Material
                double height = platform.isIos() ? 53 : 48;
                assertEquals(height, cell(list, 0).getHeight(), 0.5, platform.toString());
            }
        });
    }

    // a plain UITableView: no frame on either platform, a 1 pt line under each row and the text, both 16 pt from the edges
    @FxTest
    public void iosListHasSeparatorsAndNoFrame() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                boolean ios = platform.isIos();
                var list = list(3);
                layOut(platform, list);
                assertEquals(0, list.snappedLeftInset(), platform + " frame");
                assertEquals(0, list.snappedTopInset(), platform + " frame");
                var cell = cell(list, 1);
                var line = cell.getBorder().getStrokes().get(0);
                assertEquals(ios, line.getBottomStroke() instanceof Color color && color.getOpacity() > 0, platform + " separator");
                assertEquals(Color.TRANSPARENT, line.getTopStroke(), platform.toString());
                assertEquals(Color.TRANSPARENT, line.getLeftStroke(), platform.toString());
                if (ios) {
                    assertEquals(1, line.getWidths().getBottom(), platform.toString());
                    assertEquals(16, line.getInsets().getLeft(), platform.toString());
                    assertEquals(16, line.getInsets().getRight(), platform.toString());
                    assertEquals(16, cell.lookup(".text").getBoundsInParent().getMinX(), 0.5, platform + " text inset");
                    assertEquals(list.getWidth(), cell.getWidth(), 0.5, platform + " rows from edge to edge");
                }
                var empty = cell(list, 5);
                assertTrue(empty.isEmpty());
                assertEquals(Color.TRANSPARENT, empty.getBorder().getStrokes().get(0).getBottomStroke(), platform + " no line under an empty row");
            }
        });
    }

    // The indicator of UIScrollView on iOS 27 as measured on an iPhone 14 Pro: a thumb of 3 pt with round ends and
    // nothing behind it, 3 pt from the edge and from the ends. Android keeps the bar of AtlantaFX, which is not
    // measured.
    @FxTest
    public void scrollBarIsThePlatformsIndicator() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                boolean ios = platform.isIos();
                var scroll = new ScrollPane(rows(40));
                scroll.setPrefSize(300, 400);
                var wide = new Region();
                wide.setPrefSize(1000, 50);
                var sideways = new ScrollPane(wide);
                sideways.setPrefSize(300, 100);
                var root = layOut(platform, scroll, list(100), sideways);
                for (ScrollBar bar : bars(root)) {
                    boolean vertical = bar.getOrientation() == Orientation.VERTICAL;
                    var what = platform + " " + bar.getParent().getClass().getSimpleName() + (vertical ? " down" : " sideways");
                    var scroller = (Region) bar.getParent();
                    var thumb = (Region) bar.lookup(".thumb");
                    var inScroller = bar.localToParent(thumb.getBoundsInParent());
                    double breadth = vertical ? inScroller.getWidth() : inScroller.getHeight();
                    double fromEdge = vertical ? scroller.getWidth() - inScroller.getMaxX() : scroller.getHeight() - inScroller.getMaxY();
                    double fromStart = vertical ? thumb.getBoundsInParent().getMinY() : thumb.getBoundsInParent().getMinX();
                    assertEquals(ios ? 3 : 8, breadth, what + " thumb");
                    assertEquals(ios ? 3 : 0, fromEdge, what + " from the edge");
                    assertEquals(ios ? 3 : 0, fromStart, what + " from the start");
                    var radius = thumb.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius();
                    assertTrue(radius >= breadth / 2, what + " round ends, radius " + radius);
                    assertEquals(!ios, isDrawn(bar), what + " gutter");
                    assertFalse(isDrawn((Region) bar.lookup(".track")), what + " track");
                    // the touch input of JavaFX creates bars without this node
                    if (bar.lookup(".track-background") instanceof Region desktopTrack) {
                        assertFalse(isDrawn(desktopTrack), what + " the desktop's track");
                    }

                    bar.setValue(bar.getMax());
                    root.layout();
                    var atEnd = thumb.getBoundsInParent();
                    double fromEnd = vertical ? bar.getHeight() - atEnd.getMaxY() : bar.getWidth() - atEnd.getMaxX();
                    assertEquals(ios ? 3 : 0, fromEnd, what + " from the end");
                }
            }
        });
    }

    @FxTest
    public void tapSelectsDespiteJitter() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var list = list(10);
            layOut(MobileOs.ANDROID, list);
            var cell = cell(list, 2);
            var center = cell.localToScene(cell.getWidth() / 2, cell.getHeight() / 2);
            fire(cell, MouseEvent.MOUSE_PRESSED, center, 0);
            fire(cell, MouseEvent.MOUSE_DRAGGED, center, 3);
            fire(cell, MouseEvent.MOUSE_DRAGGED, center, -Gestures.TOUCH_SLOP);
            fire(cell, MouseEvent.MOUSE_RELEASED, center, -Gestures.TOUCH_SLOP);
            assertEquals(2, list.getSelectionModel().getSelectedIndex(), "a tap that moved within the slop");

            cell = cell(list, 4);
            center = cell.localToScene(cell.getWidth() / 2, cell.getHeight() / 2);
            fire(cell, MouseEvent.MOUSE_PRESSED, center, 0);
            fire(cell, MouseEvent.MOUSE_DRAGGED, center, 3);
            fire(cell, MouseEvent.MOUSE_DRAGGED, center, Gestures.TOUCH_SLOP + 4);
            fire(cell, MouseEvent.MOUSE_DRAGGED, center, 3);
            fire(cell, MouseEvent.MOUSE_RELEASED, center, 3);
            assertEquals(2, list.getSelectionModel().getSelectedIndex(), "a drag past the slop is no tap, even back");
        });
    }

    // A touch on a row keeps the focus and the keyboard with the text field, for example in a chat with the input below
    // the messages. The row still gets selected at the release. A mouse press focuses the list like in stock JavaFX.
    @FxTest
    public void touchOnAListKeepsTheFieldFocused() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada"));
            var list = FxTestToolkit.runAndWait(() -> list(10));
            FxTestToolkit.showScene(() -> layOut(platform, field, list).getScene(), 300, 1200);
            FxTestToolkit.runAndWait(() -> {
                field.requestFocus();
                var cell = cell(list, 2);
                tap(cell, center(cell));
                assertSame(field, field.getScene().getFocusOwner(), platform + " after a tap");
                assertEquals(2, list.getSelectionModel().getSelectedIndex(), platform + " selected");

                cell = cell(list, 3);
                var center = center(cell);
                Event.fireEvent(cell, new MouseEvent(MouseEvent.MOUSE_PRESSED, center.getX(), center.getY(), center.getX(), center.getY(),
                        MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, false, null));
                assertSame(list, list.getScene().getFocusOwner(), platform + " after a mouse press");
            });
        }
    }

    // With ON_DRAG, scrolling a list moves the focus from a text field to the root, which hides the keyboard. This is
    // the same as for a page. With NONE the field keeps the focus.
    @FxTest
    public void listScrollPutsTheKeyboardDown() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (KeyboardDismissMode mode : new KeyboardDismissMode[]{KeyboardDismissMode.ON_DRAG, KeyboardDismissMode.NONE}) {
                boolean dismiss = mode == KeyboardDismissMode.ON_DRAG;
                var what = platform + " " + mode;
                var field = FxTestToolkit.runAndWait(() -> new TextField("Ada"));
                var list = FxTestToolkit.runAndWait(() -> list(100));
                var root = FxTestToolkit.runAndWait(() -> layOut(platform, field, list));
                FxTestToolkit.showScene(root::getScene, 300, 1200);
                FxTestToolkit.runAndWait(() -> {
                    InputTraits.setKeyboardDismissMode(list, mode);
                    field.requestFocus();
                    drag(cell(list, 5), 300, 100);
                    assertTrue(((VirtualFlow<?>) list.lookup(".virtual-flow")).getPosition() > 0, what + " scrolled");
                    assertSame(dismiss ? root : field, root.getScene().getFocusOwner(), what);
                    assertEquals("Ada", field.getText(), what + " text");
                });
            }
        }
    }

    @FxTest
    public void sliderInACellGetsItsFirstDrag() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var list = list(3);
            list.setCellFactory(view -> new ListCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setGraphic(empty ? null : new Slider());
                }
            });
            layOut(MobileOs.ANDROID, list);
            var slider = (Slider) cell(list, 1).getGraphic();
            var drags = new int[1];
            slider.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> drags[0]++);
            var center = slider.localToScene(slider.getWidth() / 2, slider.getHeight() / 2);
            fire(slider, MouseEvent.MOUSE_PRESSED, center, 0);
            fire(slider, MouseEvent.MOUSE_DRAGGED, center, 3);
            fire(slider, MouseEvent.MOUSE_RELEASED, center, 3);
            assertEquals(1, drags[0], "within the slop");
        });
    }

    // Same as in UITableView and LazyColumn, a row that is wider than the list ends in an ellipsis. The trailing node
    // stays in view.
    @FxTest
    public void cellsAreAsWideAsTheList() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var wide = new ListItem();
                wide.setTitle("Row");
                wide.setSubtitle("A subtitle much longer than the list is wide, which pushed the time out of view");
                var time = new Label("9:41");
                wide.setTrailing(time);
                var list = new ListView<Node>(FXCollections.observableArrayList(wide, new Label("Row 1"), new Label("Row 2")));
                list.setPrefSize(300, 400);
                layOut(platform, list);
                var flow = list.lookup(".virtual-flow");
                for (int i = 0; i < 3; i++) {
                    assertEquals(flow.getLayoutBounds().getWidth(), cell(list, i).getWidth(), 0.5, platform + " row " + i);
                }
                assertEquals(cell(list, 0).getWidth(), wide.getWidth(), 0.5, platform.toString());
                assertTrue(Nodes.getSceneBounds(time).getMaxX() <= Nodes.getSceneBounds(flow).getMaxX(),
                        platform + " the time in view");
            }
        });
    }

    // a ListItem in a cell, also in a SwipeRow, sets the height and the divider in place of the cell
    @FxTest
    public void listItemRowsTakeTheirOwnHeight() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var plain = new ListItem();
                plain.setTitle("Ada Lovelace");
                plain.setSubtitle("Two lines with an avatar");
                plain.setLeading(new Avatar("Ada Lovelace"));
                var swiped = new ListItem();
                swiped.setTitle("Grace Hopper");
                swiped.setSubtitle("In a SwipeRow");
                swiped.setLeading(new Avatar("Grace Hopper"));
                var swipe = new SwipeRow(swiped).addAction(Icons.CLOSE, "Delete", () -> {
                });
                var list = new ListView<Node>(FXCollections.observableArrayList(plain, swipe, new Label("Row 2")));
                list.setPrefSize(300, 400);
                layOut(platform, list);
                for (int i = 0; i < 2; i++) {
                    var cell = cell(list, i);
                    var row = i == 0 ? plain : swiped;
                    var what = platform + " row " + i;
                    assertTrue(row.getHeight() >= 60, what + " two lines, " + row.getHeight());
                    assertEquals(row.getHeight(), cell.getHeight(), 1, what + " the row's height, up to the snap to a pixel");
                    assertEquals(0, cell.snappedTopInset() + cell.snappedBottomInset() + cell.snappedLeftInset(), what + " no padding or line");
                }
            }
        });
    }

    // a long list that looks like a ListGroup. The first row has the top corners of the group, the last row the bottom
    // ones.
    @FxTest
    public void groupedListHasTheCornersOfAListGroup() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var list = grouped(50);
            layOut(MobileOs.IOS, list);
            assertCorners(row(list, 0), 26, 0, "first");
            list.scrollTo(49);
            list.layout();
            assertCorners(row(list, 49), 0, 26, "last");
            assertCorners(row(list, 48), 0, 0, "middle");
        });
    }

    // the row fill of a ListGroup. On iOS the fill is on the card of the group, behind the rows.
    @FxTest
    public void groupedListRowsHaveTheFillOfAListGroup() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = grouped(3);
                var groupRow = new ListItem();
                groupRow.setTitle("Row");
                var group = new ListGroup("Group", groupRow);
                layOut(platform, list, group);
                var card = platform.isIos() ? (Region) group.lookup(".rows") : groupRow;
                assertEquals(card.getBackground().getFills().getFirst().getFill(),
                        row(list, 1).getBackground().getFills().getFirst().getFill(), platform.toString());
            }
        });
    }

    // the grouped background of iOS, also without a grouped page around the list. The row fill shows on it as a card.
    @FxTest
    public void groupedListHasTheGroupedBackground() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = grouped(3);
                var page = Page.createGroupedScrollPane(new VBox());
                layOut(platform, list, page);
                var row = row(list, 1).getBackground().getFills().getFirst().getFill();
                assertNotEquals(row, list.getBackground().getFills().getFirst().getFill(), platform.toString());
                if (platform.isIos()) {
                    assertEquals(page.getBackground().getFills().getFirst().getFill(),
                            list.getBackground().getFills().getFirst().getFill());
                }
            }
        });
    }

    // the rows of each section form a separate card below a header, as in a ListGroup
    @FxTest
    public void groupedListHasACardPerSection() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var items = FXCollections.<Node>observableArrayList(header("First", false), new ListItem("1"), new ListItem("2"),
                    new ListItem("3"), header("Second", false), new ListItem("only"));
            var list = new ListView<>(items);
            list.getStyleClass().add(Styles.GROUPED);
            list.setPrefSize(300, 600);
            var first = new ListGroup("First", new ListItem("1"), new ListItem("2"), new ListItem("3"));
            var second = new ListGroup("Second", new ListItem("only"));
            var groups = new VBox(first, second);
            layOut(MobileOs.IOS, list, groups);
            assertCorners(row(list, 1), 26, 0, "first");
            assertCorners(row(list, 2), 0, 0, "middle");
            assertCorners(row(list, 3), 0, 26, "last");
            assertCorners(row(list, 5), 26, 26, "only");
            // as far from the top as in the groups
            int[] at = {0, 1, 3, 4, 5};
            var same = List.of(first.lookup(".list-header"), first.getRows().get(0), first.getRows().get(2),
                    second.lookup(".list-header"), second.getRows().get(0));
            for (int i = 0; i < at.length; i++) {
                double expected = same.get(i).localToScene(0, 0).getY() - groups.localToScene(0, 0).getY();
                assertEquals(expected, row(list, at[i]).localToScene(0, 0).getY() - list.localToScene(0, 0).getY(), 1.01, "row " + at[i]);
            }
        });
    }

    // a cell of the app that sets last itself, for example to drop the last divider, keeps it. A list that is no longer
    // grouped has neither first nor last.
    @FxTest
    public void onlyAGroupedListSetsItsCellsFirstAndLast() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var first = PseudoClass.getPseudoClass("first");
            var last = PseudoClass.getPseudoClass("last");
            var plain = list(5);
            plain.setCellFactory(view -> new ListCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty ? null : item);
                    pseudoClassStateChanged(last, !empty && getIndex() == getListView().getItems().size() - 1);
                }
            });
            var root = layOut(MobileOs.IOS, plain);
            assertTrue(cell(plain, 4).getPseudoClassStates().contains(last), "laid out");
            ((Region) plain.lookup(".virtual-flow")).requestLayout();
            root.layout();
            assertTrue(cell(plain, 4).getPseudoClassStates().contains(last), "laid out again");

            var list = grouped(3);
            root = layOut(MobileOs.IOS, list);
            assertTrue(cell(list, 0).getPseudoClassStates().contains(first), "grouped");
            assertTrue(cell(list, 2).getPseudoClassStates().contains(last), "grouped");
            list.getStyleClass().remove(Styles.GROUPED);
            ((Region) list.lookup(".virtual-flow")).requestLayout();
            root.layout();
            for (int i = 0; i < 3; i++) {
                assertFalse(cell(list, i).getPseudoClassStates().contains(first), "row " + i);
                assertFalse(cell(list, i).getPseudoClassStates().contains(last), "row " + i);
            }
        });
    }

    // The pinned copy of a header in a grouped list is as wide as the row content. The text does not move when it pins.
    @FxTest
    public void groupedListPinsItsHeaderOverTheRows() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (double width : new double[]{400, 1200}) {
                var items = FXCollections.<Node>observableArrayList();
                for (String section : new String[]{"First", "Second"}) {
                    items.add(header(section, true));
                    for (int i = 1; i <= 15; i++) {
                        items.add(new ListItem(section + " " + i));
                    }
                }
                var list = new ListView<>(items);
                list.getStyleClass().add(Styles.GROUPED);
                list.setPrefSize(width, 400);
                layOut(MobileOs.IOS, new Group(list));
                var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                var row = cell(list, 0);
                double x = sceneX(row) + row.snappedLeftInset();
                double rowWidth = row.getWidth() - row.snappedLeftInset() - row.snappedRightInset();
                assertTrue(x > 0, width + " px inset " + x);

                flow.scrollPixels(100);
                var copy = pinned(list);
                assertNotNull(copy, width + " px");
                assertEquals(x, sceneX(copy), 0.5, width + " px");
                assertEquals(rowWidth, copy.getWidth(), 0.5, width + " px");
            }
        });
    }

    // the next header pushes part of a pinned header out of the list. That part would cover an app bar above it.
    @FxTest
    public void pinnedHeaderPushedOutStaysInItsList() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var items = FXCollections.<Node>observableArrayList();
                for (String section : new String[]{"First", "Second"}) {
                    items.add(header(section, true));
                    for (int i = 1; i <= (section.equals("First") ? 5 : 15); i++) {
                        items.add(new ListItem(section + " " + i));
                    }
                }
                var list = new ListView<>(items);
                list.setPrefSize(400, 400);
                layOut(platform, list);
                var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                flow.scrollPixels(100);
                assertNull(pinned(list).getClip(), platform + " pinned");
                double next = flow.sceneToLocal(cell(list, 6).localToScene(0, 0)).getY();
                flow.scrollPixels(next - 10);
                var copy = pinned(list);
                var bounds = list.sceneToLocal(copy.localToScene(copy.getBoundsInLocal()));
                assertEquals(0, bounds.getMinY(), 0.5, platform + " pushed");
                assertEquals(10, bounds.getMaxY(), 0.5, platform + " pushed");
            }
        });
    }

    @FxTest
    public void plainListCellsHaveNoPlaceInAGroup() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var list = list(50);
            layOut(MobileOs.IOS, list);
            list.scrollTo(49);
            list.layout();
            for (Node cell : list.lookupAll(".list-cell")) {
                assertFalse(cell.getPseudoClassStates().contains(PseudoClass.getPseudoClass("first")), cell.toString());
                assertFalse(cell.getPseudoClassStates().contains(PseudoClass.getPseudoClass("last")), cell.toString());
            }
        });
    }

    // Section headers in a plain UITableView and a stickyHeader in Compose stay at the top while their rows scroll
    // under them, until the next header pushes them up. Here only a header with the style class sticky does this.
    @FxTest
    public void stickyHeaderPinsAtTheTop() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (boolean sticky : new boolean[]{true, false}) {
                    String where = platform + (sticky ? " sticky" : " not sticky");
                    var first = header("First", sticky);
                    var second = header("Second", sticky);
                    var content = rows(20);
                    content.getChildren().add(0, first);
                    content.getChildren().add(11, second);
                    var scroll = new ScrollPane(content);
                    scroll.setPrefSize(300, 400);
                    layOut(platform, scroll);
                    var viewport = (Region) scroll.lookup(".viewport");
                    assertNull(pinned(scroll), where + " at rest");
                    double textX = sceneX(first.lookup(".text"));

                    // the first header above the top
                    scrollTo(scroll, 100);
                    if (!sticky) {
                        assertNull(pinned(scroll), where);
                        continue;
                    }
                    var copy = pinned(scroll);
                    assertNotNull(copy, where);
                    assertEquals("First", copy.getText(), where);
                    assertEquals(viewport.getLayoutY(), copy.getLayoutY(), 0.5, where + " at the top");
                    assertEquals(viewport.getWidth(), copy.getWidth(), 0.5, where);
                    assertTrue(copy.isMouseTransparent(), where);

                    // opaque over the rows, with the text in the same place as in the header at rest
                    scroll.applyCss();
                    scroll.layout();
                    assertTrue(copy.getBackground() != null && copy.getBackground().getFills().stream()
                            .anyMatch(fill -> fill.getFill() instanceof Color color && color.getOpacity() == 1), where + " background");
                    assertEquals(textX, sceneX(copy.lookup(".text")), 0.5, where + " text");

                    // The band of the second header is 10 px below the top, so it pushes the copy up. The space above
                    // the band on iOS does not count.
                    double height = first.getHeight() - first.snappedTopInset();
                    assertTrue(height > 20, where + " header " + height + " px");
                    double band = second.getBoundsInParent().getMinY() + second.snappedTopInset();
                    scrollTo(scroll, band - 10);
                    assertEquals("First", copy.getText(), where);
                    assertEquals(viewport.getLayoutY() - (height - 10), copy.getLayoutY(), 0.5, where + " pushed up");

                    // and takes its place above the top, as tall as its band
                    scrollTo(scroll, band + 10);
                    assertEquals("Second", copy.getText(), where);
                    assertEquals(viewport.getLayoutY(), copy.getLayoutY(), 0.5, where);
                    assertEquals(height, copy.getHeight(), 0.5, where + " band");

                    scrollTo(scroll, 0);
                    assertNull(pinned(scroll), where + " back at rest");
                }
            }
        });
    }

    // In a plain UITableView a header after rows has 22 pt of air above its band, and the first header on a page has 32
    // pt (iPhone). The list subheader in Compose has none.
    @FxTest
    public void headerAfterRowsIsSpacedOnIos() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var first = header("First", false);
                var second = header("Second", false);
                var content = rows(2);
                content.getChildren().add(0, first);
                content.getChildren().add(second);
                layOut(platform, content);
                assertFalse(isFollowing(first), platform.name());
                assertTrue(isFollowing(second), platform.name());
                assertEquals(platform.isIos() ? 32 : 0, first.snappedTopInset(), 0.5, platform.name());
                assertEquals(platform.isIos() ? 22 : 0, second.snappedTopInset(), 0.5, platform.name());
                assertEquals(first.getHeight() - first.snappedTopInset(), second.getHeight() - second.snappedTopInset(), 0.5, platform.name());

                content.getChildren().remove(second);
                content.getChildren().add(0, second);
                assertFalse(isFollowing(second), platform + " moved to the top");
                assertTrue(isFollowing(first), platform + " moved down");
            }
        });
    }

    // Sticky headers in a ListView that has the headers and rows as items. A header has to stay pinned after its cell
    // is gone.
    @FxTest
    public void stickyHeaderPinsAtTheTopOfAList() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (boolean sticky : new boolean[]{true, false}) {
                    String where = platform + (sticky ? " sticky" : " not sticky");
                    var items = FXCollections.<Node>observableArrayList();
                    var headers = new ArrayList<Label>();
                    for (String section : new String[]{"First", "Second", "Third", "Fourth"}) {
                        var header = header(section, sticky);
                        headers.add(header);
                        items.add(header);
                        for (int i = 1; i <= 15; i++) {
                            items.add(new Label(section + " " + i));
                        }
                    }
                    var list = new ListView<>(items);
                    list.setPrefSize(300, 400);
                    layOut(platform, list);
                    var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                    var first = headers.get(0);
                    var second = headers.get(1);
                    assertNull(pinned(list), where + " at rest");
                    double textX = sceneX(first.lookup(".text"));
                    double height = first.getHeight();
                    assertTrue(height > 20, where + " header " + height + " px");
                    assertEquals(height, cell(list, 0).getHeight(), 0.5, where + " the header's row");

                    // the first header above the top
                    flow.scrollPixels(100);
                    if (!sticky) {
                        assertNull(pinned(list), where);
                        continue;
                    }
                    var copy = pinned(list);
                    assertNotNull(copy, where);
                    assertEquals("First", copy.getText(), where);
                    assertEquals(flow.getLayoutY(), copy.getLayoutY(), 0.5, where + " at the top");
                    assertEquals(height, copy.getHeight(), 0.5, where);
                    assertEquals(((Region) flow.getSheet().getParent()).getWidth(), copy.getWidth(), 0.5, where);
                    assertTrue(copy.isMouseTransparent(), where);
                    list.applyCss();
                    list.layout();
                    assertEquals(textX, sceneX(copy.lookup(".text")), 0.5, where + " text");

                    // the second 10 px below the top pushes it up
                    flow.scrollPixels(500);
                    assertEquals("First", copy.getText(), where);
                    flow.scrollPixels(y(flow, cell(list, items.indexOf(second))) - 10);
                    assertEquals("First", copy.getText(), where);
                    assertEquals(flow.getLayoutY() - (height - 10), copy.getLayoutY(), 0.5, where + " pushed up");

                    // and takes its place above the top
                    flow.scrollPixels(20);
                    assertEquals("Second", copy.getText(), where);
                    assertEquals(flow.getLayoutY(), copy.getLayoutY(), 0.5, where);

                    // jumps far down, where the third header has no cell anymore, and back up above the second one
                    flow.scrollToTop(44);
                    list.layout();
                    assertNull(flow.getVisibleCell(items.indexOf(headers.get(2))), where + " a row no longer");
                    assertEquals("Third", copy.getText(), where + " far down");
                    assertEquals(flow.getLayoutY(), copy.getLayoutY(), 0.5, where);
                    assertEquals(height, copy.getHeight(), 0.5, where);
                    flow.scrollToTop(5);
                    list.layout();
                    assertEquals("First", copy.getText(), where + " back up");

                    // All the way down, the copy shows the section of the top row. The flow reuses cells, so this can't
                    // depend on them.
                    flow.scrollToTop(0);
                    list.layout();
                    String[] sections = {"First", "Second", "Third", "Fourth"};
                    while (flow.getPosition() < 1) {
                        flow.scrollPixels(37);
                        var top = flow.getFirstVisibleCell();
                        int section = top.getIndex() / 16 - (top.getIndex() % 16 == 0 && y(flow, top) >= 0 ? 1 : 0);
                        assertEquals(section < 0 ? null : sections[section], pinned(list) == null ? null : copy.getText(),
                                where + " at row " + top.getIndex());
                    }

                    flow.scrollToTop(0);
                    list.layout();
                    assertNull(pinned(list), where + " back at rest");
                }
            }
        });
    }

    // A header wraps at a larger text size like in a UITableView, both in a pane and in a list. The pinned copy has the
    // full height as well. The text must not end in "...".
    @FxTest
    public void headerWrapsAtALargerTextSize() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String text = "TopAppBar title graphic and subtitle";
                var header = header(text, true);
                var content = rows(20);
                content.getChildren().add(0, header);
                var scroll = new ScrollPane(content);
                scroll.setFitToWidth(true);
                scroll.setPrefSize(300, 400);
                var items = FXCollections.<Node>observableArrayList(header(text, true));
                for (int i = 1; i <= 30; i++) {
                    items.add(new Label("Row " + i));
                }
                var list = new ListView<>(items);
                list.setPrefSize(300, 400);
                var root = layOut(platform, scroll, list);
                root.getScene().setUserAgentStylesheet(FontScaleStylesheet.of(platform, 1.3));
                root.applyCss();
                root.layout();
                var inList = (Label) items.get(0);
                for (var label : List.of(header, inList)) {
                    String where = platform + (label == header ? " in a pane" : " in a list");
                    assertEquals(text, shown(label), where);
                    assertTrue(label.getHeight() >= label.prefHeight(label.getWidth()) - 0.5, where + " all its lines");
                }
                assertEquals(inList.getHeight(), cell(list, 0).getHeight(), 0.5, platform + " the header's row");

                scrollTo(scroll, 100);
                ((VirtualFlow<?>) list.lookup(".virtual-flow")).scrollPixels(100);
                root.applyCss();
                root.layout();
                var inPane = pinned(scroll);
                assertEquals(header.getHeight() - header.snappedTopInset(), inPane.getHeight(), 0.5, platform + " pinned in a pane");
                assertEquals(text, shown(inPane), platform + " pinned in a pane");
                var overList = pinned(list);
                assertEquals(inList.getHeight(), overList.getHeight(), 0.5, platform + " pinned over a list");
                assertEquals(text, shown(overList), platform + " pinned over a list");
            }
        });
    }

    // Headers in a list can't be selected, also not through the pinned copy above a row. A screen reader does not treat
    // them as list items. A button in a header still works.
    @FxTest
    public void headerOfAListTakesNoSelection() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var items = FXCollections.<Node>observableArrayList();
            var button = new Button("Edit");
            for (String section : new String[]{"First", "Second"}) {
                items.add(header(section, true));
                for (int i = 1; i <= 15; i++) {
                    items.add(new Label(section + " " + i));
                }
            }
            ((Label) items.get(0)).setGraphic(button);
            var list = new ListView<>(items);
            list.setPrefSize(300, 400);
            layOut(MobileOs.IOS, list);
            var selection = list.getSelectionModel();
            selection.select(2);
            assertEquals(AccessibleRole.TEXT, cell(list, 0).getAccessibleRole());
            assertEquals(AccessibleRole.LIST_ITEM, cell(list, 1).getAccessibleRole());
            var fired = new int[1];
            button.setOnAction(event -> fired[0]++);
            tap(button, center(button));
            assertEquals(1, fired[0], "a button in a header");

            tap(cell(list, 0), center(cell(list, 0)));
            assertEquals(2, selection.getSelectedIndex(), "a header");
            tap(cell(list, 1), center(cell(list, 1)));
            assertEquals(1, selection.getSelectedIndex(), "a row");

            // the copy is mouse transparent, so the row under it is the target
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            flow.scrollPixels(100);
            var copy = pinned(list);
            assertNotNull(copy);
            var over = center(copy);
            ListCell<?> under = null;
            for (int i = flow.getFirstVisibleCell().getIndex(); i <= flow.getLastVisibleCell().getIndex(); i++) {
                var cell = (ListCell<?>) flow.getVisibleCell(i);
                if (cell.contains(cell.sceneToLocal(over))) {
                    under = cell;
                }
            }
            assertNotNull(under);
            assertFalse(under.getItem() instanceof ListSection, "a row under the copy");
            tap(under, over);
            assertEquals(1, selection.getSelectedIndex(), "the pinned copy");
            tap(cell(list, 5), center(cell(list, 5)));
            assertEquals(5, selection.getSelectedIndex(), "a row below it");
        });
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    private static void tap(Node target, Point2D scene) {
        fire(target, MouseEvent.MOUSE_PRESSED, scene, 0);
        fire(target, MouseEvent.MOUSE_RELEASED, scene, 0);
        fire(target, MouseEvent.MOUSE_CLICKED, scene, 0);
    }

    // [px] from the top of the flow
    private static double y(VirtualFlow<?> flow, Node node) {
        return flow.sceneToLocal(node.localToScene(0, 0)).getY();
    }

    private static Label header(String text, boolean sticky) {
        var header = new ListSection(text);
        header.setSticky(sticky);
        return header;
    }

    private static String shown(Label label) {
        return ((Text) label.lookup(".text")).getText();
    }

    private static boolean isFollowing(Node header) {
        return header.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("following"));
    }

    // [px] of the content above the viewport
    private static void scrollTo(ScrollPane scroll, double offset) {
        double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        scroll.setVvalue(offset / range);
        scroll.layout();
    }

    private static double sceneX(Node node) {
        return node.localToScene(0, 0).getX();
    }

    // the showing copy of a sticky header
    private static Label pinned(Parent scroll) {
        return scroll.lookup(".list-header.pinned") instanceof Label copy && copy.isVisible() ? copy : null;
    }

    // The scale of the overscroll in the scroll direction, from the content up to its scroller. It is 1 at rest.
    private static double stretch(Node content) {
        double stretch = 1;
        for (Node node = content; node != null && !(node.getProperties().get(Scrolling.class) instanceof FingerScroller); node = node.getParent()) {
            stretch *= node.getTransforms().stream()
                    .filter(Scale.class::isInstance)
                    .mapToDouble(transform -> ((Scale) transform).getY())
                    .reduce(1, (a, b) -> a * b);
        }
        return stretch;
    }

    // [px] the distance of the overscroll downward, from the content up to its scroller. It is 0 at rest.
    private static double shift(Node content) {
        double shift = 0;
        for (Node node = content; node != null && !(node.getProperties().get(Scrolling.class) instanceof FingerScroller); node = node.getParent()) {
            shift += node.getTransforms().stream()
                    .filter(Translate.class::isInstance)
                    .mapToDouble(transform -> ((Translate) transform).getY())
                    .sum();
        }
        return shift;
    }

    private static ListView<Node> grouped(int rows) {
        var list = new ListView<Node>(FXCollections.observableArrayList(IntStream.range(0, rows).mapToObj(i -> {
            var row = new ListItem();
            row.setTitle("Row " + i);
            return (Node) row;
        }).toList()));
        list.getStyleClass().add(Styles.GROUPED);
        list.setPrefSize(300, 400);
        return list;
    }

    private static Region row(ListView<?> list, int index) {
        return (Region) cell(list, index).getGraphic();
    }

    private static void assertCorners(Region row, double top, double bottom, String what) {
        CornerRadii radii = row.getBackground().getFills().getFirst().getRadii();
        assertEquals(top, radii.getTopLeftHorizontalRadius(), what);
        assertEquals(top, radii.getTopRightHorizontalRadius(), what);
        assertEquals(bottom, radii.getBottomLeftHorizontalRadius(), what);
        assertEquals(bottom, radii.getBottomRightHorizontalRadius(), what);
    }

    static ListView<String> list(int rows) {
        var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, rows).mapToObj(i -> "Row " + i).toList()));
        list.setPrefSize(300, 400);
        return list;
    }

    // equal lines that are not the same strings
    private static ListView<String> repeated(int rows) {
        var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, rows).mapToObj(i -> "Line " + i % 10).toList()));
        list.setPrefSize(300, 400);
        return list;
    }

    // the first row shown after the change, from a list of the rows scrolled to row 500
    private static int topAfter(MobileOs platform, List<String> rows, Consumer<ObservableList<String>> change) {
        var list = new ListView<>(FXCollections.observableArrayList(rows));
        list.setPrefSize(300, 400);
        var root = layOut(platform, list);
        var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
        list.scrollTo(500);
        root.layout();
        assertEquals(500, shown(flow).getIndex(), platform + " scrolled");
        change.accept(list.getItems());
        root.layout();
        return shown(flow).getIndex();
    }

    // the first row whose bottom shows
    private static ListCell<?> shown(VirtualFlow<?> flow) {
        var top = (ListCell<?>) flow.getFirstVisibleCell();
        while (top.getLayoutY() + top.getHeight() <= 0) {
            top = (ListCell<?>) flow.getVisibleCell(top.getIndex() + 1);
        }
        return top;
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

    static ListCell<?> cell(ListView<?> list, int index) {
        for (Node node : list.lookupAll(".list-cell")) {
            if (node instanceof ListCell<?> cell && cell.getIndex() == index && cell.isVisible()
                    && cell.getParent() != null && cell.getParent().getStyleClass().contains("sheet")) {
                return cell;
            }
        }
        return null;
    }

    // The visible bars of the three scrollers, two vertical and one horizontal. With the touch input of JavaFX the
    // stock skins hide them at rest. The bar of the list shows after a press, and the ones of the panes are shown by
    // ScrollingScrollPaneSkin.
    private static List<ScrollBar> bars(Parent root) {
        if (FxTestToolkit.isTouch()) {
            var cell = cell((ListView<?>) root.lookup(".list-view"), 0);
            fire(cell, MouseEvent.MOUSE_PRESSED, 420);
            root.layout();
            fire(cell, MouseEvent.MOUSE_RELEASED, 420);
        }
        var bars = root.lookupAll(".scroll-bar").stream()
                .map(ScrollBar.class::cast)
                .filter(bar -> bar.isVisible() && bar.getParent() != null)
                .toList();
        assertEquals(List.of(Orientation.VERTICAL, Orientation.VERTICAL, Orientation.HORIZONTAL),
                bars.stream().map(ScrollBar::getOrientation).toList());
        return bars;
    }

    private static boolean isDrawn(Region region) {
        return region.getBackground() != null && region.getBackground().getFills().stream()
                .anyMatch(fill -> !(fill.getFill() instanceof Color color) || color.getOpacity() > 0);
    }

    static VBox layOut(MobileOs platform, Parent... nodes) {
        var root = new VBox(nodes);
        var scene = new Scene(root, 300, 1200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
        scene.getPreferences().setReducedMotion(false);
        root.applyCss();
        root.layout();
        return root;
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

    static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        fire(target, type, new Point2D(150, sceneY), 0);
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, Point2D scene, double dy) {
        double x = scene.getX(), y = scene.getY() + dy;
        Event.fireEvent(target, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
