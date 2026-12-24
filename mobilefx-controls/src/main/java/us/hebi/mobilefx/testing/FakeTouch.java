package us.hebi.mobilefx.testing;

import com.sun.javafx.scene.NodeHelper;
import com.sun.javafx.tk.TKSceneListener;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.Scrolling;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * A finger on the scene. The mouse events JavaFX makes of a touch go in where glass hands them over. So the scene
 * picks the node at the point and keeps the press's target for the drags and the release, as for a real touch. A
 * touch on a node lays out its scene first, as the pulse before it would. It checks that the node would get it, or
 * for a mouse transparent node the parent that takes it. FX thread only.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class FakeTouch {

    /**
     * Taps the node's center
     *
     * @throws IllegalStateException if another node on top would get the tap
     */
    public static void tap(Node node) {
        var at = toCheckedSceneCenter(node);
        tap(node.getScene(), at.getX(), at.getY());
    }

    /**
     * Taps the point in the node's own coordinates, such as a spot in a diagram
     *
     * @throws IllegalStateException if another node on top would get the tap
     */
    public static void tap(Node node, double x, double y) {
        layOut(node);
        var at = toCheckedScenePoint(node, x, y);
        tap(node.getScene(), at.getX(), at.getY());
    }

    /**
     * Taps the node's center twice, the second tap with a click count of 2 as glass sends it
     *
     * @throws IllegalStateException if another node on top would get the taps
     */
    public static void doubleTap(Node node) {
        var at = toCheckedSceneCenter(node);
        doubleTap(node.getScene(), at);
    }

    /**
     * Taps the point in the node's own coordinates twice, such as a word in a text field
     *
     * @throws IllegalStateException if another node on top would get the taps
     */
    public static void doubleTap(Node node, double x, double y) {
        layOut(node);
        doubleTap(node.getScene(), toCheckedScenePoint(node, x, y));
    }

    /**
     * Scrolls the nearest scroll pane around the node so that it shows whole first, as a user would, then taps it
     */
    public static void revealAndTap(Node node) {
        layOut(node);
        for (Node at = node.getParent(); at != null; at = at.getParent()) {
            if (at instanceof ScrollPane scroll) {
                // The scroll pane takes the new position in the next layout pass. Its content moves in the one after.
                Scrolling.reveal(scroll, node);
                FxTestToolkit.runLayoutPulse(node.getScene());
                FxTestToolkit.runLayoutPulse(node.getScene());
                break;
            }
        }
        tap(node);
    }

    /**
     * Types the text as a hardware keyboard would, a key typed event per code point, after focusing the node
     */
    public static void type(Node node, String text) {
        checkFxThread();
        if (node.isFocusTraversable() && node.getScene() != null && node.getScene().getFocusOwner() != node) {
            node.requestFocus();
        }
        text.codePoints().forEach(codePoint -> Event.fireEvent(node, new KeyEvent(node, node, KeyEvent.KEY_TYPED,
                Character.toString(codePoint), "", KeyCode.UNDEFINED, false, false, false, false)));
    }

    /**
     * Taps the point without a check
     *
     * @return the node that the tap went to, null for none
     */
    public static Node tap(Scene scene, double x, double y) {
        checkFxThread();
        var target = pick(scene, x, y);
        press(scene, x, y);
        release(scene, x, y);
        return target;
    }

    /**
     * Puts the finger down on the node's center
     *
     * @throws IllegalStateException if another node on top would get the press
     */
    public static void press(Node node) {
        var at = toCheckedSceneCenter(node);
        press(node.getScene(), at.getX(), at.getY());
    }

    public static void press(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_PRESSED, x, y);
    }

    /**
     * Moves the finger that is down to the point, for the node it went down on
     */
    public static void moveTo(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_DRAGGED, x, y);
    }

    /**
     * Lifts the finger at the point, for the node it went down on
     */
    public static void release(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_RELEASED, x, y);
    }

    /**
     * Presses at the point, drags in steps of a frame toward the other point, and lifts at that point, in a
     * {@link FxTest}. The duration sets the speed, so a short one flings.
     */
    public static void swipe(Scene scene, Point2D from, Point2D to, Duration duration) {
        checkFxTest();
        press(scene, from.getX(), from.getY());
        long frames = Math.max(1, Math.round(duration.toSeconds() * 60));
        for (long i = 1; i <= frames; i++) {
            FxTestToolkit.runFrame();
            var at = from.interpolate(to, (double) i / frames);
            moveTo(scene, at.getX(), at.getY());
            FxTestToolkit.runLayoutPulse(scene);
        }
        release(scene, to.getX(), to.getY());
    }

    /**
     * Swipes from the node's center by the distance, in a {@link FxTest}
     *
     * @throws IllegalStateException if another node on top would get the press
     */
    public static void swipe(Node node, double dx, double dy, Duration duration) {
        checkFxTest();
        var at = toCheckedSceneCenter(node);
        swipe(node.getScene(), at, at.add(dx, dy), duration);
    }

    /**
     * Pinches with two fingers side by side around the node's center from the one spread to the other
     *
     * @throws IllegalStateException if another node on top would get the fingers' middle
     */
    public static void pinch(Node node, double fromSpread, double toSpread) {
        var at = toCheckedSceneCenter(node);
        pinch(node.getScene(), at, at, fromSpread, toSpread);
    }

    /**
     * Puts two fingers down side by side around the point. Moves their middle to the other point while they spread from
     * the one distance to the other, then lifts them. Sends the touches, the first finger's mouse events, and the zoom
     * events JavaFX makes of them.
     */
    public static void pinch(Scene scene, Point2D from, Point2D to, double fromSpread, double toSpread) {
        checkFxThread();
        var touches = createSceneListener(scene);
        // The first finger goes down first and lifts last. The mouse events follow it.
        var first = from.add(-fromSpread / 2, 0);
        var second = from.add(fromSpread / 2, 0);
        touch(scene, touches, new Finger(1, TouchPoint.State.PRESSED, first));
        press(scene, first.getX(), first.getY());
        touch(scene, touches, new Finger(1, TouchPoint.State.STATIONARY, first), new Finger(2, TouchPoint.State.PRESSED, second));

        // as ZoomGestureRecognizer: it starts past a tenth from the spread at the press, then each move's factor
        double reference = fromSpread;
        double total = 1;
        boolean zooming = false;
        var middle = from;
        for (int i = 1; i <= PINCH_STEPS; i++) {
            double t = (double) i / PINCH_STEPS;
            double spread = fromSpread + (toSpread - fromSpread) * t;
            middle = from.interpolate(to, t);
            first = middle.add(-spread / 2, 0);
            second = middle.add(spread / 2, 0);
            touch(scene, touches, new Finger(1, TouchPoint.State.MOVED, first), new Finger(2, TouchPoint.State.MOVED, second));
            moveTo(scene, first.getX(), first.getY());
            double factor = spread / reference;
            if (!zooming && Math.abs(factor - 1) > ZOOM_THRESHOLD) {
                zooming = true;
                zoom(scene, touches, ZoomEvent.ZOOM_STARTED, 1, 1, middle);
            }
            if (zooming) {
                total *= factor;
                zoom(scene, touches, ZoomEvent.ZOOM, factor, total, middle);
                reference = spread;
            }
            FxTestToolkit.runLayoutPulse(scene);
        }

        touch(scene, touches, new Finger(1, TouchPoint.State.STATIONARY, first), new Finger(2, TouchPoint.State.RELEASED, second));
        if (zooming) {
            zoom(scene, touches, ZoomEvent.ZOOM_FINISHED, 1, total, middle);
        }
        touch(scene, touches, new Finger(1, TouchPoint.State.RELEASED, first));
        release(scene, first.getX(), first.getY());
    }

    private static void doubleTap(Scene scene, Point2D at) {
        for (int count = 1; count <= 2; count++) {
            send(scene, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY(), count);
            send(scene, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY(), count);
        }
    }

    // the node a touch at the scene's point goes to, as the scene picks it for a press, without sending one
    private static Node pick(Scene scene, double x, double y) {
        return (Node) invoke(PICK, scene, x, y);
    }

    // as the pulse before a touch would, such as for a node added since the last one or an overlay placed by a
    // post-layout listener
    private static void layOut(Node node) {
        checkFxThread();
        if (node.getScene() == null) {
            throw new IllegalStateException(node + " is in no scene");
        }
        FxTestToolkit.runLayoutPulse(node.getScene());
    }

    private static Point2D toCheckedSceneCenter(Node node) {
        layOut(node);
        var bounds = node.getLayoutBounds();
        return toCheckedScenePoint(node, bounds.getCenterX(), bounds.getCenterY());
    }

    // Converts the local point of the node to scene coordinates, and checks that the node or a child would receive a
    // touch there. For a mouse transparent node, such as the label in a menu row, the parent has to receive it.
    private static Point2D toCheckedScenePoint(Node node, double x, double y) {
        var scene = node.getScene();
        Node target = node.isMouseTransparent() ? node.getParent() : node;
        var at = node.localToScene(x, y, true);
        var picked = pick(scene, at.getX(), at.getY());
        // on from a sub scene's root to the sub scene
        for (Node inside = picked; inside != null; inside = inside.getParent() != null ? inside.getParent() : NodeHelper.getSubScene(inside)) {
            if (inside == target) {
                return at;
            }
        }
        throw new IllegalStateException(node + " would not receive the tap, " + (picked == null ? "the scene" : picked) + " would");
    }

    private static void send(Scene scene, EventType<MouseEvent> type, double x, double y) {
        send(scene, type, x, y, 1);
    }

    private static void send(Scene scene, EventType<MouseEvent> type, double x, double y, int clickCount) {
        checkFxThread();
        var window = scene.getWindow();
        double screenX = window == null ? x : window.getX() + scene.getX() + x;
        double screenY = window == null ? y : window.getY() + scene.getY() + y;
        invoke(PROCESS_MOUSE_EVENT, scene, new MouseEvent(type, x, y, screenX, screenY, MouseButton.PRIMARY, clickCount,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    /**
     * A finger of a touch event, at the scene's point
     */
    public record Finger(int id, TouchPoint.State state, Point2D at) {
    }

    /**
     * Sends one touch event with all fingers that are down, each to the node it went down on, without the first
     * finger's mouse events. For example for several fingers on keys.
     */
    public static void sendTouch(Scene scene, Finger... fingers) {
        checkFxThread();
        touch(scene, createSceneListener(scene), fingers);
    }

    // one touch event with all fingers that are down
    private static void touch(Scene scene, TKSceneListener touches, Finger... fingers) {
        touches.touchEventBegin(0, fingers.length, true, false, false, false, false);
        for (Finger finger : fingers) {
            var screen = toScreen(scene, finger.at());
            touches.touchEventNext(finger.state(), finger.id(), finger.at().getX(), finger.at().getY(), screen.getX(), screen.getY());
        }
        touches.touchEventEnd();
    }

    private static void zoom(Scene scene, TKSceneListener touches, EventType<ZoomEvent> type, double factor, double total, Point2D at) {
        var screen = toScreen(scene, at);
        touches.zoomEvent(type, factor, total, at.getX(), at.getY(), screen.getX(), screen.getY(),
                false, false, false, false, true, false);
    }

    private static Point2D toScreen(Scene scene, Point2D at) {
        var window = scene.getWindow();
        return window == null ? at : at.add(window.getX() + scene.getX(), window.getY() + scene.getY());
    }

    // The listener of the scene, which receives the touches from glass and the zoom gestures from quantum. The state is
    // kept in the scene, so a new listener continues a touch.
    private static TKSceneListener createSceneListener(Scene scene) {
        try {
            return SCENE_LISTENER.newInstance(scene);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void checkFxTest() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("steps the time of a @FxTest only");
        }
    }

    private static void checkFxThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("not on the FX thread: " + Thread.currentThread().getName());
        }
    }

    private static Object invoke(Method method, Scene scene, Object... args) {
        try {
            return method.invoke(scene, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException unchecked) {
                throw unchecked;
            }
            if (e.getCause() instanceof Error fatal) {
                throw fatal;
            }
            throw new RuntimeException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private FakeTouch() {
    }

    // Scene's own, where glass hands over a mouse event (SceneHelper.processMouseEvent), and the pick used by its tests
    private static final Method PROCESS_MOUSE_EVENT;
    private static final Method PICK;
    private static final Constructor<? extends TKSceneListener> SCENE_LISTENER;

    // a pinch's moves, and ZoomGestureRecognizer's default for its start
    private static final int PINCH_STEPS = 10;
    private static final double ZOOM_THRESHOLD = 0.1;

    static {
        try {
            PROCESS_MOUSE_EVENT = Scene.class.getDeclaredMethod("processMouseEvent", MouseEvent.class);
            PICK = Scene.class.getDeclaredMethod("test_pick", double.class, double.class);
            SCENE_LISTENER = Class.forName("javafx.scene.Scene$ScenePeerListener").asSubclass(TKSceneListener.class)
                    .getDeclaredConstructor(Scene.class);
            PROCESS_MOUSE_EVENT.setAccessible(true);
            PICK.setAccessible(true);
            SCENE_LISTENER.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

}
