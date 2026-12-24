package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.value.ObservableValue;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.Control;
import javafx.scene.control.SkinBase;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Base class of skins with parts that move like on the platform of the theme. -mobile-motion selects how the parts
 * move:
 * <ul>
 * <li>ios: with a spring</li>
 * <li>android: along a curve with a fixed duration, or with a spring of -mobile-motion-scheme if there is one for the
 * part</li>
 * </ul>
 * Without animations the parts jump, and with reduced motion they don't stretch or overshoot ({@link #isReduced}).
 * <p>
 * CSS creates a skin set in -fx-skin by reflection, so each subclass needs
 * {@code @Reachable(condition = <its control>.class)}. The default condition is the skin itself, which is never
 * reached. This class is only public for the skins in the stylesheets and is not an API for apps.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public abstract class MotionSkin<C extends Control> extends SkinBase<C> {

    protected MotionSkin(C control) {
        super(control);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    /**
     * The value of -mobile-motion, which the theme sets
     */
    protected Motion.Style getMotion() {
        return motion.get();
    }

    /**
     * -mobile-motion as a property, for example for a part that depends on the platform of the theme
     */
    protected ObservableValue<Motion.Style> motionProperty() {
        return motion;
    }

    /**
     * The value of -mobile-motion-scheme, which the theme sets. Only the android motion uses it.
     */
    protected MobileTheme.AndroidMotion getMotionScheme() {
        return scheme.get();
    }

    /**
     * -mobile-motion-scheme as a property, for example for a layout that depends on it
     */
    protected ObservableValue<MobileTheme.AndroidMotion> motionSchemeProperty() {
        return scheme;
    }

    /**
     * Whether animations are on. Without animations the values jump ({@link Motion#isAnimated}).
     */
    protected boolean isAnimated() {
        return Motion.isAnimated(getSkinnable());
    }

    /**
     * Whether reduced motion is on. The skin then leaves out stretching and overshoots ({@link Motion#isReduced}).
     */
    protected boolean isReduced() {
        return Motion.isReduced(getSkinnable());
    }

    /**
     * Creates a value that moves with a spring for -mobile-motion ios and along the curve for android. The value stops
     * when the skin is disposed.
     *
     * @param duration  of the curve, zero to jump
     * @param precision distance to the target that counts as reaching it, in the units of the value
     * @param onValue   receives the value in every pulse
     */
    protected AnimatedValue createAnimatedValue(Spring spring, Duration duration, Interpolator curve, double precision, DoubleConsumer onValue) {
        return createAnimatedValue(spring, duration, curve, null, precision, onValue);
    }

    /**
     * Same, but with the springs of Material. On android this uses the spring for the token in -mobile-motion-scheme,
     * and the curve only with the Views scheme.
     *
     * @param token null to use the curve in every scheme
     */
    AnimatedValue createAnimatedValue(Spring spring, Duration duration, Interpolator curve, Motion.Token token, double precision, DoubleConsumer onValue) {
        var value = new AnimatedValue(spring, duration, curve, token, precision, onValue);
        values.add(value);
        return value;
    }

    @Override
    public void dispose() {
        values.forEach(AnimatedValue::stop);
        super.dispose();
    }

    protected class AnimatedValue {

        private AnimatedValue(Spring spring, Duration duration, Interpolator curve, Motion.Token token, double precision, DoubleConsumer onValue) {
            this.spring = spring;
            this.token = token;
            this.onValue = onValue;
            springing = new SpringTransition(precision, this::show);
            easing = Motion.createTransition(duration, curve, fraction -> show(from + (to - from) * fraction));
        }

        public void animateTo(double target) {
            animateTo(target, spring);
        }

        /**
         * Uses a different spring than the default of the value, such as a softer one after a tap
         */
        public void animateTo(double target, Spring spring) {
            boolean android = getMotion().isAndroid();
            // Material's spring, null with the Views scheme
            Spring material = android && token != null ? token.getSpring(getMotionScheme(), isReduced()) : null;
            boolean eased = android && material == null;
            if (!isAnimated() || eased && easing.getCycleDuration().lessThanOrEqualTo(Duration.ZERO)) {
                set(target);
            } else if (eased) {
                springing.stop();
                from = value;
                to = target;
                easing.playFromStart();
            } else {
                // starts where the curve stopped, such as after a switch of the theme
                easing.stop();
                if (springing.getValue() != value) {
                    springing.setValue(value);
                }
                springing.animateTo(target, material != null ? material : spring);
            }
        }

        /**
         * Sets the value without an animation, for example while a finger holds the part
         */
        public void set(double value) {
            easing.stop();
            springing.setValue(value);
        }

        public double get() {
            return value;
        }

        public boolean isRunning() {
            return easing.getStatus() == Animation.Status.RUNNING || springing.getStatus() == Animation.Status.RUNNING;
        }

        private void stop() {
            easing.stop();
            springing.stop();
        }

        private void show(double value) {
            this.value = value;
            onValue.accept(value);
        }

        private final Spring spring;
        private final Motion.Token token;
        private final DoubleConsumer onValue;
        private final SpringTransition springing;
        private final Transition easing;
        private double value;
        private double from;
        private double to;

    }

    private final List<AnimatedValue> values = new ArrayList<>();
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);

    // the property belongs to the skin, and only the current skin of a control has it
    private static final CssMetaData<Control, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof MotionSkin<?> skin ? skin.motion : null);
    private static final CssMetaData<Control, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(
            control -> control.getSkin() instanceof MotionSkin<?> skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(SkinBase.getClassCssMetaData(),
            MOTION, SCHEME);

}
