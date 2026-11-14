package us.hebi.mobilefx.controls;

import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Square cells across the width, a tap picks a swatch and the picked one is selected
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ColorGridTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void tapPicks() throws Exception {
        FxTester.runAndWait(() -> {
            var grid = new ColorGrid();
            var root = new VBox(grid);
            var scene = new Scene(root, 360, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            root.applyCss();
            root.layout();
            var swatches = grid.lookupAll(".swatch").toArray(Node[]::new);
            assertEquals(ColorGrid.SWATCHES.size(), swatches.length);
            assertEquals(30, swatches[0].getLayoutBounds().getWidth());
            assertEquals(30, swatches[0].getLayoutBounds().getHeight());
            assertEquals(10 * 30, grid.getHeight());
            var outline = (Region) grid.lookup(".outline");
            assertEquals(0, grid.getChildrenUnmodifiable().indexOf(outline), "under the swatches");
            assertEquals(12 * 30, outline.getWidth());
            assertEquals(10 * 30, outline.getHeight());
            assertTrue(outline.getBorder().getOutsets().getLeft() > 0, "a line outside the swatches");
            // a grid that is wider than its cells need
            grid.resize(360, 150);
            grid.layout();
            assertEquals(12 * 15, outline.getWidth());
            assertEquals(10 * 15, outline.getHeight());
            grid.resize(360, 300);
            grid.layout();

            var swatch = swatches[2 * ColorGrid.COLUMNS + 5];
            swatch.fireEvent(mouse(swatch, MouseEvent.MOUSE_PRESSED));
            swatch.fireEvent(mouse(swatch, MouseEvent.MOUSE_RELEASED));
            assertEquals(ColorGrid.SWATCHES.get(2 * ColorGrid.COLUMNS + 5), grid.getValue());
            assertTrue(selected(swatch));
            // a color stored as #rrggbb finds its swatch
            grid.setValue(Color.web(ColorGrid.SWATCHES.get(7).toString().substring(0, 8)));
            assertTrue(selected(swatches[7]));
        });
    }

    private static boolean selected(Node node) {
        return node.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("selected"));
    }

    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}
