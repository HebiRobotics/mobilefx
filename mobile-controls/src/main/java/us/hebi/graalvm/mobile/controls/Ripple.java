package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.geometry.Insets;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Android's touch ripple (style class "ripple", the circle "wave") as the Android 16 phone plays AOSP's
 * RippleAnimationSession: the circle spreads from the touch to the farthest corner in 240 ms, fades
 * in over 90 ms and out over 375 ms after the release, at the earliest 450 ms after the touch. Solid,
 * without the sparkle pattern of AOSP's shader. Clipped to the outer shape of the control's
 * background, the theme gives the colour and its strength.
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
        setManaged(false);
        setMouseTransparent(true);
        enter.setOnFinished(event -> {
            if (released) {
                exit();
            }
        });
    }

    /**
     * Covers a control of this size, clipped to its background's first fill
     */
    void cover(double width, double height, Background background) {
        resizeRelocate(0, 0, width, height);
        Insets insets = Insets.EMPTY;
        double radius = 0;
        if (background != null && !background.getFills().isEmpty()) {
            var fill = background.getFills().get(0);
            insets = fill.getInsets();
            var radii = fill.getRadii();
            radius = radii.getTopLeftHorizontalRadius();
            if (radii.isTopLeftHorizontalRadiusAsPercentage()) {
                radius *= Math.min(width, height);
            }
        }
        clip.setX(insets.getLeft());
        clip.setY(insets.getTop());
        clip.setWidth(Math.max(0, width - insets.getLeft() - insets.getRight()));
        clip.setHeight(Math.max(0, height - insets.getTop() - insets.getBottom()));
        double arc = 2 * Math.min(radius, Math.min(clip.getWidth(), clip.getHeight()) / 2);
        clip.setArcWidth(arc);
        clip.setArcHeight(arc);
    }

    /**
     * Starts the wave at a point in the control, without motion it just covers the control
     */
    void press(double x, double y, boolean animated) {
        released = false;
        exit.stop();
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
        } else if (enter.getStatus() != Animation.Status.RUNNING) {
            exit();
        }
    }

    private void exit() {
        fadeFrom = wave.getOpacity();
        exit.playFromStart();
    }

    private final Circle wave = new Circle();
    private final Rectangle clip = new Rectangle();
    private double radius;
    private double fadeFrom;
    private boolean released = true;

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

}
