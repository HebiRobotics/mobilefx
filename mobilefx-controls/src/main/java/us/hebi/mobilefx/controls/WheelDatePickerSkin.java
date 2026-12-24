package us.hebi.mobilefx.controls;

import javafx.util.StringConverter;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * The month, day, and year wheels of a {@link WheelDatePicker} with a shared band. The order follows the date format of
 * the locale. Each wheel is a {@link WheelPicker} ("wheel-picker").
 * <p>
 * The wheels only list the months and days that are in the range and in the selected month, so the days change with the
 * month and the year. The months and the days wrap around unless the range cuts some of them off. The years have ends.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = WheelDatePicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class WheelDatePickerSkin extends WheelGroupSkin<WheelDatePicker> {

    public WheelDatePickerSkin(WheelDatePicker control) {
        super(control);
        months.setAccessibleText(Messages.get("picker.month"));
        days.setAccessibleText(Messages.get("picker.day"));
        years.setAccessibleText(Messages.get("picker.year"));
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        months.setConverter(new StringConverter<>() {
            @Override
            public String toString(Month month) {
                return month == null ? "" : month.getDisplayName(TextStyle.FULL_STANDALONE, locale);
            }

            @Override
            public Month fromString(String string) {
                throw new UnsupportedOperationException();
            }
        });
        // such as "MMM d, y" in English, "dd.MM.y" in German
        var pattern = TimePicker.getPatternWithoutQuotes(FormatStyle.MEDIUM, null);
        var positions = Map.of(months, findPosition(pattern, "ML"), days, findPosition(pattern, "d"), years, findPosition(pattern, "y"));
        var wheels = new ArrayList<WheelPicker<?>>(List.of(months, days, years));
        wheels.sort(Comparator.comparing(positions::get));
        setWheels(wheels);
        updateWheels();
        registerChangeListener(control.valueProperty(), obs -> updateWheels());
        registerChangeListener(control.minProperty(), obs -> updateWheels());
        registerChangeListener(control.maxProperty(), obs -> updateWheels());
        registerChangeListener(months.selectedIndexProperty(), obs -> updateValue());
        registerChangeListener(days.selectedIndexProperty(), obs -> updateValue());
        registerChangeListener(years.selectedIndexProperty(), obs -> updateValue());
    }

    // The wheels only list the months of the selected year and the days of the selected month that are between min and
    // max.
    private void updateWheels() {
        var first = getFirstDate();
        var last = getLastDate();
        var value = getSkinnable().getValue();
        var date = clamp(value == null ? LocalDate.now() : value);
        var month = YearMonth.from(date);
        syncing = true;
        setItems(years, IntStream.rangeClosed(first.getYear(), last.getYear()).boxed().toList());
        setItems(months, IntStream.rangeClosed(
                date.getYear() == first.getYear() ? first.getMonthValue() : 1,
                date.getYear() == last.getYear() ? last.getMonthValue() : 12).mapToObj(Month::of).toList());
        setItems(days, IntStream.rangeClosed(
                month.equals(YearMonth.from(first)) ? first.getDayOfMonth() : 1,
                month.equals(YearMonth.from(last)) ? last.getDayOfMonth() : month.lengthOfMonth()).boxed().toList());
        // The month and day wheels are endless like in UIDatePicker while they list the whole year and month. The year
        // wheel has ends.
        months.setWrapAround(months.getItems().size() == 12);
        days.setWrapAround(days.getItems().size() == month.lengthOfMonth());
        years.setSelectedIndex(years.getItems().indexOf(date.getYear()));
        months.setSelectedIndex(months.getItems().indexOf(date.getMonth()));
        days.setSelectedIndex(days.getItems().indexOf(date.getDayOfMonth()));
        syncing = false;
    }

    // a day past the end of the month moves to its last day
    private void updateValue() {
        if (syncing || years.getSelectedItem() == null || months.getSelectedItem() == null || days.getSelectedItem() == null) {
            return;
        }
        var month = YearMonth.of(years.getSelectedItem(), months.getSelectedItem());
        getSkinnable().setValue(clamp(month.atDay(Math.min(days.getSelectedItem(), month.lengthOfMonth()))));
        // also if the value stays the same, because the wheels have to turn back to it
        updateWheels();
    }

    private LocalDate clamp(LocalDate date) {
        return date.isBefore(getFirstDate()) ? getFirstDate() : date.isAfter(getLastDate()) ? getLastDate() : date;
    }

    private LocalDate getFirstDate() {
        var min = getSkinnable().getMin();
        return min == null ? WheelDatePicker.DEFAULT_MIN : min;
    }

    private LocalDate getLastDate() {
        var max = getSkinnable().getMax();
        var last = max == null ? WheelDatePicker.DEFAULT_MAX : max;
        return last.isBefore(getFirstDate()) ? getFirstDate() : last;
    }

    private static <T> void setItems(WheelPicker<T> wheel, List<T> items) {
        if (!wheel.getItems().equals(items)) {
            wheel.getItems().setAll(items);
        }
    }

    private static int findPosition(String pattern, String letters) {
        int position = Integer.MAX_VALUE;
        for (char letter : letters.toCharArray()) {
            int index = pattern.indexOf(letter);
            if (index >= 0) {
                position = Math.min(position, index);
            }
        }
        return position;
    }

    private final WheelPicker<Month> months = new WheelPicker<>();
    private final WheelPicker<Integer> days = new WheelPicker<>();
    private final WheelPicker<Integer> years = new WheelPicker<>();
    private boolean syncing;

}
