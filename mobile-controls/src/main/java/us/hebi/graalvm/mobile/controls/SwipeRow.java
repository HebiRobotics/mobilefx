package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A row that a finger drags to the left to uncover actions behind it, like the mail lists of both
 * platforms. Let go past half of the actions or with a flick it stays open, otherwise it goes
 * back, with the sheet's spring for -mobile-motion ios and Material's standard curve for android.
 * A tap on the open row closes it. The row keeps its own taps and long-presses, a drag along it
 * is not a tap there either.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class SwipeRow extends StackPane {

    public SwipeRow(Region row) {
        this.row = row;
        spring = new SpringTransition(PRECISION, row::setTranslateX);
        getStyleClass().add("swipe-row");
        actions.getStyleClass().add("swipe-actions");
        actions.setMaxWidth(Region.USE_PREF_SIZE);
        StackPane.setAlignment(actions, Pos.CENTER_RIGHT);
        // behind the row only while it moves away
        actions.visibleProperty().bind(row.translateXProperty().lessThan(0));
        getChildren().addAll(actions, row);
        setClip(clip);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::dragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::released);
        addEventFilter(Gestures.CANCELED, event -> canceled());
    }

    /**
     * Adds an action from the right edge inwards, e.g. "delete", which the themes draw red. It closes the row first.
     */
    public SwipeRow action(Icons icon, String text, String styleClass, Runnable action) {
        var label = new Label(text);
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
        Gestures.install(button).onTap(() -> {
            close();
            action.run();
        });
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
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        motion.stop();
        spring.stop();
        tracking = false;
        startX = event.getSceneX();
        startY = event.getSceneY();
        startOffset = row.getTranslateX();
        lastX = startX;
        lastNanos = System.nanoTime();
        velocity = 0;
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
            tracking = true;
        }
        long now = System.nanoTime();
        if (now > lastNanos) {
            velocity = (event.getSceneX() - lastX) / ((now - lastNanos) * 1E-9);
        }
        lastX = event.getSceneX();
        lastNanos = now;

        // free up to the actions, then at a third of the finger's speed
        double width = actions.getWidth();
        double offset = Math.min(0, startOffset + dx);
        if (offset < -width) {
            offset = -width + (offset + width) * OVERDRAG_RESISTANCE;
        }
        row.setTranslateX(offset);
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
        double width = actions.getWidth();
        boolean flick = Math.abs(velocity) > FLICK_VELOCITY;
        settle(flick ? velocity < 0 : row.getTranslateX() < -width / 2,
                Math.max(-MAX_SETTLE_VELOCITY, Math.min(MAX_SETTLE_VELOCITY, velocity)));
    }

    private void canceled() {
        startX = Double.NaN;
        closing = false;
        if (tracking) {
            tracking = false;
            settle(open);
        }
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
        pseudoClassStateChanged(OPEN, open);
        double target = open ? -actions.getWidth() : 0;
        motion.stop();
        if (!Motion.isOn(this) || row.getTranslateX() == target) {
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

    private final Region row;
    private final HBox actions = new HBox();
    private final Rectangle clip = new Rectangle();
    private Timeline motion = new Timeline();
    private final SpringTransition spring;
    private final StyleableObjectProperty<Motion.Style> style = Motion.styleProperty(this, MOTION);
    private Runnable onOpened;
    private boolean enabled = true;
    private boolean open;
    private boolean tracking;
    private boolean closing;
    private double startX = Double.NaN;
    private double startY;
    private double startOffset;
    private double lastX;
    private long lastNanos;
    private double velocity;

    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");
    private static final PseudoClass SWIPEABLE = PseudoClass.getPseudoClass("swipeable");
    private static final double OVERDRAG_RESISTANCE = 0.3;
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
