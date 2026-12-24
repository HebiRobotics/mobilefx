package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reordering a list on both platforms: a press on the grip lifts the row, the other rows make room, and the release
 * moves the item. A canceled touch puts the row back. The list scrolls near the bottom edge, a press on a grip stops a
 * fling, and the row goes to the end if the list became shorter than the drop position.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Tag("theme-install")
public class ListReorderTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void dropMovesTheItem() throws Exception {
        var haptics = new ArrayList<MobileTheme.Haptic>();
        SystemServices.setOnPlayHaptic(haptics::add);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                haptics.clear();
                var list = show(platform, 30);
                assertInstanceOf(ReorderListCellSkin.class, cell(list, 1).getSkin(), platform.name());
                double height = cell(list, 1).getHeight();
                var scene = list.getScene();
                var start = center(grip(list, 1));
                FakeTouch.press(scene, start.getX(), start.getY());
                assertNotNull(list.lookup(".list-cell.lifted"), platform + " lifted");
                assertEquals(List.of(MobileTheme.Haptic.SELECTION), haptics, platform + " the lift");
                assertEquals(0, cell(list, 1).getOpacity(), platform + " the source under the lifted row");

                // past the middle of the next row only
                FakeTouch.moveTo(scene, start.getX(), start.getY() + 0.75 * height);
                FxTestToolkit.waitForIdle();
                assertEquals(List.of(0.0, -height, 0.0), offsets(list, 0, 2, 3), platform + " the next row made way");
                assertEquals(2, reorder(list).getTarget(), platform.name());

                // and the one after
                FakeTouch.moveTo(scene, start.getX(), start.getY() + 1.75 * height);
                FxTestToolkit.waitForIdle();
                assertEquals(List.of(0.0, -height, -height, 0.0), offsets(list, 0, 2, 3, 4), platform + " two rows made way");

