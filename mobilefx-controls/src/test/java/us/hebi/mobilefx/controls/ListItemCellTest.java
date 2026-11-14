package us.hebi.mobilefx.controls;

import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.concurrent.atomic.AtomicInteger;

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
        FxTester.startOrAttach();
    }

    @FxTest
    public void fillsOneRowPerCell() throws Exception {
        FxTester.runAndWait(() -> {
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
            FxTester.runAndWait(() -> {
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

}
