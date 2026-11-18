package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Gestures' double tap at the node's own point, the single tap that waits for it only beside one, a second finger
 * that makes a touch no tap, and the pinch of the fingers' middle and spread in the node's coordinates or of a trackpad
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class GesturesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void doubleTapInTheNodesCoordinates() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var points = new ArrayList<Point2D>();
            Gestures.area(pad).onDoubleTap(points::add);
            Touch.doubleTap(pad, 20, 30);
            assertEquals(1, points.size());
            assertEquals(20, points.getFirst().getX(), 1E-9);
            assertEquals(30, points.getFirst().getY(), 1E-9);
        });
    }

    @FxTest
    public void tapWaitsBesideADoubleTap() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            var doubleTaps = new AtomicInteger();
            Gestures.area(pad).onTap(taps::incrementAndGet).onDoubleTap(at -> doubleTaps.incrementAndGet());
            Touch.tap(pad);
            FxTester.advance(Gestures.DOUBLE_TAP.subtract(Duration.millis(50)));
            assertEquals(0, taps.get(), "waits for a second tap");
            FxTester.advance(Duration.millis(100));
            assertEquals(1, taps.get());

            Touch.doubleTap(pad);
            FxTester.advance(Gestures.DOUBLE_TAP.multiply(2));
            assertEquals(1, taps.get(), "no tap of its own");
            assertEquals(1, doubleTaps.get());
        });
    }

    @FxTest
    public void tapAloneRunsAtOnce() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            Gestures.area(pad).onTap(taps::incrementAndGet);
            Touch.tap(pad);
            assertEquals(1, taps.get());
        });
    }

    @FxTest
    public void doubleTapAloneWithinTheTime() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var doubleTaps = new AtomicInteger();
            Gestures.area(pad).onDoubleTap(at -> doubleTaps.incrementAndGet());
            Touch.tap(pad);
            FxTester.advance(Gestures.DOUBLE_TAP.add(Duration.millis(50)));
            Touch.tap(pad);
            assertEquals(0, doubleTaps.get(), "too late");
            Touch.tap(pad);
            assertEquals(1, doubleTaps.get());
        });
    }

    @FxTest
    public void secondFingerIsNoTap() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var taps = new AtomicInteger();
            Gestures.area(pad).onTap(taps::incrementAndGet);
            Touch.pinch(pad, 60, 60);
            assertEquals(0, taps.get());
        });
    }

    @FxTest
    public void secondFingerIsNoLongPress() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var longPresses = new AtomicInteger();
            Gestures.area(pad).onLongPress(longPresses::incrementAndGet);
            Touch.press(pad);
            secondFinger(pad);
            FxTester.advance(Gestures.LONG_PRESS.multiply(2));
            assertEquals(0, longPresses.get());
        });
    }

    @FxTest
    public void fingerOnAnotherNodeKeepsTheTap() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var other = new Region();
            other.setPrefSize(50, 50);
            other.relocate(0, 300);
            ((Pane) pad.getParent()).getChildren().add(other);
            var taps = new AtomicInteger();
            Gestures.area(pad).onTap(taps::incrementAndGet);
            Touch.press(pad);
            touches(1, finger(pad, 1, TouchPoint.State.STATIONARY, 150, 150),
                    finger(other, 2, TouchPoint.State.PRESSED, 25, 325));
            Touch.release(pad.getScene(), 150, 150);
            assertEquals(1, taps.get(), "as UIKit's, whose recognizers see only their view's touches");
        });
    }

    @FxTest
    public void fingerOnAnotherNodeIsNoPinch() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var other = new Region();
            other.setPrefSize(50, 50);
            other.relocate(0, 300);
            ((Pane) pad.getParent()).getChildren().add(other);
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.area(pad).onPinch(pinches::add);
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
        FxTester.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.area(pad).onPinch(pinches::add);
            Touch.pinch(pad, 50, 100);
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
        FxTester.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.area(pad).onPinch(pinches::add);
            Touch.pinch(pad.getScene(), new Point2D(150, 150), new Point2D(190, 130), 60, 60);
            assertEquals(20, pinches.stream().mapToDouble(Gestures.Pinch::getDeltaX).sum(), 1E-9, "half the scene's");
            assertEquals(-10, pinches.stream().mapToDouble(Gestures.Pinch::getDeltaY).sum(), 1E-9);
            assertEquals(70, pinches.getLast().getX(), 1E-9);
            assertEquals(40, pinches.getLast().getY(), 1E-9);
            assertTrue(pinches.stream().allMatch(pinch -> near(pinch.getZoomFactor(), 1)), "no spread");
        });
    }

    @FxTest
    public void fingerMoreOrLessStartsFromWhereTheyAre() {
        FxTester.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.area(pad).onPinch(pinches::add);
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
        FxTester.runAndWait(() -> {
            var pad = pad();
            var pinches = new ArrayList<Gestures.Pinch>();
            Gestures.area(pad).onPinch(pinches::add);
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
        FxTester.runAndWait(() -> {
            var pad = pad();
            Gestures.area(pad).onPinch(pinch -> {
            });
            Touch.press(pad);
            assertFalse(pad.getPseudoClassStates().contains(Gestures.ACTIVE));
        });
    }

    // 100 x 100 at (100, 100), twice the size around its middle
    private static Region pad() {
        var pad = new Region();
        pad.setPrefSize(100, 100);
        pad.relocate(100, 100);
        pad.setScaleX(2);
        pad.setScaleY(2);
        FxTester.layoutPulse(new Scene(new Pane(pad), 300, 400));
        return pad;
    }

    private static void secondFinger(Region pad) {
        touches(1, finger(pad, 1, TouchPoint.State.STATIONARY, 140, 150), finger(pad, 2, TouchPoint.State.PRESSED, 160, 150));
    }

    // one set as the scene fires it, an event per finger to its node with all of them, at the scene's points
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

    // a trackpad's at the scene's point
    private static ZoomEvent zoom(EventType<ZoomEvent> type, double factor, double sceneX, double sceneY) {
        return new ZoomEvent(type, sceneX, sceneY, sceneX, sceneY, false, false, false, false, false, false, factor, factor, null);
    }

    private static boolean near(double value, double expected) {
        return Math.abs(value - expected) < 1E-9;
    }

}
