package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;

/**
 * Clock dial with the hours or the minutes on a ring, and a selector on the picked value. On a 24-hour clock the hours
 * 12 to 23 are on an inner ring. A tap picks the nearest hour or a multiple of five minutes, and a drag picks any hour
 * or minute. Minutes are rounded to the minute step. After an hour was picked, the dial switches to the minutes
 * ({@link ClockDialSkin}).
 * <p>
 * Part of {@link TimePickerDialog}. Similar to the ClockFace of the TimePicker in Compose Material 3.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
class ClockDial extends Control {

    ClockDial() {
        getStyleClass().add("clock-dial");
    }

    /**
     * The hour from 0 to 23, also on a 12-hour clock
     */
    final IntegerProperty hourProperty() {
        return hour;
    }

    final int getHour() {
        return hour.get();
    }

    final void setHour(int value) {
        hour.set(value);
    }

    final IntegerProperty minuteProperty() {
        return minute;
    }

    final int getMinute() {
        return minute.get();
    }

    final void setMinute(int value) {
        minute.set(value);
    }

    final BooleanProperty use24HourProperty() {
        return use24Hour;
    }

    final boolean isUse24Hour() {
        return use24Hour.get();
    }

    final void setUse24Hour(boolean value) {
        use24Hour.set(value);
    }

    /**
     * Whether the ring shows the minutes instead of the hours
     */
    final BooleanProperty showingMinutesProperty() {
        return showingMinutes;
    }

    final boolean isShowingMinutes() {
        return showingMinutes.get();
    }

    final void setShowingMinutes(boolean value) {
        showingMinutes.set(value);
    }

    /**
     * The same as {@link TimePicker#minuteStepProperty}. Values that are not supported count as 1.
     */
    final IntegerProperty minuteStepProperty() {
        return minuteStep;
    }

    final int getMinuteStep() {
        int step = minuteStep.get();
        return step >= 1 && step <= 30 && 60 % step == 0 ? step : 1;
    }

    final void setMinuteStep(int value) {
        minuteStep.set(value);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new ClockDialSkin(this);
    }

    private final IntegerProperty hour = new SimpleIntegerProperty(this, "hour");
    private final IntegerProperty minute = new SimpleIntegerProperty(this, "minute");
    private final BooleanProperty use24Hour = new SimpleBooleanProperty(this, "use24Hour");
    private final BooleanProperty showingMinutes = new SimpleBooleanProperty(this, "showingMinutes");
    private final IntegerProperty minuteStep = new SimpleIntegerProperty(this, "minuteStep", 1);

}
