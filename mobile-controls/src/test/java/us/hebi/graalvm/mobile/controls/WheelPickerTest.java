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
        FxPlatform.runAndWait(() -> {
            var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f"));
            layOut(MobileOs.IOS, picker);
            double middle = picker.getHeight() / 2;
            // two rows up, held still before letting go
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 34));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 68));
            sleep(150);
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 68));
            assertEquals(2, picker.getSelectedIndex());
            // the row below the middle
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 34));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 34));
            assertEquals(3, picker.getSelectedIndex());
            // past the end stops at the last row
            picker.setSelectedIndex(5);
            assertEquals("f", picker.getSelectedItem());
        });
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

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
