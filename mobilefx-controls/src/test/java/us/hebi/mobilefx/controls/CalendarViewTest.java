package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.controls.TimePickerTest.layOut;

/**
 * A tap picks a day inside min and max, the chevrons, a swipe and the arrow keys change the month,
 * the weekdays start on the locale's first day, the title shows the month and year wheels on iOS and a grid
 * of the years on Android
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CalendarViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void english() {
        format = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.US);
    }

    @AfterEach
    public void restoreLocale() {
        Locale.setDefault(Locale.Category.FORMAT, format);
    }

    @FxTest
    public void tapPicks() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
                var actions = new AtomicInteger();
                calendar.setOnAction(event -> actions.incrementAndGet());
                layOut(platform, calendar);
                assertTrue(selected(day(calendar, 12)), platform.name());
                double target = platform == MobileOs.IOS ? 44 : 48;
                assertEquals(target, day(calendar, 12).getHeight(), platform.name() + " target");
                assertEquals(target, day(calendar, 12).getWidth(), platform.name() + " target");

                tap(day(calendar, 20));
                assertEquals(LocalDate.of(2026, 10, 20), calendar.getValue(), platform.name());
                assertTrue(selected(day(calendar, 20)), platform.name());
                assertFalse(selected(day(calendar, 12)), platform.name());
                assertEquals(1, actions.get(), platform.name());
                // the picked day again, e.g. to close a popup
                tap(day(calendar, 20));
                assertEquals(2, actions.get(), platform.name());
            });
        }
    }

    @FxTest
    public void minAndMaxDisableDays() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 14));
            calendar.setMin(LocalDate.of(2026, 10, 5));
            calendar.setMax(LocalDate.of(2026, 11, 20));
            layOut(MobileOs.IOS, calendar);
            assertTrue(day(calendar, 4).isDisabled());
            assertFalse(day(calendar, 5).isDisabled());
            assertTrue(unavailable(day(calendar, 4)));
            assertFalse(unavailable(day(calendar, 5)));
            tap(day(calendar, 4));
            assertEquals(LocalDate.of(2026, 10, 14), calendar.getValue(), "a day before min");
            assertTrue(button(calendar, "previous").isDisabled(), "no month before min");
            assertFalse(button(calendar, "next").isDisabled());

            tap(button(calendar, "next"));
            assertEquals(YearMonth.of(2026, 11), calendar.getDisplayedMonth());
            assertTrue(button(calendar, "next").isDisabled(), "no month after max");
            assertFalse(day(calendar, 20).isDisabled());
            assertTrue(day(calendar, 21).isDisabled());

            calendar.setDisable(true);
            assertFalse(unavailable(day(calendar, 20)), "a disabled calendar's day");
            assertTrue(unavailable(day(calendar, 21)));
        });
    }

    @FxTest
    public void chevronsChangeTheMonth() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 12, 31));
            var actions = new AtomicInteger();
            calendar.setOnAction(event -> actions.incrementAndGet());
            layOut(MobileOs.ANDROID, calendar);
            assertEquals("December 2026", title(calendar).getText());
            tap(button(calendar, "next"));
            assertEquals(0, actions.get(), "a month change is not the calendar's action");
            assertEquals(YearMonth.of(2027, 1), calendar.getDisplayedMonth());
            assertEquals("January 2027", title(calendar).getText());
            assertEquals(LocalDate.of(2026, 12, 31), calendar.getValue(), "only the month changes");
            assertFalse(selected(day(calendar, 31)));
            tap(button(calendar, "previous"));
            tap(button(calendar, "previous"));
            assertEquals(YearMonth.of(2026, 11), calendar.getDisplayedMonth());
            // a value set by code shows its month
            calendar.setValue(LocalDate.of(2025, 3, 3));
            assertEquals(YearMonth.of(2025, 3), calendar.getDisplayedMonth());
            assertTrue(selected(day(calendar, 3)));
        });
    }

    @FxTest
    public void slidesUnlessReduced() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            var root = new StackPane(calendar);
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(false);
            root.applyCss();
            root.layout();
            tap(button(calendar, "next"));
            assertEquals(YearMonth.of(2026, 11), calendar.getDisplayedMonth());
            assertEquals(2, visibleMonths(calendar), "October still beside it");
            assertTrue(calendar.lookupAll(".month").stream().anyMatch(month -> month.getTranslateX() > 0), "comes in from the right");

            scene.getPreferences().setReducedMotion(true);
            tap(button(calendar, "next"));
            assertEquals(YearMonth.of(2026, 12), calendar.getDisplayedMonth());
            assertEquals(0, day(calendar, 31).getParent().getTranslateX(), "jumps");
            assertEquals(1, visibleMonths(calendar), "jumps");
        });
    }

    @FxTest
    public void swipeChangesTheMonth() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.IOS, calendar);
            drag(day(calendar, 15), -100, 0);
            assertEquals(YearMonth.of(2026, 11), calendar.getDisplayedMonth(), "to the left, the next month");
            assertEquals(LocalDate.of(2026, 10, 12), calendar.getValue(), "a swipe picks nothing");
            drag(day(calendar, 15), 100, 0);
            assertEquals(YearMonth.of(2026, 10), calendar.getDisplayedMonth(), "to the right, the month before");
            drag(day(calendar, 15), -30, 0);
            assertEquals(YearMonth.of(2026, 10), calendar.getDisplayedMonth(), "too short");
            drag(day(calendar, 15), -100, -150);
            assertEquals(YearMonth.of(2026, 10), calendar.getDisplayedMonth(), "the page's, which scrolls");
            assertEquals(1, visibleMonths(calendar));

            calendar.setMin(LocalDate.of(2026, 10, 1));
            drag(day(calendar, 15), 100, 0);
            assertEquals(YearMonth.of(2026, 10), calendar.getDisplayedMonth(), "none before min");
        });
    }

    @FxTest
    public void firstDayOfTheLocalesWeek() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.IOS, calendar);
            assertEquals("Sunday", weekdays(calendar).get(0).getAccessibleText());
            assertEquals(List.of("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"), weekdays(calendar).stream().map(Label::getText).toList());
            // Thursday 1 October, in the fifth column
            assertEquals(4, column(calendar, day(calendar, 1)));
        });
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.ANDROID, calendar);
            assertEquals(List.of("S", "M", "T", "W", "T", "F", "S"), weekdays(calendar).stream().map(Label::getText).toList());
        });
        Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.IOS, calendar);
            assertEquals(List.of("MO", "DI", "MI", "DO", "FR", "SA", "SO"), weekdays(calendar).stream().map(Label::getText).toList());
        });
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.ANDROID, calendar);
            assertEquals("Montag", weekdays(calendar).get(0).getAccessibleText());
            assertEquals("Oktober 2026", title(calendar).getText());
            assertEquals(3, column(calendar, day(calendar, 1)));
            assertEquals("Montag, 12. Oktober 2026", day(calendar, 12).getAccessibleText());
        });
    }

    @FxTest
    public void arrowKeysMoveTheFocusedDay() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.IOS, calendar);
            key(calendar, KeyCode.RIGHT);
            assertTrue(keyboardFocus(day(calendar, 13)));
            key(calendar, KeyCode.DOWN);
            assertTrue(keyboardFocus(day(calendar, 20)));
            assertFalse(keyboardFocus(day(calendar, 13)));
            key(calendar, KeyCode.ENTER);
            assertEquals(LocalDate.of(2026, 10, 20), calendar.getValue());

            calendar.setValue(LocalDate.of(2026, 10, 1));
            key(calendar, KeyCode.LEFT);
            assertEquals(YearMonth.of(2026, 9), calendar.getDisplayedMonth(), "into the month before");
            assertTrue(keyboardFocus(day(calendar, 30)));
            key(calendar, KeyCode.PAGE_DOWN);
            assertEquals(YearMonth.of(2026, 10), calendar.getDisplayedMonth());
            assertTrue(keyboardFocus(day(calendar, 30)));
            key(calendar, KeyCode.SPACE);
            assertEquals(LocalDate.of(2026, 10, 30), calendar.getValue());

            calendar.setMax(LocalDate.of(2026, 10, 31));
            key(calendar, KeyCode.DOWN);
            assertTrue(keyboardFocus(day(calendar, 31)), "stops at max");
        });
    }

    @FxTest
    public void titleShowsMonthAndYearWheels() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.IOS, calendar);
            var wheels = calendar.lookupAll(".wheel-picker").stream().map(node -> (WheelPicker<?>) node).toList();
            assertEquals(2, wheels.size());
            assertFalse(wheels.get(0).isVisible());
            tap(title(calendar));
            assertTrue(wheels.get(0).isVisible());
            assertFalse(day(calendar, 12).getParent().getParent().isVisible(), "instead of the days");
            assertTrue(title(calendar).getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("expanded")));
            assertEquals(List.of("Month", "Year"), wheels.stream().map(Node::getAccessibleText).toList());
            var years = wheels.get(1);
            years.setSelectedIndex(years.getItems().indexOf(2030));
            assertEquals(YearMonth.of(2030, 10), calendar.getDisplayedMonth());
            wheels.get(0).setSelectedIndex(1);
            assertEquals(YearMonth.of(2030, 2), calendar.getDisplayedMonth());
            tap(title(calendar));
            assertFalse(wheels.get(0).isVisible());
            assertEquals("February 2030", title(calendar).getText());
            assertFalse(calendar.lookup(".years").isVisible(), "no grid of years");
        });
    }

    @FxTest
    public void titleShowsYearGridOnAndroid() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            calendar.setMin(LocalDate.of(2024, 1, 1));
            calendar.setMax(LocalDate.of(2028, 12, 31));
            layOut(MobileOs.ANDROID, calendar);
            var grid = calendar.lookup(".years");
            assertFalse(grid.isVisible());
            tap(title(calendar));
            pulse(calendar);
            assertTrue(grid.isVisible());
            assertTrue(calendar.lookupAll(".wheel-picker").stream().noneMatch(Node::isVisible), "no wheels");
            assertFalse(day(calendar, 12).getParent().getParent().isVisible(), "instead of the days");
            assertFalse(button(calendar, "next").isVisible(), "the months stay on the arrows");
            assertTrue(title(calendar).getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("expanded")));
            assertEquals(List.of("2024", "2025", "2026", "2027", "2028"), years(calendar).stream().map(Label::getText).toList());
            assertTrue(selected(year(calendar, 2026)));
            assertFalse(selected(year(calendar, 2027)));

            // three to a row, the sizes from the theme
            var first = year(calendar, 2024).getBoundsInParent();
            var third = year(calendar, 2026).getBoundsInParent();
            var fourth = year(calendar, 2027).getBoundsInParent();
            assertEquals(first.getMinY(), third.getMinY());
            assertTrue(third.getMinX() > first.getMinX());
            assertEquals(first.getMinX(), fourth.getMinX());
            assertEquals(52, fourth.getMinY() - first.getMinY(), "row pitch");
            assertEquals(72, first.getWidth());

            tap(year(calendar, 2028));
            assertFalse(grid.isVisible());
            assertTrue(day(calendar, 12).isVisible());
            assertEquals(YearMonth.of(2028, 10), calendar.getDisplayedMonth(), "the same month in that year");
            assertEquals("October 2028", title(calendar).getText());
            assertEquals(LocalDate.of(2026, 10, 12), calendar.getValue(), "picks no day");
            assertFalse(title(calendar).getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("expanded")));
        });
    }

    @FxTest
    public void yearGridKeepsInsideMinAndMax() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            calendar.setMin(LocalDate.of(2024, 3, 10));
            calendar.setMax(LocalDate.of(2028, 5, 20));
            layOut(MobileOs.ANDROID, calendar);
            tap(title(calendar));
            pulse(calendar);
            assertEquals(List.of("2024", "2025", "2026", "2027", "2028"), years(calendar).stream().map(Label::getText).toList());
            tap(year(calendar, 2028));
            assertEquals(YearMonth.of(2028, 5), calendar.getDisplayedMonth(), "October 2028 is after max");
            assertTrue(button(calendar, "next").isDisabled());

            calendar.setDisplayedMonth(YearMonth.of(2026, 1));
            tap(title(calendar));
            pulse(calendar);
            tap(year(calendar, 2024));
            assertEquals(YearMonth.of(2024, 3), calendar.getDisplayedMonth(), "January 2024 is before min");
        });
    }

    @FxTest
    public void yearGridOpensAtTheShownYear() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.ANDROID, calendar);
            tap(title(calendar));
            pulse(calendar);
            var grid = calendar.lookup(".years");
            var years = years(calendar);
            assertEquals("1900", years.get(0).getText(), "Material's range without min and max");
            assertEquals("2100", years.get(years.size() - 1).getText());
            var view = grid.localToScene(grid.getLayoutBounds());
            var shown = year(calendar, 2026);
            var bounds = shown.localToScene(shown.getLayoutBounds());
            assertTrue(view.contains(bounds), "2026 in view");
            assertEquals(view.getMinY(), bounds.getMinY(), 1, "in the top row");

            // the year of the month on screen, not the value's
            tap(year(calendar, 2026));
            calendar.setDisplayedMonth(YearMonth.of(2071, 4));
            tap(title(calendar));
            pulse(calendar);
            var later = year(calendar, 2071);
            assertTrue(view.contains(later.localToScene(later.getLayoutBounds())), "2071 in view");
            assertTrue(selected(year(calendar, 2026)), "the value's year stays filled");
            assertFalse(selected(later));
        });
    }

    @FxTest
    public void tapBesideOrOnTheBandShowsTheDays() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
                // Android's by an app's own rule
                calendar.setStyle("-mobile-year-picker: wheels;");
                layOut(platform, calendar);
                var wheels = calendar.lookupAll(".wheel-picker").stream().map(node -> (WheelPicker<?>) node).toList();
                var months = wheels.get(0);
                tap(title(calendar));
                var middle = months.localToScene(months.getWidth() / 2, months.getHeight() / 2);
                double row = calendar.lookupAll(".selection").stream().filter(band -> band.getParent() == calendar)
                        .findFirst().orElseThrow().getLayoutBounds().getHeight();

                // a row above the band turns the wheel there
                tapAt(months, middle.getX(), middle.getY() - 2 * row);
                assertTrue(months.isVisible(), platform.name());
                assertEquals(YearMonth.of(2026, 8), calendar.getDisplayedMonth(), platform.name());
                tapAt(months, middle.getX(), middle.getY());
                assertFalse(months.isVisible(), platform + " the value itself");
                assertEquals(YearMonth.of(2026, 8), calendar.getDisplayedMonth(), platform.name());

                tap(title(calendar));
                months.setSelectedIndex(2);
                var beside = calendar.localToScene(4, months.getBoundsInParent().getMinY() + 4);
                tapAt(calendar, beside.getX(), beside.getY());
                assertFalse(months.isVisible(), platform + " beside the wheels");
                assertEquals(YearMonth.of(2026, 3), calendar.getDisplayedMonth(), platform.name());
                // a wheel that comes to rest after it went keeps the days
                months.setSelectedIndex(4);
                assertFalse(months.isVisible(), platform.name());
                assertEquals(YearMonth.of(2026, 5), calendar.getDisplayedMonth(), platform.name());
            });
        }
    }

    @FxTest
    public void accessibility() {
        FxTester.runAndWait(() -> {
            var calendar = new CalendarView(LocalDate.of(2026, 10, 12));
            layOut(MobileOs.ANDROID, calendar);
            var day = day(calendar, 12);
            assertEquals(AccessibleRole.RADIO_BUTTON, day.getAccessibleRole());
            assertEquals("Monday, October 12, 2026", day.getAccessibleText());
            assertEquals(true, day.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            day(calendar, 13).executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(LocalDate.of(2026, 10, 13), calendar.getValue());
            var next = button(calendar, "next");
            assertEquals(AccessibleRole.BUTTON, next.getAccessibleRole());
            assertEquals("Next month", next.getAccessibleText());
            next.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(YearMonth.of(2026, 11), calendar.getDisplayedMonth());
            assertEquals("Previous month", button(calendar, "previous").getAccessibleText());
            assertEquals(AccessibleRole.BUTTON, title(calendar).getAccessibleRole());
        });
    }

    // the day of the month on the page at rest
    static Label day(CalendarView calendar, int dayOfMonth) {
        return calendar.lookupAll(".day").stream()
                .map(node -> (Label) node)
                .filter(day -> day.isVisible() && day.getParent().getTranslateX() == 0 && day.getText().equals(String.valueOf(dayOfMonth)))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no day " + dayOfMonth));
    }

    private static List<Label> years(CalendarView calendar) {
        return calendar.lookupAll(".year").stream().map(node -> (Label) node).toList();
    }

    private static Label year(CalendarView calendar, int year) {
        return years(calendar).stream()
                .filter(label -> label.getText().equals(String.valueOf(year)))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no year " + year));
    }

    // as the next frame, which styles and lays out the grid that just opened
    private static void pulse(CalendarView calendar) {
        calendar.getScene().getRoot().applyCss();
        calendar.getScene().getRoot().layout();
    }

    private static Node button(CalendarView calendar, String styleClass) {
        return calendar.lookup("." + styleClass);
    }

    private static Label title(CalendarView calendar) {
        return (Label) calendar.lookup(".title");
    }

    private static List<Label> weekdays(CalendarView calendar) {
        return calendar.lookupAll(".weekday").stream().map(node -> (Label) node).toList();
    }

    private static int column(CalendarView calendar, Node day) {
        double width = day.getParent().getLayoutBounds().getWidth() / 7;
        return (int) (day.getBoundsInParent().getCenterX() / width);
    }

    private static long visibleMonths(CalendarView calendar) {
        return calendar.lookupAll(".month").stream().filter(Node::isVisible).count();
    }

    private static boolean selected(Node node) {
        return node.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("selected"));
    }

    private static boolean unavailable(Node node) {
        return node.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("unavailable"));
    }

    private static boolean keyboardFocus(Node node) {
        return node.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("keyboard-focus"));
    }

    private static void key(Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    static void tap(Node node) {
        var bounds = node.getLayoutBounds();
        var center = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        fire(node, MouseEvent.MOUSE_PRESSED, center.getX(), center.getY());
        fire(node, MouseEvent.MOUSE_RELEASED, center.getX(), center.getY());
    }

    // on the node the scene picks there
    private static void tapAt(Node node, double sceneX, double sceneY) {
        fire(node, MouseEvent.MOUSE_PRESSED, sceneX, sceneY);
        fire(node, MouseEvent.MOUSE_RELEASED, sceneX, sceneY);
    }

    // in steps, as a finger moves
    private static void drag(Node node, double dx, double dy) {
        var bounds = node.getLayoutBounds();
        var center = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        fire(node, MouseEvent.MOUSE_PRESSED, center.getX(), center.getY());
        for (int step = 1; step <= 10; step++) {
            fire(node, MouseEvent.MOUSE_DRAGGED, center.getX() + dx * step / 10, center.getY() + dy * step / 10);
        }
        fire(node, MouseEvent.MOUSE_RELEASED, center.getX() + dx, center.getY() + dy);
    }

    private static void fire(Node target, EventType<MouseEvent> type, double x, double y) {
        Event.fireEvent(target, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private Locale format;

}
