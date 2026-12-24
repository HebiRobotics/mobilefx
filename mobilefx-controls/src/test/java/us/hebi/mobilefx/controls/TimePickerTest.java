package us.hebi.mobilefx.controls;

import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The wheels show the value, and a wheel at rest sets it. This covers 12 and 24 hour clocks, minute steps, the shared
 * band of the picker, and AM/PM, which changes when the hour wheel passes 12. This is the iOS picker.
 * {@link TimePickerDialogTest} tests the dial on Android.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class TimePickerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void oneBandOverAllWheels() {
        var platform = MobileOs.IOS;
        FxTestToolkit.runAndWait(() -> {
            var picker = new TimePicker(LocalTime.of(9, 41));
            layOut(platform, picker);
            var band = (Region) picker.getChildrenUnmodifiable().get(0);
            assertTrue(band.getStyleClass().contains("selection"), platform.name());
            assertTrue(band.isVisible(), platform.name());
            var drawn = band.getBackground().getFills().get(0).getInsets();
            assertEquals(34, band.getHeight() - drawn.getTop() - drawn.getBottom(), 0, platform.name());
            assertEquals(drawn.getTop(), drawn.getBottom(), 0, platform.name());
            // the band of UIDatePicker ends 9 pt inside the sides of the picker
            assertEquals(picker.getWidth(), band.getWidth(), 0, platform.name());
            assertEquals(9, drawn.getLeft(), 0, platform.name());
            assertEquals(9, drawn.getRight(), 0, platform.name());
            // the band is a capsule as in UIPickerView
            double radius = band.getBackground().getFills().get(0).getRadii().getTopLeftVerticalRadius();
            assertTrue(radius >= 17, platform + " band radius " + radius);
            for (var wheel : wheels(picker)) {
                var own = wheel.lookup(".selection");
                assertFalse(own.isVisible(), platform.name());
                // the rows of UIDatePicker are 32 pt under a band of 34 pt
                assertEquals(32, own.getLayoutBounds().getHeight(), 0, platform.name());
                assertEquals(band.getLayoutY() + drawn.getTop() + 1, wheel.getLayoutY() + own.getLayoutY(), 0.5, platform.name());
            }
        });
    }

    @FxTest
    public void twelveHourClock() {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void twentyFourHourClock() {
        FxTestToolkit.runAndWait(() -> {
            var picker = new TimePicker(LocalTime.of(21, 41));
            picker.setUse24Hour(true);
            layOut(MobileOs.IOS, picker);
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

    @FxTest
    public void minuteStep() {
        FxTestToolkit.runAndWait(() -> {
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
            // like minuteInterval of UIDatePicker, a step that does not divide 60 counts as 1
            picker.setMinuteStep(7);
            assertEquals(60, wheels(picker).get(1).getItems().size());
            assertEquals("15", text(wheels(picker).get(1)));
        });
    }

    @FxTest
    public void hoursAndMinutesGoAround() {
        var platform = MobileOs.IOS;
        FxTestToolkit.runAndWait(() -> {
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

            // On a 12 hour clock, the hour after 11 is 12 in the other half of the day. The AM/PM wheel does not wrap
            // around.
            picker.setUse24Hour(false);
            picker.setValue(LocalTime.of(23, 30));
            var period = wheels(picker).get(2);
            assertFalse(period.isWrapAround(), platform.name());
            wheels(picker).get(0).executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(LocalTime.of(0, 30), picker.getValue(), platform.name());
            period.executeAccessibleAction(AccessibleAction.INCREMENT);
            period.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(LocalTime.of(12, 30), picker.getValue(), platform + ", PM is the last row");
        });
    }

    // from memory of UIDatePicker and the hour spinner of TimePickerSpinnerDelegate, not measured
    @FxTest
    public void hourWheelPastTwelveChangesThePeriod() {
        var platform = MobileOs.IOS;
        FxTestToolkit.runAndWait(() -> {
            var picker = new TimePicker(LocalTime.of(11, 59));
            picker.setUse24Hour(false);
            layOut(platform, picker);
            var hours = wheels(picker).get(0);
            var minutes = wheels(picker).get(1);
            var period = wheels(picker).get(2);
            double y = drag(platform, hours, 1);
            assertEquals("PM", text(period), platform + " under the finger");
            assertEquals(LocalTime.of(11, 59), picker.getValue(), platform + " not 11 PM under the finger");
            lift(hours, y);
            assertEquals(LocalTime.of(12, 59), picker.getValue(), platform + " 11 AM to 12");
            lift(hours, drag(platform, hours, -1));
            assertEquals(LocalTime.of(11, 59), picker.getValue(), platform + " 12 PM to 11");
            lift(hours, drag(platform, hours, -1));
            assertEquals(LocalTime.of(10, 59), picker.getValue(), platform + " 11 AM to 10");
            lift(minutes, drag(platform, minutes, 1));
            assertEquals(LocalTime.of(10, 0), picker.getValue(), platform + " the minutes carry nothing");

            // twice around under one finger, past 12 three times
            picker.setValue(LocalTime.of(23, 30));
            var periods = new ArrayList<String>();
            period.selectedIndexProperty().addListener(obs -> periods.add(text(period)));
            lift(hours, drag(platform, hours, 25));
            assertEquals(List.of("AM", "PM", "AM"), periods, platform.name());
            assertEquals(LocalTime.of(0, 30), picker.getValue(), platform + " 11 PM to 12, twice around");
            lift(hours, drag(platform, hours, -1));
            assertEquals(LocalTime.of(23, 30), picker.getValue(), platform + " 12 AM to 11");
            hours.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
            assertEquals(LocalTime.of(0, 30), picker.getValue(), platform + " a key");
            // once around to 12 again, which only changes the half of the day
            lift(hours, drag(platform, hours, 12));
            assertEquals(LocalTime.of(12, 30), picker.getValue(), platform + " once around");

            picker.setUse24Hour(true);
            picker.getParent().applyCss();
            picker.getParent().layout();
            picker.setValue(LocalTime.of(11, 30));
            lift(wheels(picker).get(0), drag(platform, wheels(picker).get(0), 1));
            assertEquals(LocalTime.of(12, 30), picker.getValue(), platform + " 24 hours");
            lift(wheels(picker).get(0), drag(platform, wheels(picker).get(0), 12));
            assertEquals(LocalTime.of(0, 30), picker.getValue(), platform + " 24 hours");
        });
    }

    /**
     * Presses the middle of the wheel and drags it by 32 px per row, down for a negative number
     *
     * @return where the finger is
     */
    private static double drag(MobileOs platform, WheelPicker<Object> wheel, int rows) {
        long[] nanos = {0};
        ((WheelPickerSkin<?>) wheel.getSkin()).nanoTime = () -> nanos[0] += FRAME_NANOS;
        double middle = wheel.getHeight() / 2;
        // NumberPicker follows the finger from where it left the touch slop
        double slop = middle - Math.signum(rows) * 20;
        double y = platform.isAndroid() ? slop : middle;
        wheel.fireEvent(mouse(wheel, MouseEvent.MOUSE_PRESSED, middle));
        wheel.fireEvent(mouse(wheel, MouseEvent.MOUSE_DRAGGED, slop));
        for (int i = 0; i < Math.abs(rows); i++) {
            y -= Math.signum(rows) * 32;
            wheel.fireEvent(mouse(wheel, MouseEvent.MOUSE_DRAGGED, y));
        }
        return y;
    }

    // after a rest, so without a fling
    private static void lift(WheelPicker<Object> wheel, double y) {
        var skin = (WheelPickerSkin<?>) wheel.getSkin();
        long now = skin.nanoTime.getAsLong() + STILL_NANOS;
        skin.nanoTime = () -> now;
        wheel.fireEvent(mouse(wheel, MouseEvent.MOUSE_RELEASED, y));
    }

    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double y) {
        var scene = node.localToScene(node.getLayoutBounds().getWidth() / 2, y);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    @FxTest
    public void localeClock() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);
            assertTrue(FxTestToolkit.runAndWait(() -> new TimePicker().isUse24Hour()), "German");
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            assertFalse(FxTestToolkit.runAndWait(() -> new TimePicker().isUse24Hour()), "US");
            Locale.setDefault(Locale.Category.FORMAT, Locale.KOREA);
            FxTestToolkit.runAndWait(() -> {
                var picker = new TimePicker(LocalTime.of(15, 0));
                picker.setUse24Hour(false);
                layOut(MobileOs.IOS, picker);
                assertEquals("AM/PM", wheels(picker).get(0).getAccessibleText(), "Korean puts it first");
            });
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    @FxTest
    public void periodOfA24HourLocale() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            for (Locale locale : new Locale[]{Locale.CHINA, Locale.JAPAN, Locale.GERMANY}) {
                Locale.setDefault(Locale.Category.FORMAT, locale);
                FxTestToolkit.runAndWait(() -> {
                    var picker = new TimePicker(LocalTime.of(15, 0));
                    assertTrue(picker.isUse24Hour(), locale.toString());
                    picker.setUse24Hour(false);
                    layOut(MobileOs.IOS, picker);
                    // Chinese and Japanese write AM/PM before the hour on a 12 hour clock, German after it
                    assertEquals(locale == Locale.GERMANY ? "Hour" : "AM/PM", wheels(picker).get(0).getAccessibleText(), locale.toString());
                });
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    // UIDatePicker under English / Austria showed "AM" and "PM", where CLDR has "am" and "pm"
    @FxTest
    public void periodInCapitalsForEnglish() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            for (String tag : List.of("en-GB", "en-AT", "en-US", "de-AT", "nl-NL", "sv-SE")) {
                var locale = Locale.forLanguageTag(tag);
                Locale.setDefault(Locale.Category.FORMAT, locale);
                var jdk = DateTimeFormatter.ofPattern("a", locale);
                FxTestToolkit.runAndWait(() -> {
                    var picker = new TimePicker(LocalTime.of(15, 0));
                    picker.setUse24Hour(false);
                    layOut(MobileOs.IOS, picker);
                    var period = wheels(picker).stream().filter(wheel -> "AM/PM".equals(wheel.getAccessibleText())).findFirst().orElseThrow();
                    assertEquals(tag.startsWith("en") ? List.of("AM", "PM") : List.of(jdk.format(LocalTime.MIDNIGHT), jdk.format(LocalTime.NOON)),
                            period.getItems(), tag);
                });
            }
            // the languages that would be wrong with capitals everywhere
            assertEquals("a.m.", DateTimeFormatter.ofPattern("a", Locale.forLanguageTag("nl-NL")).format(LocalTime.MIDNIGHT));
            assertEquals("pm", DateTimeFormatter.ofPattern("a", Locale.forLanguageTag("en-GB")).format(LocalTime.NOON));
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    // the 24 hour setting of the phone, which the hosts pass as the hc extension of the locale
    @FxTest
    public void localeHourCycle() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("en-US-u-hc-h23"));
            FxTestToolkit.runAndWait(() -> {
                var picker = new TimePicker(LocalTime.of(21, 41));
                layOut(MobileOs.IOS, picker);
                assertEquals(List.of("Hour", "Minute"), wheels(picker).stream().map(Node::getAccessibleText).toList(), "no AM/PM");
                assertEquals(24, wheels(picker).get(0).getItems().size());
                assertEquals("21", text(wheels(picker).get(0)));
            });
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("de-AT-u-hc-h12"));
            var platform = MobileOs.IOS;
            FxTestToolkit.runAndWait(() -> {
                var picker = new TimePicker(LocalTime.of(11, 59));
                layOut(platform, picker);
                var wheels = wheels(picker);
                assertEquals(List.of("Hour", "Minute", "AM/PM"), wheels.stream().map(Node::getAccessibleText).toList());
                var hours = wheels.get(0);
                assertEquals(12, hours.getItems().size());
                assertEquals("AM", text(wheels.get(2)));
                lift(hours, drag(platform, hours, 1));
                assertEquals(1, hours.turnCount.get(), platform.name());
                assertEquals("PM", text(wheels.get(2)), platform.name());
                assertEquals(LocalTime.of(12, 59), picker.getValue(), platform + " 11 AM to 12");
            });
            // h11 is a 12 hour clock that starts at 0, and h24 is a 24 hour clock that ends at 24
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("de-AT-u-hc-h11"));
            assertFalse(FxTestToolkit.runAndWait(() -> new TimePicker().isUse24Hour()), "h11");
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("en-US-u-hc-h24"));
            assertTrue(FxTestToolkit.runAndWait(() -> new TimePicker().isUse24Hour()), "h24");
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("en-US-u-fw-mon"));
            assertFalse(FxTestToolkit.runAndWait(() -> new TimePicker().isUse24Hour()), "US without an hour cycle");
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("de-AT-u-hc-h25"));
            assertTrue(FxTestToolkit.runAndWait(() -> new TimePicker().isUse24Hour()), "Austria with an unknown one");
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    // iOS's own table of the styles, which the host passes through the theme
    @FxTest
    public void systemPatterns() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.US);
            SystemServices.setSystemDateTimePatterns((date, time) -> time == FormatStyle.SHORT ? "HH:mm" : null);
            assertTrue(FxTestToolkit.runAndWait(() -> new TimePicker().isUse24Hour()), "the system's 24 hour pattern");
            SystemServices.setSystemDateTimePatterns((date, time) -> time == FormatStyle.SHORT ? "a h:mm" : null);
            FxTestToolkit.runAndWait(() -> {
                var picker = new TimePicker(LocalTime.of(9, 41));
                assertFalse(picker.isUse24Hour());
                layOut(MobileOs.IOS, picker);
                assertEquals(List.of("AM/PM", "Hour", "Minute"), wheels(picker).stream().map(Node::getAccessibleText).toList());
            });
            // the pattern letter b of ICU (AM, PM, noon, and midnight) does not exist in java.time
            SystemServices.setSystemDateTimePatterns((date, time) -> "b h:mm");
            assertEquals("h:mm a", TimePicker.getPatternWithoutQuotes(null, FormatStyle.SHORT).replace(' ', ' '));
            FxTestToolkit.runAndWait(() -> {
                var picker = new TimePicker(LocalTime.of(9, 41));
                assertFalse(picker.isUse24Hour());
                layOut(MobileOs.IOS, picker);
                assertEquals(List.of("Hour", "Minute", "AM/PM"), wheels(picker).stream().map(Node::getAccessibleText).toList(), "the JDK's");
            });
        } finally {
            SystemServices.setSystemDateTimePatterns(null);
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

    // Two comments: '// between two drags of a 120 Hz screen' above FRAME_NANOS, and '// longer than a finger may rest
    // before its lift still counts as a flick' above STILL_NANOS
    private static final long FRAME_NANOS = 8_000_000;
    private static final long STILL_NANOS = 150_000_000;

}
