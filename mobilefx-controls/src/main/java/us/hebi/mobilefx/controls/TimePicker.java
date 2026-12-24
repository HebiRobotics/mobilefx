package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalTime;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * TimePicker as UIDatePicker's time wheels on iOS. On Android it is a field that opens Compose Material 3's
 * TimePickerDialog. The iOS theme shows wheels for the hour, the minute, and, on a 12 hour clock, AM or PM, under one
 * band ({@link WheelTimePickerSkin}). Its value changes when a wheel comes to rest. The Android theme shows the time in
 * a field. A tap on it opens the clock dial, and OK takes the time ({@link DialTimePickerSkin}). No seconds.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class TimePicker extends Control {

    /**
     * Now to the minute
     */
    public TimePicker() {
        this(LocalTime.now().truncatedTo(ChronoUnit.MINUTES));
    }

    public TimePicker(LocalTime value) {
        getStyleClass().add("time-picker");
        setValue(value);
    }

    /**
     * The picked time. Null shows midnight.
     */
    public final ObjectProperty<LocalTime> valueProperty() {
        return value;
    }

    public final LocalTime getValue() {
        return value.get();
    }

    public final void setValue(LocalTime time) {
        value.set(time);
    }

    /**
     * Hours 0 to 23 without an AM/PM wheel. By default the hour cycle of the format locale ("-u-hc-h23"), or how the
     * locale writes times when it has none.
     */
    public final BooleanProperty use24HourProperty() {
        return use24Hour;
    }

    public final boolean isUse24Hour() {
        return use24Hour.get();
    }

    public final void setUse24Hour(boolean value) {
        use24Hour.set(value);
    }

    /**
     * The minutes between two rows of the minute wheel, 1 by default. As UIDatePicker's minuteInterval it must divide
     * 60 and be at most 30. Other values count as 1. A minute between two steps shows on the step below. On Android's
     * dial it sets the steps of a drag ({@link TimePickerDialog#minuteStepProperty}).
     */
    public final IntegerProperty minuteStepProperty() {
        return minuteStep;
    }

    public final int getMinuteStep() {
        return minuteStep.get();
    }

    public final void setMinuteStep(int value) {
        minuteStep.set(value);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new WheelTimePickerSkin(this);
    }

    /**
     * The pattern of a date or a time, the system's where java.time reads it
     * ({@link SystemServices#setSystemDateTimePatterns}),
     * otherwise the format locale's, such as "h:mm a" or "MMM d, y"
     */
    static String getDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle) {
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        var system = MobileTheme.getSystemDateTimePattern(dateStyle, timeStyle);
        if (system != null) {
            try {
                DateTimeFormatter.ofPattern(system, locale);
                return system;
            } catch (IllegalArgumentException e) {
                if (!rejectedLogged) {
                    rejectedLogged = true;
                    System.getLogger("mobilefx-controls").log(System.Logger.Level.WARNING,
                            "the JDK's date and time patterns in place of the system's \"" + system + "\": " + e.getMessage());
                }
            }
        }
        return DateTimeFormatterBuilder.getLocalizedDateTimePattern(dateStyle, timeStyle, IsoChronology.INSTANCE, locale);
    }

    // The pattern without the quoted text, so that a letter in it is always a field. For example, "H:mm 'Uhr'" becomes
    // "H:mm".
    static String getPatternWithoutQuotes(FormatStyle dateStyle, FormatStyle timeStyle) {
        return getDateTimePattern(dateStyle, timeStyle).replaceAll("'[^']*'", "");
    }

    // the hc extension is the 24 hour setting of the phone, which the JDK patterns do not follow
    static boolean is24HourLocale() {
        var hourCycle = Locale.getDefault(Locale.Category.FORMAT).getUnicodeLocaleType("hc");
        if ("h23".equals(hourCycle) || "h24".equals(hourCycle)) {
            return true;
        }
        if ("h12".equals(hourCycle) || "h11".equals(hourCycle)) {
            return false;
        }
        var pattern = getPatternWithoutQuotes(null, FormatStyle.SHORT);
        return pattern.contains("H") || pattern.contains("k");
    }

    private final ObjectProperty<LocalTime> value = new SimpleObjectProperty<>(this, "value");
    private final BooleanProperty use24Hour = new SimpleBooleanProperty(this, "use24Hour", is24HourLocale());
    private final IntegerProperty minuteStep = new SimpleIntegerProperty(this, "minuteStep", 1);
    private static boolean rejectedLogged;

}
