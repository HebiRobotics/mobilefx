package us.hebi.mobilefx.controls;

import javafx.collections.FXCollections;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * One ListItem per cell that the fill sets up on each item, nothing in an empty cell
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ListItemCellTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void fillsOneRowPerCell() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var fills = new AtomicInteger();
            var cell = new ListItemCell<String>((row, item) -> {
                fills.incrementAndGet();
                row.setTitle(item);
            });
            var row = cell.getListItem();

            cell.updateItem("Base", false);
            assertSame(row, cell.getGraphic());
            assertNull(cell.getText());
            assertEquals("Base", row.getTitle());

            cell.updateItem("Elbow", false);
            assertSame(row, cell.getGraphic());
            assertEquals("Elbow", row.getTitle());
            assertEquals(2, fills.get());

            cell.updateItem(null, true);
            assertNull(cell.getGraphic());
            assertNull(cell.getText());
            assertEquals(2, fills.get());
        });
    }

    @FxTest
    public void emptyCellsShowNothing() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var list = new ListView<>(FXCollections.observableArrayList("Base", "Elbow"));
                list.setCellFactory(view -> new ListItemCell<>(ListItem::setTitle));
                var root = new StackPane(list);
                var scene = new Scene(root, 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();

                int rows = 0;
                int empties = 0;
                for (var node : list.lookupAll(".list-cell")) {
                    var cell = (ListCell<?>) node;
                    if (!cell.isVisible()) {
                        continue;
                    }
                    assertNull(cell.getText(), platform.name());
                    if (cell.isEmpty()) {
                        empties++;
                        assertNull(cell.getGraphic(), platform.name());
                    } else {
                        rows++;
                        assertEquals(cell.getItem(), ((ListItem) cell.getGraphic()).getTitle(), platform.name());
                    }
                }
                assertEquals(2, rows, platform.name());
                assertTrue(empties > 0, platform.name());
            });
        }
    }

    @FxTest
    public void rowsWithAnActionTakeNoSelection() throws Exception {
        for (boolean swiped : new boolean[]{false, true}) {
            FxTestToolkit.runAndWait(() -> {
                var actions = new AtomicInteger();
                var list = new ListView<>(FXCollections.observableArrayList("Base", "Elbow", "Wrist"));
                BiConsumer<ListItem, String> fill = (row, item) -> {
                    row.setTitle(item);
                    row.setOnAction("Wrist".equals(item) ? null : event -> actions.incrementAndGet());
                };
                list.setCellFactory(view -> !swiped ? new ListItemCell<>(fill) : new ListCell<>() {
                    @Override
                    protected void updateItem(String item, boolean empty) {
                        super.updateItem(item, empty);
                        if (!empty && item != null) {
                            fill.accept(row, item);
                        }
                        setGraphic(empty || item == null ? null : swipe);
                    }

                    private final ListItem row = new ListItem();
                    private final SwipeRow swipe = new SwipeRow(row);
                });
                var root = new StackPane(list);
                var scene = new Scene(root, 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                root.applyCss();
                root.layout();
                String name = swiped ? "in a SwipeRow" : "as the graphic";
                int focused = list.getFocusModel().getFocusedIndex();

                tap(row(list, "Elbow"));
                assertEquals(1, actions.get(), name);
                assertEquals(-1, list.getSelectionModel().getSelectedIndex(), name);
                assertEquals(focused, list.getFocusModel().getFocusedIndex(), name);

                tap(row(list, "Wrist"));
                assertEquals(2, list.getSelectionModel().getSelectedIndex(), name + " without an action");
            });
        }
    }

    private static ListItem row(ListView<String> list, String title) {
        return list.lookupAll(".list-item").stream()
                .map(ListItem.class::cast)
                .filter(row -> row.isVisible() && title.equals(row.getTitle()))
                .findFirst().orElseThrow();
    }

    // a press and a release in the middle of the node, synthesized like the mouse events that JavaFX makes from touch
    private static void tap(Node node) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        for (EventType<MouseEvent> type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            node.fireEvent(new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                    false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, true, false, false, null));
        }
    }

}
