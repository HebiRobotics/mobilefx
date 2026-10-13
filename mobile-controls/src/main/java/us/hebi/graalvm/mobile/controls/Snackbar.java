package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A short message about something that just happened, with at most one action, that goes away by
 * itself. Material's snackbar at the bottom on Android, fading in while it grows from 80 %; on iOS a
 * banner that slides down from the top, as iOS has no snackbar. A swipe dismisses it, a finger on it holds
 * it until it lifts. A new one on the same root sends the one showing away and follows once it is gone,
 * as Material's SnackbarManager, which keeps only the newest one waiting. The node fills the root's
 * snackbar layer and its padding keeps the bar ("bar") off the edges, so only the bar takes taps.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class Snackbar extends StackPane {

    public Snackbar(String message) {
        getStyleClass().add("snackbar");
        setPickOnBounds(false);
        setMaxHeight(Region.USE_PREF_SIZE);
        var text = new Label(message);
        text.getStyleClass().add("message");
        text.setWrapText(true);
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);
        bar.getStyleClass().add("bar");
        bar.setMaxHeight(Region.USE_PREF_SIZE);
        bar.getChildren().add(text);
        getChildren().add(bar);
        Gestures.install(bar).onSwipe(swipe -> hide());
        // Material's pauseTimeout and restoreTimeoutIfPaused, which starts the duration over
        bar.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> timeout.pause());
        bar.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (timeout.getStatus() == Animation.Status.PAUSED) {
                timeout.playFromStart();
            }
        });
        timeout.setOnFinished(event -> hide());
    }

    /**
     * A text button at the end, e.g. Undo. A tap hides the snackbar, then runs.
     */
    public Snackbar action(String text, Runnable action) {
        var button = Gestures.buttonLabel(text);
        button.getStyleClass().add("action");
        Gestures.install(button).onTap(() -> {
            hide();
            action.run();
        });
        bar.getChildren().add(button);
        return this;
    }

    /**
     * How long it shows, 4 s by default
     */
    public Snackbar duration(Duration duration) {
        timeout.setDuration(duration);
        return this;
    }

    /**
     * Shows it on the snackbar layer of the {@link MobileRoot} above the node, at the bottom on Android and
     * the top on iOS, once the one showing there has gone. A shell above the node keeps it clear of its safe
     * area and tab bar. Without a root a StackPane hosts it itself, as before there was one.
     *
     * @param from a node below the root, e.g. the shell
     */
    public void show(Node from) {
        this.from = from;
        var host = MobileRoot.host(MobileRoot.Layer.SNACKBAR, from);
        var overlays = MobileRoot.overlays(host);
        var showing = overlays.stream()
                .filter(node -> node instanceof Snackbar && node != this)
                .map(Snackbar.class::cast)
                .findFirst();
        if (showing.isPresent()) {
            if (host.getProperties().put(Snackbar.class, this) instanceof Snackbar dropped && dropped != this) {
                dropped.waitingOn = null;
            }
            waitingOn = host;
            showing.get().hide();
            return;
        }
        waitingOn = null;
        if (!overlays.contains(this)) {
            overlays.add(this);
        }
        var shell = Shell.of(from);
        if (shell != null) {
            shell.padSnackbar(this);
        }
        applyCss();
        boolean material = motion.get() == Motion.Style.ANDROID;
        // the bar's edge of the layer, and the node's of a StackPane that hosts it
        setAlignment(material ? Pos.BOTTOM_CENTER : Pos.TOP_CENTER);
        StackPane.setAlignment(this, getAlignment());
        stopMotion();
        if (Motion.isOn(this)) {
            if (material) {
                var fade = new FadeTransition(Motion.SNACKBAR_IN, bar);
                fade.setFromValue(0);
                fade.setToValue(1);
                fade.setInterpolator(Interpolator.LINEAR);
                var scale = new ScaleTransition(Motion.SNACKBAR_IN, bar);
                scale.setFromX(0.8);
                scale.setFromY(0.8);
                scale.setToX(1);
                scale.setToY(1);
                scale.setInterpolator(Motion.ENTER);
                playMotion(new ParallelTransition(fade, scale));
            } else {
                var slide = new SpringTransition(PRECISION, bar::setTranslateY);
                slide.set(-prefHeight(host.getWidth()));
                slide.animateTo(Motion.BANNER, 0);
                playMotion(slide);
            }
        }
        timeout.playFromStart();
    }

    /**
     * Goes away, or no longer shows after the one it waits for
     */
    public void hide() {
        timeout.stop();
        if (waitingOn != null) {
            waitingOn.getProperties().remove(Snackbar.class, this);
            waitingOn = null;
            return;
        }
        if (!(getParent() instanceof Region host) || leaving) {
            return;
        }
        stopMotion();
        if (!Motion.isOn(this)) {
            leave(host);
            return;
        }
        leaving = true;
        Animation exit;
        if (motion.get() == Motion.Style.ANDROID) {
            var fade = new FadeTransition(Motion.SNACKBAR_OUT, bar);
            fade.setToValue(0);
            fade.setInterpolator(Interpolator.LINEAR);
            exit = fade;
        } else {
            var slide = new SpringTransition(PRECISION, bar::setTranslateY);
            slide.set(bar.getTranslateY());
            slide.animateTo(Motion.BANNER, -prefHeight(getWidth()));
            exit = slide;
        }
        exit.setOnFinished(event -> {
            leaving = false;
            leave(host);
        });
        playMotion(exit);
    }

    private void leave(Region host) {
        MobileRoot.overlays(host).remove(this);
        if (host.getProperties().remove(Snackbar.class) instanceof Snackbar next) {
            next.waitingOn = null;
            next.show(next.from);
        }
    }

    HBox getBar() {
        return bar;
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

    private final HBox bar = new HBox();
    private final PauseTransition timeout = new PauseTransition(Duration.seconds(4));
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private Animation current;
    private boolean leaving;
    // the node it was shown from
    private Node from;
    // the layer it shows on once the one there has gone
    private Region waitingOn;

    // [px] of the slide
    private static final double PRECISION = 0.1;
    private static final CssMetaData<Snackbar, Motion.Style> MOTION = Motion.styleMetaData(snackbar -> snackbar.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(StackPane.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
