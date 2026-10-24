package us.hebi.mobile.ui.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalDate;

/**
 * WheelDatePicker as UIDatePicker's wheels, the iOS form, which Android borrows: a date on wheels for the month,
 * the day and the year under one band, in the order of the format locale ({@link WheelDatePickerSkin}). On Android
 * prefer DatePicker, which opens Material 3's date picker. The compact alternative to the calendar of the stock DatePicker.
 * The value changes when a wheel comes to rest, a day past the end of the month moves to its last day
 * and a date outside the range to its bound.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class WheelDatePicker extends Control {

    /**
     * Today
     */
    public WheelDatePicker() {
        this(LocalDate.now());
    }

    public WheelDatePicker(LocalDate value) {
        getStyleClass().add("wheel-date-picker");
        setValue(value);
    }

    /**
     * The picked date, null shows today
     */
    public final ObjectProperty<LocalDate> valueProperty() {
        return value;
    }

    public final LocalDate getValue() {
        return value.get();
    }

    public final void setValue(LocalDate date) {
        value.set(date);
    }

    /**
     * The first date on the wheels, 1 Jan 1900 by default and for null
     */
    public final ObjectProperty<LocalDate> minProperty() {
        return min;
    }

    public final LocalDate getMin() {
        return min.get();
    }

    public final void setMin(LocalDate date) {
        min.set(date);
    }

    /**
     * The last date on the wheels, 31 Dec 2100 by default and for null
     */
    public final ObjectProperty<LocalDate> maxProperty() {
        return max;
    }

    public final LocalDate getMax() {
        return max.get();
    }

    public final void setMax(LocalDate date) {
        max.set(date);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new WheelDatePickerSkin(this);
    }

    static final LocalDate DEFAULT_MIN = LocalDate.of(1900, 1, 1);
    static final LocalDate DEFAULT_MAX = LocalDate.of(2100, 12, 31);

    private final ObjectProperty<LocalDate> value = new SimpleObjectProperty<>(this, "value");
    private final ObjectProperty<LocalDate> min = new SimpleObjectProperty<>(this, "min", DEFAULT_MIN);
    private final ObjectProperty<LocalDate> max = new SimpleObjectProperty<>(this, "max", DEFAULT_MAX);

}
