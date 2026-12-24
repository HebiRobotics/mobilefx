package us.hebi.mobilefx.controls;

import javafx.util.StringConverter;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalTime;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/**
 * The hour, minute, and AM/PM wheels of a {@link TimePicker} with a shared band. AM/PM comes before the hour if the
 * format locale writes it first. Each wheel is a {@link WheelPicker} ("wheel-picker").
 * <p>
 * The hours and the minutes wrap around. The AM/PM wheel has ends, and it also changes when the hours pass between 11
 * and 12. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = TimePicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class WheelTimePickerSkin extends WheelGroupSkin<TimePicker> {

    public WheelTimePickerSkin(TimePicker control) {
        super(control);
        hours.setAccessibleText(Messages.get("picker.hour"));
        minutes.setAccessibleText(Messages.get("picker.minute"));
        period.setAccessibleText(Messages.get("picker.period"));
        // endless like in UIDatePicker and NumberPicker, but a full turn of the minutes does not change the hour
        hours.setWrapAround(true);
        minutes.setWrapAround(true);
        minutes.setConverter(createConverter(minute -> String.format("%02d", minute)));
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        var periods = DateTimeFormatter.ofPattern("a", locale);
        // The world-English locales of CLDR write am/pm in lowercase as in running text, and the JDK has no other form.
        // The native wheels show capitals (measured with en_AT on iOS 27, en_US already has them).
        UnaryOperator<String> symbol = text -> "en".equals(locale.getLanguage()) ? text.toUpperCase(locale) : text;
        period.getItems().setAll(symbol.apply(periods.format(LocalTime.MIDNIGHT)), symbol.apply(periods.format(LocalTime.NOON)));
        var pattern = TimePicker.getPatternWithoutQuotes(null, FormatStyle.SHORT);
        // a 24 hour locale has AM/PM in its 12 hour pattern only, "ah:mm" in China
        if (pattern.contains("H") || pattern.contains("k")) {
            pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern("hm", IsoChronology.INSTANCE, locale).replaceAll("'[^']*'", "");
        }
        periodFirst = pattern.matches("[^hHkK]*a.*");
        rebuild();
        registerChangeListener(control.use24HourProperty(), obs -> rebuild());
        registerChangeListener(control.minuteStepProperty(), obs -> rebuild());
        registerChangeListener(control.valueProperty(), obs -> updateWheels());
        registerChangeListener(hours.selectedIndexProperty(), obs -> updateValue());
        registerChangeListener(minutes.selectedIndexProperty(), obs -> updateValue());
        registerChangeListener(period.selectedIndexProperty(), obs -> updateValue());
        registerChangeListener(hours.turnCount, obs -> updatePeriod());
        registerChangeListener(hours.restCount, obs -> updateValue());
    }

    private void rebuild() {
        boolean use24Hour = getSkinnable().isUse24Hour();
        int step = getMinuteStep();
        syncing = true;
        // 0 is 12 on a 12 hour clock, so the row is the hour of the day modulo 12
        hours.setConverter(createConverter(use24Hour ? hour -> String.format("%02d", hour) : hour -> hour == 0 ? "12" : String.valueOf(hour)));
        hours.getItems().setAll(IntStream.range(0, use24Hour ? 24 : 12).boxed().toList());
        minutes.getItems().setAll(IntStream.range(0, 60 / step).mapToObj(row -> row * step).toList());
        syncing = false;
        var wheels = new ArrayList<WheelPicker<?>>(List.of(hours, minutes));
        if (!use24Hour) {
            wheels.add(periodFirst ? 0 : wheels.size(), period);
        }
        setWheels(wheels);
        updateWheels();
    }

    private void updateWheels() {
        var time = getSkinnable().getValue() == null ? LocalTime.MIDNIGHT : getSkinnable().getValue();
        syncing = true;
        hours.setSelectedIndex(getSkinnable().isUse24Hour() ? time.getHour() : time.getHour() % 12);
        minutes.setSelectedIndex(time.getMinute() / getMinuteStep());
        period.setSelectedIndex(time.getHour() < 12 ? 0 : 1);
        syncing = false;
    }

    private void updateValue() {
        if (syncing || minutes.getSelectedItem() == null) {
            return;
        }
        int hour = hours.getSelectedIndex() + (getSkinnable().isUse24Hour() ? 0 : 12 * period.getSelectedIndex());
        getSkinnable().setValue(LocalTime.of(hour, minutes.getSelectedItem()));
    }

    // AM/PM changes each time the hour wheel passes between 11 and 12 in a drag or a fling. UIDatePicker and the hour
    // spinner of TimePickerSpinnerDelegate do the same, but this is from memory and not measured. The value only
    // changes once the hour wheel rests, because until then it would combine the new half of the day with the old hour.
    private void updatePeriod() {
        boolean odd = (hours.turnCount.get() - hourTurns) % 2 != 0;
        hourTurns = hours.turnCount.get();
        if (odd && !getSkinnable().isUse24Hour()) {
            syncing = true;
            period.setSelectedIndex(1 - period.getSelectedIndex());
            syncing = false;
        }
    }

    private int getMinuteStep() {
        int step = getSkinnable().getMinuteStep();
        return step >= 1 && step <= 30 && 60 % step == 0 ? step : 1;
    }

    private static StringConverter<Integer> createConverter(IntFunction<String> text) {
        return new StringConverter<>() {
            @Override
            public String toString(Integer value) {
                return value == null ? "" : text.apply(value);
            }

            @Override
            public Integer fromString(String string) {
                throw new UnsupportedOperationException();
            }
        };
    }

    private final WheelPicker<Integer> hours = new WheelPicker<>();
    private final WheelPicker<Integer> minutes = new WheelPicker<>();
    private final WheelPicker<String> period = new WheelPicker<>();
    // where the locale puts AM/PM before the hour, such as Korean
    private final boolean periodFirst;
    private boolean syncing;
    // the turns of the hour wheel that are already included in AM/PM
    private int hourTurns;

}
