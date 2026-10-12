package us.hebi.graalvm.mobile.controls;

import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seven rows of the theme's height, the selected one in the band, a drag by rows selects where it
 * lets go and a tap turns the tapped row into the middle
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class WheelPickerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void rowsAndBand() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e"));
                picker.setSelectedIndex(2);
                layOut(platform, picker);
                assertEquals(7 * 34, picker.getHeight(), platform.name());
                var band = (Region) picker.lookup(".selection");
                var rows = picker.lookupAll(".item").toArray(Node[]::new);
                assertEquals(band.getLayoutY(), rows[2].getLayoutY(), 0.5, platform.name());
            });
        }
    }

    @Test
    public void dragAndTap() throws Exception {
        var picker = FxPlatform.runAndWait(() -> new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f")));
        double middle = FxPlatform.runAndWait(() -> {
            layOut(MobileOs.IOS, picker);
            return picker.getHeight() / 2;
        });
        // two rows up, held still before letting go
        FxPlatform.runAndWait(() -> {
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 34));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 68));
        });
        Thread.sleep(150);
        FxPlatform.runAndWait(() -> {
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 68));
            assertEquals(2, picker.getSelectedIndex());
            // the row below the middle
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 34));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 34));
            assertEquals(3, picker.getSelectedIndex());
            // a drag far past the end stops on the last row
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 500));
        });
        Thread.sleep(150);
        FxPlatform.runAndWait(() -> {
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 500));
            assertEquals("f", picker.getSelectedItem());
        });
    }

    @Test
    public void fewerItemsKeepASelection() throws Exception {
        FxPlatform.runAndWait(() -> {
            var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f"));
            picker.setSelectedIndex(5);
            layOut(MobileOs.IOS, picker);
            picker.getItems().setAll("x", "y");
            assertEquals("y", picker.getSelectedItem());
        });
    }

    @Test
    public void selectsAtRest() throws Exception {
        var picker = FxPlatform.runAndWait(() -> new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f")));
        FxPlatform.showScene(() -> {
            var scene = new Scene(new StackPane(picker), 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 400);
        double middle = FxPlatform.runAndWait(() -> picker.getHeight() / 2);
        // a tap two rows down turns the wheel, the selection follows when it stops
        FxPlatform.runAndWait(() -> {
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 68));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 68));
            assertEquals(0, picker.getSelectedIndex(), "still turning");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> picker.getSelectedIndex() == 2));
    }

    private static void layOut(MobileOs platform, Node node) {
        var root = new StackPane(node);
        var scene = new Scene(root, 393, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
    }

    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double y) {
        var scene = node.localToScene(node.getLayoutBounds().getWidth() / 2, y);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}