                FakeTouch.release(scene, start.getX(), start.getY() + 1.75 * height);
                FxTestToolkit.waitForIdle();
                assertEquals(List.of("Row 0", "Row 2", "Row 3", "Row 1", "Row 4"), list.getItems().subList(0, 5), platform.name());
                assertNull(list.lookup(".list-cell.lifted"), platform + " dropped");
                assertEquals(List.of(0.0, 0.0, 0.0, 0.0), offsets(list, 0, 1, 2, 3), platform + " at rest");
                assertEquals(1, cell(list, 3).getOpacity(), platform.name());
            }
        } finally {
            SystemServices.setOnPlayHaptic(null);
        }
    }

    // a list whose rows open pages has no selection
    @FxTest
    public void dropMovesTheItemOfAListWithoutSelection() throws Exception {
        var list = show(MobileOs.IOS, 30);
        FxTestToolkit.runAndWait(() -> {
            list.setSelectionModel(null);
            list.setFocusModel(null);
        });
        FxTestToolkit.waitForEvents();
        double height = cell(list, 1).getHeight();
        var scene = list.getScene();
        var start = center(grip(list, 1));
        FakeTouch.press(scene, start.getX(), start.getY());
        FakeTouch.moveTo(scene, start.getX(), start.getY() + 1.75 * height);
        FakeTouch.release(scene, start.getX(), start.getY() + 1.75 * height);
        FxTestToolkit.waitForIdle();
        assertEquals(List.of("Row 0", "Row 2", "Row 3", "Row 1"), list.getItems().subList(0, 4));
    }

    @FxTest
    public void cancelPutsTheRowBack() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var list = show(platform, 30);
            double height = cell(list, 2).getHeight();
            var scene = list.getScene();
            var items = List.copyOf(list.getItems());

            // a touch the system takes
            var start = center(grip(list, 2));
            FakeTouch.press(scene, start.getX(), start.getY());
            FakeTouch.moveTo(scene, start.getX(), start.getY() - 1.75 * height);
            FxTestToolkit.waitForIdle();
            assertEquals(List.of(height, height, 0.0), offsets(list, 1, 0, 3), platform + " the rows above made way");
            Event.fireEvent(grip(list, 2), new Event(Gestures.CANCELED));
            FxTestToolkit.waitForIdle();
            assertNull(list.lookup(".list-cell.lifted"), platform + " put back");
            assertEquals(List.of(0.0, 0.0, 0.0), offsets(list, 1, 0, 3), platform.name());
            FakeTouch.release(scene, start.getX(), start.getY() - 1.75 * height);
            assertEquals(items, list.getItems(), platform + " no move");

            // the editing state ends under the finger
            FakeTouch.press(scene, start.getX(), start.getY());
            FakeTouch.moveTo(scene, start.getX(), start.getY() + height);
            ListReorder.setReorderable(list, false);
            FxTestToolkit.waitForIdle();
            assertNull(list.lookup(".list-cell.lifted"), platform + " put back");
            FakeTouch.release(scene, start.getX(), start.getY() + height);
            assertEquals(items, list.getItems(), platform + " no move");
        }
    }

    @FxTest
    public void scrollsNearTheEdge() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var list = show(platform, 60);
            var scene = list.getScene();
            var start = center(grip(list, 0));
            FakeTouch.press(scene, start.getX(), start.getY());
            var bottom = list.localToScene(0, list.getHeight() - 2);
            FakeTouch.moveTo(scene, start.getX(), bottom.getY());
            FxTestToolkit.advance(Duration.seconds(1));
            int target = reorder(list).getTarget();
            assertTrue(target > 15, platform + " scrolled on to row " + target);
            FakeTouch.release(scene, start.getX(), bottom.getY());
            FxTestToolkit.waitForIdle();
            assertEquals("Row 0", list.getItems().get(target), platform.name());
            assertEquals("Row 1", list.getItems().getFirst(), platform.name());
        }
    }

    // the rows must not move under the lifted row, same as for a press anywhere else on the list
    @FxTest
    public void gripPressStopsAFling() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var list = show(platform, 60);
            var scene = list.getScene();
            var scrolling = ((ScrollingListViewSkin<?>) list.getSkin()).getScroller();
            long[] nanos = {0};
            scrolling.nanoTime = () -> nanos[0];
            // 1000 px/s up, a drag every 8 ms
            for (int i = 0; i <= 16; i++) {
                nanos[0] = i * 8_000_000L;
                if (i == 0) {
                    FakeTouch.press(scene, 40, 300);
                } else {
                    FakeTouch.moveTo(scene, 40, 300 - 8 * i);
                }
            }
            FakeTouch.release(scene, 40, 300 - 8 * 16);
            assertEquals(Animation.Status.RUNNING, scrolling.fling.getStatus(), platform + " flung");
            FxTestToolkit.advance(Duration.millis(50));

            var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
            int row = flow.getFirstVisibleCell().getIndex() + 3;
            var grip = center(grip(list, row));
            FakeTouch.press(scene, grip.getX(), grip.getY());
            double position = flow.getPosition();
            FxTestToolkit.advance(Duration.millis(500));
            assertEquals(position, flow.getPosition(), platform + " held");
            assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
            FakeTouch.release(scene, grip.getX(), grip.getY());
            FxTestToolkit.waitForIdle();
        }
    }

    @FxTest
    public void dropOnShrunkItemsMovesToTheEnd() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var list = show(platform, 30);
            double height = cell(list, 1).getHeight();
            var scene = list.getScene();
            var start = center(grip(list, 1));
            FakeTouch.press(scene, start.getX(), start.getY());
            FakeTouch.moveTo(scene, start.getX(), start.getY() + 3.75 * height);
            FxTestToolkit.waitForIdle();
            assertEquals(5, reorder(list).getTarget(), platform.name());
            // the app removes the rows past the third under the finger
            list.getItems().remove(3, 30);
            FakeTouch.release(scene, start.getX(), start.getY() + 3.75 * height);
            FxTestToolkit.waitForIdle();
            assertEquals(List.of("Row 0", "Row 2", "Row 1"), list.getItems(), platform.name());
        }
    }

    // The finger is held longer than the long press of glass, and the row with the grip scrolls out of the list on the
    // way to the end. LongPressRepair has to deliver the release to that grip.
    @FxTest
    public void heldDropAfterTheSourceScrolledOut() throws Exception {
        // with LongPressRepair on the window, as in an app
        MobileTheme.install();
        try {
            var list = show(MobileOs.IOS, 8);
            list.setMaxHeight(240);
            FxTestToolkit.waitForEvents();
            var scene = list.getScene();
            var finger = new LongPressRepairTest.Finger(scene);
            var start = center(grip(list, 0));
            finger.down(start);
            finger.longPress();
            finger.move(new Point2D(start.getX(), list.localToScene(0, list.getHeight() + 40).getY()));
            FxTestToolkit.advance(Duration.seconds(3));
            assertEquals(7, reorder(list).getTarget(), "at the end");
            finger.lift();
            FxTestToolkit.waitForIdle();
            assertEquals("Row 0", list.getItems().getLast());
            assertNull(list.lookup(".list-cell.lifted"), "dropped");
            for (Node node : list.lookupAll(".list-cell")) {
                assertEquals(0, node.getTranslateY(), "at rest");
                assertEquals(1, node.getOpacity());
            }
        } finally {
            Application.setUserAgentStylesheet(null);
        }
    }

    private static ListView<String> show(MobileOs platform, int rows) throws Exception {
        var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, rows).mapToObj(i -> "Row " + i).toList()));
        ListReorder.setReorderable(list, true);
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(list), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 300, 400);
        FxTestToolkit.waitForEvents();
        return list;
    }

    @SuppressWarnings("unchecked")
    private static ListReorder<String> reorder(ListView<String> list) {
        return ((ScrollingListViewSkin<String>) list.getSkin()).getReorder();
    }

    private static ListCell<?> cell(ListView<?> list, int index) {
        for (Node node : list.lookupAll(".list-cell")) {
            if (node instanceof ListCell<?> cell && cell.getIndex() == index && cell.isVisible()
                    && cell.getParent() != null && cell.getParent().getStyleClass().contains("sheet")) {
                return cell;
            }
        }
        throw new AssertionError("no cell for row " + index);
    }

    private static Node grip(ListView<?> list, int index) {
        var grip = cell(list, index).lookup(".reorder-grip");
        assertTrue(grip.isVisible(), "the grip of row " + index);
        return grip;
    }

    private static List<Double> offsets(ListView<?> list, int... rows) {
        return IntStream.of(rows).mapToObj(row -> cell(list, row).getTranslateY()).toList();
    }

    private static Point2D center(Node node) {
        var bounds = node.localToScene(node.getBoundsInLocal());
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

}
