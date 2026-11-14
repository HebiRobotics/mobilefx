package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Shown sets and binds visible and managed together
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class NodesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void setsVisibleAndManaged() throws Exception {
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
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

}
