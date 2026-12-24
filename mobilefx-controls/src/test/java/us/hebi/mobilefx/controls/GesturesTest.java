package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Taps, long presses, pinches, and pans of {@link Gestures}, with points in the coordinates of the node. A tap only
 * waits for a second one if there is a handler for double taps, and a second finger on the node cancels it. A pinch
 * comes from two or more fingers or from a trackpad. A pan starts when a finger moves past the touch slop, also inside
 * a scroller.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class GesturesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void doubleTapInTheNodesCoordinates() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var points = new ArrayList<Point2D>();
            Gestures.installUnstyled(pad).onDoubleTap(points::add);
            FakeTouch.doubleTap(pad, 20, 30);
            assertEquals(1, points.size());
            assertEquals(20, points.getFirst().getX(), 1E-9);
            assertEquals(30, points.getFirst().getY(), 1E-9);
        });
    }

    @FxTest
    public void longPressInTheNodesCoordinates() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var points = new ArrayList<Point2D>();
            Gestures.installUnstyled(pad).onLongPress(points::add);
            var at = pad.localToScene(20, 30);
            FakeTouch.press(pad.getScene(), at.getX(), at.getY());
            FxTestToolkit.advance(Gestures.LONG_PRESS.multiply(2));
            assertEquals(1, points.size());
            assertEquals(20, points.getFirst().getX(), 1E-9);
            assertEquals(30, points.getFirst().getY(), 1E-9);
        });
    }

    @FxTest
    public void tapWaitsBesideADoubleTap() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            var doubleTaps = new AtomicInteger();
            Gestures.installUnstyled(pad).onTap(taps::incrementAndGet).onDoubleTap(at -> doubleTaps.incrementAndGet());
            FakeTouch.tap(pad);
            FxTestToolkit.advance(Gestures.DOUBLE_TAP.subtract(Duration.millis(50)));
            assertEquals(0, taps.get(), "waits for a second tap");
            FxTestToolkit.advance(Duration.millis(100));
            assertEquals(1, taps.get());

            FakeTouch.doubleTap(pad);
            FxTestToolkit.advance(Gestures.DOUBLE_TAP.multiply(2));
            assertEquals(1, taps.get(), "no tap of its own");
            assertEquals(1, doubleTaps.get());
        });
    }

    @FxTest
    public void tapAloneRunsAtOnce() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            Gestures.installUnstyled(pad).onTap(taps::incrementAndGet);
            FakeTouch.tap(pad);
            assertEquals(1, taps.get());
        });
    }

    @FxTest
    public void doubleTapAloneWithinTheTime() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var doubleTaps = new AtomicInteger();
            Gestures.installUnstyled(pad).onDoubleTap(at -> doubleTaps.incrementAndGet());
            FakeTouch.tap(pad);
            FxTestToolkit.advance(Gestures.DOUBLE_TAP.add(Duration.millis(50)));
            FakeTouch.tap(pad);
            assertEquals(0, doubleTaps.get(), "too late");
            FakeTouch.tap(pad);
            assertEquals(1, doubleTaps.get());
        });
    }

    @FxTest
    public void secondFingerIsNoTap() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            Gestures.installUnstyled(pad).onTap(taps::incrementAndGet);
            FakeTouch.pinch(pad, 60, 60);
            assertEquals(0, taps.get());
        });
    }

    @FxTest
    public void secondFingerIsNoLongPress() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var longPresses = new AtomicInteger();
            Gestures.installUnstyled(pad).onLongPress(at -> longPresses.incrementAndGet());
            FakeTouch.press(pad);
            secondFinger(pad);
            FxTestToolkit.advance(Gestures.LONG_PRESS.multiply(2));
            assertEquals(0, longPresses.get());
        });
    }

    @FxTest
    public void fingerOnAnotherNodeKeepsTheTap() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var other = new Region();
            other.setPrefSize(50, 50);
            other.relocate(0, 300);
            ((Pane) pad.getParent()).getChildren().add(other);
            var taps = new AtomicInteger();
            Gestures.installUnstyled(pad).onTap(taps::incrementAndGet);
            FakeTouch.press(pad);
            touches(1, finger(pad, 1, TouchPoint.State.STATIONARY, 150, 150),
                    finger(other, 2, TouchPoint.State.PRESSED, 25, 325));
            FakeTouch.release(pad.getScene(), 150, 150);
            assertEquals(1, taps.get(), "as UIKit's, whose recognizers see only their view's touches");
        });
    }

    @FxTest
    public void fingerOnAnotherNodeIsNoPinch() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var other = new Region();
            other.setPrefSize(50, 50);
            other.relocate(0, 300);
            ((Pane) pad.getParent()).getChildren().add(other);
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.installUnstyled(pad).onPinch(pinches::add);
            touches(1, finger(pad, 1, TouchPoint.State.PRESSED, 130, 150), finger(other, 2, TouchPoint.State.PRESSED, 25, 325));
            assertEquals(List.of(), pinches);
            touches(2, finger(pad, 1, TouchPoint.State.STATIONARY, 130, 150),
                    finger(other, 2, TouchPoint.State.STATIONARY, 25, 325), finger(pad, 3, TouchPoint.State.PRESSED, 170, 150));
            assertEquals(1, pinches.size());
            assertTrue(pinches.getFirst().isStart());
            assertEquals(50, pinches.getFirst().getX(), 1E-9, "the pad's two fingers' middle");
            assertEquals(50, pinches.getFirst().getY(), 1E-9);
            touches(3, finger(pad, 1, TouchPoint.State.MOVED, 110, 150),
                    finger(other, 2, TouchPoint.State.STATIONARY, 25, 325), finger(pad, 3, TouchPoint.State.MOVED, 190, 150));
            assertEquals(2, pinches.getLast().getZoomFactor(), 1E-9, "their spread only");
        });
    }

    @FxTest
    public void pinchSpreadsAroundTheMiddle() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.installUnstyled(pad).onPinch(pinches::add);
            FakeTouch.pinch(pad, 50, 100);
            assertTrue(pinches.getFirst().isStart());
            assertTrue(pinches.getLast().isEnd());
            assertTrue(pinches.subList(1, pinches.size() - 1).stream().noneMatch(pinch -> pinch.isStart() || pinch.isEnd()));
            assertEquals(2, pinches.stream().mapToDouble(Gestures.Pinch::getZoomFactor).reduce(1, (a, b) -> a * b), 1E-9,
                    "the touches' spread, not the zoom events as well");
            assertTrue(pinches.stream().allMatch(pinch -> near(pinch.getX(), 50) && near(pinch.getY(), 50)
                    && pinch.getDeltaX() == 0 && pinch.getDeltaY() == 0), "around the middle: " + pinches);
        });
    }

    @FxTest
    public void pinchMovesTheMiddle() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.installUnstyled(pad).onPinch(pinches::add);
            FakeTouch.pinch(pad.getScene(), new Point2D(150, 150), new Point2D(190, 130), 60, 60);
            assertEquals(20, pinches.stream().mapToDouble(Gestures.Pinch::getDeltaX).sum(), 1E-9, "half the scene's");
            assertEquals(-10, pinches.stream().mapToDouble(Gestures.Pinch::getDeltaY).sum(), 1E-9);
            assertEquals(70, pinches.getLast().getX(), 1E-9);
            assertEquals(40, pinches.getLast().getY(), 1E-9);
            assertTrue(pinches.stream().allMatch(pinch -> near(pinch.getZoomFactor(), 1)), "no spread");
        });
    }

    @FxTest
    public void fingerMoreOrLessStartsFromWhereTheyAre() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.installUnstyled(pad).onPinch(pinches::add);
            touches(1, finger(pad, 1, TouchPoint.State.PRESSED, 130, 150), finger(pad, 2, TouchPoint.State.PRESSED, 170, 150));
            touches(2, finger(pad, 1, TouchPoint.State.STATIONARY, 130, 150),
                    finger(pad, 2, TouchPoint.State.STATIONARY, 170, 150), finger(pad, 3, TouchPoint.State.PRESSED, 150, 210));
            assertEquals(1, pinches.size(), "no step to the three fingers' middle");
            touches(3, finger(pad, 1, TouchPoint.State.MOVED, 140, 150), finger(pad, 2, TouchPoint.State.MOVED, 180, 150),
                    finger(pad, 3, TouchPoint.State.MOVED, 160, 210));
            touches(4, finger(pad, 1, TouchPoint.State.STATIONARY, 140, 150),
                    finger(pad, 2, TouchPoint.State.STATIONARY, 180, 150), finger(pad, 3, TouchPoint.State.RELEASED, 160, 210));
            touches(5, finger(pad, 1, TouchPoint.State.MOVED, 120, 150), finger(pad, 2, TouchPoint.State.MOVED, 200, 150));
            touches(6, finger(pad, 1, TouchPoint.State.RELEASED, 120, 150), finger(pad, 2, TouchPoint.State.RELEASED, 200, 150));
            assertEquals(4, pinches.size(), "start, a step of three, one of two and the end: " + pinches);
            assertEquals(5, pinches.get(1).getDeltaX(), 1E-9);
            assertEquals(1, pinches.get(1).getZoomFactor(), 1E-9);
            assertEquals(0, pinches.get(2).getDeltaX(), 1E-9, "from the two fingers' middle");
            assertEquals(2, pinches.get(2).getZoomFactor(), 1E-9);
            assertTrue(pinches.get(3).isEnd());
        });
    }

    @FxTest
    public void trackpadZoomIsAPinch() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.installUnstyled(pad).onPinch(pinches::add);
            var passed = new ArrayList<ZoomEvent>();
            pad.getParent().addEventHandler(ZoomEvent.ANY, passed::add);
            Event.fireEvent(pad, zoom(ZoomEvent.ZOOM_STARTED, 1, 150, 150));
            Event.fireEvent(pad, zoom(ZoomEvent.ZOOM, 1.5, 170, 150));
            Event.fireEvent(pad, zoom(ZoomEvent.ZOOM_FINISHED, 1, 170, 150));
            assertEquals(3, pinches.size());
            assertTrue(pinches.get(0).isStart());
            assertEquals(1.5, pinches.get(1).getZoomFactor(), 1E-9);
            assertEquals(10, pinches.get(1).getDeltaX(), 1E-9);
            assertEquals(60, pinches.get(1).getX(), 1E-9);
            assertTrue(pinches.get(2).isEnd());
            assertEquals(List.of(), passed, "not on to the parent");
        });
    }

    @FxTest
    public void pinchAloneHasNoPress() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            Gestures.installUnstyled(pad).onPinch(pinch -> {
            });
            FakeTouch.press(pad);
            assertFalse(pad.getPseudoClassStates().contains(Gestures.ACTIVE));
        });
    }

    @FxTest
    public void dragWithinTheSlopIsATap() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            var pans = new ArrayList<Gestures.Pan>();
            Gestures.installUnstyled(pad).onTap(taps::incrementAndGet).onPan(pans::add);
            FakeTouch.press(pad.getScene(), 150, 150);
            FakeTouch.moveTo(pad.getScene(), 155, 150);
            FakeTouch.release(pad.getScene(), 155, 150);
            assertEquals(1, taps.get());
            assertEquals(List.of(), pans);
        });
    }

    @FxTest
    public void panStepsInTheNodesCoordinates() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            var pans = new ArrayList<Gestures.Pan>();
            Gestures.installUnstyled(pad).onTap(taps::incrementAndGet).onPan(pans::add);
            var scene = pad.getScene();
            FakeTouch.press(scene, 150, 150);
            FakeTouch.moveTo(scene, 160, 150);
            FakeTouch.moveTo(scene, 170, 140);
            FakeTouch.release(scene, 170, 140);
            assertEquals(3, pans.size(), pans.toString());
            var start = pans.get(0);
            assertTrue(start.isStart() && !start.isEnd());
            assertEquals(55, start.getX(), 1E-9);
            assertEquals(50, start.getY(), 1E-9);
            assertEquals(5, start.getDeltaX(), 1E-9, "from the press, half the scene's");
            assertEquals(0, start.getDeltaY(), 1E-9);
            var step = pans.get(1);
            assertFalse(step.isStart() || step.isEnd());
            assertEquals(5, step.getDeltaX(), 1E-9);
            assertEquals(-5, step.getDeltaY(), 1E-9);
            assertEquals(60, step.getX(), 1E-9);
            assertEquals(45, step.getY(), 1E-9);
            assertTrue(pans.get(2).isEnd());
            assertEquals(0, pans.get(2).getDeltaX(), 1E-9);
            assertEquals(0, taps.get());
        });
    }

    @FxTest
    public void longPressThatFiredIsNoPan() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var longPresses = new AtomicInteger();
            var pans = new ArrayList<Gestures.Pan>();
            Gestures.installUnstyled(pad).onLongPress(at -> longPresses.incrementAndGet()).onPan(pans::add);
            FakeTouch.press(pad.getScene(), 150, 150);
            FxTestToolkit.advance(Gestures.LONG_PRESS.multiply(2));
            FakeTouch.moveTo(pad.getScene(), 190, 150);
            FakeTouch.release(pad.getScene(), 190, 150);
            assertEquals(1, longPresses.get());
            assertEquals(List.of(), pans);
        });
    }

    @FxTest
    public void pinchTakesOverThePan() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var pans = new ArrayList<Gestures.Pan>();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.installUnstyled(pad).onPan(pans::add).onPinch(pinches::add);
            var scene = pad.getScene();
            FakeTouch.press(scene, 140, 150);
            FakeTouch.moveTo(scene, 120, 150);
            touches(1, finger(pad, 1, TouchPoint.State.STATIONARY, 120, 150), finger(pad, 2, TouchPoint.State.PRESSED, 160, 150));
            assertEquals(2, pans.size(), pans.toString());
            assertTrue(pans.getLast().isEnd());
            assertEquals(35, pans.getLast().getX(), 1E-9);
            assertEquals(1, pinches.size());
            touches(2, finger(pad, 1, TouchPoint.State.STATIONARY, 120, 150), finger(pad, 2, TouchPoint.State.RELEASED, 160, 150));
            FakeTouch.moveTo(scene, 100, 150);
            FakeTouch.release(scene, 100, 150);
            assertEquals(2, pans.size(), "not again with one finger left: " + pans);
        });
    }

    @FxTest
    public void panWithoutPinchFollowsTheFirstFinger() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var pans = new ArrayList<Gestures.Pan>();
            Gestures.installUnstyled(pad).onPan(pans::add);
            var scene = pad.getScene();
            FakeTouch.press(scene, 140, 150);
            FakeTouch.moveTo(scene, 120, 150);
            touches(1, finger(pad, 1, TouchPoint.State.STATIONARY, 120, 150), finger(pad, 2, TouchPoint.State.PRESSED, 160, 150));
            FakeTouch.moveTo(scene, 110, 150);
            touches(2, finger(pad, 1, TouchPoint.State.STATIONARY, 110, 150), finger(pad, 2, TouchPoint.State.RELEASED, 160, 150));
            FakeTouch.moveTo(scene, 100, 150);
            FakeTouch.release(scene, 100, 150);
            assertEquals(4, pans.size(), pans.toString());
            assertFalse(pans.get(2).isEnd(), "as Compose's detectDragGestures: " + pans);
            assertEquals(-20, pans.stream().mapToDouble(Gestures.Pan::getDeltaX).sum(), 1E-9, "the first finger's 40 px on a pad scaled by 2");
            assertTrue(pans.getLast().isEnd());
        });
    }

    @FxTest
    public void secondFingerInTheSlopStillPans() {
        FxTestToolkit.runAndWait(() -> {
            var pad = pad();
            var pans = new ArrayList<Gestures.Pan>();
            var taps = new AtomicInteger();
            Gestures.installUnstyled(pad).onTap(taps::incrementAndGet).onPan(pans::add);
            var scene = pad.getScene();
            FakeTouch.press(scene, 140, 150);
            secondFinger(pad);
            FakeTouch.moveTo(scene, 110, 150);
            FakeTouch.release(scene, 110, 150);
            assertEquals(2, pans.size(), pans.toString());
            assertEquals(0, taps.get());
        });
    }

    @FxTest
    public void panInAScrollerKeepsTheDrag() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var plot = new Region();
                plot.setPrefSize(300, 200);
                var rows = new Region();
                rows.setPrefSize(300, 2000);
                var scroll = new ScrollPane(new VBox(plot, rows));
                scroll.setPrefSize(300, 400);
                var scene = new Scene(new VBox(scroll), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                FxTestToolkit.runLayoutPulse(scene);
                var pans = new ArrayList<Gestures.Pan>();
                Gestures.installUnstyled(plot).onPan(pans::add);

                swipeUp(scene, 150, 180);
                assertEquals(0, scroll.getVvalue(), platform + " scrolled");
                assertEquals(-80, pans.stream().mapToDouble(Gestures.Pan::getDeltaY).sum(), 1E-9, platform + " " + pans);
                assertTrue(pans.getLast().isEnd());

                swipeUp(scene, 150, 380);
                assertTrue(scroll.getVvalue() > 0, platform + " the rows below scroll");
            }
        });
    }

    // moves a finger up by 80 px in steps of 10, starting at a point in the scene
    private static void swipeUp(Scene scene, double x, double y) {
        FakeTouch.press(scene, x, y);
        for (int dy = 10; dy <= 80; dy += 10) {
            FakeTouch.moveTo(scene, x, y - dy);
        }
        FakeTouch.release(scene, x, y - 80);
    }

    // 100 x 100 at (100, 100), scaled by 2 around the middle
    private static Region pad() {
        var pad = new Region();
        pad.setPrefSize(100, 100);
        pad.relocate(100, 100);
        pad.setScaleX(2);
        pad.setScaleY(2);
        FxTestToolkit.runLayoutPulse(new Scene(new Pane(pad), 300, 400));
        return pad;
    }

    private static void secondFinger(Region pad) {
        touches(1, finger(pad, 1, TouchPoint.State.STATIONARY, 140, 150), finger(pad, 2, TouchPoint.State.PRESSED, 160, 150));
    }

    // Fires one set of touch events like a scene does. The node under each finger gets an event that lists all fingers.
    private static void touches(int set, TouchPoint... fingers) {
        for (TouchPoint finger : fingers) {
            var type = switch (finger.getState()) {
                case PRESSED -> TouchEvent.TOUCH_PRESSED;
                case MOVED -> TouchEvent.TOUCH_MOVED;
                case STATIONARY -> TouchEvent.TOUCH_STATIONARY;
                case RELEASED -> TouchEvent.TOUCH_RELEASED;
            };
            Event.fireEvent(finger.getTarget(), new TouchEvent(type, finger, List.of(fingers), set, false, false, false, false));
        }
    }

    private static TouchPoint finger(Node node, int id, TouchPoint.State state, double sceneX, double sceneY) {
        return new TouchPoint(id, state, sceneX, sceneY, sceneX, sceneY, node, null);
    }

    // a zoom event from a trackpad
    private static ZoomEvent zoom(EventType<ZoomEvent> type, double factor, double sceneX, double sceneY) {
        return new ZoomEvent(type, sceneX, sceneY, sceneX, sceneY, false, false, false, false, false, false, factor, factor, null);
    }

    private static boolean near(double value, double expected) {
        return Math.abs(value - expected) < 1E-9;
    }

}
