package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * Snackbar as Material 3's snackbar. iOS has no snackbar, so there it is a banner that slides down from the top. It
 * shows a short message about something that just happened, with at most one action and a close icon, and goes
 * away by itself. On Android it fades in while it grows from 80 %. It sits at the edge -mobile-side sets, by default
 * the bottom on Android and the top on iOS, where the banner slides in from that edge. A swipe dismisses it. A finger on
 * the snackbar holds it until the finger lifts.
 * <p>
 * The look depends on the platform:
 * <ul>
 * <li>Android: fades in at the bottom while it grows from 80 %</li>
 * <li>iOS: slides in from the top as a banner, because iOS has no snackbar</li>
 * </ul>
 * The CSS property -mobile-snackbar-side selects the edge, and the banner slides in from that edge.
 * <p>
 * A root shows only one snackbar at a time. A new snackbar waits until the current one and all that are already waiting
 * are gone. With {@link MobileTheme.AndroidMotion#VIEWS} a new snackbar closes the current one instead, and only the
 * newest one waits.
 * <p>
 * The node fills the snackbar layer of the root. The padding keeps the visible bar ("bar") off the edges, and only the
 * bar takes taps. Screen readers announce the message when it appears.
 * <p>
 * Similar to the snackbar in Material 3. The queue works like SnackbarHostState in Compose, also on iOS, or like
 * SnackbarManager with the Views scheme.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Snackbar extends StackPane implements Overlay {

    /**
     * How it went away, Compose's SnackbarResult
     */
    public enum Result {
        /** It timed out, was swiped, dismissed or hidden, or another one sent it away */
        DISMISSED,
        /** Its action was tapped and has run */
        ACTION_PERFORMED
    }

    // the value of -mobile-snackbar-side, which is the edge of the layer where the snackbar shows
    enum Side {
        TOP,
        BOTTOM
    }

    public Snackbar() {
        getStyleClass().add("snackbar");
        setPickOnBounds(false);
        setMaxHeight(Region.USE_PREF_SIZE);
        message.getStyleClass().addAll("message", TextRole.SUBHEADLINE.getStyleClass());
        message.setWrapText(true);
        message.setMaxWidth(Double.MAX_VALUE);
        // A screen reader reads it out as it appears. Compose's snackbar is a polite live region.
        message.setAccessibleRoleDescription("live");
        HBox.setHgrow(message, Priority.ALWAYS);
        bar.getStyleClass().add("bar");
        Skins.cacheWhileEffect(bar);
        bar.setMaxHeight(Region.USE_PREF_SIZE);
        bar.getChildren().add(message);
        getChildren().add(bar);
        actionButton.getStyleClass().addAll("action", TextRole.LABEL_LARGE.getStyleClass());
        actionButton.textProperty().bind(actionText);
        // keeps its whole label, and the message wraps beside it as in Compose
        actionButton.setMinWidth(Region.USE_PREF_SIZE);
        Gestures.install(actionButton).onTap(() -> {
            if (isShowing()) {
                close(Result.ACTION_PERFORMED);
            }
        });
        actionText.addListener((InvalidationListener) obs -> updateBar());
        dismissActionVisible.addListener((InvalidationListener) obs -> updateBar());
        Gestures.install(bar).onSwipe(swipe -> hide());
        // as pauseTimeout and restoreTimeoutIfPaused in Material, where the duration starts over
        bar.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (timeout.isPending()) {
                stopTimeout();
                held = true;
            }
        });
        bar.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (held) {
                startTimeout();
            }
        });
        parentProperty().addListener((obs, old, parent) -> {
            overlayState.update();
            if (parent == null) {
                overlayState.fireHidden();
            }
        });
    }

    public Snackbar(String message) {
        this();
        setMessage(message);
    }

    public final StringProperty messageProperty() {
        return message.textProperty();
    }

    public final String getMessage() {
        return message.getText();
    }

    public final void setMessage(String value) {
        message.setText(value);
    }

    /**
     * Sets the action's text, such as Undo, and what it runs
     */
    public Snackbar setAction(String text, Runnable action) {
        setActionText(text);
        setOnAction(event -> action.run());
        return this;
    }

    /**
     * The text of a text button at the end, such as Undo, null for none. A tap closes the snackbar, then fires
     * {@link #onActionProperty()}, then reports {@link Result#ACTION_PERFORMED}. A tap while it leaves does nothing.
     */
    public final StringProperty actionTextProperty() {
        return actionText;
    }

    public final String getActionText() {
        return actionText.get();
    }

    public final void setActionText(String value) {
        actionText.set(value);
    }

    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    /**
     * A close icon at the end, after the action, as Compose's Snackbar(withDismissAction = true). A tap closes the
     * snackbar and reports {@link Result#DISMISSED}. For example for one of an indefinite duration. On iOS it is
     * UIKit's close button.
     */
    public final BooleanProperty dismissActionVisibleProperty() {
        return dismissActionVisible;
    }

    public final boolean isDismissActionVisible() {
        return dismissActionVisible.get();
    }

    public final void setDismissActionVisible(boolean value) {
        dismissActionVisible.set(value);
    }

    // the message, then the action, then the dismiss action
    private void updateBar() {
        var children = new ArrayList<Node>(3);
        children.add(message);
        if (getActionText() != null) {
            children.add(actionButton);
        }
        if (isDismissActionVisible()) {
            if (dismiss == null) {
                dismiss = new IconButton(Icons.CLOSE, () -> {
                    if (isShowing()) {
                        hide();
                    }
                });
                dismiss.getStyleClass().add("dismiss");
                dismiss.setAccessibleText("Dismiss");
            }
            children.add(dismiss);
        }
        bar.getChildren().setAll(children);
    }

    /**
     * How long it shows, 4 s by default
     */
    public final ObjectProperty<Duration> durationProperty() {
        return duration;
    }

    public final Duration getDuration() {
        return duration.get();
    }

    public final void setDuration(Duration value) {
        duration.set(value);
    }

    /**
     * Shows a plain message as {@link #show(Node)} does, for one without an action or a result
     */
    public static Snackbar show(Node from, String message) {
        var snackbar = new Snackbar(message);
        snackbar.show(from);
        return snackbar;
    }

    /**
     * Shows the snackbar on the {@link MobileRoot} that contains the node. If another snackbar is open, this one waits
     * until the other one is gone. By default a snackbar appears at the bottom on Android and at the top on iOS
     * (-mobile-snackbar-side).
     * <p>
     * If the node is inside a {@link Shell}, the snackbar stays clear of the safe area and the tab bar. On Android a
     * snackbar at the top also stays below the top app bar of the page.
     * <p>
     * Nothing is shown if the node has been removed in the meantime, e.g., because the page was closed. A node in a
     * scene without a MobileRoot throws an IllegalStateException.
     *
     * @param from a node below the root, such as the shell
     */
    public void show(Node from) {
        showOrQueue(from, null);
    }

    /**
     * Shows it as {@link #show(Node)} does and reports once how it went away, as Compose's showSnackbar returns its
     * SnackbarResult. It reports right as it starts to leave, after the action has run, or when it closes while it
     * waits.
     *
     * @param from     a node below the root, such as the shell
     * @param onResult receives the result once
     */
    public void show(Node from, Consumer<Result> onResult) {
        showOrQueue(from, onResult);
    }

    private void showOrQueue(Node from, Consumer<Result> onResult) {
        var host = MobileRoot.findLayer(MobileRoot.Layer.SNACKBAR, from);
        if (host == null) {
            if (onResult != null) {
                onResult.accept(Result.DISMISSED);
            }
            return;
        }
        this.from = from;
        this.onResult = onResult;
        var overlays = host.getNodes();
        var shown = overlays.stream()
                .filter(node -> node instanceof Snackbar && node != this)
                .map(Snackbar.class::cast)
                .findFirst();
        if (shown.isPresent()) {
            var waiting = getWaitingSnackbars(host);
            boolean sendsAway = shown.get().isReplacedByNext();
            if (sendsAway) {
                // the newest one alone waits
                waiting.remove(this);
                for (Snackbar dropped : List.copyOf(waiting)) {
                    dropped.hide();
                }
            }
            if (!waiting.contains(this)) {
                waiting.add(this);
            }
            waitingOn = host;
            if (sendsAway) {
                shown.get().hide();
            }
            return;
        }
        waitingOn = null;
        MobileRoot.inheritStyle(this, from);
        if (!overlays.contains(this)) {
            overlays.add(this);
        }
        // The next lines read styled values, so the CSS has to be applied now. -mobile-snackbar-side selects the edge, the
        // motion style selects the animation, and the banner slides by the styled height.
        applyCss();
        pad();
        boolean material = motion.get().isAndroid();
        boolean top = isTop();
        stopMotion();
        overlayState.update();
        if (Motion.isCrossFade(this)) {
            // with cross-fade a fade replaces the growth or the slide, not measured
            playEnter(Motion.createFade(bar, 0, 1, material ? Motion.SNACKBAR_IN : Motion.CROSS_FADE));
        } else if (Motion.isAnimated(this)) {
            if (material) {
                // Compose's SnackbarHost: FastEffects and FastSpatial
                Spring effects = Motion.Token.FAST_EFFECTS.getSpring(scheme.get(), this);
                Spring spatial = Motion.Token.FAST_SPATIAL.getSpring(scheme.get(), this);
                var fade = new FadeTransition(Motion.computeDuration(effects, Motion.SNACKBAR_IN), bar);
                fade.setFromValue(0);
                fade.setToValue(1);
                fade.setInterpolator(Motion.createCurve(effects, Motion.EMPHASIZED));
                var scale = new ScaleTransition(Motion.computeDuration(spatial, Motion.SNACKBAR_IN), bar);
                scale.setFromX(0.8);
                scale.setFromY(0.8);
                scale.setToX(1);
                scale.setToY(1);
                scale.setInterpolator(Motion.createCurve(spatial, Motion.EMPHASIZED));
                playEnter(new ParallelTransition(fade, scale));
            } else {
                var slide = new SpringTransition(PRECISION, bar::setTranslateY);
                slide.setValue(top ? -prefHeight(host.getWidth()) : prefHeight(host.getWidth()));
                slide.animateTo(0, Motion.BANNER);
                playEnter(slide);
            }
        }
        startTimeout();
    }

    /**
     * Goes away, or no longer shows after the one it waits for. Reports {@link Result#DISMISSED}.
     */
    @Override
    public void hide() {
        close(Result.DISMISSED);
    }

    // above the bars and the keyboard of the shell it was shown from
    void pad() {
        // at the top or the bottom of the layer
        setAlignment(isTop() ? Pos.TOP_CENTER : Pos.BOTTOM_CENTER);
        var shell = Shell.of(from);
        if (shell != null) {
            shell.padSnackbar(this);
        } else {
            Chrome.padSnackbarAlone(this, from, isTop(), motion.get().isAndroid());
        }
    }

    private void close(Result result) {
        var report = onResult;
        onResult = null;
        startClosing();
        if (result == Result.ACTION_PERFORMED && getOnAction() != null) {
            getOnAction().handle(new ActionEvent(this, null));
        }
        if (report != null) {
            report.accept(result);
        }
    }

    private void startClosing() {
        stopTimeout();
        if (waitingOn != null) {
            getWaitingSnackbars(waitingOn).remove(this);
            waitingOn = null;
            return;
        }
        if (!(getParent() instanceof MobileRoot.LayerRegion host) || leaving) {
            return;
        }
        stopMotion();
        if (!Motion.isAnimated(this)) {
            removeAndShowNext(host);
            return;
        }
        leaving = true;
        overlayState.update();
        Animation exit;
        boolean material = motion.get().isAndroid();
        if (material || Motion.isCrossFade(this)) {
            boolean emphasized = material && !Motion.isCrossFade(this);
            Spring effects = emphasized ? Motion.Token.FAST_EFFECTS.getSpring(scheme.get(), this) : null;
            var fade = new FadeTransition(Motion.computeDuration(effects, material ? Motion.SNACKBAR_OUT : Motion.CROSS_FADE), bar);
            fade.setToValue(0);
            fade.setInterpolator(Motion.createCurve(effects, emphasized ? Motion.EMPHASIZED : Interpolator.LINEAR));
            exit = fade;
        } else {
            var slide = new SpringTransition(PRECISION, bar::setTranslateY);
            slide.setValue(bar.getTranslateY());
            slide.animateTo(isTop() ? -prefHeight(getWidth()) : prefHeight(getWidth()), Motion.BANNER);
            exit = slide;
        }
        exit.setOnFinished(event -> {
            leaving = false;
            removeAndShowNext(host);
        });
        playMotion(exit);
    }

    /**
     * On its layer. False while it waits for the one before it, and once it closes, also while it leaves.
     */
    @Override
    public final boolean isShowing() {
        return getParent() instanceof MobileRoot.LayerRegion && !leaving;
    }

    /**
     * Follows {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    /**
     * Called once it is on its layer, before its entrance motion ends
     */
    public final ObjectProperty<Runnable> onShownProperty() {
        return overlayState.onShown;
    }

    public final Runnable getOnShown() {
        return overlayState.onShown.get();
    }

    public final void setOnShown(Runnable handler) {
        overlayState.onShown.set(handler);
    }

    /**
     * Called once it has gone, after its exit motion
     */
    public final ObjectProperty<Runnable> onHiddenProperty() {
        return overlayState.onHidden;
    }

    public final Runnable getOnHidden() {
        return overlayState.onHidden.get();
    }

    public final void setOnHidden(Runnable handler) {
        overlayState.onHidden.set(handler);
    }

    private void removeAndShowNext(MobileRoot.LayerRegion host) {
        host.getNodes().remove(this);
        var next = getWaitingSnackbars(host).poll();
        // skips the ones whose node was removed while they waited
        while (next != null && MobileRoot.isDetached(next.from)) {
            next.close(Result.DISMISSED);
            next = getWaitingSnackbars(host).poll();
        }
        if (next != null) {
            next.waitingOn = null;
            next.show(next.from, next.onResult);
        }
    }

    // The Views scheme works like SnackbarManager in Views, which closes the current snackbar for a new one.
    // SnackbarHostState in Compose keeps the current one until the time is up, and so does the banner on iOS.
    private boolean isReplacedByNext() {
        return motion.get().isAndroid() && scheme.get() == MobileTheme.AndroidMotion.VIEWS;
    }

    // the ones to show on the host's layer after the one on that layer, in their order
    @SuppressWarnings("unchecked")
    private static Deque<Snackbar> getWaitingSnackbars(Region host) {
        return (Deque<Snackbar>) host.getProperties().computeIfAbsent(Snackbar.class, key -> new ArrayDeque<Snackbar>());
    }

    HBox getBar() {
        return bar;
    }

    // at the top of its layer, else at the bottom
    boolean isTop() {
        return side.get() == Side.TOP;
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    private void playMotion(Animation animation) {
        current = animation;
        animation.play();
    }

    // From the frame after the bar's first, which held it where it starts. ValueAnimator also starts its time only once
    // its first frame is drawn, and the S20 took longer for this frame than the enter lasts.
    private void playEnter(Animation enter) {
        current = enter;
        enter.play();
        enter.pause();
        enter.jumpTo(Duration.ZERO);
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (current != enter) {
                    stop();
                } else if (++pulses == 2) {
                    stop();
                    enter.play();
                }
            }

            private int pulses;
        }.start();
    }

    // From a Delay, as a PauseTransition pulses in every frame. That is 120 times a second on the iPhone for the 4 s
    // the bar stands still.
    private void startTimeout() {
        stopTimeout();
        if (!getDuration().isIndefinite()) {
            timeout.start(getDuration());
        }
    }

    private void stopTimeout() {
        held = false;
        timeout.stop();
    }

    private void stopMotion() {
        if (current != null) {
            current.stop();
            current = null;
        }
        leaving = false;
        bar.setOpacity(1);
        bar.setScaleX(1);
        bar.setScaleY(1);
        bar.setTranslateY(0);
    }

    private final Label message = new Label();
    private final HBox bar = new HBox();
    private final Label actionButton = Gestures.createButtonLabel(null);
    private final StringProperty actionText = new SimpleStringProperty(this, "actionText");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>(this, "onAction");
    private final BooleanProperty dismissActionVisible = new SimpleBooleanProperty(this, "dismissActionVisible");
    private IconButton dismiss;
    private final ObjectProperty<Duration> duration = new SimpleObjectProperty<>(this, "duration", Duration.seconds(4));
    // FX thread only: the pending timeout, held while a finger is on the bar
    private final Delay timeout = new Delay(this::hide);
    private boolean held;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
    private final StyleableObjectProperty<Side> side = new SimpleStyleableObjectProperty<>(SIDE, this, "side", DEFAULT_SIDE);
    private Animation current;
    private boolean leaving;
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    // the node it was shown from
    private Node from;
    // until it reports, then null
    private Consumer<Result> onResult;
    // the layer it shows on once the one there has gone
    private Region waitingOn;

    // [px] of the slide
    private static final double PRECISION = 0.1;
    private static final CssMetaData<Snackbar, Motion.Style> MOTION = Motion.createStyleMetaData(snackbar -> snackbar.motion);
    private static final CssMetaData<Snackbar, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(snackbar -> snackbar.scheme);
    private static final Side DEFAULT_SIDE = Motion.ANDROID ? Side.BOTTOM : Side.TOP;
    private static final CssMetaData<Snackbar, Side> SIDE = Css.createEnum("-mobile-snackbar-side", Side.class, DEFAULT_SIDE, false,
            snackbar -> snackbar.side);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION, SCHEME, SIDE);

}
