package us.hebi.mobilefx.sampler;

import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.CalendarView;
import us.hebi.mobilefx.controls.DatePickerDialog;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.TimePicker;
import us.hebi.mobilefx.controls.TimePickerDialog;
import us.hebi.mobilefx.controls.WheelDatePicker;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

import static us.hebi.mobilefx.sampler.SampleLayouts.closeWithPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createGroupHeader;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;
import static us.hebi.mobilefx.sampler.Samples.OPEN;

/**
 * Date and time pickers, and the calendar
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class DateAndTimePage {

    static Region create() {
        return createPage(createPickers(), createGroupHeader("Calendar"), createCalendar());
    }

    // the pickers, and a button that opens the date dialog, with the picked date in a row below
    private static Region createPickers() {
        var date = new SimpleObjectProperty<>(LocalDate.of(2026, 11, 3));
        var picked = new ListItem("Picked");
        picked.subtitleProperty().bind(date.map(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)::format));
        var pick = new Button("Pick a date");
        pick.setOnAction(event -> {
            var dialog = new DatePickerDialog(date.get());
            dialog.show(pick, result -> {
                if (result == ButtonType.OK) {
                    date.set(dialog.getValue());
                }
            });
            closeWithPage(pick, dialog);
        });
        return createColumn(
                createSectionTitle("The locale's clock", "TimePicker"), new TimePicker(LocalTime.of(9, 41)),
                createSectionTitle("Date wheels", "WheelDatePicker"), new WheelDatePicker(LocalDate.of(2026, 10, 12)),
                createSectionTitle("Date picker", "DatePicker"), new DatePicker(LocalDate.of(2026, 12, 31)),
                createSectionTitle("Date dialog", "DatePickerDialog"), pick, picked);
    }

    private static Region createCalendar() {
        return createColumn(createSectionTitle("Inline calendar", "CalendarView"), new CalendarView(LocalDate.of(2026, 10, 14)));
    }

    // Variants of the pickers. The DatePicker with the OPEN id comes first, so there is room for the calendar below it.
    // The snapshots and the phone checks open this calendar.
    static Region createPickerVariants() {
        var open = new DatePicker(LocalDate.of(2026, 10, 14));
        open.setId(OPEN);
        var clock24 = new TimePicker(LocalTime.of(21, 45));
        clock24.setUse24Hour(true);
        clock24.setMinuteStep(5);
        var range = new WheelDatePicker(LocalDate.of(2026, 10, 12));
        range.setMin(LocalDate.of(2026, 3, 15));
        range.setMax(LocalDate.of(2027, 2, 10));
        var clock12 = new TimePicker(LocalTime.of(11, 55));
        clock12.setUse24Hour(false);
        var date = new DatePicker();
        date.setValue(LocalDate.of(2026, 12, 31));
        // the dialog of Compose for the Android TimePicker, opened directly on both platforms
        var dial = new Button("Pick a time");
        dial.setOnAction(event -> {
            var dialog = new TimePickerDialog(LocalTime.of(21, 45));
            dialog.setUse24Hour(true);
            dialog.show(dial, result -> {
            });
            closeWithPage(dial, dialog);
        });
        var calendar = new CalendarView(LocalDate.of(2026, 10, 14));
        calendar.setMin(LocalDate.of(2024, 1, 1));
        calendar.setMax(LocalDate.of(2028, 12, 31));
        return createColumn(
                createSectionTitle("Open calendar", "DatePicker"), open,
                createSectionTitle("24 hours in steps of 5 minutes", "TimePicker"), clock24,
                createSectionTitle("Mar 15 to Feb 10 next year", "WheelDatePicker"), range,
                createSectionTitle("12 hours", "TimePicker"), clock12,
                createSectionTitle("A value set later", "DatePicker"), date,
                createSectionTitle("Dialog, 24 hours", "TimePickerDialog"), dial,
                createSectionTitle("Years 2024 to 2028", "CalendarView"), calendar);
    }

    private DateAndTimePage() {
    }

}
