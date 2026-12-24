package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.controls.TimePickerTest.*;

/**
 * The month, day, and year wheels are in the order of the locale and stay in the range. The day is clamped to the
 * month.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class WheelDatePickerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void wheelsInLocaleOrder() {
        FxTestToolkit.runAndWait(() -> {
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
            FxTestToolkit.runAndWait(() -> {
                var picker = new WheelDatePicker(LocalDate.of(2026, 10, 12));
                layOut(MobileOs.ANDROID, picker);
                assertEquals(List.of("Day", "Month", "Year"), wheels(picker).stream().map(Node::getAccessibleText).toList());
                assertEquals("Oktober", text(wheels(picker).get(1)));
            });
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    // the medium date pattern of the system wins over the one of the JDK, which has the month first for the US
    @FxTest
    public void wheelsInSystemOrder() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            SystemServices.setSystemDateTimePatterns((date, time) -> date == FormatStyle.MEDIUM ? "dd.MM.y" : null);
            FxTestToolkit.runAndWait(() -> {
                var picker = new WheelDatePicker(LocalDate.of(2026, 10, 14));
                layOut(MobileOs.IOS, picker);
                assertEquals(List.of("Day", "Month", "Year"), wheels(picker).stream().map(Node::getAccessibleText).toList());
            });
        } finally {
            SystemServices.setSystemDateTimePatterns(null);
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    @FxTest
    public void dayClampsToMonth() {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void monthsAndDaysGoAround() {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void minAndMax() {
        FxTestToolkit.runAndWait(() -> {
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

    // The rows of a NumberPicker at the largest text size of Android. A narrow picker first gives up the side padding
    // of the wheels and then shortens only the month, so the day and the year keep their digits.
    @FxTest
    public void narrowPickerShortensOnlyTheMonth() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            for (double width : new double[]{360, 300, 200}) {
                FxTestToolkit.runAndWait(() -> {
                    var picker = new WheelDatePicker(LocalDate.of(2026, 9, 30));
                    var root = new StackPane(picker);
                    var scene = new Scene(root, width, 800);
                    scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 2));
                    root.applyCss();
                    root.layout();
                    var wheels = wheels(picker);
                    double pref = 0;
                    double least = 0;
                    double total = 0;
                    for (var wheel : wheels) {
                        pref += wheel.prefWidth(-1);
                        least += wheel.minWidth(-1);
                        total += wheel.getWidth();
                    }
                    assertTrue(pref > 360, "wider than the phone at 2.0: " + pref);
                    assertEquals(Math.min(width, pref), total, 1, "at " + width);
                    for (int i = 0; i < wheels.size(); i++) {
                        for (var node : wheels.get(i).lookupAll(".item")) {
                            var row = (Label) node;
                            var shown = ((Text) row.lookup(".text")).getText();
                            if (i == 0 && least > width) {
                                assertTrue(!row.getText().equals("September") || !shown.equals(row.getText()), "at " + width);
                            } else if (row.isVisible()) {
                                assertEquals(row.getText(), shown, "at " + width);
                            }
                        }
                    }
                });
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

}
