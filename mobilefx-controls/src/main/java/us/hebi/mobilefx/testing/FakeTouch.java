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
 * Simulates touch input on a scene. The mouse events that JavaFX creates for a touch are sent through the same method
 * that glass uses. The scene therefore picks the node at the point, and the drags and the release go to the pressed
 * node like in a real touch.
 * <p>
 * Methods with a node first run the layout of the scene, as the previous pulse would have done. They also check that
 * the node would receive the touch. For a mouse transparent node, the parent has to receive it. FX thread only.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class FakeTouch {

    /**
     * Taps on the center of the node
     *
     * @throws IllegalStateException if another node on top would get the tap
     */
    public static void tap(Node node) {
        var at = toCheckedSceneCenter(node);
        tap(node.getScene(), at.getX(), at.getY());
    }

    /**
     * Taps on a point in the local coordinates of the node, such as a spot in a diagram
     *
     * @throws IllegalStateException if another node on top would get the tap
     */
    public static void tap(Node node, double x, double y) {
        layOut(node);
        var at = toCheckedScenePoint(node, x, y);
        tap(node.getScene(), at.getX(), at.getY());
    }

    /**
     * Taps on the center of the node twice. The second tap has a click count of 2, like the events from glass.
     *
     * @throws IllegalStateException if another node on top would get the taps
     */
    public static void doubleTap(Node node) {
        var at = toCheckedSceneCenter(node);
        doubleTap(node.getScene(), at);
    }

    /**
     * Taps twice on a point in the local coordinates of the node, such as a word in a text field
     *
     * @throws IllegalStateException if another node on top would get the taps
     */
    public static void doubleTap(Node node, double x, double y) {
        layOut(node);
        doubleTap(node.getScene(), toCheckedScenePoint(node, x, y));
    }

    /**
     * Scrolls the nearest scroll pane around the node until the whole node is visible, and then taps on the node
     */
    public static void revealAndTap(Node node) {
        layOut(node);
        for (Node at = node.getParent(); at != null; at = at.getParent()) {
            if (at instanceof ScrollPane scroll) {
                // The scroll pane takes the new position in the next layout pass, and the content moves in the pass
                // after that.
                Scrolling.reveal(scroll, node);
                FxTestToolkit.runLayoutPulse(node.getScene());
                FxTestToolkit.runLayoutPulse(node.getScene());
                break;
            }
        }
        tap(node);
    }

    /**
     * Focuses the node and types the text like a hardware keyboard, with a key typed event for each code point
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
     * Taps on a point without checking which node receives the tap
     *
     * @return the node that received the tap, or null if there was none
     */
    public static Node tap(Scene scene, double x, double y) {
        checkFxThread();
        var target = pick(scene, x, y);
        press(scene, x, y);
        release(scene, x, y);
        return target;
    }

    /**
     * Puts the finger down on the center of the node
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
     * Moves the finger to the point. The pressed node receives the event.
     */
    public static void moveTo(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_DRAGGED, x, y);
    }

    /**
     * Lifts the finger at the point. The pressed node receives the event.
     */
    public static void release(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_RELEASED, x, y);
    }

    /**
     * Presses at the first point, drags to the second point in steps of one frame, and lifts the finger there. The
     * duration determines the speed, so a short duration results in a fling. This only works in an {@link FxTest}.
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
     * Swipes from the center of the node by the given distance. This only works in an {@link FxTest}.
     *
     * @throws IllegalStateException if another node on top would get the press
     */
    public static void swipe(Node node, double dx, double dy, Duration duration) {
        checkFxTest();
        var at = toCheckedSceneCenter(node);
        swipe(node.getScene(), at, at.add(dx, dy), duration);
    }

    /**
     * Pinches around the center of the node with two fingers side by side. The spread is the distance between the
     * fingers.
     *
     * @throws IllegalStateException if another node on top would receive a touch at the center
     */
    public static void pinch(Node node, double fromSpread, double toSpread) {
        var at = toCheckedSceneCenter(node);
        pinch(node.getScene(), at, at, fromSpread, toSpread);
    }

    /**
     * Puts two fingers down side by side around the first point, and lifts them at the end. In between, the middle of
     * the fingers moves to the second point, and the distance between them changes from the first to the second spread.
     * This sends the touch events, the mouse events of the first finger, and the zoom events that JavaFX creates for a
     * pinch.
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

        // Same as ZoomGestureRecognizer: the zoom starts once the spread has changed by more than a tenth, and every
        // move then reports a factor relative to the move before.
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

    // returns the node that a press at the point would go to, without sending an event
    private static Node pick(Scene scene, double x, double y) {
        return (Node) invoke(PICK, scene, x, y);
    }

    // Runs the layout like the pulse before a touch. This is needed for a node that was added since the last pulse, or
    // an overlay that is placed by a post-layout listener.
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
        // the root of a sub scene has no parent, so continue with the sub scene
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
     * A finger of a touch event, with the position in the scene
     */
    public record Finger(int id, TouchPoint.State state, Point2D at) {
    }

    /**
     * Sends a single touch event with all fingers that are down, e.g., for several fingers on keys. Each finger goes to
     * the node that it went down on. This does not send the mouse events of the first finger.
     */
    public static void sendTouch(Scene scene, Finger... fingers) {
        checkFxThread();
        touch(scene, createSceneListener(scene), fingers);
    }

    // sends a single touch event with all fingers that are down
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
            throw new IllegalStateException("this method only works in a @FxTest, because it steps the time");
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

    // The methods of Scene that receive a mouse event from glass (SceneHelper.processMouseEvent), and that pick a node
    // in the tests of JavaFX
    private static final Method PROCESS_MOUSE_EVENT;
    private static final Method PICK;
    private static final Constructor<? extends TKSceneListener> SCENE_LISTENER;

    // the number of moves in a pinch, and the default start threshold of ZoomGestureRecognizer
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
