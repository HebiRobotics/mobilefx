package us.hebi.mobilefx.testing;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The scene picks the target as for a finger, and a tap on a covered node fails
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class TouchTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void tapFiresAButton() {
        FxTester.runAndWait(() -> {
            var fired = new AtomicInteger();
            var button = new Button("Save");
            button.setOnAction(event -> fired.incrementAndGet());
            scene(new StackPane(button));
            Touch.tap(button);
            assertEquals(1, fired.get());
        });
    }

    // e.g. a swipe action's Delete under the row
    @FxTest
    public void tapOnACoveredNodeFails() {
        FxTester.runAndWait(() -> {
            var fired = new AtomicInteger();
            var button = new Button("Delete");
            button.setOnAction(event -> fired.incrementAndGet());
            var cover = new Region();
            cover.setMaxSize(200, 200);
            var scene = scene(new StackPane(button, cover));
            var error = assertThrows(IllegalStateException.class, () -> Touch.tap(button));
            assertEquals(button + " would not receive the tap, " + cover + " would", error.getMessage());
            assertThrows(IllegalStateException.class, () -> Touch.press(button));
            assertEquals(0, fired.get(), "nothing sent");

            var center = button.localToScene(button.getLayoutBounds()).getCenterX();
            assertSame(cover, Touch.tap(scene, center, 200), "unchecked at a point");
            assertNull(Touch.tap(scene, -10, -10), "outside the scene");
        });
    }

    // the drags and the release go to the node the finger went down on, also once it left it
    @FxTest
    public void dragStaysWithThePress() {
        FxTester.runAndWait(() -> {
            var top = new Region();
            top.setPrefSize(300, 100);
            var below = new Region();
            below.setPrefSize(300, 100);
            var scene = scene(new VBox(top, below));
            var events = new ArrayList<String>();
            for (Node node : List.of(top, below)) {
                node.addEventHandler(MouseEvent.ANY, event -> {
                    if (!event.getEventType().getName().contains("ENTERED") && !event.getEventType().getName().contains("EXITED")) {
                        events.add((node == top ? "top " : "below ") + event.getEventType() + " " + event.isSynthesized());
                    }
                });
            }
            Touch.press(top);
            Touch.drag(scene, 150, 150);
            Touch.release(scene, 150, 150);
            assertEquals(List.of("top MOUSE_PRESSED true", "top MOUSE_DRAGGED true", "top DRAG_DETECTED true",
                    "top MOUSE_RELEASED true"), events, "with the scene's drag detection");
        });
    }

    @Test
    public void onlyOnTheFxThread() {
        var button = new Button("Save");
        FxTester.runAndWait(() -> scene(new StackPane(button)));
        assertThrows(IllegalStateException.class, () -> Touch.tap(button));
    }

    private static Scene scene(Region root) {
        var scene = new Scene(root, 300, 400);
        root.applyCss();
        root.layout();
        return scene;
    }

}
