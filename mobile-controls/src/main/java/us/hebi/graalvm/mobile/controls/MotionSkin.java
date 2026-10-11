package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.scene.control.Control;
import javafx.scene.control.SkinBase;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Base of the skins whose parts move like the platform's: a spring on iOS, a duration and curve on
 * Android, nothing while the Animations setting is off. CSS creates a skin named in -fx-skin by
 * reflection, so each subclass carries @Reachable(condition = <its control>.class). On the skin
 * itself the default condition, the skin, is never reached.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public abstract class MotionSkin<C extends Control> extends SkinBase<C> {

    protected MotionSkin(C control) {
        super(control);
    }

    /**
     * False while the Animations setting is off, then values jump
     */
    protected boolean isAnimated() {
        return Motion.isOn(getSkinnable());
    }

    /**
     * A value that springs on iOS and follows the curve on Android, stopped when the skin goes
     *
     * @param precision distance to the target that counts as there, in the units of the value
     * @param onValue   receives the value in every pulse
     */
    protected Value value(Spring spring, Duration duration, Interpolator curve, double precision, DoubleConsumer onValue) {
        var value = new Value(spring, duration, curve, precision, onValue);
        values.add(value);
        return value;
    }

    @Override
    public void dispose() {
        values.forEach(Value::stop);
        super.dispose();
    }

    protected class Value {

        private Value(Spring spring, Duration duration, Interpolator curve, double precision, DoubleConsumer onValue) {
            this.spring = spring;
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
            if (!isAnimated()) {
                set(target);
            } else if (Motion.ANDROID) {
                from = value;
                to = target;
                easing.playFromStart();
            } else {
                springing.animateTo(spring, target);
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
        private final DoubleConsumer onValue;
        private final SpringTransition springing;
        private final Transition easing;
        private double value;
        private double from;
        private double to;

    }

    private final List<Value> values = new ArrayList<>();

}
