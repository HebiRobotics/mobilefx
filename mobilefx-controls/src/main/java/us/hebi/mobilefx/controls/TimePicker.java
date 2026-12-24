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
 * Shows a time that users can change. It has no seconds. The look depends on the platform:
 * <ul>
 * <li>iOS: wheels for the hour, the minute, and, on a 12 hour clock, AM or PM ({@link WheelTimePickerSkin}). The value
 * changes when a wheel comes to rest.</li>
 * <li>Android: a field that shows the time. A tap on the field opens a {@link TimePickerDialog} with a clock dial, and
 * OK sets the value ({@link DialTimePickerSkin}).</li>
 * </ul>
 * Similar to UIDatePicker with time wheels in UIKit, and to TimePickerDialog in Compose Material 3.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class TimePicker extends Control {

    /**
     * Creates a picker with the current time, without the seconds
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
     * Whether the hours go from 0 to 23, without AM and PM. The default is the hour cycle of the format locale, such as
     * "-u-hc-h23". If the locale does not have one, the default is the way in which the locale writes times.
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
     * The minutes between two rows of the minute wheel. The default is 1. The step has to divide 60 and can be at most
     * 30, like minuteInterval of UIDatePicker. Any other value counts as 1. A time between two steps shows the step
     * below.
     * <p>
     * On Android the dial has no rows, so this sets the steps of a drag ({@link TimePickerDialog#minuteStepProperty}).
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
     * Returns the pattern of a date or a time, such as "h:mm a" or "MMM d, y". This is the pattern of the system
     * ({@link SystemServices#setSystemDateTimePatterns}) if there is one that java.time can read, or otherwise the
     * pattern of the format locale.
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
                            "using the date and time patterns of the JDK, because java.time can't read the pattern of the system \"" + system + "\": " + e.getMessage());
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

    // The hc extension is the 24 hour setting of the phone. The patterns of the JDK do not follow it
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
