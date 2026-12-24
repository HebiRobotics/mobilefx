package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.ModifiableObservableListBase;
import javafx.collections.ObservableList;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * SwipeRow as UITableView's swipe actions. On Android it is Compose's SwipeToDismissBox. A finger drags the row aside
 * to uncover actions behind it at its trailing or leading edge, one side at a time, like the mail lists of both
 * platforms.
 * <p>
 * With -mobile-motion ios it takes UIKit's form. Released past half of the actions or with a flick, it stays open.
 * Otherwise it goes back with the sheet's spring. A tap on the open row closes it. So does a touch anywhere else,
 * which does nothing more. The row follows the finger past its actions. Released past about half of its width, it
 * runs the action at the edge (a full swipe).
 * <p>
 * With android it takes Material's form. The row follows the finger up to its width, with only the action at that
 * edge behind it. It goes out on Compose's tween and runs the action when released on its way out past 56 px or at
 * 125 px/s, or when held still past half its width. Otherwise it goes back. A row left in place by the action comes
 * back. The other actions of a side get no swipe on Android, as SwipeToDismissBox has a single background for each.
 * <p>
 * The row keeps its own taps and long-presses. A drag along the row is not a tap on the row either. A swipe takes the
 * press from a button in the row ({@link Gestures#CANCELED}).
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
@DefaultProperty("row")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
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
        // Pos is logical, both sides mirror under RIGHT_TO_LEFT
        StackPane.setAlignment(actions, Pos.CENTER_RIGHT);
        actions.setVisible(false);
        leadingActions.getStyleClass().addAll("swipe-actions", "leading");
        leadingActions.setMaxWidth(Region.USE_PREF_SIZE);
        StackPane.setAlignment(leadingActions, Pos.CENTER_LEFT);
        leadingActions.setVisible(false);
        row.addListener((obs, old, node) -> {
            actions.visibleProperty().unbind();
            actions.setVisible(false);
            leadingActions.visibleProperty().unbind();
            leadingActions.setVisible(false);
            if (old != null) {
                old.translateXProperty().removeListener(uncovered);
                old.backgroundProperty().removeListener(restyled);
                getChildren().remove(old);
            }
            if (node != null) {
                // Behind the row only while it moves away. translateX is mirrored with the row under RIGHT_TO_LEFT.
                actions.visibleProperty().bind(node.translateXProperty().lessThan(0));
                leadingActions.visibleProperty().bind(node.translateXProperty().greaterThan(0));
                node.translateXProperty().addListener(uncovered);
                node.backgroundProperty().addListener(restyled);
                getChildren().add(node);
            }
            updateClip();
        });
        getChildren().add(actions);
        setClip(clip);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);
        addEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, this::onMouseEntered);
        addEventFilter(Gestures.CANCELED, event -> onCanceled());
        sceneProperty().addListener((obs, old, scene) -> {
            if (open) {
                addTouchFilter();
            } else {
                removeTouchFilter();
            }
        });
        parentProperty().addListener((obs, old, parent) -> {
            if (getRow() instanceof ListItem) {
                ListItem.moveCellMark(old, parent);
            }
        });
        swipeEnabled.addListener((obs, old, enabled) -> {
            if (!enabled) {
                reset();
            }
            updateSwipeable();
        });
        actionList.addListener((InvalidationListener) obs -> onActionsChanged());
        leadingActionList.addListener((InvalidationListener) obs -> onActionsChanged());
    }

    public SwipeRow(Region row) {
        this();
        setRow(row);
    }

    /**
     * What a finger drags aside, such as a list row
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
     * The actions at the trailing edge, from the edge inwards, such as Delete. They close the row before they run. A
     * change closes the row and the next swipe shows the new ones, as UIKit asks for a row's actions at each swipe. A
     * {@link ActionStyle#DISABLED} one throws an IllegalArgumentException, as no native swipe action is disabled.
     */
    public final ObservableList<Action> getActions() {
        return actionList;
    }

    /**
     * The actions at the leading edge, from the edge inwards, such as Archive or Unread. A change closes the row.
     */
    public final ObservableList<Action> getLeadingActions() {
        return leadingActionList;
    }

    /**
     * Adds an action to {@link #getActions()}
     */
    public SwipeRow addAction(Icon icon, String text, Runnable action, ActionStyle... styles) {
        actionList.add(new Action(icon, text, action, styles));
        return this;
    }

    /**
     * Adds an action to {@link #getLeadingActions()}
     */
    public SwipeRow addLeadingAction(Icon icon, String text, Runnable action, ActionStyle... styles) {
        leadingActionList.add(new Action(icon, text, action, styles));
        return this;
    }

    // ends a swipe that is under way and closes the row, so the next swipe shows the new actions
    private void onActionsChanged() {
        if (tracking) {
            tracking = false;
            startX = Double.NaN;
        }
        setFull(null);
        rebuild(actions, actionList, true);
        rebuild(leadingActions, leadingActionList, false);
        if (leadingActions.getChildren().isEmpty()) {
            getChildren().remove(leadingActions);
        } else if (leadingActions.getParent() == null) {
            getChildren().add(0, leadingActions);
        }
        reset();
        updateSwipeable();
    }

    private void rebuild(HBox side, List<Action> list, boolean trailing) {
        var buttons = new ArrayList<Node>(list.size());
        for (Action action : list) {
            buttons.add(createActionButton(action, buttons.isEmpty()));
        }
        if (trailing) {
            Collections.reverse(buttons);
        }
        side.getChildren().setAll(buttons);
    }

    // the action at the edge stretches over the area that the row uncovers
    private Region createActionButton(Action action, boolean edge) {
        var text = action.getText();
        var label = new Label(text);
        label.getStyleClass().add(TextRole.LABEL_LARGE.getStyleClass());
        var button = new VBox(label) {
            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!Gestures.fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        if (action.getIcon() != null) {
            button.getChildren().add(0, action.getIcon().create());
        }
        button.getStyleClass().add("swipe-action");
        for (ActionStyle style : action.getStyles()) {
            switch (style) {
                case DESTRUCTIVE -> button.getStyleClass().add("destructive");
            }
        }
        button.setAccessibleRole(AccessibleRole.BUTTON);
        button.setAccessibleText(text);
        Gestures.install(button).onTap(() -> run(action));
        if (edge) {
            HBox.setHgrow(button, Priority.ALWAYS);
        }
        return button;
    }

    private void run(Action action) {
        reset();
        action.getOnAction().run();
    }

    /**
     * Called when a swipe left the row open, such as to close the one that was open before
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onOpenedProperty() {
        return onOpened;
    }

    public final EventHandler<ActionEvent> getOnOpened() {
        return onOpened.get();
    }

    public final void setOnOpened(EventHandler<ActionEvent> handler) {
        onOpened.set(handler);
    }

    /**
     * False closes the row and ignores drags, such as while the list selects
     */
    public final BooleanProperty swipeEnabledProperty() {
        return swipeEnabled;
    }

    public final boolean isSwipeEnabled() {
        return swipeEnabled.get();
    }

    public final void setSwipeEnabled(boolean enabled) {
        swipeEnabled.set(enabled);
    }

    public boolean isOpen() {
        return open;
    }

    /**
     * Closes the row, as Compose's SwipeToDismissBoxState.reset
     */
    public void reset() {
        settle(false);
    }

    /**
     * Closes the row at once without the motion, as Compose's SwipeToDismissBoxState.snapTo. For example for a list
     * cell that takes another item.
     */
    public void closeAtOnce() {
        motion.stop();
        spring.setValue(0);
        settle(false);
    }

    /**
     * Takes the row away and then runs removal, such as to drop it from its list. With -mobile-motion ios it slides out
     * while its height closes, as UITableView's deleteRows. With android it fades out and then closes, as
     * RecyclerView's DefaultItemAnimator. Without motion it goes at once. Afterwards it is closed and whole again.
     */
    public void dismiss(Runnable removal) {
        settle(false);
        motion.stop();
        spring.stop();
        var row = getRow();
        if (!Motion.isAnimated(this) || row == null) {
            finishDismiss(removal);
            return;
        }
        setMouseTransparent(true);
        if (style.get().isAndroid()) {
            motion = new Timeline(
                    new KeyFrame(Motion.ROW_FADE, new KeyValue(opacityProperty(), 0, Interpolator.EASE_BOTH), new KeyValue(shown, 1)),
                    new KeyFrame(Motion.ROW_FADE.add(Motion.ROW_CLOSE), new KeyValue(shown, 0, Interpolator.EASE_BOTH)));
        } else {
            // out at the side it was open to
            double out = row.getTranslateX() > 0 ? getWidth() : -getWidth();
            motion = new Timeline(new KeyFrame(Motion.ROW_DELETE, new KeyValue(row.translateXProperty(), out, Interpolator.EASE_BOTH),
                    new KeyValue(shown, 0, Interpolator.EASE_BOTH)));
        }
        motion.setOnFinished(event -> finishDismiss(removal));
        motion.play();
    }

    /**
     * Runs insertion, such as to put the row back into its list after an undo, and then brings it in. With
     * -mobile-motion ios it fades in while its height opens, as UITableView's insertRows. With android its height opens
     * and then it fades in, as RecyclerView's DefaultItemAnimator. Without motion it comes at once.
     */
    public void insert(Runnable insertion) {
        motion.stop();
        spring.setValue(0);
        settle(false);
        insertion.run();
        if (!Motion.isAnimated(this) || getRow() == null) {
            finishInsert();
            return;
        }
        setMouseTransparent(true);
        setOpacity(0);
        shown.set(0);
        if (style.get().isAndroid()) {
            motion = new Timeline(
                    new KeyFrame(Motion.ROW_CLOSE, new KeyValue(shown, 1, Interpolator.EASE_BOTH), new KeyValue(opacityProperty(), 0)),
                    new KeyFrame(Motion.ROW_CLOSE.add(Motion.ROW_FADE), new KeyValue(opacityProperty(), 1, Interpolator.EASE_BOTH)));
        } else {
            motion = new Timeline(new KeyFrame(Motion.ROW_DELETE, new KeyValue(opacityProperty(), 1, Interpolator.EASE_BOTH),
                    new KeyValue(shown, 1, Interpolator.EASE_BOTH)));
        }
        motion.setOnFinished(event -> finishInsert());
        motion.play();
    }

    private void finishInsert() {
        setMouseTransparent(false);
        setOpacity(1);
        shown.set(1);
    }

    // fully visible again for a list that adds the row back, such as after an undo
    private void finishDismiss(Runnable removal) {
        removal.run();
        setMouseTransparent(false);
        setOpacity(1);
        shown.set(1);
        spring.setValue(0);
    }

    // a row that closes takes its share of the height
    @Override
    protected double computeMinHeight(double width) {
        return super.computeMinHeight(width) * shown.get();
    }

    @Override
    protected double computePrefHeight(double width) {
        return super.computePrefHeight(width) * shown.get();
    }

    // and keeps its own, cut off at the bottom as UITableView's
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        var row = getRow();
        if (shown.get() < 1 && row != null) {
            double height = Math.max(row.minHeight(row.getWidth()), row.prefHeight(row.getWidth()));
            row.resizeRelocate(row.getLayoutX(), snappedTopInset(), row.getWidth(), snapSizeY(height));
        }
        cornerClip.resize(getWidth(), getHeight());
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    private void onMousePressed(MouseEvent event) {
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
        dir = getEffectiveNodeOrientation() == NodeOrientation.RIGHT_TO_LEFT ? -1 : 1;
        pressNanos = nanoTime.getAsLong();
        finger.press(pressNanos, startX, event.isSynthesized());
        // a tap on the open row closes it instead of reaching the row
        closing = open && row.localToScene(row.getBoundsInLocal()).contains(event.getSceneX(), event.getSceneY());
        // Material's row on its way out or back catches the touch at once, as anchoredDraggable's startDragImmediately
        boolean caught = !style.get().isIos() && startOffset != 0;
        if (caught) {
            tracking = true;
        }
        if (closing || caught) {
            event.consume();
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (closing) {
            event.consume();
            return;
        }
        if (!isSwipeEnabled() || (actions.getChildren().isEmpty() && leadingActions.getChildren().isEmpty()) || Double.isNaN(startX)) {
            return;
        }
        double dx = event.getSceneX() - startX;
        if (!tracking) {
            if (Math.abs(dx) <= Gestures.TOUCH_SLOP || Math.abs(dx) <= Math.abs(event.getSceneY() - startY)) {
                return;
            }
            // in a closed row, a pan or a list that can still scroll that way keeps the drag
            if (!open && Scrolling.isClaimed(event.getTarget() instanceof Node node ? node : null, this, true, -dx)) {
                startX = Double.NaN;
                return;
            }
            // a control in the row that the finger rested on keeps it, as from a scroller
            if (style.get().isIos() && Gestures.isKeptByControl(event.getTarget(), this, nanoTime.getAsLong() - pressNanos)) {
                startX = Double.NaN;
                return;
            }
            tracking = true;
            // What the finger went down on releases the press, as when a scroller takes the touch. A stock button moves
            // along with the row and would fire at the lift, on iOS also from UIControl's band around it.
            Gestures.cancelPress(this, event.getTarget(), this);
            // not before all actions are fully visible, such as three actions in a narrow row
            fullSwipeAt = Math.max(FULL_SWIPE * getWidth(), computeActionsWidth(false));
            leadingFullSwipeAt = Math.max(FULL_SWIPE * getWidth(), computeActionsWidth(true));
        }
        finger.addSample(nanoTime.getAsLong(), event.getSceneX());

        // UIKit's row goes on with the finger. Past the threshold of a full swipe the action at the edge takes the
        // place of the others. In logical px, positive uncovers the leading actions. An open row goes back to shut, not
        // on to the other side.
        double offset = startOffset + dx * dir;
        if (startOffset > 0 || actions.getChildren().isEmpty()) {
            offset = Math.max(0, offset);
        }
        if (startOffset < 0 || leadingActions.getChildren().isEmpty()) {
            offset = Math.min(0, offset);
        }
        if (style.get().isIos()) {
            var wasFull = full;
            setFull(offset < -fullSwipeAt ? actions : offset > leadingFullSwipeAt ? leadingActions : null);
            // UIKit marks the threshold with a haptic thud
            if (full != null && full != wasFull) {
                MobileTheme.playHaptic(MobileTheme.Haptic.THRESHOLD);
            }
        } else {
            // Material's row goes with the finger as far as SwipeToDismissBox's anchors at its width
            offset = Math.max(-getWidth(), Math.min(getWidth(), offset));
            setFull(offset < 0 ? actions : offset > 0 ? leadingActions : null);
        }
        getRow().setTranslateX(offset);
    }

    private void onMouseReleased(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        startX = Double.NaN;
        if (closing) {
            closing = false;
            event.consume();
            reset();
            return;
        }
        if (!tracking) {
            return;
        }
        tracking = false;
        if (!style.get().isIos()) {
            finishAndroidSwipe();
            return;
        }
        if (full != null) {
            var edge = (full == leadingActions ? leadingActionList : actionList).get(0);
            setFull(null);
            run(edge);
            return;
        }
        double offset = getRow().getTranslateX();
        leading = offset > 0 || actions.getChildren().isEmpty();
        double width = computeActionsWidth(leading);
        // [logical px/s] of the finger, negative toward the leading edge
        double velocity = finger.getReleaseVelocity(nanoTime.getAsLong(), style.get()) * dir;
        boolean flick = Math.abs(velocity) > FLICK_VELOCITY;
        setOpen(flick ? (leading ? velocity > 0 : velocity < 0) : Math.abs(offset) > width / 2,
                Math.max(-MAX_SETTLE_VELOCITY, Math.min(MAX_SETTLE_VELOCITY, velocity)));
    }

    // Material's row ends at 0 or a full width out, picked like in computeTarget of anchoredDraggable
    private void finishAndroidSwipe() {
        var row = getRow();
        double offset = row.getTranslateX();
        double out = Math.abs(offset);
        // [logical px/s] of the finger, positive toward the edge the row moves to
        double velocity = finger.getReleaseVelocity(nanoTime.getAsLong(), style.get()) * dir * Math.signum(offset);
        boolean dismiss = offset != 0 && (velocity == 0 ? out >= getWidth() / 2
                : Math.abs(velocity) >= DISMISS_VELOCITY ? velocity > 0
                : velocity > 0 ? out >= DISMISS_DISTANCE : getWidth() - out < DISMISS_DISTANCE);
        if (!dismiss) {
            settle(false);
            return;
        }
        var edge = (offset > 0 ? leadingActionList : actionList).get(0);
        if (!Motion.isAnimated(this)) {
            run(edge);
            return;
        }
        motion.stop();
        spring.stop();
        // AnchoredDraggableDefaults.SnapAnimationSpec, Compose's tween(): 300 ms on FastOutSlowInEasing
        motion = new Timeline(new KeyFrame(Motion.LONG, new KeyValue(row.translateXProperty(), Math.copySign(getWidth(), offset), Motion.FAST_OUT_SLOW_IN)));
        motion.setOnFinished(event -> run(edge));
        motion.play();
    }

    // a stock button stays pressed until the release and would arm again if the finger comes back over it
    private void onMouseEntered(MouseEvent event) {
        if (tracking) {
            event.consume();
        }
    }

    private void onCanceled() {
        if (Gestures.isCanceling(this)) {
            return;
        }
        startX = Double.NaN;
        closing = false;
        if (tracking) {
            tracking = false;
            setFull(null);
            settle(open);
        }
    }

    // only the action at the edge of a side, as wide as what the row uncovers, or null for all of them
    private void setFull(HBox side) {
        if (full == side) {
            return;
        }
        if (full != null) {
            showAllButEdge(full, true);
        }
        full = side;
        if (side != null) {
            showAllButEdge(side, false);
        }
    }

    private void showAllButEdge(HBox side, boolean visible) {
        var buttons = side.getChildren();
        var others = side == actions ? buttons.subList(0, buttons.size() - 1) : buttons.subList(1, buttons.size());
        for (var button : others) {
            Nodes.setShown(button, visible);
        }
    }

    // [px] the width of the actions next to each other, without the stretching for a row that is farther out
    private double computeActionsWidth(boolean leading) {
        return (leading ? leadingActions : actions).prefWidth(-1);
    }

    // The touches of the scene while the row is open. With UIKit's motion also until the touch that closed it ended.
    // An open row that changes its scene takes the filter along, and one without a scene has none.
    private void addTouchFilter() {
        var scene = getScene();
        if (scene == watched) {
            return;
        }
        removeTouchFilter();
        watched = scene;
        if (scene != null) {
            scene.addEventFilter(MouseEvent.ANY, onTouch);
        }
    }

    private void removeTouchFilter() {
        if (watched != null) {
            watched.removeEventFilter(MouseEvent.ANY, onTouch);
            watched = null;
        }
    }

    private void onTouch(MouseEvent event) {
        var type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            swallowing = false;
            if (!open) {
                removeTouchFilter();
                return;
            }
            if (event.getButton() != MouseButton.PRIMARY || isOwn(event.getTarget())) {
                return;
            }
            swallowing = style.get().isIos();
            reset();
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
        setOpen(open, spring.getStatus() == Animation.Status.RUNNING ? spring.getVelocity() : 0);
    }

    /**
     * @param velocity [px/s] the row keeps on iOS, such as from the finger
     */
    private void setOpen(boolean open, double velocity) {
        boolean opened = open && !this.open;
        this.open = open;
        if (open) {
            addTouchFilter();
        } else if (!swallowing) {
            removeTouchFilter();
        }
        pseudoClassStateChanged(OPEN, open);
        double target = !open ? 0 : leading ? computeActionsWidth(true) : -computeActionsWidth(false);
        motion.stop();
        var row = getRow();
        if (!Motion.isAnimated(this) || row == null || row.getTranslateX() == target) {
            spring.setValue(target);
        } else if (style.get().isAndroid()) {
            spring.stop();
            motion = new Timeline(new KeyFrame(Motion.MEDIUM, new KeyValue(row.translateXProperty(), target, Motion.STANDARD)));
            motion.play();
        } else {
            if (spring.getStatus() != Animation.Status.RUNNING) {
                spring.setValue(row.getTranslateX());
            }
            spring.animateTo(target, Motion.SHEET, velocity);
        }
        if (opened && getOnOpened() != null) {
            getOnOpened().handle(new ActionEvent(this, null));
        }
    }

    // The actions take the row's corners while they show, such as those of a card's first row, as UIKit clips them to
    // the section. A shaped clip costs a mask on every frame, so a row at rest keeps the rectangle.
    private void updateClip() {
        var row = getRow();
        var fills = row == null || row.getTranslateX() == 0 || row.getBackground() == null ? null : row.getBackground().getFills();
        var radii = fills == null || fills.isEmpty() ? CornerRadii.EMPTY : fills.get(0).getRadii();
        if (radii.equals(CornerRadii.EMPTY)) {
            setClip(clip);
            return;
        }
        var shape = cornerClip.getBackground();
        if (shape == null || !radii.equals(shape.getFills().get(0).getRadii())) {
            cornerClip.setBackground(new Background(new BackgroundFill(Color.BLACK, radii, null)));
        }
        cornerClip.resize(getWidth(), getHeight());
        setClip(cornerClip);
    }

    private void updateSwipeable() {
        pseudoClassStateChanged(SWIPEABLE, isSwipeEnabled() && !(actions.getChildren().isEmpty() && leadingActions.getChildren().isEmpty()));
    }

    // at the trailing edge
    private final HBox actions = new HBox();
    private final HBox leadingActions = new HBox();
    private final Rectangle clip = new Rectangle();
    private final Region cornerClip = new Region();
    private Timeline motion = new Timeline();
    // of its height that a dismissed row still takes
    private final DoubleProperty shown = new SimpleDoubleProperty(this, "shown", 1) {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private final SpringTransition spring;
    private final StyleableObjectProperty<Motion.Style> style = Motion.createStyleProperty(this, MOTION);
    private final ObjectProperty<Region> row = new SimpleObjectProperty<>(this, "row");
    // UIKit's actions fill what the row uncovers, and the one at the edge takes what is beyond their own widths.
    // Material's single action does the same.
    private final InvalidationListener uncovered = obs -> {
        boolean fill = style.get().isIos() || this.full != null;
        actions.setMinWidth(fill ? Math.max(0, -getRow().getTranslateX()) : Region.USE_COMPUTED_SIZE);
        leadingActions.setMinWidth(fill ? Math.max(0, getRow().getTranslateX()) : Region.USE_COMPUTED_SIZE);
        updateClip();
    };
    // an open row takes the corners of its new place, such as once the row above it is gone
    private final ChangeListener<Background> restyled = (obs, old, background) -> updateClip();
    private final EventHandler<MouseEvent> onTouch = this::onTouch;
    private Scene watched;
    private final ObjectProperty<EventHandler<ActionEvent>> onOpened = new SimpleObjectProperty<>(this, "onOpened");
    private final ObservableList<Action> actionList = new SwipeActions();
    private final ObservableList<Action> leadingActionList = new SwipeActions();
    private final BooleanProperty swipeEnabled = new SimpleBooleanProperty(this, "swipeEnabled", true);
    private boolean open;
    // the side that is open or was last
    private boolean leading;
    // the rest of the touch that closed the row from elsewhere
    private boolean swallowing;
    private boolean tracking;
    private boolean closing;
    // the side past the threshold of a full swipe, which is this far out [px], or the one Material's row moved to
    private HBox full;
    private double fullSwipeAt;
    private double leadingFullSwipeAt;
    private double startX = Double.NaN;
    private double startY;
    private double startOffset;
    // +1 for LEFT_TO_RIGHT, -1 for RIGHT_TO_LEFT, from scene px to the row's
    private int dir = 1;
    private long pressNanos;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;

    private static final PseudoClass OPEN = PseudoClass.getPseudoClass("open");
    private static final PseudoClass SWIPEABLE = PseudoClass.getPseudoClass("swipeable");
    // of the row's width. UITableView runs the first action of a row released farther out, measured at about 0.53.
    private static final double FULL_SWIPE = 0.53;
    private static final double PRECISION = 0.1;
    // [px/s] sideways at the release, about what the platforms take as a fling
    private static final double FLICK_VELOCITY = 600;
    // [px/s] a faster flick would throw the row far past its actions
    private static final double MAX_SETTLE_VELOCITY = 3000;
    // [px] and [px/s] toward an edge past which Material's row goes out, SwipeToDismissBoxDefaults.positionalThreshold
    // and anchoredDraggable's AnchoredDraggableMinFlingVelocity
    private static final double DISMISS_DISTANCE = 56;
    private static final double DISMISS_VELOCITY = 125;

    private static final CssMetaData<SwipeRow, Motion.Style> MOTION = Motion.createStyleMetaData(row -> row.style);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION);

    // rejects a disabled action before it is added
    private static final class SwipeActions extends ModifiableObservableListBase<Action> {

        @Override
        public Action get(int index) {
            return list.get(index);
        }

        @Override
        public int size() {
            return list.size();
        }

        @Override
        protected void doAdd(int index, Action element) {
            list.add(index, check(element));
        }

        @Override
        protected Action doSet(int index, Action element) {
            return list.set(index, check(element));
        }

        @Override
        protected Action doRemove(int index) {
            return list.remove(index);
        }

        private static Action check(Action action) {
            if (action.getStyles().contains(ActionStyle.DISABLED)) {
                throw new IllegalArgumentException("A swipe action cannot be disabled: " + action.getText());
            }
            return action;
        }

        private final List<Action> list = new ArrayList<>();

    }

}
