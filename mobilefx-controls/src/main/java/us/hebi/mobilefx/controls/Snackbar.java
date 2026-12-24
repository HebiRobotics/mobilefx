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
 * Shows a short message about something that just happened, with an optional action and an optional close icon. The
 * snackbar goes away by itself after the {@link #durationProperty()}. Swiping dismisses it early. A finger on the
 * snackbar keeps it open, and the duration starts over when the finger lifts.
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
     * How the snackbar went away. Similar to SnackbarResult in Compose.
     */
    public enum Result {
        /** The snackbar timed out, was closed by the user or the app, or was replaced by another snackbar */
        DISMISSED,
        /** The action was tapped and has already run */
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
        // Screen readers read the message when the snackbar appears, like the polite live region in Compose.
        message.setAccessibleRoleDescription("live");
        HBox.setHgrow(message, Priority.ALWAYS);
        bar.getStyleClass().add("bar");
        Skins.cacheWhileEffect(bar);
        bar.setMaxHeight(Region.USE_PREF_SIZE);
        bar.getChildren().add(message);
        getChildren().add(bar);
        actionButton.getStyleClass().addAll("action", TextRole.LABEL_LARGE.getStyleClass());
        actionButton.textProperty().bind(actionText);
        // keeps the whole label, and the message wraps beside it as in Compose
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
     * Sets the text of the action, such as Undo, and what it runs
     */
    public Snackbar setAction(String text, Runnable action) {
        setActionText(text);
        setOnAction(event -> action.run());
        return this;
    }

    /**
     * The text of the action button, such as Undo, null for none. A tap closes the snackbar, fires
     * {@link #onActionProperty()}, and then reports {@link Result#ACTION_PERFORMED}. Taps do nothing while the snackbar
     * is closing.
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
     * Whether there is a close icon at the end, after the action. This is useful for a snackbar with an indefinite
     * duration. A tap closes the snackbar and reports {@link Result#DISMISSED}. The default is false.
     * <p>
     * Similar to withDismissAction in Compose. On iOS it looks like the close button of UIKit.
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
     * How long the snackbar stays open. The default is 4 seconds.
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
     * Shows a plain message without an action or a result, see {@link #show(Node)}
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
     * Shows the snackbar like {@link #show(Node)} and reports once how it went away. The result arrives as soon as the
     * snackbar starts to close, after the action has run. A snackbar that is closed while it waits also reports a
     * result. If the node has been removed, the result is {@link Result#DISMISSED} immediately.
     * <p>
     * Similar to showSnackbar in Compose, which returns the SnackbarResult.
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
                // only the newest one waits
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
     * Closes the snackbar and reports {@link Result#DISMISSED}. A snackbar that is still waiting will not show anymore.
     */
    @Override
    public void hide() {
        close(Result.DISMISSED);
    }

    // clear of the bars and the keyboard of the shell that it was shown from
    void pad() {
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
     * Whether the snackbar is open. The value is false while the snackbar waits for another one. It turns false as soon
     * as the snackbar starts to close, even if the animation is still running.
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
     * Called once the snackbar is open, before the entrance animation ends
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
     * Called once the snackbar is gone, after the exit animation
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

    // the snackbars that wait for the current one on this layer, in the order they will show
    @SuppressWarnings("unchecked")
    private static Deque<Snackbar> getWaitingSnackbars(Region host) {
        return (Deque<Snackbar>) host.getProperties().computeIfAbsent(Snackbar.class, key -> new ArrayDeque<Snackbar>());
    }

    HBox getBar() {
        return bar;
    }

    // whether the snackbar is at the top of the layer instead of at the bottom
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

    // The first frame shows the bar in the start position, and the animation starts one frame later. ValueAnimator also
    // starts the time only once the first frame is drawn. On a Galaxy S20 this first frame took longer than the whole
    // enter animation.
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

    // Uses a Delay, because a PauseTransition pulses in every frame. On the iPhone that is 120 times a second for the
    // 4 s in which nothing moves.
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
    // the layer where this snackbar waits for the current one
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
