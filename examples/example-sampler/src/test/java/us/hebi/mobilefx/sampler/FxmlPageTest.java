package us.hebi.mobilefx.sampler;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The FXML page has the library's controls from its file, and its button calls the controller, which changes the label
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class FxmlPageTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void buttonChangesTheLabel() {
        FxTestToolkit.runAndWait(() -> {
            var page = Samples.getAll().stream().filter(sample -> sample.getName().equals("FXML")).findFirst().orElseThrow().createContent();
            var row = (ListItem) page.lookup(".list-item");
            assertEquals("Arm", row.getTitle());
            assertTrue(((Switch) page.lookup(".switch")).isSelected());

            var status = (Label) page.lookup("#status");
            assertEquals("Not tapped", status.getText());
            var button = (Button) page.lookupAll(".button").stream()
                    .filter(node -> node instanceof Button tap && tap.getText().equals("Tap")).findFirst().orElseThrow();
            button.fire();
            assertEquals("Tapped 1 time", status.getText());
            button.fire();
            assertEquals("Tapped 2 times", status.getText());
        });
    }

}
