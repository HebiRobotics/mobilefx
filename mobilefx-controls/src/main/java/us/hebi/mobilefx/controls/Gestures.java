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
import javafx.util.Duration;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Tap, long-press and swipe on mouse events, which is what JavaFX synthesizes from touch on the
 * phones and what the harness robot produces on the desktop, so both run the same code. The :active
 * state is set in the press handler itself, so it renders in the next pulse. Nested targets (the
 * bulb inside a row) work because the innermost one claims the press and the outer ones see the
 * same pick result and stay out of it.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class Gestures {

    public enum Swipe {LEFT, RIGHT, UP, DOWN}

    // see claimHorizontal
    enum Claim {WAIT, YIELD, CLAIMED}

    /**
     * Makes the node a touch target with the style class tappable, e.g. for a card's pressed state
     */
    public static Gestures target(Node node) {
        node.getStyleClass().add(TAPPABLE);
        return new Gestures(node);
    }

    /**
     * Leaves the node a plain area without the tappable class, e.g. the page between its buttons
     */
    public static Gestures area(Node node) {
        return new Gestures(node);
    }

    public Gestures onTap(Runnable action) {
        this.onTap = action;
        return this;
    }

    // the node's own after the app's tap, e.g. a ListItem's ActionEvent
    Gestures afterTap(Runnable action) {
        this.afterTap = action;
        return this;
    }

    public Gestures onLongPress(Runnable action) {
        this.onLongPress = action;
        return this;
    }

    // for the long-press tooltip, which then stays away
    boolean hasLongPress() {
        return onLongPress != null;
    }

    public Gestures onSwipe(Consumer<Swipe> action) {
        this.onSwipe = action;
        return this;
    }

    /**
     * Runs the node's tap for a screen reader's FIRE unless it is disabled, from an executeAccessibleAction override
     *
     * @return false for another action or a node without a tap, which the caller passes on to super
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
     * A Label that a screen reader sees as a button, its FIRE runs the tap that {@link #install} gives it
     */
    static Label buttonLabel(String text) {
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
     * Whether a press stays with the control under it, as a touch that rested on a UIControl in a UIScrollView:
     * a button, switch, segment, stepper, slider, range slider or text field, not a row or a text area
     *
     * @param below     the scroller around it, which then leaves the touch alone for good
     * @param restNanos from the press to the drag that left the touch slop by the handlers' times, in place of which it
     *                  takes the system's samples of a finger that is down where the app hands them over
     */
    static boolean isKeptByControl(EventTarget pressed, Node below, long restNanos) {
        if (systemRest(restNanos) < CONTROL_REST_NANOS) {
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

    // a stock button knows no CANCELED and moves along under the finger, so it would stay armed and fire at the release
    static void disarm(EventTarget target, Node below) {
        for (var node = target instanceof Node n ? n : null; node != null && node != below; node = node.getParent()) {
            if (node instanceof ButtonBase button) {
                button.disarm();
            }
        }
    }

    // fires CANCELED at the pressed node, during which the canceler's own CANCELED handler can tell it apart
    static void cancel(Object by, EventTarget target) {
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
        cancel(by, target);
    }

    /**
     * Whether a drag past the touch slop is a horizontal swipe of the owner's, which then takes the press from the
     * pressed node and a vertical scroller around it. This drag goes on to them, the next ones and the release are
     * the owner's.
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
        if (dx <= dy || kept) {
            return Claim.YIELD;
        }
        cancel(by, event.getTarget());
        disarm(event.getTarget(), owner);
        return Claim.CLAIMED;
    }

    static boolean isCanceling(Object by) {
        return canceler == by;
    }

    // The handlers' times bunch while the FX thread is busy, e.g. with the press's restyle. The samples start at the
    // press or reach back a tenth of a second at least, longer than the rest.
    private static long systemRest(long handlerNanos) {
        TouchSamples touch = MobileTheme.getSystemTouch();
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
                // a View's long click
                if (MobileTheme.getPlatform() == MobileOs.ANDROID) {
                    MobileTheme.haptic(MobileTheme.Haptic.LONG_PRESS);
                }
                onLongPress.run();
            }
        });
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, pressedHandler);
        node.addEventHandler(MouseEvent.MOUSE_DRAGGED, draggedHandler);
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, releasedHandler);
        node.addEventHandler(CANCELED, canceledHandler);
    }

    // takes back what install did, e.g. for a ListItem that no longer has a handler
    void uninstall() {
        canceled();
        node.getStyleClass().remove(TAPPABLE);
        node.getProperties().remove(Gestures.class);
        node.removeEventHandler(MouseEvent.MOUSE_PRESSED, pressedHandler);
        node.removeEventHandler(MouseEvent.MOUSE_DRAGGED, draggedHandler);
        node.removeEventHandler(MouseEvent.MOUSE_RELEASED, releasedHandler);
        node.removeEventHandler(CANCELED, canceledHandler);
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || event.getPickResult() == claimed || node.isDisabled()) {
            return;
        }
        claimed = event.getPickResult();
        start = new Point2D(event.getSceneX(), event.getSceneY());
        moved = false;
        longPressed = false;
        node.pseudoClassStateChanged(CANCELED_STATE, false);
        setPressed(true);
        if (onLongPress != null) {
            longPressTimer.playFromStart();
        }
    }

    private void dragged(MouseEvent event) {
        // no press of its own, e.g. one that a handler before this one consumed
        if (start == null || !pressed && !moved) {
            return;
        }
        if (start.distance(event.getSceneX(), event.getSceneY()) > TOUCH_SLOP) {
            // a finger that moves is scrolling or swiping, not tapping
            moved = true;
            longPressTimer.stop();
            cancelPressed();
        }
    }

    private void released(MouseEvent event) {
        if (start == null || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        longPressTimer.stop();
        boolean tapped = pressed && !moved && !longPressed;
        setPressed(false);
        var delta = new Point2D(event.getSceneX(), event.getSceneY()).subtract(start);
        start = null;
        claimed = null;
        if (tapped && hasTap() && node.contains(node.sceneToLocal(event.getSceneX(), event.getSceneY()))) {
            tap();
        } else if (moved && onSwipe != null) {
            swipe(delta).ifPresent(onSwipe);
        }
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

    // another gesture took the finger, e.g. a scroll, so neither the drags nor the release act on it
    private void canceled() {
        if (start == null) {
            return;
        }
        longPressTimer.stop();
        cancelPressed();
        start = null;
        claimed = null;
    }

    // Lets go without the fade of a release: :canceled for the next CSS pass, whose rules leave the fade out, as
    // _list-item.scss on iOS. A fade that has started runs on, so a finger that leaves the slop cancels it too.
    private void cancelPressed() {
        if (!pressed) {
            return;
        }
        node.pseudoClassStateChanged(CANCELED_STATE, true);
        setPressed(false);
        // at rest after that pass, so no fade starts and a later deselect fades; without a root until the next press
        var root = MobileRoot.of(node);
        if (root != null) {
            root.afterNextLayout(() -> node.pseudoClassStateChanged(CANCELED_STATE, false));
        }
    }

    // the node's state in its next CSS pass without the theme's fades, as a canceled press lets go
    static void endFades(Node node) {
        node.pseudoClassStateChanged(CANCELED_STATE, true);
        var root = MobileRoot.of(node);
        if (root != null) {
            root.afterNextLayout(() -> node.pseudoClassStateChanged(CANCELED_STATE, false));
        }
    }

    private static Optional<Swipe> swipe(Point2D delta) {
        double dx = delta.getX(), dy = delta.getY();
        if (Math.abs(dx) >= SWIPE_DISTANCE && Math.abs(dx) > 2 * Math.abs(dy)) {
            return Optional.of(dx < 0 ? Swipe.LEFT : Swipe.RIGHT);
        }
        if (Math.abs(dy) >= SWIPE_DISTANCE && Math.abs(dy) > 2 * Math.abs(dx)) {
            return Optional.of(dy < 0 ? Swipe.UP : Swipe.DOWN);
        }
        return Optional.empty();
    }

    private void setPressed(boolean value) {
        pressed = value;
        node.pseudoClassStateChanged(ACTIVE, value);
    }

    private final Node node;
    private final PauseTransition longPressTimer = new PauseTransition(LONG_PRESS);
    private final EventHandler<MouseEvent> pressedHandler = this::pressed;
    private final EventHandler<MouseEvent> draggedHandler = this::dragged;
    private final EventHandler<MouseEvent> releasedHandler = this::released;
    private final EventHandler<Event> canceledHandler = event -> canceled();
    private Runnable onTap;
    private Runnable afterTap;
    private Runnable onLongPress;
    private Consumer<Swipe> onSwipe;
    private Point2D start;
    private boolean pressed;
    private boolean moved;
    private boolean longPressed;

    // bubbling copies of one event share the pick result, so it identifies the press across nested targets
    private static PickResult claimed;
    // the one firing CANCELED right now, see cancel
    private static Object canceler;

    /**
     * Fired at the pressed node when another gesture takes the finger over, e.g. the edge swipe back
     * or a scroll, which keeps the drags and the release from then on
     */
    public static final EventType<Event> CANCELED = new EventType<>(Event.ANY, "MOBILEFX_GESTURE_CANCELED");
    static final String TAPPABLE = "tappable";
    // not :pressed, which JavaFX sets on every node of the press chain, so the row lit up under its bulb
    static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    // only for the CSS pass in which a canceled press lets go
    static final PseudoClass CANCELED_STATE = PseudoClass.getPseudoClass("canceled");
    /**
     * How long a touch holds before it is a long press
     */
    public static final Duration LONG_PRESS = Duration.millis(450);
    /**
     * The longest gap between the taps of a double tap
     */
    public static final Duration DOUBLE_TAP = Duration.millis(300);
    /**
     * How far a finger moves before a touch is a drag, as Compose's touchSlop and Android's 8 dp
     */
    public static final double TOUCH_SLOP = 8;
    // measured on UIScrollView: a finger that rests 0.10 s on a control leaves a 10 pt slop after about 0.14 s and
    // keeps the touch, one that rests 0.05 s leaves it after about 0.09 s and scrolls
    static final long CONTROL_REST_NANOS = 100_000_000;
    // [px] around a UIControl's bounds in which a lift still acts, about 70 pt: measured on an iPhone 14 Pro, where
    // UIButton, UISwitch and UISegmentedControl act at a lift 63-66 pt from their edge
    static final double LIFT_BAND = 70;
    private static final double SWIPE_DISTANCE = 48;

}
