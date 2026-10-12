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
import javafx.scene.control.Label;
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
 * banner that slides down from the top, as iOS has no snackbar. A swipe dismisses it, a new one on the
 * same host replaces it. The node is as wide as the host and its padding keeps the bar ("bar") off the
 * edges, so only the bar takes taps.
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
        bar.getChildren().add(text);
        getChildren().add(bar);
        Gestures.install(bar).onSwipe(swipe -> hide());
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
     * Shows it over the host, e.g. the {@link Shell}, at the bottom on Android and the top on iOS. A
     * shell keeps it clear of its safe area and tab bar.
     */
    public void show(StackPane host) {
        for (var node : List.copyOf(host.getChildren())) {
            if (node instanceof Snackbar previous) {
                previous.timeout.stop();
                previous.stopMotion();
                host.getChildren().remove(previous);
            }
        }
        host.getChildren().add(this);
        if (host instanceof Shell shell) {
            shell.padSnackbar(this);
        }
        applyCss();
        boolean material = motion.get() == Motion.Style.ANDROID;
        StackPane.setAlignment(this, material ? Pos.BOTTOM_CENTER : Pos.TOP_CENTER);
        stopMotion();
        if (Motion.isOn(this)) {
            if (material) {
                var fade = new FadeTransition(Motion.SNACKBAR_IN, this);
                fade.setFromValue(0);
                fade.setToValue(1);
                fade.setInterpolator(Interpolator.LINEAR);
                var scale = new ScaleTransition(Motion.SNACKBAR_IN, this);
                scale.setFromX(0.8);
                scale.setFromY(0.8);
                scale.setToX(1);
                scale.setToY(1);
                scale.setInterpolator(Motion.ENTER);
                playMotion(new ParallelTransition(fade, scale));
            } else {
                var slide = new SpringTransition(PRECISION, this::setTranslateY);
                slide.set(-prefHeight(host.getWidth()));
                slide.animateTo(Motion.BANNER, 0);
                playMotion(slide);
            }
        }
        timeout.playFromStart();
    }

    public void hide() {
        timeout.stop();
        if (!(getParent() instanceof StackPane host) || !host.getChildren().contains(this) || leaving) {
            return;
        }
        stopMotion();
        if (!Motion.isOn(this)) {
            host.getChildren().remove(this);
            return;
        }
        leaving = true;
        Animation exit;
        if (motion.get() == Motion.Style.ANDROID) {
            var fade = new FadeTransition(Motion.SNACKBAR_OUT, this);
            fade.setToValue(0);
            fade.setInterpolator(Interpolator.LINEAR);
            exit = fade;
        } else {
            var slide = new SpringTransition(PRECISION, this::setTranslateY);
            slide.set(getTranslateY());
            slide.animateTo(Motion.BANNER, -getHeight());
            exit = slide;
        }
        exit.setOnFinished(event -> {
            leaving = false;
            host.getChildren().remove(this);
        });
        playMotion(exit);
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
        setOpacity(1);
        setScaleX(1);
        setScaleY(1);
        setTranslateY(0);
    }

    private final HBox bar = new HBox();
    private final PauseTransition timeout = new PauseTransition(Duration.seconds(4));
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private Animation current;
    private boolean leaving;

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
