package us.hebi.mobilefx.testing;

import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SubScene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.FingerScroller;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Scrolling;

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
public class FakeTouchTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void tapFiresAButton() {
        FxTestToolkit.runAndWait(() -> {
            var fired = new AtomicInteger();
            var button = new Button("Save");
            button.setOnAction(event -> fired.incrementAndGet());
            scene(new StackPane(button));
            FakeTouch.tap(button);
            assertEquals(1, fired.get());
        });
    }

    @FxTest
    public void typeAppendsToTheCaret() {
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField("x");
            scene(new StackPane(field));
            var emoji = new String(Character.toChars(0x1F600));
            field.requestFocus();
            field.positionCaret(1);
            FakeTouch.type(field, "ab" + emoji);
            assertEquals("xab" + emoji, field.getText());
        });
    }

    @FxTest
    public void typeFocusesTheNode() {
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField();
            var scene = scene(new StackPane(field));
            FakeTouch.type(field, "a");
            assertSame(field, scene.getFocusOwner());
        });
    }

    // e.g. the zoom of a photo viewer, whose handler sees the second click
    @FxTest
    public void doubleTapCountsTwoClicks() {
        FxTestToolkit.runAndWait(() -> {
            var counts = new ArrayList<Integer>();
            var photo = new Region();
            photo.setMaxSize(200, 200);
            photo.setOnMouseClicked(event -> counts.add(event.getClickCount()));
            scene(new StackPane(photo));
            FakeTouch.doubleTap(photo);
            FakeTouch.doubleTap(photo, 10, 10);
            assertEquals(List.of(1, 2, 1, 2), counts);
        });
    }

    // e.g. the Delete button of a swipe action under the row
    @FxTest
    public void tapOnACoveredNodeFails() {
        FxTestToolkit.runAndWait(() -> {
            var fired = new AtomicInteger();
            var button = new Button("Delete");
            button.setOnAction(event -> fired.incrementAndGet());
            var cover = new Region();
            cover.setMaxSize(200, 200);
            var scene = scene(new StackPane(button, cover));
            var error = assertThrows(IllegalStateException.class, () -> FakeTouch.tap(button));
            assertEquals(button + " would not receive the tap, " + cover + " would", error.getMessage());
            assertThrows(IllegalStateException.class, () -> FakeTouch.press(button));
            assertEquals(0, fired.get(), "nothing sent");

            var center = Nodes.getSceneBounds(button).getCenterX();
            assertSame(cover, FakeTouch.tap(scene, center, 200), "unchecked at a point");
            assertNull(FakeTouch.tap(scene, -10, -10), "outside the scene");
        });
    }

    // e.g. the label of a menu row
    @FxTest
    public void tapOnAMouseTransparentNodeGoesToItsParent() {
        FxTestToolkit.runAndWait(() -> {
            var clicked = new AtomicInteger();
            var label = new Label("Reset");
            label.setMouseTransparent(true);
            var row = new StackPane(label);
            row.setMaxSize(200, 40);
            row.setOnMouseClicked(event -> clicked.incrementAndGet());
            var cover = new Region();
            scene(new StackPane(row, cover));
            cover.setMouseTransparent(true);
            FakeTouch.tap(label);
            assertEquals(1, clicked.get());

            cover.setMouseTransparent(false);
            var error = assertThrows(IllegalStateException.class, () -> FakeTouch.tap(label));
            assertEquals(label + " would not receive the tap, " + cover + " would", error.getMessage());
            assertEquals(1, clicked.get(), "nothing sent");
        });
    }

    // e.g. the hidden chrome of a viewer over the photo
    @FxTest
    public void tapInsideAMouseTransparentParentFails() {
        FxTestToolkit.runAndWait(() -> {
            var fired = new AtomicInteger();
            var button = new Button("Close");
            button.setOnAction(event -> fired.incrementAndGet());
            var bar = new StackPane(button);
            bar.setMouseTransparent(true);
            var photo = new Region();
            scene(new StackPane(photo, bar));
            var error = assertThrows(IllegalStateException.class, () -> FakeTouch.tap(button));
            assertEquals(button + " would not receive the tap, " + photo + " would", error.getMessage());
            assertEquals(0, fired.get(), "nothing sent");
        });
    }

    // the drags and the release go to the node under the press, even after the finger left the node
    @FxTest
    public void dragStaysWithThePress() {
        FxTestToolkit.runAndWait(() -> {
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
            FakeTouch.press(top);
            FakeTouch.moveTo(scene, 150, 150);
            FakeTouch.release(scene, 150, 150);
            assertEquals(List.of("top MOUSE_PRESSED true", "top MOUSE_DRAGGED true", "top DRAG_DETECTED true",
                    "top MOUSE_RELEASED true"), events, "with the scene's drag detection");
        });
    }

    // e.g. a spot in a diagram, checked as a tap on the node
    @FxTest
    public void tapAtAPointInTheNode() {
        FxTestToolkit.runAndWait(() -> {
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
            FakeTouch.tap(row, 150, 50);
            assertEquals(List.of(new Point2D(150, 50)), at);
            var error = assertThrows(IllegalStateException.class, () -> FakeTouch.tap(row, 50, 50));
            assertEquals(row + " would not receive the tap, " + cover + " would", error.getMessage());
        });
    }

    // e.g. the Save button of a form below the visible part
    @FxTest
    public void revealAndTapScrollsToTheNode() {
        FxTestToolkit.runAndWait(() -> {
            var fired = new AtomicInteger();
            var spacer = new Region();
            spacer.setPrefHeight(300);
            var button = new Button("Save");
            button.setOnAction(event -> fired.incrementAndGet());
            var scroll = new ScrollPane(new VBox(spacer, button));
            scroll.setPrefHeight(100);
            scene(new VBox(scroll));
            assertThrows(IllegalStateException.class, () -> FakeTouch.tap(button));
            FakeTouch.revealAndTap(button);
            assertEquals(1, fired.get());
            assertTrue(scroll.getVvalue() > 0);

            FakeTouch.revealAndTap(button);
            assertEquals(2, fired.get(), "already showing");
        });
    }

    // e.g. a button in a row that came with the data
    @FxTest
    public void tapLaysOutANodeAddedSinceThePulse() {
        FxTestToolkit.runAndWait(() -> {
            var fired = new AtomicInteger();
            var rows = new VBox(new Label("Title"));
            scene(rows);
            var button = new Button("Save");
            button.setOnAction(event -> fired.incrementAndGet());
            rows.getChildren().add(button);
            FakeTouch.tap(button);
            assertEquals(1, fired.get());
        });
    }

    // e.g. the popup of a menu, which moves out from under a bar that covered it
    @FxTest
    public void tapHitsANodePlacedByAPostLayoutListener() {
        FxTestToolkit.runAndWait(() -> {
            var fired = new AtomicInteger();
            var button = new Button("Open");
            button.setOnAction(event -> fired.incrementAndGet());
            var bar = new Region();
            bar.setPrefSize(300, 100);
            var scene = scene(new Pane(button, bar));
            scene.addPostLayoutPulseListener(() -> button.relocate(100, 200));
            FakeTouch.tap(button);
            assertEquals(1, fired.get());
        });
    }

    // e.g. the overlay of a 3D view, at the point of the button in the sub scene
    @FxTest
    public void tapHitsANodeInsideASubScene() {
        FxTestToolkit.runAndWait(() -> {
            var fired = new AtomicInteger();
            var at = new ArrayList<Point2D>();
            var button = new Button("Save");
            button.setOnAction(event -> fired.incrementAndGet());
            button.setOnMousePressed(event -> at.add(new Point2D(event.getX(), event.getY())));
            var view = new SubScene(new StackPane(button), 200, 100);
            view.relocate(50, 150);
            scene(new Pane(view));
            FakeTouch.tap(button);
            assertEquals(1, fired.get());
            var bounds = button.getLayoutBounds();
            assertEquals(List.of(new Point2D(bounds.getCenterX(), bounds.getCenterY())), at);
        });
    }

    // as from glass and the zoom recognizer of JavaFX: the touches, the mouse events of the first finger, and the zoom
    // from start to end
    @FxTest
    public void pinchSendsTouchesMouseAndZoom() {
        FxTestToolkit.runAndWait(() -> {
            var pad = new Region();
            pad.setPrefSize(300, 400);
            scene(new StackPane(pad));
            var touches = new ArrayList<String>();
            var mouse = new ArrayList<String>();
            var zooms = new ArrayList<ZoomEvent>();
            pad.addEventHandler(TouchEvent.ANY, event -> touches.add(event.getEventType() + " " + event.getTouchCount()));
            pad.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> mouse.add("pressed " + event.getX()));
            pad.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> mouse.add("released " + event.getX()));
            pad.addEventHandler(ZoomEvent.ANY, zooms::add);
            FakeTouch.pinch(pad, 100, 200);

            assertEquals(List.of("TOUCH_PRESSED 1", "TOUCH_STATIONARY 2", "TOUCH_PRESSED 2"), touches.subList(0, 3));
            assertEquals(List.of("TOUCH_STATIONARY 2", "TOUCH_RELEASED 2", "TOUCH_RELEASED 1"), touches.subList(touches.size() - 3, touches.size()));
            assertEquals(List.of("pressed 100.0", "released 50.0"), mouse, "the first finger");
            assertEquals(ZoomEvent.ZOOM_STARTED, zooms.getFirst().getEventType());
            assertEquals(ZoomEvent.ZOOM_FINISHED, zooms.getLast().getEventType());
            assertTrue(zooms.subList(1, zooms.size() - 1).stream().allMatch(zoom -> zoom.getEventType() == ZoomEvent.ZOOM));
            assertEquals(2, zooms.getLast().getTotalZoomFactor(), 1E-9);
            assertEquals(2, zooms.stream().mapToDouble(ZoomEvent::getZoomFactor).reduce(1, (a, b) -> a * b), 1E-9);
            assertTrue(zooms.stream().allMatch(zoom -> zoom.getX() == 150 && zoom.getY() == 200 && zoom.isDirect()), "around the middle");
        });
    }

    @FxTest
    public void swipeUpScrolls() {
        FxTestToolkit.runAndWait(() -> {
            var scroll = scrollPane();
            FakeTouch.swipe(scroll, 0, -200, Duration.seconds(1));
            double offset = Scrolling.getVerticalOffset(scroll);
            assertTrue(offset > 200 - 2 * Gestures.TOUCH_SLOP && offset <= 200, "under the finger from where it left the slop: " + offset);
        });
    }

    @FxTest
    public void fastSwipeFlings() {
        FxTestToolkit.runAndWait(() -> {
            var scroll = scrollPane();
            FakeTouch.swipe(scroll.getScene(), new Point2D(150, 300), new Point2D(150, 100), Duration.millis(100));
            double released = Scrolling.getVerticalOffset(scroll);
            FxTestToolkit.advance(Duration.millis(100));
            assertTrue(Scrolling.getVerticalOffset(scroll) > released + 100, "flung on from " + released + " to " + Scrolling.getVerticalOffset(scroll));
        });
    }

    @FxTest
    public void slowSwipeStays() {
        FxTestToolkit.runAndWait(() -> {
            var scroll = scrollPane();
            FakeTouch.swipe(scroll.getScene(), new Point2D(150, 300), new Point2D(150, 200), Duration.seconds(4));
            double released = Scrolling.getVerticalOffset(scroll);
            assertTrue(released > 0, "scrolled under the finger");
            FxTestToolkit.advance(Duration.millis(500));
            assertEquals(released, Scrolling.getVerticalOffset(scroll), 0);
        });
    }

    @Test
    public void swipeOnlyInAFxTest() {
        var scroll = FxTestToolkit.runAndWait(FakeTouchTest::scrollPane);
        var error = assertThrows(IllegalStateException.class, () -> FakeTouch.swipe(scroll, 0, -200, Duration.seconds(1)));
        assertEquals("this method only works in a @FxTest, because it steps the time", error.getMessage());
    }

    @Test
    public void onlyOnTheFxThread() {
        var button = new Button("Save");
        FxTestToolkit.runAndWait(() -> scene(new StackPane(button)));
        assertThrows(IllegalStateException.class, () -> FakeTouch.tap(button));
    }

    // a page of rows in Android's scroller
    private static ScrollPane scrollPane() {
        var rows = new Region();
        rows.setMinHeight(20000);
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        var scene = new Scene(scroll, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
        scene.getPreferences().setReducedMotion(false);
        FingerScroller.install(scroll);
        // the first pass creates the skins
        FxTestToolkit.runLayoutPulse(scene);
        FxTestToolkit.runLayoutPulse(scene);
        return scroll;
    }

    private static Scene scene(Region root) {
        var scene = new Scene(root, 300, 400);
        root.applyCss();
        root.layout();
        return scene;
    }

}
