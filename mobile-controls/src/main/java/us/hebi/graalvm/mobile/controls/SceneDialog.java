package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.ListChangeListener;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * A DialogPane over a scrim inside the scene, instead of the window that Dialog and Alert open, so
 * it moves like the platform's alert and stays inside the app's bounds on the phones. A button
 * closes it with its ButtonType, back or Escape through {@link Shell#back} with the cancel button's or
 * null without one, and on Android also a tap on the scrim, both unless it is not cancelable. The
 * layer ("scene-dialog") fills the host, the scrim ("scrim") lies under the pane.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SceneDialog extends StackPane {

    public SceneDialog(DialogPane pane) {
        this.pane = pane;
        getStyleClass().add("scene-dialog");
        scrim.getStyleClass().add("scrim");
        Gestures.area(scrim).onTap(() -> {
            if (motion.get() == Motion.Style.ANDROID) {
                cancel();
            }
        });
        getChildren().addAll(scrim, pane);
        pane.getButtonTypes().addListener((ListChangeListener<ButtonType>) change -> closeOnButtons());
        closeOnButtons();
    }

    /**
     * A message with buttons, like an Alert without a graphic
     *
     * @param title null for none
     */
    public static SceneDialog message(String title, String message, ButtonType... buttons) {
        var pane = new DialogPane();
        pane.setHeaderText(title);
        pane.setContentText(message);
        pane.getButtonTypes().addAll(buttons);
        return new SceneDialog(pane);
    }

    public DialogPane getDialogPane() {
        return pane;
    }

    /**
     * False keeps it on back and on Android's scrim tap, as Android's setCancelable(false), so only a
     * button closes it
     */
    public final BooleanProperty cancelableProperty() {
        return cancelable;
    }

    public final boolean isCancelable() {
        return cancelable.get();
    }

    public final void setCancelable(boolean value) {
        cancelable.set(value);
    }

    /**
     * Shows it over the host, e.g. the {@link Shell}, replacing a dialog that it shows already
     *
     * @param onResult receives the ButtonType that closed it, null when it was cancelled without a
     *                 cancel button or another dialog replaced it
     */
    public void show(StackPane host, Consumer<ButtonType> onResult) {
        for (var node : List.copyOf(host.getChildren())) {
            if (node instanceof SceneDialog previous) {
                // its caller learns that it went without a choice
                previous.stopMotion();
                previous.closing = false;
                host.getChildren().remove(previous);
                if (previous.onResult != null && previous != this) {
                    previous.onResult.accept(null);
                }
            }
        }
        closing = false;
        this.onResult = onResult;
        host.getChildren().add(this);
        applyCss();
        stopMotion();
        if (Motion.isOn(this)) {
            boolean material = motion.get() == Motion.Style.ANDROID;
            Duration duration = material ? Motion.DIALOG_IN : Motion.ALERT_IN;
            var scale = new ScaleTransition(duration, pane);
            scale.setFromX(material ? 0.8 : 1.2);
            scale.setFromY(material ? 0.8 : 1.2);
            scale.setToX(1);
            scale.setToY(1);
            scale.setInterpolator(material ? Motion.ENTER : Motion.STANDARD);
            playMotion(new ParallelTransition(fade(scrim, 0, 1, duration), fade(pane, 0, 1, duration), scale));
        }
        var button = defaultButton();
        if (button != null) {
            button.requestFocus();
        }
    }

    /**
     * Closes it with the cancel button's type, or with null without one, like Android's back
     *
     * @return false when it is not cancelable, it then stays
     */
    public boolean cancel() {
        if (!isCancelable()) {
            return false;
        }
        for (ButtonType type : pane.getButtonTypes()) {
            if (type.getButtonData().isCancelButton()) {
                close(type);
                return true;
            }
        }
        close(null);
        return true;
    }

    public void close(ButtonType result) {
        if (!(getParent() instanceof StackPane host) || closing) {
            return;
        }
        closing = true;
        stopMotion();
        Runnable done = () -> {
            closing = false;
            host.getChildren().remove(this);
            if (onResult != null) {
                onResult.accept(result);
            }
        };
        if (!Motion.isOn(this)) {
            done.run();
            return;
        }
        var exit = new ParallelTransition(fade(scrim, 1, 0, Motion.DIALOG_OUT), fade(pane, 1, 0, Motion.DIALOG_OUT));
        exit.setOnFinished(event -> done.run());
        playMotion(exit);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // the scrim over everything, the pane in the middle at a width that fits and the height for that width
    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        double x = snappedLeftInset();
        double y = snappedTopInset();
        double width = getWidth() - x - snappedRightInset();
        double height = getHeight() - y - snappedBottomInset();
        double paneWidth = snapSizeX(Math.min(width, Math.max(pane.minWidth(-1), Math.min(pane.prefWidth(-1), pane.maxWidth(-1)))));
        double paneHeight = snapSizeY(Math.min(height, pane.prefHeight(paneWidth)));
        pane.resizeRelocate(snapPositionX(x + (width - paneWidth) / 2), snapPositionY(y + (height - paneHeight) / 2),
                paneWidth, paneHeight);
    }

    private void closeOnButtons() {
        for (ButtonType type : pane.getButtonTypes()) {
            if (pane.lookupButton(type) instanceof Button button) {
                button.setOnAction(event -> close(type));
                // Escape comes through Shell.back on its release, a press must not close the dialog before
                button.setCancelButton(false);
            }
        }
    }

    private Button defaultButton() {
        for (ButtonType type : pane.getButtonTypes()) {
            if (type.getButtonData().isDefaultButton() && pane.lookupButton(type) instanceof Button button) {
                return button;
            }
        }
        return null;
    }

    private static FadeTransition fade(Node node, double from, double to, Duration duration) {
        var fade = new FadeTransition(duration, node);
        fade.setFromValue(from);
        fade.setToValue(to);
        fade.setInterpolator(Interpolator.LINEAR);
        return fade;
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
        scrim.setOpacity(1);
        pane.setOpacity(1);
        pane.setScaleX(1);
        pane.setScaleY(1);
    }

    private final DialogPane pane;
    private final Region scrim = new Region();
    private final BooleanProperty cancelable = new SimpleBooleanProperty(this, "cancelable", true);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private Consumer<ButtonType> onResult;
    private Animation current;
    private boolean closing;

    private static final CssMetaData<SceneDialog, Motion.Style> MOTION = Motion.styleMetaData(dialog -> dialog.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(StackPane.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
