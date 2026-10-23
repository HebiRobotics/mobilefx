package us.hebi.mobile.ui.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.InvalidationListener;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.List;

/**
 * Android's touch ripple (style class "ripple", the circle "wave") as the Android 16 phone plays AOSP's
 * RippleAnimationSession, solid without the sparkle of AOSP's shader. Clipped to the outer shape of
 * the control's background. It is "showing" while a wave plays, the stylesheet hides it otherwise
 * so that an idle ripple costs no render pass.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class Ripple extends Region {

    Ripple() {
        getStyleClass().add("ripple");
        wave.getStyleClass().add("wave");
        wave.setOpacity(0);
        getChildren().add(wave);
        setClip(clip);
        shapedClip.setPickOnBounds(false);
        setManaged(false);
        setMouseTransparent(true);
        enter.setOnFinished(event -> {
            if (released) {
                exit();
            }
        });
        exit.setOnFinished(event -> pseudoClassStateChanged(SHOWING, false));
    }

    /**
     * Plays while the button is armed, from the touch point by a finger, from the middle by a key. For
     * the button's skin, which places it with {@link #layoutIn} and stops it with {@link #unfollow}.
     */
    void follow(ButtonBase button) {
        this.button = button;
        // a filter, so the point is there before the behavior arms the button
        button.addEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        button.armedProperty().addListener(onArmed);
        button.addEventHandler(Gestures.CANCELED, onCanceled);
    }

    void unfollow() {
        button.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        button.armedProperty().removeListener(onArmed);
        button.removeEventHandler(Gestures.CANCELED, onCanceled);
    }

    /**
     * First among the skin's children, which LabeledSkinBase replaces when the graphic or the content
     * display changes, over the whole button
     */
    void layoutIn(List<Node> children) {
        if (children.isEmpty() || children.get(0) != this) {
            children.remove(this);
            children.add(0, this);
        }
        cover(button.getWidth(), button.getHeight(), button.getBackground());
    }

    /**
     * Covers a control of this size, clipped to its background's first fill
     */
    void cover(double width, double height, Background background) {
        resizeRelocate(0, 0, width, height);
        Insets insets = Insets.EMPTY;
        CornerRadii radii = CornerRadii.EMPTY;
        if (background != null && !background.getFills().isEmpty()) {
            var fill = background.getFills().get(0);
            insets = fill.getInsets();
            radii = fill.getRadii();
        }
        if (!radii.isUniform()) {
            // corners that differ, e.g. a grouped row's, drawn as the control draws its fill
            var outline = new Background(new BackgroundFill(Color.BLACK, radii, insets));
            if (!outline.equals(shapedClip.getBackground())) {
                shapedClip.setBackground(outline);
            }
            shapedClip.resize(width, height);
            setClip(shapedClip);
            // not a plain rectangle, cached for the opacity as below
            setCache(true);
            return;
        }
        double radius = radii.getTopLeftHorizontalRadius();
        if (radii.isTopLeftHorizontalRadiusAsPercentage()) {
            radius *= Math.min(width, height);
        }
        setClip(clip);
        clip.setX(insets.getLeft());
        clip.setY(insets.getTop());
        clip.setWidth(Math.max(0, width - insets.getLeft() - insets.getRight()));
        clip.setHeight(Math.max(0, height - insets.getTop() - insets.getBottom()));
        double arc = 2 * Math.min(radius, Math.min(clip.getWidth(), clip.getHeight()) / 2);
        clip.setArcWidth(arc);
        clip.setArcHeight(arc);
        // NGNode.renderClip applies the node's opacity twice under a clip that is not a plain rectangle
        // (see JDK-8089024), so the 10 % of a pill showed as 1 %. A cached node renders its clip at full opacity.
        setCache(arc > 0);
    }

    /**
     * Starts the wave at a point in the control, without motion it just covers the control
     */
    void press(double x, double y, boolean animated) {
        released = false;
        exit.stop();
        pseudoClassStateChanged(SHOWING, true);
        wave.setCenterX(x);
        wave.setCenterY(y);
        radius = Math.hypot(Math.max(x, getWidth() - x), Math.max(y, getHeight() - y));
        if (animated) {
            enter.playFromStart();
        } else {
            enter.stop();
            wave.setRadius(radius);
            wave.setOpacity(1);
        }
    }

    void release(boolean animated) {
        released = true;
        if (!animated) {
            enter.stop();
            exit.stop();
            wave.setOpacity(0);
            pseudoClassStateChanged(SHOWING, false);
        } else if (enter.getStatus() != Animation.Status.RUNNING) {
            exit();
        }
    }

    /**
     * Gone at once when another gesture takes the finger, e.g. a scroll, instead of finishing the enter first
     */
    void cancel() {
        release(false);
    }

    private void exit() {
        fadeFrom = wave.getOpacity();
        exit.playFromStart();
    }

    private void armedChanged() {
        boolean animated = Motion.isOn(button);
        if (button.isArmed()) {
            double x = Double.isNaN(pressX) ? button.getWidth() / 2 : pressX;
            double y = Double.isNaN(pressY) ? button.getHeight() / 2 : pressY;
            press(x, y, animated);
        } else {
            release(animated);
        }
        pressX = Double.NaN;
        pressY = Double.NaN;
    }

    private final Circle wave = new Circle();
    private final Rectangle clip = new Rectangle();
    private final Region shapedClip = new Region();
    private double radius;
    private double fadeFrom;
    private boolean released = true;
    private ButtonBase button;
    private double pressX = Double.NaN;
    private double pressY = Double.NaN;
    private final EventHandler<MouseEvent> onPress = event -> {
        pressX = event.getX();
        pressY = event.getY();
    };
    private final InvalidationListener onArmed = obs -> armedChanged();
    private final EventHandler<Event> onCanceled = event -> cancel();

    private final Transition enter = new Transition() {
        {
            setCycleDuration(ENTER);
            setInterpolator(Interpolator.LINEAR);
        }

        @Override
        protected void interpolate(double fraction) {
            double millis = fraction * ENTER.toMillis();
            wave.setRadius(radius * SPREADING.interpolate(0.0, 1.0, Math.min(1, millis / SPREAD.toMillis())));
            wave.setOpacity(Math.min(1, millis / FADE_IN.toMillis()));
        }
    };

    private final Transition exit = new Transition() {
        {
            setCycleDuration(FADE_OUT);
            setInterpolator(Interpolator.LINEAR);
        }

        @Override
        protected void interpolate(double fraction) {
            wave.setOpacity(fadeFrom * (1 - fraction));
        }
    };

    // fitted to the Android 16 phone's frames, max deviation 0.03
    private static final Interpolator SPREADING = Interpolator.SPLINE(0.3, 0, 0.4, 0.8);
    private static final Duration SPREAD = Duration.millis(240);
    private static final Duration FADE_IN = Duration.millis(90);
    // RippleAnimationSession's enter and exit, the fade out waits for the enter
    private static final Duration ENTER = Duration.millis(450);
    private static final Duration FADE_OUT = Duration.millis(375);
    private static final PseudoClass SHOWING = PseudoClass.getPseudoClass("showing");

}
