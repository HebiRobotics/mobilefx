package us.hebi.mobilefx.controls;

import javafx.animation.PauseTransition;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.util.Duration;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Adds taps, double taps, long presses, swipes, pans, and pinches to a node. JavaFX synthesizes mouse events from
 * touch, so the same code runs on the phones and with a mouse on the desktop. A pinch comes from the touches, or from
 * the zoom gesture of a trackpad.
 * <p>
 * Targets can be nested, such as a button inside a row. Only the innermost target gets the press. It has the
 * pseudo-class :active while it is pressed.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class Gestures {

    public enum SwipeDirection {LEFT, RIGHT, UP, DOWN}

    /**
     * A step of a pinch, with the center between the fingers in the coordinates of the node, how far the center moved,
     * and how much the fingers spread since the last step
     */
    public static final class Pinch {

        Pinch(double x, double y, double deltaX, double deltaY, double zoomFactor, boolean start, boolean end) {
            this.x = x;
            this.y = y;
            this.deltaX = deltaX;
            this.deltaY = deltaY;
            this.zoomFactor = zoomFactor;
            this.start = start;
            this.end = end;
        }

        /**
         * The distance of the center between the fingers from the left edge of the node
         */
        public double getX() {
            return x;
        }

        /**
         * The distance of the center between the fingers from the top edge of the node
         */
        public double getY() {
            return y;
        }

        /**
         * How far the center moved to the right since the last step
         */
        public double getDeltaX() {
            return deltaX;
        }

        /**
         * How far the center moved down since the last step
         */
        public double getDeltaY() {
            return deltaY;
        }

        /**
         * How much the fingers spread since the last step. Values above 1 mean that they move apart, and values below 1
         * that they move together.
         */
        public double getZoomFactor() {
            return zoomFactor;
        }

        /**
         * Whether this is the first step, before any movement
         */
        public boolean isStart() {
            return start;
        }

        /**
         * Whether this is the last step. It comes once fewer than two fingers are down on the node, or once the zoom
         * gesture of a trackpad ends.
         */
        public boolean isEnd() {
            return end;
        }

        @Override
        public String toString() {
            return "Pinch{x=" + x + ", y=" + y + ", deltaX=" + deltaX + ", deltaY=" + deltaY + ", zoomFactor=" + zoomFactor
                    + (start ? ", start" : "") + (end ? ", end" : "") + "}";
        }

        private final double x;
        private final double y;
        private final double deltaX;
        private final double deltaY;
        private final double zoomFactor;
        private final boolean start;
        private final boolean end;

    }

    /**
     * A step of a pan, with the position of the finger in the coordinates of the node and how far the finger moved
     * since the last step
     */
    public static final class Pan {

        Pan(double x, double y, double deltaX, double deltaY, boolean start, boolean end) {
            this.x = x;
            this.y = y;
            this.deltaX = deltaX;
            this.deltaY = deltaY;
            this.start = start;
            this.end = end;
        }

        /**
         * The distance of the finger from the left edge of the node
         */
        public double getX() {
            return x;
        }

        /**
         * The distance of the finger from the top edge of the node
         */
        public double getY() {
            return y;
        }

        /**
         * How far the finger moved to the right since the last step, or since the press for the first step
         */
        public double getDeltaX() {
            return deltaX;
        }

        /**
         * How far the finger moved down since the last step, or since the press for the first step
         */
        public double getDeltaY() {
            return deltaY;
        }

        /**
         * Whether this is the first step, sent once the finger moved past the touch slop
         */
        public boolean isStart() {
            return start;
        }

        /**
         * Whether this is the last step. It comes when the finger lifts, or when another gesture such as the edge swipe
         * back takes over. With {@link #onPinch} set, it also comes when a second finger goes down.
         */
        public boolean isEnd() {
            return end;
        }

        @Override
        public String toString() {
            return "Pan{x=" + x + ", y=" + y + ", deltaX=" + deltaX + ", deltaY=" + deltaY
                    + (start ? ", start" : "") + (end ? ", end" : "") + "}";
        }

        private final double x;
        private final double y;
        private final double deltaX;
        private final double deltaY;
        private final boolean start;
        private final boolean end;

    }

    // WAIT: still inside the touch slop. YIELD: the drag belongs to something else. CLAIMED: the owner gets the drag.
    enum Claim {WAIT, YIELD, CLAIMED}

    /**
     * Makes the node a touch target with the style class tappable, which the theme uses for the pressed state of a
     * card. On the desktop, a tap on the node keeps the keyboard drawn by JavaFX open, the same as a tap on a button.
     */
    public static Gestures install(Node node) {
        node.getStyleClass().add(TAPPABLE);
        return new Gestures(node);
    }

    /**
     * Adds gestures without the style class tappable, such as for the empty area of a page between the buttons
     */
    public static Gestures installUnstyled(Node node) {
        return new Gestures(node);
    }

    /**
     * Runs the action for a tap. Similar to UITapGestureRecognizer in UIKit and to onTap of detectTapGestures in
     * Compose.
     */
    public Gestures onTap(Runnable action) {
        this.onTap = action;
        return this;
    }

    // the tap of the control itself, which runs after the tap of the app, such as the ActionEvent of a ListItem
    Gestures onAfterTap(Runnable action) {
        this.afterTap = action;
        return this;
    }

    /**
     * Runs the action for two taps in a row. The action gets the position of the second tap in the coordinates of the
     * node. With a double tap set, {@link #onTap} has to wait {@link #DOUBLE_TAP} for a possible second tap.
     * <p>
     * Similar to UITapGestureRecognizer with numberOfTapsRequired 2 in UIKit, and to onDoubleTap of detectTapGestures
     * in Compose.
     */
    public Gestures onDoubleTap(Consumer<Point2D> action) {
        this.onDoubleTap = action;
        return this;
    }

    /**
     * Runs the action when the finger has been held in place for {@link #LONG_PRESS}. The action gets the position of
     * the press in the coordinates of the node.
     * <p>
     * Similar to UILongPressGestureRecognizer in UIKit and to onLongPress of detectTapGestures in Compose.
     */
    public Gestures onLongPress(Consumer<Point2D> action) {
        this.onLongPress = action;
        return this;
    }

    // the long-press tooltip does not show if the node has a long press
    boolean hasLongPress() {
        return onLongPress != null;
    }

    /**
     * Runs the action for a swipe when the finger lifts. Similar to UISwipeGestureRecognizer in UIKit. Compose has no
     * swipe detector, so Android uses the same swipe as iOS.
     */
    public Gestures onSwipe(Consumer<SwipeDirection> action) {
        this.onSwipe = action;
        return this;
    }

    /**
     * Runs the action for each step of a drag with one finger. The pan starts once the finger moves past
     * {@link #TOUCH_SLOP}, unless a long press has already run. A scroller, pager, carousel, or swipe row around the
     * node leaves the drags to the pan. See gestures.md for details.
     * <p>
     * Similar to UIPanGestureRecognizer in UIKit and to detectDragGestures in Compose.
     */
    public Gestures onPan(Consumer<Pan> action) {
        this.onPan = action;
        return this;
    }

    // a scroller around the node leaves the drags to a pan, see Scrolling.isClaimed
    boolean hasPan() {
        return onPan != null;
    }

    /**
     * Runs the action for each step of a pinch with two or more fingers on the node, or of the zoom gesture of a
     * trackpad. Similar to UIPinchGestureRecognizer in UIKit and to detectTransformGestures in Compose.
     */
    public Gestures onPinch(Consumer<Pinch> action) {
        this.onPinch = action;
        return this;
    }

    /**
     * Runs the tap of the node for the FIRE action of a screen reader, unless the node is disabled. This is called from
     * overrides of executeAccessibleAction.
     *
     * @return false for another action or a node without a tap. The caller then passes the action on to super
     */
    static boolean fire(Node node, AccessibleAction action) {
        if (action != AccessibleAction.FIRE || !(node.getProperties().get(Gestures.class) instanceof Gestures gestures)
                || !gestures.hasTap()) {
            return false;
        }
        if (!node.isDisabled()) {
            gestures.tap();
        }
        return true;
    }

    /**
     * Creates a label that a screen reader sees as a button. The FIRE action runs the tap set by {@link #install}.
     */
    static Label createButtonLabel(String text) {
        var label = new Label(text) {
            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        label.setAccessibleRole(AccessibleRole.BUTTON);
        return label;
    }

    /**
     * Whether a press stays with the control under it, like a touch that rested on a UIControl in a UIScrollView. This
     * is the case for a button, switch, segment, stepper, slider, range slider, or text field, but not for a row or a
     * text area.
     *
     * @param below     the scroller around the control, which then leaves the touch alone for good
     * @param restNanos from the press to the drag that left the touch slop, by the times of the handlers. If the app
     *                  passes the system samples of a finger that is down, the samples are used instead.
     */
    static boolean isKeptByControl(EventTarget pressed, Node below, long restNanos) {
        if (computeRestNanos(restNanos) < CONTROL_REST_NANOS) {
            return false;
        }
        for (var node = pressed instanceof Node hit ? hit : null; node != null && node != below; node = node.getParent()) {
            if (node instanceof ButtonBase || node instanceof SegmentedControl || node instanceof Spinner || node instanceof Slider || node instanceof RangeSlider
                    || node instanceof TextInputControl && !(node instanceof TextArea)) {
                return true;
            }
        }
        return false;
    }

    // a stock button does not know CANCELED and moves along under the finger, so it would stay armed and fire at the
    // release
    static void disarm(EventTarget target, Node below) {
        for (var node = target instanceof Node n ? n : null; node != null && node != below; node = node.getParent()) {
            if (node instanceof ButtonBase button) {
                button.disarm();
            }
        }
    }

    // fires CANCELED at the pressed node. During the event, the canceler can use isCanceling in a CANCELED handler to
    // recognize that the event came from itself.
    static void fireCanceled(Object by, EventTarget target) {
        Object previous = canceler;
        canceler = by;
        try {
            Event.fireEvent(target, new Event(CANCELED));
        } finally {
            canceler = previous;
        }
    }

    static void cancelPress(Object by, EventTarget target, Node below) {
        disarm(target, below);
        fireCanceled(by, target);
    }

    /**
     * Whether a drag past the touch slop is a horizontal swipe for the owner. The owner then takes the press from the
     * pressed node and from a vertical scroller around that node. The current drag event still goes to them, but the
     * next drags and the release go to the owner. A pan keeps the drag. A list, pager, or carousel keeps the drag if it
     * can still move in that direction, like HorizontalPager in Compose.
     *
     * @param checkKept whether a control that the finger rested on keeps the press, see isKeptByControl
     */
    static Claim claimHorizontal(MouseEvent event, Object by, Node owner, double pressX, double pressY, boolean checkKept, long restNanos) {
        double dx = Math.abs(event.getSceneX() - pressX);
        double dy = Math.abs(event.getSceneY() - pressY);
        if (Math.max(dx, dy) <= TOUCH_SLOP) {
            return Claim.WAIT;
        }
        boolean kept = checkKept && isKeptByControl(event.getTarget(), owner, restNanos);
        if (dx <= dy || kept || Scrolling.isClaimed(event.getTarget() instanceof Node node ? node : null, owner, true,
                pressX - event.getSceneX())) {
            return Claim.YIELD;
        }
        fireCanceled(by, event.getTarget());
        disarm(event.getTarget(), owner);
        return Claim.CLAIMED;
    }

    static boolean isCanceling(Object by) {
        return canceler == by;
    }

    // The times of the handlers bunch up while the FX thread is busy, such as with the restyle after the press. The
    // samples start at the press, or reach back at least a tenth of a second, which is enough for CONTROL_REST_NANOS.
    private static long computeRestNanos(long handlerNanos) {
        TouchSamples touch = MobileTheme.getSystemTouchSamples();
        if (touch == null || touch.liftNanos != 0 || touch.nanos.length == 0) {
            return handlerNanos;
        }
        return touch.nanos[touch.nanos.length - 1] - touch.nanos[0];
    }

    private Gestures(Node node) {
        this.node = node;
        node.getProperties().put(Gestures.class, this);
        longPressTimer.setOnFinished(e -> {
            if (pressed && onLongPress != null) {
                longPressed = true;
                setPressed(false);
                // same as the long click of a View
                if (MobileTheme.getPlatform().isAndroid()) {
                    MobileTheme.playHaptic(MobileTheme.Haptic.LONG_PRESS);
                }
                onLongPress.accept(node.sceneToLocal(start));
            }
        });
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, pressedHandler);
        node.addEventHandler(MouseEvent.MOUSE_DRAGGED, draggedHandler);
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, releasedHandler);
        node.addEventHandler(CANCELED, canceledHandler);
        node.addEventHandler(TouchEvent.ANY, touchHandler);
        node.addEventHandler(ZoomEvent.ANY, zoomHandler);
    }

    // undoes target and area, for example for a ListItem that no longer has a handler
    void uninstall() {
        onCanceled();
        doubleTapWait.stop();
        node.getStyleClass().remove(TAPPABLE);
        node.getProperties().remove(Gestures.class);
        node.removeEventHandler(MouseEvent.MOUSE_PRESSED, pressedHandler);
        node.removeEventHandler(MouseEvent.MOUSE_DRAGGED, draggedHandler);
        node.removeEventHandler(MouseEvent.MOUSE_RELEASED, releasedHandler);
        node.removeEventHandler(CANCELED, canceledHandler);
        node.removeEventHandler(TouchEvent.ANY, touchHandler);
        node.removeEventHandler(ZoomEvent.ANY, zoomHandler);
    }

    private void onMousePressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || event.getPickResult() == claimed || node.isDisabled() || !hasPress()) {
            return;
        }
        claimed = event.getPickResult();
        start = new Point2D(event.getSceneX(), event.getSceneY());
        moved = false;
        longPressed = false;
        secondFinger = false;
        node.pseudoClassStateChanged(CANCELED_STATE, false);
        setPressed(true);
        if (onLongPress != null) {
            longPressTimer.playFromStart();
        }
    }

    private void onMouseDragged(MouseEvent event) {
        // without a press, such as one consumed by an earlier handler, or after a long press
        if (start == null || !pressed && !moved && !secondFinger) {
            return;
        }
        if (!moved && start.distance(event.getSceneX(), event.getSceneY()) > TOUCH_SLOP) {
            // a finger that moves is scrolling, swiping, or panning, not tapping
            moved = true;
            longPressTimer.stop();
            releaseWithoutFade();
            if (onPan != null) {
                panning = true;
                panX = start.getX();
                panY = start.getY();
                sendPan(event.getSceneX(), event.getSceneY(), true, false);
            }
        } else if (panning) {
            sendPan(event.getSceneX(), event.getSceneY(), false, false);
        }
    }

    private void onMouseReleased(MouseEvent event) {
        if (start == null || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        longPressTimer.stop();
        boolean tapped = pressed && !moved && !longPressed;
        setPressed(false);
        var delta = new Point2D(event.getSceneX(), event.getSceneY()).subtract(start);
        endPan(event.getSceneX(), event.getSceneY());
        start = null;
        claimed = null;
        if (tapped && (hasTap() || onDoubleTap != null) && node.contains(node.sceneToLocal(event.getSceneX(), event.getSceneY()))) {
            onTapped(event.getSceneX(), event.getSceneY());
        } else if (moved && onSwipe != null) {
            detectSwipe(delta).ifPresent(onSwipe);
        }
    }

    // A second tap within DOUBLE_TAP and the double-tap slop of Android is a double tap. A single tap has to wait for a
    // possible second tap.
    private void onTapped(double sceneX, double sceneY) {
        if (onDoubleTap == null) {
            tap();
            return;
        }
        if (doubleTapWait.isPending() && firstTap.distance(sceneX, sceneY) <= DOUBLE_TAP_SLOP) {
            doubleTapWait.stop();
            onDoubleTap.accept(node.sceneToLocal(sceneX, sceneY));
            return;
        }
        firstTap = new Point2D(sceneX, sceneY);
        doubleTapWait.start(DOUBLE_TAP);
    }

    // A second finger on the node rules out a tap, double tap, or long press. Without onPinch, the first finger keeps
    // panning, as in detectDragGestures in Compose. With onPinch, the pinch follows the center of the fingers and the
    // sum of their distances from the center. It starts at once, like in UIScrollView, while JavaFX zooms only while
    // the spread changes. After a finger is added or lifted, the pinch continues from the current positions. A new
    // first finger ends a pinch that never got an end.
    private void onTouch(TouchEvent event) {
        int own = 0;
        for (TouchPoint point : event.getTouchPoints()) {
            if (point.belongsTo(node)) {
                own++;
            }
        }
        if (own >= 2) {
            longPressTimer.stop();
            releaseWithoutFade();
            doubleTapWait.stop();
            if (onPinch != null) {
                endPan(panX, panY);
            } else {
                secondFinger = onPan != null && !longPressed;
            }
        }
        if (onPinch == null) {
            return;
        }
        int count = 0;
        double x = 0;
        double y = 0;
        for (TouchPoint point : event.getTouchPoints()) {
            if (point.getState() != TouchPoint.State.RELEASED && point.belongsTo(node)) {
                count++;
                x += point.getSceneX();
                y += point.getSceneY();
            }
        }
        if (count < 2) {
            if (pinching) {
                pinching = false;
                sendPinch(pinchX, pinchY, 1, false, true);
            }
            return;
        }
        x /= count;
        y /= count;
        double spread = 0;
        for (TouchPoint point : event.getTouchPoints()) {
            if (point.getState() != TouchPoint.State.RELEASED && point.belongsTo(node)) {
                spread += Math.hypot(point.getSceneX() - x, point.getSceneY() - y);
            }
        }
        if (!pinching) {
            pinching = true;
            pinchX = x;
            pinchY = y;
            sendPinch(x, y, 1, true, false);
        } else if (count == fingers && pinchSpread > 0 && (x != pinchX || y != pinchY || spread != pinchSpread)) {
            // the target of each finger gets the whole set, so only a change counts as a step
            sendPinch(x, y, spread / pinchSpread, false, false);
        }
        fingers = count;
        pinchSpread = spread;
        pinchX = x;
        pinchY = y;
    }

    // Handles the pinch of a trackpad. The pinch of a touch screen comes from the touches. The parents don't get any of
    // the zoom events, including the direct ones and the inertia.
    private void onZoom(ZoomEvent event) {
        if (onPinch == null) {
            return;
        }
        event.consume();
        var type = event.getEventType();
        if (event.isDirect() || event.isInertia()) {
            return;
        }
        if (type == ZoomEvent.ZOOM_STARTED && !pinching && !zooming) {
            zooming = true;
            pinchX = event.getSceneX();
            pinchY = event.getSceneY();
            sendPinch(pinchX, pinchY, 1, true, false);
        } else if (type == ZoomEvent.ZOOM && zooming) {
            sendPinch(event.getSceneX(), event.getSceneY(), event.getZoomFactor(), false, false);
            pinchX = event.getSceneX();
            pinchY = event.getSceneY();
        } else if (type == ZoomEvent.ZOOM_FINISHED && zooming) {
            zooming = false;
            sendPinch(pinchX, pinchY, 1, false, true);
        }
    }

    // the step from the last center to this one in the scene, both converted to the current coordinates of the node
    private void sendPinch(double sceneX, double sceneY, double zoomFactor, boolean start, boolean end) {
        var at = node.sceneToLocal(sceneX, sceneY);
        var last = node.sceneToLocal(pinchX, pinchY);
        onPinch.accept(new Pinch(at.getX(), at.getY(), at.getX() - last.getX(), at.getY() - last.getY(), zoomFactor, start, end));
    }

    // the step from the last scene point to this one, both converted to the current coordinates of the node
    private void sendPan(double sceneX, double sceneY, boolean start, boolean end) {
        var at = node.sceneToLocal(sceneX, sceneY);
        var last = node.sceneToLocal(panX, panY);
        panX = sceneX;
        panY = sceneY;
        onPan.accept(new Pan(at.getX(), at.getY(), at.getX() - last.getX(), at.getY() - last.getY(), start, end));
    }

    private void endPan(double sceneX, double sceneY) {
        if (panning) {
            panning = false;
            sendPan(sceneX, sceneY, false, true);
        }
    }

    // a node that only pinches has no press, such as a photo with its own drags
    private boolean hasPress() {
        return hasTap() || onDoubleTap != null || onLongPress != null || onSwipe != null || onPan != null;
    }

    private boolean hasTap() {
        return onTap != null || afterTap != null;
    }

    private void tap() {
        if (onTap != null) {
            onTap.run();
        }
        if (afterTap != null) {
            afterTap.run();
        }
    }

    // another gesture took over the touch, such as a scroll, so neither the drags nor the release act on it
    private void onCanceled() {
        if (start == null) {
            return;
        }
        longPressTimer.stop();
        releaseWithoutFade();
        endPan(panX, panY);
        start = null;
        claimed = null;
    }

    // Releases the press without the fade of a normal release. The rules of :canceled leave out the fade, such as in
    // _list-item.scss on iOS, so :canceled is set for the next CSS pass. A fade that has already started continues, so
    // this is also done for a finger that leaves the slop.
    private void releaseWithoutFade() {
        if (!pressed) {
            return;
        }
        node.pseudoClassStateChanged(CANCELED_STATE, true);
        setPressed(false);
        // Cleared after that pass, so no fade starts now, but a later deselect still fades. Without a root, the state
        // stays until the next press.
        var root = MobileRoot.of(node);
        if (root != null) {
            root.runAfterNextLayout(() -> node.pseudoClassStateChanged(CANCELED_STATE, false));
        }
    }

    // applies the state of the node in the next CSS pass without the fades of the theme, like for a canceled press
    static void skipNextFades(Node node) {
        node.pseudoClassStateChanged(CANCELED_STATE, true);
        var root = MobileRoot.of(node);
        if (root != null) {
            root.runAfterNextLayout(() -> node.pseudoClassStateChanged(CANCELED_STATE, false));
        }
    }

    private static Optional<SwipeDirection> detectSwipe(Point2D delta) {
        double dx = delta.getX(), dy = delta.getY();
        if (Math.abs(dx) >= SWIPE_DISTANCE && Math.abs(dx) > 2 * Math.abs(dy)) {
            return Optional.of(dx < 0 ? SwipeDirection.LEFT : SwipeDirection.RIGHT);
        }
        if (Math.abs(dy) >= SWIPE_DISTANCE && Math.abs(dy) > 2 * Math.abs(dx)) {
            return Optional.of(dy < 0 ? SwipeDirection.UP : SwipeDirection.DOWN);
        }
        return Optional.empty();
    }

    private void setPressed(boolean value) {
        pressed = value;
        node.pseudoClassStateChanged(ACTIVE, value);
    }

    private final Node node;
    private final PauseTransition longPressTimer = new PauseTransition(LONG_PRESS);
    private final EventHandler<MouseEvent> pressedHandler = this::onMousePressed;
    private final EventHandler<MouseEvent> draggedHandler = this::onMouseDragged;
    private final EventHandler<MouseEvent> releasedHandler = this::onMouseReleased;
    private final EventHandler<Event> canceledHandler = event -> onCanceled();
    private final EventHandler<TouchEvent> touchHandler = this::onTouch;
    private final EventHandler<ZoomEvent> zoomHandler = this::onZoom;
    // waits for a second tap, and runs the tap of the node if none comes
    private final Delay doubleTapWait = new Delay(() -> {
        if (hasTap()) {
            tap();
        }
    });
    private Runnable onTap;
    private Runnable afterTap;
    private Consumer<Point2D> onDoubleTap;
    private Point2D firstTap;
    private Consumer<Point2D> onLongPress;
    private Consumer<SwipeDirection> onSwipe;
    private Consumer<Pinch> onPinch;
    private Consumer<Pan> onPan;
    private Point2D start;
    private boolean pressed;
    private boolean moved;
    private boolean longPressed;
    private boolean secondFinger;
    // whether the press pans, and the last point of the finger in the scene
    private boolean panning;
    private double panX;
    private double panY;
    // a pinch of the fingers or of a trackpad: the center in the scene, and the spread and the number of the fingers
    private boolean pinching;
    private boolean zooming;
    private double pinchX;
    private double pinchY;
    private double pinchSpread;
    private int fingers;

    // bubbling copies of one event share the pick result, so it identifies the press across nested targets
    private static PickResult claimed;
    // the one firing CANCELED right now, see cancel
    private static Object canceler;

    /**
     * Fired at the pressed node when another gesture takes over the touch, such as the edge swipe back or a scroll.
     * From then on, the other gesture gets the drags and the release.
     * <p>
     * It is also fired when the system takes the touch away. In this case the pressed node still gets the release after
     * this event.
     */
    public static final EventType<Event> CANCELED = new EventType<>(Event.ANY, "MOBILEFX_GESTURE_CANCELED");
    static final String TAPPABLE = "tappable";
    // JavaFX sets :pressed on every node of the press chain, so a press on the bulb would also light up the row. That
    // is why this is a separate pseudo-class
    static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    // only for the CSS pass in which a canceled press is released
    static final PseudoClass CANCELED_STATE = PseudoClass.getPseudoClass("canceled");
    /**
     * How long a touch has to be held to count as a long press
     */
    public static final Duration LONG_PRESS = Duration.millis(450);
    /**
     * The longest time between the taps of a double tap
     */
    public static final Duration DOUBLE_TAP = Duration.millis(300);
    /**
     * How far a finger has to move before a touch counts as a drag. Same as touchSlop in Compose and the 8 dp of
     * Android.
     */
    public static final double TOUCH_SLOP = 8;
    // measured on UIScrollView: a finger that rests 0.10 s on a control leaves a 10 pt slop after about 0.14 s and
    // keeps the touch. One that rests 0.05 s leaves it after about 0.09 s and scrolls
    static final long CONTROL_REST_NANOS = 100_000_000;
    // [px] around the bounds of a UIControl in which a lift still acts, about 70 pt. Measured on an iPhone 14 Pro,
    // where UIButton, UISwitch, and UISegmentedControl act at a lift 63-66 pt from the edge
    static final double LIFT_BAND = 70;
    private static final double SWIPE_DISTANCE = 48;
    // [px] between the taps of a double tap, as Android's 100 dp
    private static final double DOUBLE_TAP_SLOP = 100;

}
