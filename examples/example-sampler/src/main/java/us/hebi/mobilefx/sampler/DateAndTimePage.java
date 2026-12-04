package us.hebi.mobilefx.sampler;

import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.CalendarView;
import us.hebi.mobilefx.controls.DatePickerDialog;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.TimePicker;
import us.hebi.mobilefx.controls.TimePickerDialog;
import us.hebi.mobilefx.controls.WheelDatePicker;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

import static us.hebi.mobilefx.sampler.SamplerPages.OPEN;
import static us.hebi.mobilefx.sampler.SamplerPages.closeWithPage;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Date and time pickers and the calendar
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class DateAndTimePage {

    static Region create() {
        return joined(new ListSection("Date and time"), dateAndTime(), new ListSection("Calendar"), calendar());
    }

    // a form's row with the picker at its trailing edge
    private static Region dateAndTime() {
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
        return column(
                section("The locale's clock", "TimePicker"), new TimePicker(LocalTime.of(9, 41)),
                section("Date wheels", "WheelDatePicker"), new WheelDatePicker(LocalDate.of(2026, 10, 12)),
                section("Date picker", "DatePicker"), new DatePicker(LocalDate.of(2026, 12, 31)),
                section("Date dialog", "DatePickerDialog"), pick, picked);
    }

    private static Region calendar() {
        return column(section("Inline calendar", "CalendarView"), new CalendarView(LocalDate.of(2026, 10, 14)));
    }

    // The variants of the pickers. The DatePicker whose calendar the phone checks open whole on the screen, as the
    // snapshots do, comes first so that its calendar opens below it.
    static Region dateAndTimePickers() {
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
        // Compose's dialog for the Android TimePicker, by itself, on both platforms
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
        return column(
                section("Open calendar", "DatePicker"), open,
                section("24 hours in steps of 5 minutes", "TimePicker"), clock24,
                section("Mar 15 to Feb 10 next year", "WheelDatePicker"), range,
                section("12 hours", "TimePicker"), clock12,
                section("A value set later", "DatePicker"), date,
                section("Dialog, 24 hours", "TimePickerDialog"), dial,
                section("Years 2024 to 2028", "CalendarView"), calendar);
    }

    private DateAndTimePage() {
    }

}
