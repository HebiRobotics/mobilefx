package us.hebi.mobile.ui.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobile.ui.controls.TimePickerTest.*;

/**
 * Month, day and year wheels in the locale's order, the day clamped to the month, the wheels kept in
 * the range
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class WheelDatePickerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void wheelsInLocaleOrder() {
        FxPlatform.runAndWait(() -> {
            var picker = new WheelDatePicker(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.IOS, picker);
            var wheels = wheels(picker);
            assertEquals(List.of("Month", "Day", "Year"), wheels.stream().map(Node::getAccessibleText).toList());
            assertEquals(List.of("October", "12", "2026"), wheels.stream().map(TimePickerTest::text).toList());
            wheels.get(2).setSelectedIndex(wheels.get(2).getItems().indexOf(2030));
            assertEquals(LocalDate.of(2030, 10, 12), picker.getValue());
        });
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);
            FxPlatform.runAndWait(() -> {
                var picker = new WheelDatePicker(LocalDate.of(2026, 10, 12));
                layOut(MobileOs.ANDROID, picker);
                assertEquals(List.of("Day", "Month", "Year"), wheels(picker).stream().map(Node::getAccessibleText).toList());
                assertEquals("Oktober", text(wheels(picker).get(1)));
            });
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    // the system's medium date in place of the JDK's, here the US's with the month first
    @Test
    public void wheelsInSystemOrder() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            MobileTheme.setSystemDateTimePatterns((date, time) -> date == FormatStyle.MEDIUM ? "dd.MM.y" : null);
            FxPlatform.runAndWait(() -> {
                var picker = new WheelDatePicker(LocalDate.of(2026, 10, 14));
                layOut(MobileOs.IOS, picker);
                assertEquals(List.of("Day", "Month", "Year"), wheels(picker).stream().map(Node::getAccessibleText).toList());
            });
        } finally {
            MobileTheme.setSystemDateTimePatterns(null);
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    @Test
    public void dayClampsToMonth() {
        FxPlatform.runAndWait(() -> {
            var picker = new WheelDatePicker(LocalDate.of(2024, 1, 30));
            layOut(MobileOs.IOS, picker);
            var months = wheels(picker).get(0);
            var days = wheels(picker).get(1);
            var years = wheels(picker).get(2);
            assertEquals(31, days.getItems().size());
            months.setSelectedIndex(months.getItems().indexOf(Month.FEBRUARY));
            assertEquals(LocalDate.of(2024, 2, 29), picker.getValue(), "leap year");
            assertEquals(29, days.getItems().size());
            assertEquals("29", text(days));
            years.setSelectedIndex(years.getItems().indexOf(2026));
            assertEquals(LocalDate.of(2026, 2, 28), picker.getValue());
            assertEquals(28, days.getItems().size());
            months.setSelectedIndex(months.getItems().indexOf(Month.MARCH));
            assertEquals(LocalDate.of(2026, 3, 28), picker.getValue(), "the day stays where it moved");
            assertEquals(31, days.getItems().size());
        });
    }

    @Test
    public void monthsAndDaysGoAround() {
        FxPlatform.runAndWait(() -> {
            // UIDatePicker: January follows December and 1 follows 31, the years end
            var picker = new WheelDatePicker(LocalDate.of(2026, 12, 31));
            layOut(MobileOs.IOS, picker);
            var months = wheels(picker).get(0);
            var days = wheels(picker).get(1);
            var years = wheels(picker).get(2);
            assertTrue(months.isWrapAround() && days.isWrapAround());
            assertFalse(years.isWrapAround());
            days.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(LocalDate.of(2026, 12, 1), picker.getValue(), "the month stays");
            months.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(LocalDate.of(2026, 1, 1), picker.getValue(), "the year stays");
            days.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(LocalDate.of(2026, 1, 31), picker.getValue());

            // a wheel that the range cuts short has ends
            picker.setMin(LocalDate.of(2026, 2, 10));
            assertFalse(months.isWrapAround() || days.isWrapAround(), "from the 10th of February");
            assertEquals(List.of("February", "10", "2026"), wheels(picker).stream().map(TimePickerTest::text).toList());
            days.executeAccessibleAction(AccessibleAction.DECREMENT);
            months.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(List.of("February", "10", "2026"), wheels(picker).stream().map(TimePickerTest::text).toList(), "the first rows");
            years.setSelectedIndex(years.getItems().indexOf(2027));
            assertEquals(LocalDate.of(2027, 2, 10), picker.getValue());
            assertTrue(months.isWrapAround() && days.isWrapAround(), "a whole year and month again");
        });
    }

    @Test
    public void minAndMax() {
        FxPlatform.runAndWait(() -> {
            var picker = new WheelDatePicker(LocalDate.of(2026, 10, 12));
            picker.setMin(LocalDate.of(2026, 3, 15));
            picker.setMax(LocalDate.of(2027, 2, 10));
            layOut(MobileOs.ANDROID, picker);
            var months = wheels(picker).get(0);
            var days = wheels(picker).get(1);
            var years = wheels(picker).get(2);
            assertEquals(List.of(2026, 2027), years.getItems());
            assertEquals(Month.MARCH, months.getItems().get(0));
            assertEquals(10, months.getItems().size());
            // October 2027 is past the end
            years.setSelectedIndex(1);
            assertEquals(LocalDate.of(2027, 2, 10), picker.getValue());
            assertEquals(List.of(Month.JANUARY, Month.FEBRUARY), months.getItems());
            assertEquals(10, days.getItems().size());
            months.setSelectedIndex(0);
            assertEquals(LocalDate.of(2027, 1, 10), picker.getValue());
            // a value outside shows on the bound and stays until a wheel turns
            picker.setValue(LocalDate.of(2020, 6, 1));
            assertEquals(List.of("March", "15", "2026"), wheels(picker).stream().map(TimePickerTest::text).toList());
            assertEquals(17, days.getItems().size());
            assertEquals(LocalDate.of(2020, 6, 1), picker.getValue());
            days.setSelectedIndex(1);
            assertEquals(LocalDate.of(2026, 3, 16), picker.getValue());
        });
    }

}
