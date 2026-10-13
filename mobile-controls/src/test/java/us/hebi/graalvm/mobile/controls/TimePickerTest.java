package us.hebi.graalvm.mobile.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The wheels show the value and a wheel at rest sets it, on a 12 and a 24 hour clock and in minute
 * steps, under the one band of the picker
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class TimePickerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void oneBandOverAllWheels() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var picker = new TimePicker(LocalTime.of(9, 41));
                layOut(platform, picker);
                var band = (Region) picker.getChildrenUnmodifiable().get(0);
                assertTrue(band.getStyleClass().contains("selection"), platform.name());
                assertTrue(band.isVisible(), platform.name());
                assertEquals(34, band.getHeight(), platform.name());
                // UIDatePicker's band ends 9 pt inside the picker's sides
                assertEquals(picker.getWidth(), band.getWidth(), 0, platform.name());
                var drawn = band.getBackground().getFills().get(0).getInsets();
                assertEquals(platform == MobileOs.IOS ? 9 : 0, drawn.getLeft(), 0, platform.name());
                assertEquals(platform == MobileOs.IOS ? 9 : 0, drawn.getRight(), 0, platform.name());
                assertEquals(0, drawn.getTop() + drawn.getBottom(), 0, platform.name());
                for (var wheel : wheels(picker)) {
                    var own = wheel.lookup(".selection");
                    assertFalse(own.isVisible(), platform.name());
                    assertEquals(band.getLayoutY(), wheel.getLayoutY() + own.getLayoutY(), 0.5, platform.name());
                    assertEquals(band.getHeight(), own.getLayoutBounds().getHeight(), 0.5, platform.name());
                }
            });
        }
    }

    @Test
    public void twelveHourClock() {
        FxPlatform.runAndWait(() -> {
            var picker = new TimePicker(LocalTime.of(21, 41));
            picker.setUse24Hour(false);
            layOut(MobileOs.IOS, picker);
            var wheels = wheels(picker);
            assertEquals(List.of("Hour", "Minute", "AM/PM"), wheels.stream().map(Node::getAccessibleText).toList());
            var hours = wheels.get(0);
            var minutes = wheels.get(1);
            var period = wheels.get(2);
            assertEquals(12, hours.getItems().size());
            assertEquals("9", text(hours));
            assertEquals("41", text(minutes));
            assertEquals("PM", text(period));
            hours.setSelectedIndex(0);
            assertEquals(LocalTime.of(12, 41), picker.getValue());
            period.setSelectedIndex(0);
            assertEquals(LocalTime.of(0, 41), picker.getValue());
            assertEquals("12", text(hours));
            picker.setValue(LocalTime.of(13, 5));
            assertEquals("1", text(hours));
            assertEquals("05", text(minutes));
            assertEquals("PM", text(period));
        });
    }

    @Test
    public void twentyFourHourClock() {
        FxPlatform.runAndWait(() -> {
            var picker = new TimePicker(LocalTime.of(21, 41));
            picker.setUse24Hour(true);
            layOut(MobileOs.ANDROID, picker);
            var wheels = wheels(picker);
            assertEquals(2, wheels.size(), "no AM/PM");
            assertEquals(24, wheels.get(0).getItems().size());
            assertEquals("21", text(wheels.get(0)));
            wheels.get(0).setSelectedIndex(7);
            assertEquals(LocalTime.of(7, 41), picker.getValue());
            assertEquals("07", text(wheels.get(0)));
            // back to 12 hours keeps the time
            picker.setUse24Hour(false);
            assertEquals(3, wheels(picker).size());
            assertEquals("7", text(wheels(picker).get(0)));
            assertEquals("AM", text(wheels(picker).get(2)));
        });
    }

    @Test
    public void minuteStep() {
        FxPlatform.runAndWait(() -> {
            var picker = new TimePicker(LocalTime.of(9, 43, 20));
            picker.setUse24Hour(true);
            picker.setMinuteStep(5);
            layOut(MobileOs.IOS, picker);
            var minutes = wheels(picker).get(1);
            assertEquals(12, minutes.getItems().size());
            assertEquals("40", text(minutes), "the step below");
            assertEquals(LocalTime.of(9, 43, 20), picker.getValue(), "unchanged until a wheel turns");
            minutes.setSelectedIndex(3);
            assertEquals(LocalTime.of(9, 15), picker.getValue());
            // as UIDatePicker's minuteInterval, a step that does not divide 60 counts as 1
            picker.setMinuteStep(7);
            assertEquals(60, wheels(picker).get(1).getItems().size());
            assertEquals("15", text(wheels(picker).get(1)));
        });
    }

    @Test
    public void hoursAndMinutesGoAround() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                // 00 follows 23 and 59 as on UIDatePicker and NumberPicker, here each wheel by itself
                var picker = new TimePicker(LocalTime.of(23, 59));
                picker.setUse24Hour(true);
                layOut(platform, picker);
                var hours = wheels(picker).get(0);
                var minutes = wheels(picker).get(1);
                assertTrue(hours.isWrapAround() && minutes.isWrapAround(), platform.name());
                minutes.executeAccessibleAction(AccessibleAction.INCREMENT);
                assertEquals(LocalTime.of(23, 0), picker.getValue(), platform + ", the hour stays");
                hours.executeAccessibleAction(AccessibleAction.INCREMENT);
                assertEquals(LocalTime.of(0, 0), picker.getValue(), platform.name());
                minutes.executeAccessibleAction(AccessibleAction.DECREMENT);
                assertEquals(LocalTime.of(0, 59), picker.getValue(), platform.name());

                // on a 12 hour clock 12 follows 11 and the half of the day stays, whose wheel has ends
                picker.setUse24Hour(false);
                picker.setValue(LocalTime.of(23, 30));
                var period = wheels(picker).get(2);
                assertFalse(period.isWrapAround(), platform.name());
                wheels(picker).get(0).executeAccessibleAction(AccessibleAction.INCREMENT);
                assertEquals(LocalTime.of(12, 30), picker.getValue(), platform.name());
                period.executeAccessibleAction(AccessibleAction.INCREMENT);
                assertEquals(LocalTime.of(12, 30), picker.getValue(), platform + ", PM is the last row");
            });
        }
    }

    @Test
    public void localeClock() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);
            assertTrue(FxPlatform.runAndWait(() -> new TimePicker().isUse24Hour()), "German");
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            assertFalse(FxPlatform.runAndWait(() -> new TimePicker().isUse24Hour()), "US");
            Locale.setDefault(Locale.Category.FORMAT, Locale.KOREA);
            FxPlatform.runAndWait(() -> {
                var picker = new TimePicker(LocalTime.of(15, 0));
                picker.setUse24Hour(false);
                layOut(MobileOs.IOS, picker);
                assertEquals("AM/PM", wheels(picker).get(0).getAccessibleText(), "Korean puts it first");
            });
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    @SuppressWarnings("unchecked")
    static List<WheelPicker<Object>> wheels(Parent picker) {
        return picker.getChildrenUnmodifiable().stream()
                .filter(WheelPicker.class::isInstance).map(node -> (WheelPicker<Object>) node).toList();
    }

    static String text(WheelPicker<Object> wheel) {
        return wheel.getConverter().toString(wheel.getSelectedItem());
    }

    static void layOut(MobileOs platform, Node node) {
        var root = new StackPane(node);
        var scene = new Scene(root, 393, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
    }

}
