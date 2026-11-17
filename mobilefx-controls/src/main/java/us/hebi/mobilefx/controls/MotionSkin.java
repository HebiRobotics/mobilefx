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
import java.util.Collections;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Base of the skins whose parts move like the platform's: a spring for -mobile-motion ios, for android the
 * spring of -mobile-motion-scheme or with the Views scheme a duration and curve, nothing without motion, and with
 * reduced motion without a stretch or overshoot ({@link #isReduced}). CSS creates a skin named
 * in -fx-skin by reflection, so each subclass carries {@code @Reachable(condition = <its control>.class)}. On the
 * skin itself the default condition, the skin, is never reached. Public for the stylesheets' skins, not API.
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
     * -mobile-motion, from the theme
     */
    protected Motion.Scheme getMotion() {
        return motion.get();
    }

    /**
     * -mobile-motion-scheme, from the theme, for android's motion
     */
    protected MobileTheme.AndroidMotion getMotionScheme() {
        return scheme.get();
    }

    /**
     * -mobile-motion-scheme as a property, e.g. for a layout that depends on it
     */
    protected ObservableValue<MobileTheme.AndroidMotion> motionSchemeProperty() {
        return scheme;
    }

    /**
     * False without motion, then values jump ({@link Motion#isOn})
     */
    protected boolean isAnimated() {
        return Motion.isOn(getSkinnable());
    }

    /**
     * True with reduced motion, where a skin leaves out a stretch or overshoot ({@link Motion#isReduced})
     */
    protected boolean isReduced() {
        return Motion.isReduced(getSkinnable());
    }

    /**
     * A value that springs for -mobile-motion ios and follows the curve for android, stopped when the skin goes
     *
     * @param duration  of the curve, zero jumps
     * @param precision distance to the target that counts as there, in the units of the value
     * @param onValue   receives the value in every pulse
     */
    protected Value value(Spring spring, Duration duration, Interpolator curve, double precision, DoubleConsumer onValue) {
        return value(spring, duration, curve, null, precision, onValue);
    }

    /**
     * Also with Material's springs: on android the token's spring of -mobile-motion-scheme, the curve only with the Views scheme
     *
     * @param token null for the curve in every scheme
     */
    Value value(Spring spring, Duration duration, Interpolator curve, Motion.Token token, double precision, DoubleConsumer onValue) {
        var value = new Value(spring, duration, curve, token, precision, onValue);
        values.add(value);
        return value;
    }

    @Override
    public void dispose() {
        values.forEach(Value::stop);
        super.dispose();
    }

    protected class Value {

        private Value(Spring spring, Duration duration, Interpolator curve, Motion.Token token, double precision, DoubleConsumer onValue) {
            this.spring = spring;
            this.token = token;
            this.onValue = onValue;
            springing = new SpringTransition(precision, this::show);
            easing = new Transition() {
                {
                    setCycleDuration(duration);
                    setInterpolator(curve);
                }

                @Override
                protected void interpolate(double fraction) {
                    show(from + (to - from) * fraction);
                }
            };
        }

        public void animateTo(double target) {
            animateTo(target, spring);
        }

        /**
         * With another spring than the value's, e.g. a softer one after a tap
         */
        public void animateTo(double target, Spring spring) {
            boolean android = getMotion() == Motion.Scheme.ANDROID;
            // Material's spring, null with the Views scheme
            Spring material = android && token != null ? token.spring(getMotionScheme(), isReduced()) : null;
            boolean eased = android && material == null;
            if (!isAnimated() || eased && easing.getCycleDuration().lessThanOrEqualTo(Duration.ZERO)) {
                set(target);
            } else if (eased) {
                springing.stop();
                from = value;
                to = target;
                easing.playFromStart();
            } else {
                // from where the curve left it, e.g. after a switch of the theme
                easing.stop();
                if (springing.getValue() != value) {
                    springing.set(value);
                }
                springing.animateTo(material != null ? material : spring, target);
            }
        }

        /**
         * Places the value without motion, e.g. while a finger holds it
         */
        public void set(double value) {
            easing.stop();
            springing.set(value);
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

    private final List<Value> values = new ArrayList<>();
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);

    // the property is the skin's, which only the current skin of a control has
    private static final CssMetaData<Control, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof MotionSkin<?> skin ? skin.motion : null);
    private static final CssMetaData<Control, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof MotionSkin<?> skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SkinBase.getClassCssMetaData());
        list.add(MOTION);
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
