package us.hebi.mobilefx.testing;

import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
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

    // e.g. a menu row's label
    @FxTest
    public void tapOnAMouseTransparentNodeGoesToItsParent() {
        FxTester.runAndWait(() -> {
            var clicked = new AtomicInteger();
            var label = new Label("Reset");
            label.setMouseTransparent(true);
            var row = new StackPane(label);
            row.setMaxSize(200, 40);
            row.setOnMouseClicked(event -> clicked.incrementAndGet());
            var cover = new Region();
            scene(new StackPane(row, cover));
            cover.setMouseTransparent(true);
            Touch.tap(label);
            assertEquals(1, clicked.get());

            cover.setMouseTransparent(false);
            var error = assertThrows(IllegalStateException.class, () -> Touch.tap(label));
            assertEquals(label + " would not receive the tap, " + cover + " would", error.getMessage());
            assertEquals(1, clicked.get(), "nothing sent");
        });
    }

    // e.g. a viewer's hidden chrome over its photo
    @FxTest
    public void tapInsideAMouseTransparentParentFails() {
        FxTester.runAndWait(() -> {
            var fired = new AtomicInteger();
            var button = new Button("Close");
            button.setOnAction(event -> fired.incrementAndGet());
            var bar = new StackPane(button);
            bar.setMouseTransparent(true);
            var photo = new Region();
            scene(new StackPane(photo, bar));
            var error = assertThrows(IllegalStateException.class, () -> Touch.tap(button));
            assertEquals(button + " would not receive the tap, " + photo + " would", error.getMessage());
            assertEquals(0, fired.get(), "nothing sent");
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

    // e.g. a spot in a diagram, checked as a tap on the node
    @FxTest
    public void tapAtAPointInTheNode() {
        FxTester.runAndWait(() -> {
            var left = new Region();
            left.setPrefSize(100, 100);
            var right = new Region();
            right.setPrefSize(100, 100);
            var row = new HBox(left, right);
            var cover = new Region();
            cover.setMaxSize(100, 100);
            StackPane.setAlignment(cover, Pos.TOP_LEFT);
            scene(new StackPane(row, cover));
            var at = new ArrayList<Point2D>();
            row.setOnMousePressed(event -> at.add(new Point2D(event.getX(), event.getY())));
            Touch.tap(row, 150, 50);
            assertEquals(List.of(new Point2D(150, 50)), at);
            var error = assertThrows(IllegalStateException.class, () -> Touch.tap(row, 50, 50));
            assertEquals(row + " would not receive the tap, " + cover + " would", error.getMessage());
        });
    }

    // e.g. a form's Save below the fold
    @FxTest
    public void revealAndTapScrollsToTheNode() {
        FxTester.runAndWait(() -> {
            var fired = new AtomicInteger();
            var spacer = new Region();
            spacer.setPrefHeight(300);
            var button = new Button("Save");
            button.setOnAction(event -> fired.incrementAndGet());
            var scroll = new ScrollPane(new VBox(spacer, button));
            scroll.setPrefHeight(100);
            scene(new VBox(scroll));
            assertThrows(IllegalStateException.class, () -> Touch.tap(button));
            Touch.revealAndTap(button);
            assertEquals(1, fired.get());
            assertTrue(scroll.getVvalue() > 0);

            Touch.revealAndTap(button);
            assertEquals(2, fired.get(), "already showing");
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
