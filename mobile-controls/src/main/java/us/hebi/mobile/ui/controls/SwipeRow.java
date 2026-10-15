package us.hebi.mobile.ui.controls;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * A row that a finger drags to the left to uncover actions behind it, like the mail lists of both
 * platforms. Let go past half of the actions or with a flick it stays open, otherwise it goes
 * back, with the sheet's spring for -mobile-motion ios and Material's standard curve for android.
 * A tap on the open row closes it, and so does a touch anywhere else: with UIKit's motion that is
 * all the touch does, with Material's it goes on to what it hit. UIKit's row follows the finger
 * past its actions, and let go past about half of its width it runs the action at the edge (a full
 * swipe). The row keeps its own taps and long-presses, a drag along it is not a tap there either, and
 * a swipe takes the press from a button in the row ({@link Gestures#CANCELED}).
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
@DefaultProperty("row")
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SwipeRow extends StackPane {

    public SwipeRow() {
        spring = new SpringTransition(PRECISION, x -> {
            if (getRow() != null) {
                getRow().setTranslateX(x);
            }
        });
        getStyleClass().add("swipe-row");
        actions.getStyleClass().add("swipe-actions");
        actions.setMaxWidth(Region.USE_PREF_SIZE);
        StackPane.setAlignment(actions, Pos.CENTER_RIGHT);
        actions.setVisible(false);
        row.addListener((obs, old, node) -> {
            actions.visibleProperty().unbind();
            actions.setVisible(false);
            if (old != null) {
                old.translateXProperty().removeListener(uncovered);
                getChildren().remove(old);
            }
            if (node != null) {
                // behind the row only while it moves away
                actions.visibleProperty().bind(node.translateXProperty().lessThan(0));
                node.translateXProperty().addListener(uncovered);
                getChildren().add(node);
            }
        });
        getChildren().add(actions);
        setClip(clip);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::dragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::released);
        addEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, this::entered);
        addEventFilter(Gestures.CANCELED, event -> canceled());
        sceneProperty().addListener((obs, old, scene) -> watch(open));
    }

    public SwipeRow(Region row) {
        this();
        setRow(row);
    }

    /**
     * What a finger drags aside, e.g. a list row
     */
    public final ObjectProperty<Region> rowProperty() {
        return row;
    }

    public final Region getRow() {
        return row.get();
    }

    public final void setRow(Region value) {
        row.set(value);
    }

    /**
     * Adds an action from the right edge inwards, e.g. "delete", which the themes draw red. It closes the row first.
     */
    public SwipeRow action(Icon icon, String text, String styleClass, Runnable action) {
        var label = new Label(text);
        label.getStyleClass().add(TextRole.LABEL.styleClass());
        var button = new VBox(icon.create(), label) {
            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!Gestures.fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        button.getStyleClass().addAll("swipe-action", styleClass);
        button.setAccessibleRole(AccessibleRole.BUTTON);
        button.setAccessibleText(text);
        Runnable tap = () -> {
            close();
            action.run();
        };
        Gestures.install(button).onTap(tap);
        if (actions.getChildren().isEmpty()) {
            HBox.setHgrow(button, Priority.ALWAYS);
            onFullSwipe = tap;
        }
        actions.getChildren().add(0, button);
        updateSwipeable();
        return this;
    }

    /**
     * Runs when a swipe left the row open, e.g. to close the one that was open before
     */
    public void setOnOpened(Runnable listener) {
        onOpened = listener;
    }

    /**
     * False closes the row and ignores drags, e.g. while the list selects
     */
    public void setSwipeEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            close();
        }
        updateSwipeable();
    }

    public boolean isOpen() {
        return open;
    }

    public void close() {
        settle(false);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    private void pressed(MouseEvent event) {
        var row = getRow();
        if (event.getButton() != MouseButton.PRIMARY || row == null) {
            return;
        }
        motion.stop();
        spring.stop();
        tracking = false;
        startX = event.getSceneX();
        startY = event.getSceneY();
        startOffset = row.getTranslateX();
        pressNanos = nanoTime.getAsLong();
        finger.press(pressNanos, startX, event.isSynthesized());
        // a tap on the open row closes it instead of reaching the row
        closing = open && row.localToScene(row.getBoundsInLocal()).contains(event.getSceneX(), event.getSceneY());
        if (closing) {
            event.consume();
        }
    }

    private void dragged(MouseEvent event) {
        if (closing) {
            event.consume();
            return;
        }
        if (!enabled || actions.getChildren().isEmpty() || Double.isNaN(startX)) {
            return;
        }
        double dx = event.getSceneX() - startX;
        if (!tracking) {
            if (Math.abs(dx) <= Gestures.TOUCH_SLOP || Math.abs(dx) <= Math.abs(event.getSceneY() - startY)) {
                return;
            }
            // a control in the row that the finger rested on keeps it, as from a scroller
            if (style.get() == Motion.Style.IOS && Gestures.isKeptByControl(event.getTarget(), this, nanoTime.getAsLong() - pressNanos)) {
                startX = Double.NaN;
                return;
            }
            tracking = true;
            cancelPress(event.getTarget());
            // not before the actions show whole, e.g. three of them in a narrow row
            fullSwipeAt = Math.max(FULL_SWIPE * getWidth(), actionsWidth());
        }
        finger.add(nanoTime.getAsLong(), event.getSceneX());

        // Free up to the actions, then at a third of the finger's speed. UIKit's row goes on with the finger, and
        // past the threshold of a full swipe the action at the edge takes the place of the others.
        double offset = Math.min(0, startOffset + dx);
        if (style.get() == Motion.Style.IOS) {
            setFull(-offset > fullSwipeAt);
        } else {
            double width = actionsWidth();
            if (offset < -width) {
                offset = -width + (offset + width) * OVERDRAG_RESISTANCE;
            }
        }
        getRow().setTranslateX(offset);
    }

    private void released(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        startX = Double.NaN;
        if (closing) {
            closing = false;
            event.consume();
            close();
            return;
        }
        if (!tracking) {
            return;
        }
        tracking = false;
        if (full) {
            setFull(false);
            onFullSwipe.run();
            return;
        }
        double width = actionsWidth();
        // [px/s] of the finger, negative to the left
        double velocity = finger.lift(nanoTime.getAsLong(), style.get());
        boolean flick = Math.abs(velocity) > FLICK_VELOCITY;
        settle(flick ? velocity < 0 : getRow().getTranslateX() < -width / 2,
                Math.max(-MAX_SETTLE_VELOCITY, Math.min(MAX_SETTLE_VELOCITY, velocity)));
    }

    // What the finger went down on lets go of the press, as when a scroller takes the touch, see Scrolling. A stock
    // button moves along with the row and would fire at the lift, on iOS also from UIControl's band around it.
    private void cancelPress(EventTarget target) {
        for (var node = target instanceof Node n ? n : null; node != null && node != this; node = node.getParent()) {
            if (node instanceof ButtonBase button) {
                button.disarm();
            }
        }
        canceling = true;
        try {
            Event.fireEvent(target, new Event(Gestures.CANCELED));
        } finally {
            canceling = false;
        }
    }

    // a stock button stays pressed until the release and would arm again when the finger comes back over it
    private void entered(MouseEvent event) {
        if (tracking) {
            event.consume();
        }
    }

    private void canceled() {
        if (canceling) {
            return;
        }
        startX = Double.NaN;
        closing = false;
        if (tracking) {
            tracking = false;
            setFull(false);
            settle(open);
        }
    }

    // the action at the edge alone, as wide as what the row uncovers
    private void setFull(boolean value) {
        if (full == value) {
            return;
        }
        full = value;
        var buttons = actions.getChildren();
        for (var button : buttons.subList(0, buttons.size() - 1)) {
            button.setVisible(!value);
            button.setManaged(!value);
        }
    }

    // [px] of the actions side by side, without the stretch of a row that is farther out
    private double actionsWidth() {
        return actions.prefWidth(-1);
    }

    // The touches of the scene while the row is open, and with UIKit's motion until the one that closed it has ended
    private void watch(boolean on) {
        var scene = on ? getScene() : null;
        if (scene == watched) {
            return;
        }
        if (watched != null) {
            watched.removeEventFilter(MouseEvent.ANY, onTouch);
        }
        watched = scene;
        if (scene != null) {
            scene.addEventFilter(MouseEvent.ANY, onTouch);
        }
    }

    private void touched(MouseEvent event) {
        var type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            swallowing = false;
            if (!open) {
                watch(false);
                return;
            }
            if (event.getButton() != MouseButton.PRIMARY || isOwn(event.getTarget())) {
                return;
            }
            swallowing = style.get() == Motion.Style.IOS;
            close();
        }
        if (swallowing && (type == MouseEvent.MOUSE_PRESSED || type == MouseEvent.MOUSE_DRAGGED
                || type == MouseEvent.MOUSE_RELEASED || type == MouseEvent.MOUSE_CLICKED)) {
            event.consume();
        }
    }

    private boolean isOwn(EventTarget target) {
        for (var node = target instanceof Node hit ? hit : null; node != null; node = node.getParent()) {
            if (node == this) {
                return true;
            }
        }
        return false;
    }

    private void settle(boolean open) {
        settle(open, spring.getStatus() == Animation.Status.RUNNING ? spring.getVelocity() : 0);
    }

    /**
     * @param velocity [px/s] the row keeps on iOS, e.g. from the finger
     */
    private void settle(boolean open, double velocity) {
        boolean opened = open && !this.open;
        this.open = open;
        if (open || !swallowing) {
            watch(open);
        }
        pseudoClassStateChanged(OPEN, open);
        double target = open ? -actionsWidth() : 0;
        motion.stop();
        var row = getRow();
        if (!Motion.isOn(this) || row == null || row.getTranslateX() == target) {
            spring.set(target);
        } else if (style.get() == Motion.Style.ANDROID) {
            spring.stop();
            motion = new Timeline(new KeyFrame(Motion.MEDIUM, new KeyValue(row.translateXProperty(), target, Motion.STANDARD)));
            motion.play();
        } else {
            if (spring.getStatus() != Animation.Status.RUNNING) {
                spring.set(row.getTranslateX());
            }
            spring.animateTo(Motion.SHEET, target, velocity);
        }
        if (opened && onOpened != null) {
            onOpened.run();
        }
    }

    private void updateSwipeable() {
        pseudoClassStateChanged(SWIPEABLE, enabled && !actions.getChildren().isEmpty());
    }

    private final HBox actions = new HBox();
    private final Rectangle clip = new Rectangle();
    private Timeline motion = new Timeline();
    private final SpringTransition spring;
    private final StyleableObjectProperty<Motion.Style> style = Motion.styleProperty(this, MOTION);
    private final ObjectProperty<Region> row = new SimpleObjectProperty<>(this, "row");
    // UIKit's actions fill what the row uncovers, the one at the edge takes what is beyond their own widths
    private final InvalidationListener uncovered = obs -> actions.setMinWidth(
            style.get() == Motion.Style.IOS ? Math.max(0, -getRow().getTranslateX()) : Region.USE_COMPUTED_SIZE);
    private final EventHandler<MouseEvent> onTouch = this::touched;
    private Scene watched;
    private Runnable onOpened;
    // the tap of the action at the edge
    private Runnable onFullSwipe;
    private boolean enabled = true;
    private boolean open;
    // the rest of the touch that closed the row from elsewhere
    private boolean swallowing;
    private boolean tracking;
    private boolean canceling;
    private boolean closing;
    // past the threshold of a full swipe, which is this far out [px]
    private boolean full;
    private double fullSwipeAt;
    private double startX = Double.NaN;
    private double startY;
    private double startOffset;
    private long pressNanos;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    // System.nanoTime, a test's own clock in its place
    LongSupplier nanoTime = System::nanoTime;

    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");
    private static final PseudoClass SWIPEABLE = PseudoClass.getPseudoClass("swipeable");
    private static final double OVERDRAG_RESISTANCE = 0.3;
    // of the row's width, UITableView runs the first action of a row let go farther out, measured at about 0.53
    private static final double FULL_SWIPE = 0.53;
    private static final double PRECISION = 0.1;
    // [px/s] sideways at the release, about what the platforms take as a fling
    private static final double FLICK_VELOCITY = 600;
    // [px/s] a faster flick would throw the row far past its actions
    private static final double MAX_SETTLE_VELOCITY = 3000;

    private static final CssMetaData<SwipeRow, Motion.Style> MOTION = Motion.styleMetaData(row -> row.style);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(StackPane.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
