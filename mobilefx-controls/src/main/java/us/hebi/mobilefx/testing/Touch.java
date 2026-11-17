package us.hebi.mobilefx.testing;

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
import javafx.util.Duration;
import us.hebi.mobilefx.controls.Scrolling;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * A finger on the scene: the mouse events JavaFX makes of a touch go in where glass hands them over, so the scene
 * picks the node at the point and keeps the press's target for the drags and the release, as for a real one. A touch
 * on a node lays out its scene first, as the pulse before it would, and checks that the node would get it, or for a
 * mouse transparent node the parent that takes it. FX thread only.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class Touch {

    /**
     * Taps the node's center
     *
     * @throws IllegalStateException if another node on top would get the tap
     */
    public static void tap(Node node) {
        var at = hitCenter(node);
        tap(node.getScene(), at.getX(), at.getY());
    }

    /**
     * Taps the point in the node's own coordinates, e.g. a spot in a diagram
     *
     * @throws IllegalStateException if another node on top would get the tap
     */
    public static void tap(Node node, double x, double y) {
        layOut(node);
        var at = hit(node, x, y);
        tap(node.getScene(), at.getX(), at.getY());
    }

    /**
     * Taps the node's center twice, the second tap with a click count of 2 as glass sends it
     *
     * @throws IllegalStateException if another node on top would get the taps
     */
    public static void doubleTap(Node node) {
        var at = hitCenter(node);
        doubleTap(node.getScene(), at);
    }

    /**
     * Taps the point in the node's own coordinates twice, e.g. a word in a text field
     *
     * @throws IllegalStateException if another node on top would get the taps
     */
    public static void doubleTap(Node node, double x, double y) {
        layOut(node);
        doubleTap(node.getScene(), hit(node, x, y));
    }

    /**
     * Scrolls the nearest scroll pane around the node so that it shows whole first, as a user would, then taps it
     */
    public static void revealAndTap(Node node) {
        layOut(node);
        for (Node at = node.getParent(); at != null; at = at.getParent()) {
            if (at instanceof ScrollPane scroll) {
                // the scroll pane takes the new position in the next layout pass, its content moves in the one after
                Scrolling.reveal(scroll, node);
                FxTester.layoutPulse(node.getScene());
                FxTester.layoutPulse(node.getScene());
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
        var at = hitCenter(node);
        press(node.getScene(), at.getX(), at.getY());
    }

    public static void press(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_PRESSED, x, y);
    }

    /**
     * Moves the finger that is down to the point, for the node it went down on
     */
    public static void drag(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_DRAGGED, x, y);
    }

    /**
     * Lifts the finger at the point, for the node it went down on
     */
    public static void release(Scene scene, double x, double y) {
        send(scene, MouseEvent.MOUSE_RELEASED, x, y);
    }

    /**
     * Presses at the point, drags in steps of a frame toward the other and lifts there, in a {@link FxTest}. The
     * duration sets the speed, so a short one flings.
     */
    public static void swipe(Scene scene, Point2D from, Point2D to, Duration duration) {
        checkFxTest();
        press(scene, from.getX(), from.getY());
        long frames = Math.max(1, Math.round(duration.toSeconds() * 60));
        for (long i = 1; i <= frames; i++) {
            FxTester.frame();
            var at = from.interpolate(to, (double) i / frames);
            drag(scene, at.getX(), at.getY());
            FxTester.layoutPulse(scene);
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
        var at = hitCenter(node);
        swipe(node.getScene(), at, at.add(dx, dy), duration);
    }

    private static void doubleTap(Scene scene, Point2D at) {
        for (int count = 1; count <= 2; count++) {
            send(scene, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY(), count);
            send(scene, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY(), count);
        }
    }

    // the node that a touch at the scene's point goes to, as the scene picks it for a press, without sending one
    private static Node pick(Scene scene, double x, double y) {
        return (Node) invoke(PICK, scene, x, y);
    }

    // as the pulse before a touch would, e.g. for a node added since the last one or an overlay that a post-layout
    // listener places
    private static void layOut(Node node) {
        checkFxThread();
        if (node.getScene() == null) {
            throw new IllegalStateException(node + " is in no scene");
        }
        FxTester.layoutPulse(node.getScene());
    }

    private static Point2D hitCenter(Node node) {
        layOut(node);
        var bounds = node.getLayoutBounds();
        return hit(node, bounds.getCenterX(), bounds.getCenterY());
    }

    // the node's local point in the scene, where the node or one inside it takes a touch, and for a mouse transparent
    // node the parent that takes it, e.g. a menu row's label
    private static Point2D hit(Node node, double x, double y) {
        var scene = node.getScene();
        Node target = node.isMouseTransparent() ? node.getParent() : node;
        var at = node.localToScene(x, y);
        var picked = pick(scene, at.getX(), at.getY());
        for (Node inside = picked; inside != null; inside = inside.getParent()) {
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

    private Touch() {
    }

    // Scene's own, where glass hands over a mouse event (SceneHelper.processMouseEvent) and the pick its tests use
    private static final Method PROCESS_MOUSE_EVENT;
    private static final Method PICK;

    static {
        try {
            PROCESS_MOUSE_EVENT = Scene.class.getDeclaredMethod("processMouseEvent", MouseEvent.class);
            PICK = Scene.class.getDeclaredMethod("test_pick", double.class, double.class);
            PROCESS_MOUSE_EVENT.setAccessible(true);
            PICK.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

}
