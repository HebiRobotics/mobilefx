package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalDate;

/**
 * Shows a date on wheels for the month, the day, and the year. The order of the wheels follows the format locale. The
 * value changes when a wheel comes to rest. If the new month is too short for the selected day, the day moves to the
 * end of the month. For a value outside of the range, the wheels show the nearest bound. The value itself only changes
 * once a wheel is turned.
 * <p>
 * The wheels are a compact alternative to the calendar of a DatePicker. They also work on Android, but a DatePicker is
 * the better choice there because it opens the date picker of Material 3.
 * <p>
 * Similar to UIDatePicker with date wheels in UIKit.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class WheelDatePicker extends Control {

    /**
     * Creates a picker with the current date
     */
    public WheelDatePicker() {
        this(LocalDate.now());
    }

    public WheelDatePicker(LocalDate value) {
        getStyleClass().add("wheel-date-picker");
        setValue(value);
    }

    /**
     * The picked date. Null shows today.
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
     * The first date on the wheels. The default is 1 Jan 1900, which is also used for null.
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
     * The last date on the wheels. The default is 31 Dec 2100, which is also used for null.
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
