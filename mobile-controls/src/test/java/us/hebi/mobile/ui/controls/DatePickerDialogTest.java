package us.hebi.mobile.ui.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's DatePicker opens Compose's phone picker: a modal dialog over a scrim whose tap closes it and goes no
 * further, a day tap that only selects, OK that takes the date, Cancel and back that leave it, and an input mode
 * that parses the locale's pattern and rejects what does not fit. iOS keeps its compact calendar.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class DatePickerDialogTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @BeforeEach
    public void english() {
        format = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.US);
    }

    @AfterEach
    public void restore() {
        Locale.setDefault(Locale.Category.FORMAT, format);
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
    }

    @Test
    public void androidOpensTheModalPicker() throws Exception {
        var page = page(MobileOs.ANDROID);
        FxPlatform.runAndWait(() -> assertEquals(280, page.date.getWidth(), 0.5, "Compose's TextFieldDefaults.MinWidth, as the TimePicker's field"));
        FxPlatform.runAndWait(page.date::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var dialog = dialog(page);
            assertNotNull(dialog, "a dialog on the root's dialog layer");
            assertNull(page.root.lookup(".scene-menu"), "no docked calendar");
            assertTrue(page.date.isShowing());
            assertEquals(DatePickerDialog.DisplayMode.PICKER, dialog.getDisplayMode());
            assertSame(dialog.calendar, dialog.lookup(".calendar-view"), "the calendar in picker mode");
            assertNull(dialog.lookup(".text-input"), "no text field in picker mode");
            assertEquals(Strings.get("date.title"), ((Label) dialog.lookup(".title")).getText());
            assertEquals("Oct 12, 2026", ((Label) dialog.lookup(".headline")).getText());
            assertEquals(LocalDate.of(2026, 10, 12), dialog.calendar.getValue());
            var pane = dialog.getDialogPane();
            assertEquals(360, pane.getWidth(), 0.5, "Compose's container width");
            assertEquals(568, pane.getHeight(), 8, "about Compose's 568 dp with 48 dp rows");
            var cancel = button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE);
            var ok = (Button) pane.lookupButton(ButtonType.OK);
            assertTrue(sceneX(cancel) < sceneX(ok), "Cancel before OK");
            page.date.hide();
        });
    }

    @Test
    public void dayTapSelectsAndOkCommits() throws Exception {
        var page = page(MobileOs.ANDROID);
        FxPlatform.runAndWait(page.date::show);
        FxPlatform.waitForEvents();
        var dialog = FxPlatform.runAndWait(() -> dialog(page));
        tap(page.scene, FxPlatform.runAndWait(() -> center(CalendarViewTest.day(dialog.calendar, 20))));
        FxPlatform.runAndWait(() -> {
            assertEquals(LocalDate.of(2026, 10, 20), dialog.getValue(), "selected");
            assertEquals(LocalDate.of(2026, 10, 12), page.date.getValue(), "a day tap does not commit");
            assertTrue(page.date.isShowing(), "and does not close");
            assertSame(dialog, dialog(page));
            assertEquals("Oct 20, 2026", ((Label) dialog.lookup(".headline")).getText());
        });
        tap(page.scene, FxPlatform.runAndWait(() -> center(dialog.getDialogPane().lookupButton(ButtonType.OK))));
        FxPlatform.runAndWait(() -> {
            assertEquals(LocalDate.of(2026, 10, 20), page.date.getValue(), "OK commits");
            assertFalse(page.date.isShowing());
            assertNull(dialog(page));
        });
    }

    @Test
    public void cancelBackAndScrimDiscard() throws Exception {
        var page = page(MobileOs.ANDROID);
        for (String way : List.of("Cancel", "back", "scrim")) {
            FxPlatform.runAndWait(page.date::show);
            FxPlatform.waitForEvents();
            var dialog = FxPlatform.runAndWait(() -> dialog(page));
            tap(page.scene, FxPlatform.runAndWait(() -> center(CalendarViewTest.day(dialog.calendar, 3))));
            FxPlatform.runAndWait(() -> assertEquals(LocalDate.of(2026, 10, 3), dialog.getValue(), way));
            switch (way) {
                case "Cancel" -> tap(page.scene, FxPlatform.runAndWait(() -> center(button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE))));
                case "back" -> FxPlatform.runAndWait(() -> assertTrue(page.root.back(), way));
                // the button under the scrim at the page's top
                default -> tap(page.scene, FxPlatform.runAndWait(() -> center(page.under)));
            }
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertEquals(LocalDate.of(2026, 10, 12), page.date.getValue(), way + " leaves the date");
                assertFalse(page.date.isShowing(), way);
                assertNull(dialog(page), way);
                assertEquals(List.of(), page.fired, way + ": nothing under the scrim got the tap");
            });
        }
    }

    @Test
    public void inputModeParsesAndRejects() throws Exception {
        var dateKeys = new ArrayList<Node>();
        FxPlatform.runAndWait(() -> MobileTheme.setSystemKeyboard((node, kind) -> {
            if (kind == MobileTheme.Keys.DATE) {
                dateKeys.add(node);
            }
        }));
        try {
            var page = page(MobileOs.ANDROID);
            FxPlatform.runAndWait(page.date::show);
            FxPlatform.waitForEvents();
            var dialog = FxPlatform.runAndWait(() -> dialog(page));
            tap(page.scene, FxPlatform.runAndWait(() -> center(dialog.lookup(".mode"))));
            FxPlatform.runAndWait(() -> {
                assertEquals(DatePickerDialog.DisplayMode.INPUT, dialog.getDisplayMode());
                assertNull(dialog.lookup(".calendar-view"), "the field in place of the calendar");
                var field = dialog.input.getField();
                assertSame(field, page.scene.getFocusOwner(), "the field takes the focus and the keyboard");
                assertTrue(dateKeys.contains(field), "a keyboard for a date " + dateKeys);
                assertEquals("10/12/2026", field.getText(), "the date in the locale's pattern");
                assertEquals("MM/DD/YYYY", ((Label) dialog.input.lookup(".supporting")).getText());
                var ok = dialog.getDialogPane().lookupButton(ButtonType.OK);

                field.setText("11/3/2026");
                assertEquals(LocalDate.of(2026, 11, 3), dialog.getValue(), "one digit of the day");
                assertEquals("Nov 3, 2026", ((Label) dialog.lookup(".headline")).getText());
                assertFalse(ok.isDisabled());

                field.setText("13/45/2026");
                assertNull(dialog.getValue(), "no such date");
                assertEquals(Strings.format("date.invalid-pattern", "MM/DD/YYYY"), problem(dialog));
                assertTrue(ok.isDisabled(), "OK waits for a date");
                assertEquals(Strings.get("date.input-headline"), ((Label) dialog.lookup(".headline")).getText());

                field.setText("11/3");
                assertNull(dialog.getValue());
                assertEquals("", problem(dialog), "no complaint while it is shorter than the pattern");

                field.setText("01/01/1800");
                assertNull(dialog.getValue(), "before the calendar's years");
                assertEquals(Strings.format("date.not-allowed", "Jan 1, 1800"), problem(dialog));

                field.setText("ab");
                assertEquals("01/01/1800", field.getText(), "digits and the delimiter only");
                field.setText("01/01/20260");
                assertEquals("01/01/1800", field.getText(), "no longer than the pattern");

                field.setText("12/24/2026");
                ((Button) ok).fire();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertEquals(LocalDate.of(2026, 12, 24), page.date.getValue(), "OK takes the entered date");
                assertFalse(page.date.isShowing());
            });

            FxPlatform.runAndWait(page.date::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertEquals(DatePickerDialog.DisplayMode.PICKER, dialog.getDisplayMode(), "the picker again at the next show");
                dialog.setDisplayMode(DatePickerDialog.DisplayMode.INPUT);
                dialog.input.getField().setText("12/25/2026");
                dialog.setDisplayMode(DatePickerDialog.DisplayMode.PICKER);
                assertEquals(LocalDate.of(2026, 12, 25), dialog.calendar.getValue(), "the entered date in the calendar");
                page.date.hide();
            });
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemKeyboard(null));
        }
    }

    // No keyboard shows over the dialog: it takes the focus from the field, which gets it back without the keyboard,
    // or while OK waits for a date the field keeps the focus and the keyboard goes through the app's hook. A day cell
    // factory keeps the stock calendar in its window.
    @Test
    public void androidKeyboardGoesAndAFactoryKeepsTheWindow() throws Exception {
        var page = page(MobileOs.ANDROID);
        var withoutKeyboard = new ArrayList<Node>();
        FxPlatform.runAndWait(() -> {
            // as the phone's host, which focuses the node and leaves its keyboard down
            MobileTheme.setSystemFocusWithoutKeyboard(node -> {
                withoutKeyboard.add(node);
                node.requestFocus();
            });
            page.date.requestFocus();
            page.date.show();
        });
        try {
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertSame(dialog(page).getDialogPane().lookupButton(ButtonType.OK), page.scene.getFocusOwner(), "the dialog takes the focus");
                page.date.hide();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertSame(page.date, page.scene.getFocusOwner(), "back to the field");
                assertEquals(List.of(page.date), withoutKeyboard, "without its keyboard");
                withoutKeyboard.clear();
                page.date.setValue(null);
                page.date.show();
            });
            FxPlatform.waitForEvents();
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertSame(page.date, page.scene.getFocusOwner(), "the field keeps the focus while OK waits");
                assertEquals(List.of(page.date), withoutKeyboard, "and its keyboard goes");
                page.date.hide();
                page.date.setDayCellFactory(picker -> new DateCell());
                page.date.show();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertNull(dialog(page), "no dialog with a day cell factory");
                assertTrue(Window.getWindows().stream().anyMatch(window -> window instanceof PopupWindow && window.isShowing()),
                        "the stock calendar in its window");
                page.date.hide();
            });
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemFocusWithoutKeyboard(null));
        }
    }

    @Test
    public void inputPatternOfTheLocale() {
        assertEquals("MM/dd/yyyy", DatePickerDialog.inputPattern("M/d/yy"));
        assertEquals("dd.MM.yyyy", DatePickerDialog.inputPattern("dd.MM.yy"));
        assertEquals("yyyy-MM-dd", DatePickerDialog.inputPattern("y-MM-dd"));
        assertEquals("yyyy.MM.dd", DatePickerDialog.inputPattern("yy. M. d."));
    }

    @Test
    public void iosKeepsTheCompactCalendar() throws Exception {
        var page = page(MobileOs.IOS);
        FxPlatform.runAndWait(page.date::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertNull(dialog(page), "no dialog");
            assertNotNull(page.root.lookup(".scene-menu .calendar-view"), "the calendar in the scene's menu");
            page.date.hide();
        });
    }

    private static Page page(MobileOs platform) throws Exception {
        var page = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            return new Page();
        });
        FxPlatform.showScene(() -> {
            var scene = new Scene(page.root);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            // closes at once
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 412, 900);
        FxPlatform.runAndWait(() -> page.scene = page.root.getScene());
        FxPlatform.waitForEvents();
        return page;
    }

    private static final class Page {

        Page() {
            date = new DatePicker(LocalDate.of(2026, 10, 12));
            date.relocate(20, 300);
            under = new Button("Under");
            under.relocate(20, 20);
            under.setOnAction(event -> fired.add(under.getText()));
            root = new MobileRoot(new Pane(under, date));
        }

        final DatePicker date;
        final Button under;
        final MobileRoot root;
        final List<String> fired = new ArrayList<>();
        Scene scene;

    }

    // Android's DatePicker was 213 px wide in its first frame, then 249 (9c5e4e73), here added to a page that shows and
    // not as a root's new content, which the root styles at once
    @Test
    public void addedPickerIsSettledInItsFirstFrame() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var page = page(platform);
            var frames = new ArrayList<String>();
            var pickers = new ArrayList<DatePicker>();
            Runnable pulsed = () -> frames.add(widths(pickers));
            FxPlatform.runAndWait(() -> {
                page.scene.addPostLayoutPulseListener(pulsed);
                var readOnly = new DatePicker(LocalDate.of(2026, 10, 12));
                readOnly.setEditable(false);
                pickers.addAll(List.of(readOnly, new DatePicker(LocalDate.of(2026, 10, 12))));
                readOnly.relocate(20, 400);
                pickers.get(1).relocate(20, 460);
                ((Pane) page.root.getContent()).getChildren().addAll(pickers);
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> page.scene.removePostLayoutPulseListener(pulsed));
            assertEquals(FxPlatform.runAndWait(() -> widths(pickers)), frames.getFirst(), platform + " first frame");
        }
    }

    private static String widths(List<DatePicker> pickers) {
        var widths = new StringBuilder();
        for (DatePicker picker : pickers) {
            widths.append(picker.getWidth()).append(" ").append(picker.getEditor().getFont()).append(" ");
        }
        return widths.toString();
    }

    private static DatePickerDialog dialog(Page page) {
        return (DatePickerDialog) page.root.lookup(".date-picker-dialog");
    }

    private static Node button(DatePickerDialog dialog, ButtonBar.ButtonData data) {
        var pane = dialog.getDialogPane();
        return pane.getButtonTypes().stream()
                .filter(type -> type.getButtonData() == data)
                .map(pane::lookupButton)
                .findFirst()
                .orElseThrow();
    }

    private static String problem(DatePickerDialog dialog) {
        return ((Label) dialog.input.lookup(".problem")).getText();
    }

    private static double sceneX(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinX();
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    // a finger's tap through the scene, which picks the node under it
    private static void tap(Scene scene, Point2D at) {
        FxPlatform.runAndWait(() -> {
            glass(scene, MouseEvent.MOUSE_MOVED, at);
            glass(scene, MouseEvent.MOUSE_PRESSED, at);
            glass(scene, MouseEvent.MOUSE_RELEASED, at);
        });
        FxPlatform.waitForEvents();
    }

    private static void glass(Scene scene, EventType<MouseEvent> type, Point2D at) {
        boolean button = type == MouseEvent.MOUSE_PRESSED || type == MouseEvent.MOUSE_RELEASED;
        double screenX = scene.getWindow().getX() + scene.getX() + at.getX();
        double screenY = scene.getWindow().getY() + scene.getY() + at.getY();
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), screenX, screenY,
                button ? MouseButton.PRIMARY : MouseButton.NONE, 1, false, false, false, false,
                type == MouseEvent.MOUSE_PRESSED, false, false, true, false, false, null));
    }

    private Locale format;

}
