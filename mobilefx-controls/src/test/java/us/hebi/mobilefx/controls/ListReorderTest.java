package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.animation.Animation;
import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A reorderable list's grip lifts its row, the rows between make way while it moves, the release moves the item in
 * the list's items and a canceled touch puts the row back, on both platforms. Near the bottom edge the list scrolls on,
 * a grip press stops a fling, and a drop onto items that shrank under the finger lands at their end.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class ListReorderTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void dropMovesTheItem() throws Exception {
        var haptics = new ArrayList<MobileTheme.Haptic>();
        MobileTheme.Host.setSystemHaptics(haptics::add);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                haptics.clear();
                var list = show(platform, 30);
                assertInstanceOf(ReorderListCellSkin.class, cell(list, 1).getSkin(), platform.name());
                double height = cell(list, 1).getHeight();
                var scene = list.getScene();
                var start = center(grip(list, 1));
                finger(scene, MouseEvent.MOUSE_PRESSED, start);
                assertNotNull(list.lookup(".list-cell.lifted"), platform + " lifted");
                assertEquals(List.of(MobileTheme.Haptic.SELECTION), haptics, platform + " the lift");
                assertEquals(0, cell(list, 1).getOpacity(), platform + " the source under the lifted row");

                // past the middle of the next row only
                finger(scene, MouseEvent.MOUSE_DRAGGED, start.add(0, 0.75 * height));
                FxTester.finishTransitions();
                assertEquals(List.of(0.0, -height, 0.0), offsets(list, 0, 2, 3), platform + " the next row made way");
                assertEquals(2, reorder(list).getTarget(), platform.name());

                // and the one after
                finger(scene, MouseEvent.MOUSE_DRAGGED, start.add(0, 1.75 * height));
                FxTester.finishTransitions();
                assertEquals(List.of(0.0, -height, -height, 0.0), offsets(list, 0, 2, 3, 4), platform + " two rows made way");

                finger(scene, MouseEvent.MOUSE_RELEASED, start.add(0, 1.75 * height));
                FxTester.finishTransitions();
                assertEquals(List.of("Row 0", "Row 2", "Row 3", "Row 1", "Row 4"), list.getItems().subList(0, 5), platform.name());
                assertNull(list.lookup(".list-cell.lifted"), platform + " dropped");
                assertEquals(List.of(0.0, 0.0, 0.0, 0.0), offsets(list, 0, 1, 2, 3), platform + " at rest");
                assertEquals(1, cell(list, 3).getOpacity(), platform.name());
            }
        } finally {
            MobileTheme.Host.setSystemHaptics(null);
        }
    }

    // a list whose rows open pages has no selection
    @FxTest
    public void dropMovesTheItemOfAListWithoutSelection() throws Exception {
        var list = show(MobileOs.IOS, 30);
        FxTester.runAndWait(() -> {
            list.setSelectionModel(null);
            list.setFocusModel(null);
        });
        FxTester.waitForEvents();
        double height = cell(list, 1).getHeight();
        var scene = list.getScene();
        var start = center(grip(list, 1));
        finger(scene, MouseEvent.MOUSE_PRESSED, start);
        finger(scene, MouseEvent.MOUSE_DRAGGED, start.add(0, 1.75 * height));
        finger(scene, MouseEvent.MOUSE_RELEASED, start.add(0, 1.75 * height));
        FxTester.finishTransitions();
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
            finger(scene, MouseEvent.MOUSE_PRESSED, start);
            finger(scene, MouseEvent.MOUSE_DRAGGED, start.add(0, -1.75 * height));
            FxTester.finishTransitions();
            assertEquals(List.of(height, height, 0.0), offsets(list, 1, 0, 3), platform + " the rows above made way");
            Event.fireEvent(grip(list, 2), new Event(Gestures.CANCELED));
            FxTester.finishTransitions();
            assertNull(list.lookup(".list-cell.lifted"), platform + " put back");
            assertEquals(List.of(0.0, 0.0, 0.0), offsets(list, 1, 0, 3), platform.name());
            finger(scene, MouseEvent.MOUSE_RELEASED, start.add(0, -1.75 * height));
            assertEquals(items, list.getItems(), platform + " no move");

            // the editing state ends under the finger
            finger(scene, MouseEvent.MOUSE_PRESSED, start);
            finger(scene, MouseEvent.MOUSE_DRAGGED, start.add(0, height));
            ListReorder.setReorderable(list, false);
            FxTester.finishTransitions();
            assertNull(list.lookup(".list-cell.lifted"), platform + " put back");
            finger(scene, MouseEvent.MOUSE_RELEASED, start.add(0, height));
            assertEquals(items, list.getItems(), platform + " no move");
        }
    }

    @FxTest
    public void scrollsNearTheEdge() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var list = show(platform, 60);
            var scene = list.getScene();
            var start = center(grip(list, 0));
            finger(scene, MouseEvent.MOUSE_PRESSED, start);
            var bottom = list.localToScene(0, list.getHeight() - 2);
            finger(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(start.getX(), bottom.getY()));
            FxTester.advance(Duration.seconds(1));
            int target = reorder(list).getTarget();
            assertTrue(target > 15, platform + " scrolled on to row " + target);
            finger(scene, MouseEvent.MOUSE_RELEASED, new Point2D(start.getX(), bottom.getY()));
            FxTester.finishTransitions();
            assertEquals("Row 0", list.getItems().get(target), platform.name());
            assertEquals("Row 1", list.getItems().getFirst(), platform.name());
        }
    }

    // as a press elsewhere on the list, the rows hold still under the lifted one
    @FxTest
    public void gripPressStopsAFling() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var list = show(platform, 60);
            var scene = list.getScene();
            var scrolling = ((ScrollingListViewSkin<?>) list.getSkin()).scrolling();
            long[] nanos = {0};
            scrolling.nanoTime = () -> nanos[0];
            // 1000 px/s up, a drag every 8 ms
            for (int i = 0; i <= 16; i++) {
                nanos[0] = i * 8_000_000L;
                finger(scene, i == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, new Point2D(40, 300 - 8 * i));
            }
            finger(scene, MouseEvent.MOUSE_RELEASED, new Point2D(40, 300 - 8 * 16));
            assertEquals(Animation.Status.RUNNING, scrolling.fling.getStatus(), platform + " flung");
            FxTester.advance(Duration.millis(50));

            var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
            int row = flow.getFirstVisibleCell().getIndex() + 3;
            var grip = center(grip(list, row));
            finger(scene, MouseEvent.MOUSE_PRESSED, grip);
            double position = flow.getPosition();
            FxTester.advance(Duration.millis(500));
            assertEquals(position, flow.getPosition(), platform + " held");
            assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
            finger(scene, MouseEvent.MOUSE_RELEASED, grip);
            FxTester.finishTransitions();
        }
    }

    @FxTest
    public void dropOnShrunkItemsMovesToTheEnd() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var list = show(platform, 30);
            double height = cell(list, 1).getHeight();
            var scene = list.getScene();
            var start = center(grip(list, 1));
            finger(scene, MouseEvent.MOUSE_PRESSED, start);
            finger(scene, MouseEvent.MOUSE_DRAGGED, start.add(0, 3.75 * height));
            FxTester.finishTransitions();
            assertEquals(5, reorder(list).getTarget(), platform.name());
            // the app removes the rows past the third under the finger
            list.getItems().remove(3, 30);
            finger(scene, MouseEvent.MOUSE_RELEASED, start.add(0, 3.75 * height));
            FxTester.finishTransitions();
            assertEquals(List.of("Row 0", "Row 2", "Row 1"), list.getItems(), platform.name());
        }
    }

    // the sampler's list on iOS, with a finger held past glass's long press, whose release TouchHold makes for the
    // grip that scrolled out of the list on the way to its end
    @FxTest
    public void heldDropAfterTheSourceScrolledOut() throws Exception {
        // with TouchHold on the window, as in an app
        MobileTheme.install();
        try {
            var list = show(MobileOs.IOS, 8);
            list.setMaxHeight(240);
            FxTester.waitForEvents();
            var scene = list.getScene();
            var finger = new TouchHoldTest.Finger(scene);
            var start = center(grip(list, 0));
            finger.down(start);
            finger.longPress();
            finger.move(new Point2D(start.getX(), list.localToScene(0, list.getHeight() + 40).getY()));
            FxTester.advance(Duration.seconds(3));
            assertEquals(7, reorder(list).getTarget(), "at the end");
            finger.lift();
            FxTester.finishTransitions();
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
        FxTester.showScene(() -> {
            var scene = new Scene(new StackPane(list), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 300, 400);
        FxTester.waitForEvents();
        return list;
    }

    @SuppressWarnings("unchecked")
    private static ListReorder<String> reorder(ListView<String> list) {
        return ((ScrollingListViewSkin<String>) list.getSkin()).reorder();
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

    // a finger, whose mouse events JavaFX synthesizes from the touch
    private static void finger(Scene scene, EventType<MouseEvent> type, Point2D at) {
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static Point2D center(Node node) {
        var bounds = node.localToScene(node.getBoundsInLocal());
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

}
