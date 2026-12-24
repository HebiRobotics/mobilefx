package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A themed ListView that stacks its rows from the end, like a chat. A few rows sit at the bottom of the list, and new
 * rows keep the end visible. After the user scrolls away from the end, rows added above don't move the visible rows.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class ListStackFromEndTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void shortRowsSitAtTheEnd() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(3);
            var root = layOut(platform, list);
            var flow = flow(list);
            assertEquals(flow.getViewportLength(), end(list, 2), 0.5, platform + " the last row at the end");
            assertTrue(cell(list, 0).getLayoutY() > 0, platform + " room above the first");
            assertTrue(list.lookupAll(".list-cell").stream().noneMatch(node -> node.isVisible() && ((ListCell<?>) node).isEmpty()
                    && node.getParent() == flow.getSheet()), platform + " no empty rows");

            // more rows that still fit, and then enough rows to go past the end of the flow
            list.getItems().addAll(rows(3, 2));
            root.layout();
            assertEquals(flow.getViewportLength(), end(list, 4), 0.5, platform + " five rows");
            list.getItems().addAll(rows(5, 10));
            root.layout();
            assertEquals(flow.getViewportLength(), end(list, 14), 0.5, platform + " past the end");
            assertTrue(cell(list, 0) == null || cell(list, 0).getLayoutY() < 0, platform + " the first above the top");
        }
    }

    // the flag belongs to the list, so it also applies to a skin that is set later, for example after a change of the
    // theme
    @FxTest
    public void aNewSkinKeepsTheFlag() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(3);
            var root = layOut(platform, list);
            list.setSkin(new ScrollingListViewSkin<>(list));
            root.layout();
            assertEquals(flow(list).getViewportLength(), end(list, 2), 0.5, platform + " the last row at the end");
            assertTrue(list.getPseudoClassStates().contains(PseudoClass.getPseudoClass("stack-from-end")), platform.toString());
        }
    }

    // a list with a height of zero must not request a layout in every pulse, for example the chat list in a column with
    // all pages of the sampler
    @FxTest
    public void aCollapsedListAsksForNoLayout() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(4);
            list.setPrefHeight(0);
            var root = layOut(platform, list);
            root.layout();
            assertFalse(flow(list).isNeedsLayout(), platform + " at rest");
        }
    }

    @FxTest
    public void newRowsKeepTheEndInView() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(60);
            var root = layOut(platform, list);
            var flow = flow(list);
            assertEquals(flow.getViewportLength(), end(list, 59), 0.5, platform + " at the end at first");
            for (int round = 0; round < 5; round++) {
                int count = list.getItems().size();
                list.getItems().addAll(rows(count, 3));
                root.layout();
                assertEquals(flow.getViewportLength(), end(list, count + 2), 0.5, platform + " round " + round);
            }

            // a row at the end that grows
            int last = list.getItems().size() - 1;
            list.getItems().set(last, "Grown 300");
            root.layout();
            assertEquals(flow.getViewportLength(), end(list, last), 0.5, platform + " grown");
        }
    }

    // After scrolling away from the end, rows added at the end or above do not move the visible rows. This includes
    // setting all rows at once.
    @FxTest
    public void rowsInViewStayWhereTheyAre() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(60);
            var root = layOut(platform, list);
            var flow = flow(list);
            flow.scrollPixels(-300);
            root.layout();
            var shown = shown(list);

            list.getItems().addAll(rows(60, 5));
            root.layout();
            assertEquals(shown, shown(list), platform + " rows at the end");

            list.getItems().addAll(0, rows(100, 20));
            root.layout();
            assertEquals(shift(shown, 20), shown(list), platform + " rows above");

            var older = new ArrayList<>(rows(200, 15));
            older.addAll(list.getItems());
            list.getItems().setAll(older);
            root.layout();
            assertEquals(shift(shown, 35), shown(list), platform + " all set anew");
        }
    }

    // a scroll back to the end and a jump there keep it in view again, a jump to a row leaves it
    @FxTest
    public void scrollToTheEndKeepsItInView() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(60);
            var atEnd = Scrolling.atEndProperty(list);
            assertTrue(atEnd.get(), platform + " before its skin");
            var root = layOut(platform, list);
            var flow = flow(list);
            assertTrue(atEnd.get(), platform + " at the end at first");
            flow.scrollPixels(-300);
            root.layout();
            assertFalse(atEnd.get(), platform + " scrolled away");
            flow.scrollPixels(1000);
            root.layout();
            assertTrue(Scrolling.isAtEnd(list), platform + " scrolled back");
            list.getItems().addAll(rows(60, 3));
            root.layout();
            assertEquals(flow.getViewportLength(), end(list, 62), 0.5, platform + " scrolled back");

            list.scrollTo(10);
            root.layout();
            assertFalse(Scrolling.isAtEnd(list), platform + " jumped to a row");
            var shown = shown(list);
            list.getItems().addAll(rows(63, 3));
            root.layout();
            assertEquals(shown, shown(list), platform + " after a jump to a row");

            list.scrollTo(list.getItems().size() - 1);
            root.layout();
            assertTrue(Scrolling.isAtEnd(list), platform + " jumped to the end");
            int count = list.getItems().size();
            list.getItems().addAll(rows(count, 3));
            root.layout();
            assertEquals(flow.getViewportLength(), end(list, count + 2), 0.5, platform + " after a jump to the end");
        }
    }

    // VirtualFlow places the rows by estimated heights after a jump to the end. The end has to stay visible if the last
    // rows are taller than estimated, or if short rows grow after the jump.
    @FxTest
    public void theEndStaysInViewForRowsTallerThanTheEstimates() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(0);
            var items = new ArrayList<String>();
            for (int i = 0; i < 200; i++) {
                items.add("Row " + i + " " + (i < 194 ? 30 : 150));
            }
            list.getItems().setAll(items);
            var root = layOut(platform, list);
            var flow = flow(list);
            list.scrollTo(0);
            root.layout();
            assertEquals(0, flow.getFirstVisibleCell().getIndex(), platform + " at the start");
            list.scrollTo(199);
            root.layout();
            assertTrue(Scrolling.isAtEnd(list), platform + " jumped to the end");
            assertEquals(flow.getViewportLength(), end(list, 199), 0.5, platform + " jumped to the end");

            list.scrollTo(0);
            root.layout();
            for (int i = 194; i < 200; i++) {
                list.getItems().set(i, "Row " + i + " 30");
            }
            list.scrollTo(199);
            root.layout();
            for (int i = 194; i < 200; i++) {
                list.getItems().set(i, "Row " + i + " 260");
            }
            root.layout();
            assertEquals(flow.getViewportLength(), end(list, 199), 0.5, platform + " rows grown");
        }
    }

    // Like sending a message in a chat: the previous row gets shorter without its receipt, a new row comes in at the
    // end, and the app jumps to it. VirtualFlow places it by estimated heights.
    @FxTest
    public void aJumpToANewRowAtTheEndKeepsItInView() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(60);
            var root = layOut(platform, list);
            var flow = flow(list);
            for (int round = 0; round < 5; round++) {
                int count = list.getItems().size();
                String sent = list.getItems().get(count - 1);
                list.getItems().set(count - 1, "Sent " + (count - 1) + " " + (height(sent) - 37));
                list.getItems().addAll(rows(count, 1));
                list.scrollTo(count);
                root.layout();
                assertTrue(Scrolling.isAtEnd(list), platform + " round " + round);
                assertEquals(flow.getViewportLength(), end(list, count), 0.5, platform + " round " + round);
            }
        }
    }

    // VirtualFlow places the rows in each scroll and layout by estimating the rows that it has not measured yet. The
    // visible rows must not jump by a few px because of it.
    @FxTest
    public void theRowsMoveWithTheFingerOnTheFirstPass() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = list(100);
            var root = layOut(platform, list);
            var flow = flow(list);
            var jumps = new ArrayList<String>();
            var summary = new ArrayList<String>();
            for (String pass : List.of("up 1", "down 1", "up 2", "down 2")) {
                double step = pass.startsWith("up") ? -7 : 7;
                int index = -1;
                int count = 0;
                double y = 0;
                double most = 0;
                for (int i = 0; i < 2000; i++) {
                    var row = index < 0 ? null : flow.getVisibleCell(index);
                    if (row == null || row.getLayoutY() < 50 || row.getLayoutY() > flow.getViewportLength() - 50 - row.getHeight()) {
                        row = middleRow(flow);
                        index = row.getIndex();
                        y = row.localToScene(0, 0).getY();
                    }
                    double moved = flow.scrollByUser(step);
                    root.layout();
                    if (moved == 0) {
                        break;
                    }
                    row = flow.getVisibleCell(index);
                    double now = row == null ? Double.NaN : row.localToScene(0, 0).getY();
                    if (!(Math.abs(now - y + moved) <= 0.5)) {
                        jumps.add(platform + " " + pass + " step " + i + " row " + index + " by " + (now - y + moved));
                        count++;
                        most = Math.max(most, Math.abs(now - y + moved));
                    }
                    y = now;
                }
                summary.add(platform + " " + pass + ": " + count + " jumps, at most " + most + " px");
                var first = flow.getFirstVisibleCell();
                var last = flow.getLastVisibleCell();
                double end = last.getLayoutY() + last.getHeight() - flow.getViewportLength();
                if (step < 0 && (first.getIndex() != 0 || Math.abs(first.getLayoutY()) > 0.5)) {
                    jumps.add(platform + " " + pass + " ends with row " + first.getIndex() + " at " + first.getLayoutY());
                } else if (step > 0 && !Scrolling.isAtEnd(list)) {
                    jumps.add(platform + " " + pass + " ends short of the end");
                } else if (step > 0 && (last.getIndex() != flow.getCellCount() - 1 || Math.abs(end) > 0.5)) {
                    jumps.add(platform + " " + pass + " ends with row " + last.getIndex() + " off the end by " + end);
                }
            }
            assertEquals(List.of(), jumps, String.join(", ", summary));
        }
    }

    // the rows have different heights, so the flow estimates for the rows that are not measured yet are off
    private static ListView<String> list(int rows) {
        var list = new ListView<>(FXCollections.observableArrayList(rows(0, rows)));
        list.setPrefSize(300, 400);
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(String row, boolean empty) {
                super.updateItem(row, empty);
                setText(row);
                setPrefHeight(empty ? USE_COMPUTED_SIZE : height(row));
            }
        });
        Scrolling.setStackFromEnd(list, true);
        return list;
    }

    // [px] the height of the row, which is the last word of the name
    private static double height(String row) {
        return Double.parseDouble(row.substring(row.lastIndexOf(' ') + 1));
    }

    // rows by name, each with its height
    private static List<String> rows(int from, int count) {
        return IntStream.range(from, from + count).mapToObj(i -> "Row " + i + " " + (30 + (i * 37) % 120)).toList();
    }

    private static VBox layOut(MobileOs platform, ListView<?> list) {
        var root = new VBox(list);
        var scene = new Scene(root, 300, 1200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
        root.applyCss();
        root.layout();
        return root;
    }

    private static ScrollingVirtualFlow<?> flow(ListView<?> list) {
        return (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
    }

    // the row nearest the middle of the flow, which stays in view for many steps
    private static IndexedCell<?> middleRow(ScrollingVirtualFlow<?> flow) {
        var row = flow.getFirstVisibleCell();
        while (row.getLayoutY() + row.getHeight() < flow.getViewportLength() / 2) {
            row = flow.getVisibleCell(row.getIndex() + 1);
        }
        return row;
    }

    private static ListCell<?> cell(ListView<?> list, int index) {
        return (ListCell<?>) flow(list).getVisibleCell(index);
    }

    // [px] where the row ends in the flow
    private static double end(ListView<?> list, int index) {
        var cell = cell(list, index);
        assertNotNull(cell, "row " + index + " a cell");
        return cell.getLayoutY() + cell.getHeight();
    }

    // index and top of each row in view
    private static List<String> shown(ListView<?> list) {
        var flow = flow(list);
        var shown = new ArrayList<String>();
        for (int i = flow.getFirstVisibleCell().getIndex(); i <= flow.getLastVisibleCell().getIndex(); i++) {
            var cell = flow.getVisibleCell(i);
            if (cell != null && cell.getLayoutY() + cell.getHeight() > 0 && cell.getLayoutY() < flow.getViewportLength()) {
                shown.add(i + " at " + cell.getLayoutY());
            }
        }
        return shown;
    }

    private static List<String> shift(List<String> shown, int rows) {
        return shown.stream().map(row -> {
            int at = row.indexOf(' ');
            return (Integer.parseInt(row.substring(0, at)) + rows) + row.substring(at);
        }).toList();
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
