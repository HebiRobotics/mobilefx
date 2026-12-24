package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Selects a range between a low and a high value, such as a filter from 20 to 80 %. There is a thumb for each value.
 * <p>
 * The low value stays between min and high, and the high value stays between low and max. To move both values up, set
 * the high value first, because the low value stops at the old high value otherwise.
 * <p>
 * Similar to the range slider in Material 3. iOS does not have a range slider, so it looks like a UISlider with two
 * thumbs there.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class RangeSlider extends Control {

    public RangeSlider() {
        this(0, 100, 0, 100);
    }

    public RangeSlider(double min, double max, double low, double high) {
        getStyleClass().add("range-slider");
        setAccessibleRole(AccessibleRole.PARENT);
        setMin(min);
        setMax(max);
        // sets low to min first, so that high can have any value
        setLow(getMin());
        setHigh(high);
        setLow(low);
    }

    public final DoubleProperty minProperty() {
        return min;
    }

    public final double getMin() {
        return min.get();
    }

    public final void setMin(double value) {
        min.set(value);
    }

    public final DoubleProperty maxProperty() {
        return max;
    }

    public final double getMax() {
        return max.get();
    }

    public final void setMax(double value) {
        max.set(value);
    }

    /**
     * The start of the range, limited to values between min and high
     */
    public final DoubleProperty lowProperty() {
        return low;
    }

    public final double getLow() {
        return low.get();
    }

    public final void setLow(double value) {
        low.set(value);
    }

    /**
     * The end of the range, limited to values between low and max
     */
    public final DoubleProperty highProperty() {
        return high;
    }

    public final double getHigh() {
        return high.get();
    }

    public final void setHigh(double value) {
        high.set(value);
    }

    /**
     * Whether the thumbs snap to the major ticks. A thumb moves to the nearest tick when it is released, and keys move
     * it by one tick. Similar to Slider in JavaFX.
     */
    public final BooleanProperty snapToTicksProperty() {
        return snapToTicks;
    }

    public final boolean isSnapToTicks() {
        return snapToTicks.get();
    }

    public final void setSnapToTicks(boolean value) {
        snapToTicks.set(value);
    }

    /**
     * The distance between two ticks. The default is 25, the same as for Slider.
     */
    public final DoubleProperty majorTickUnitProperty() {
        return majorTickUnit;
    }

    public final double getMajorTickUnit() {
        return majorTickUnit.get();
    }

    public final void setMajorTickUnit(double value) {
        majorTickUnit.set(value);
    }

    /**
     * How far a key or a screen reader moves a thumb if the slider does not snap. The default is 10, the same as for
     * Slider.
     */
    public final DoubleProperty blockIncrementProperty() {
        return blockIncrement;
    }

    public final double getBlockIncrement() {
        return blockIncrement.get();
    }

    public final void setBlockIncrement(double value) {
        blockIncrement.set(value);
    }

    /**
     * Returns the value of the nearest tick between min and max, or the unchanged value if the slider does not snap.
     */
    public double snap(double value) {
        if (!isSnapToTicks() || getMajorTickUnit() <= 0) {
            return value;
        }
        double ticks = Math.round((value - getMin()) / getMajorTickUnit());
        return Math.clamp(getMin() + ticks * getMajorTickUnit(), getMin(), getMax());
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new RangeSliderSkin(this);
    }

    private final DoubleProperty min = new SimpleDoubleProperty(this, "min", 0) {
        @Override
        protected void invalidated() {
            if (getMax() < get()) {
                setMax(get());
            }
            if (getHigh() < get()) {
                setHigh(get());
            }
            if (getLow() < get()) {
                setLow(get());
            }
        }
    };
    private final DoubleProperty max = new SimpleDoubleProperty(this, "max", 100) {
        @Override
        protected void invalidated() {
            if (getMin() > get()) {
                setMin(get());
            }
            if (getLow() > get()) {
                setLow(get());
            }
            if (getHigh() > get()) {
                setHigh(get());
            }
        }
    };
    private final DoubleProperty low = new SimpleDoubleProperty(this, "low", 0) {
        @Override
        protected void invalidated() {
            double clamped = Math.clamp(get(), getMin(), getHigh());
            if (clamped != get()) {
                set(clamped);
            }
        }
    };
    private final DoubleProperty high = new SimpleDoubleProperty(this, "high", 100) {
        @Override
        protected void invalidated() {
            double clamped = Math.clamp(get(), getLow(), getMax());
            if (clamped != get()) {
                set(clamped);
            }
        }
    };
    private final BooleanProperty snapToTicks = new SimpleBooleanProperty(this, "snapToTicks");
    private final DoubleProperty majorTickUnit = new SimpleDoubleProperty(this, "majorTickUnit", 25);
    private final DoubleProperty blockIncrement = new SimpleDoubleProperty(this, "blockIncrement", 10);

}
