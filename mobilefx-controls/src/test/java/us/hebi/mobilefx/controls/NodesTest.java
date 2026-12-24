package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.BoundingBox;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Shown sets and binds visible and managed together, getSceneBounds gives the layout bounds in the scene
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class NodesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void setsVisibleAndManaged() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var node = new Region();
            Nodes.setShown(node, false);
            assertFalse(node.isVisible());
            assertFalse(node.isManaged());
            Nodes.setShown(node, true);
            assertTrue(node.isVisible());
            assertTrue(node.isManaged());
        });
    }

    @FxTest
    public void bindsVisibleAndManaged() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var node = new Region();
            var shown = new SimpleBooleanProperty(false);
            Nodes.bindShown(node, shown);
            assertFalse(node.isVisible());
            assertFalse(node.isManaged());
            shown.set(true);
            assertTrue(node.isVisible());
            assertTrue(node.isManaged());
        });
    }

    // e.g. a map(...) result, which is no ObservableBooleanValue
    @FxTest
    public void bindsAMappedValue() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var node = new Region();
            var text = new SimpleStringProperty("");
            Nodes.bindShown(node, text.map(value -> !value.isEmpty()));
            assertFalse(node.isVisible());
            assertFalse(node.isManaged());
            text.set("log");
            assertTrue(node.isVisible());
            assertTrue(node.isManaged());
        });
    }

    @FxTest
    public void givesTheLayoutBoundsInTheScene() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var node = new Region();
            node.resize(30, 20);
            node.setTranslateX(5);
            node.setTranslateY(7);
            var parent = new Pane(node);
            parent.setLayoutX(100);
            parent.setLayoutY(50);
            new Scene(new Group(parent), 300, 200);
            assertEquals(new BoundingBox(105, 57, 30, 20), Nodes.getSceneBounds(node));
        });
    }

}
