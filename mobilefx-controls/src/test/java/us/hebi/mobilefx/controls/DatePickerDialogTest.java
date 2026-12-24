package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.application.Application;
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
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The DatePicker on Android opens a modal dialog like the phone picker in Compose. A tap on a day only selects it, and
 * OK takes the date. Cancel, back, and a tap on the scrim close the dialog and leave the date. The input mode parses
 * the pattern of the locale and rejects invalid text. iOS keeps its compact calendar.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class DatePickerDialogTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void useEnglishLocale() {
        format = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.US);
    }

    @AfterEach
    public void restoreLocale() {
        Locale.setDefault(Locale.Category.FORMAT, format);
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @FxTest
    public void androidOpensTheModalPicker() throws Exception {
        var page = page(MobileOs.ANDROID);
        FxTestToolkit.runAndWait(() -> assertEquals(280, page.date.getWidth(), 0.5, "Compose's TextFieldDefaults.MinWidth, as the TimePicker's field"));
        FxTestToolkit.runAndWait(page.date::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var dialog = dialog(page);
            assertNotNull(dialog, "a dialog on the root's dialog layer");
            assertNull(page.root.lookup(".scene-menu"), "no docked calendar");
            assertTrue(page.date.isShowing());
            assertEquals(DatePickerDialog.DisplayMode.PICKER, dialog.getDisplayMode());
            assertSame(dialog.calendar, dialog.lookup(".calendar-view"), "the calendar in picker mode");
            assertNull(dialog.lookup(".text-input"), "no text field in picker mode");
            assertEquals(Messages.get("date.title"), ((Label) dialog.lookup(".title")).getText());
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

    @FxTest
    public void dayTapSelectsAndOkCommits() throws Exception {
        var page = page(MobileOs.ANDROID);
        FxTestToolkit.runAndWait(page.date::show);
        FxTestToolkit.waitForEvents();
        var dialog = FxTestToolkit.runAndWait(() -> dialog(page));
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(CalendarViewTest.day(dialog.calendar, 20))));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalDate.of(2026, 10, 20), dialog.getValue(), "selected");
            assertEquals(LocalDate.of(2026, 10, 12), page.date.getValue(), "a day tap does not commit");
            assertTrue(page.date.isShowing(), "and does not close");
            assertSame(dialog, dialog(page));
            assertEquals("Oct 20, 2026", ((Label) dialog.lookup(".headline")).getText());
        });
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.getDialogPane().lookupButton(ButtonType.OK))));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalDate.of(2026, 10, 20), page.date.getValue(), "OK commits");
            assertFalse(page.date.isShowing());
            assertNull(dialog(page));
        });
    }

    @FxTest
    public void cancelBackAndScrimDiscard() throws Exception {
        var page = page(MobileOs.ANDROID);
        for (String way : List.of("Cancel", "back", "scrim")) {
            FxTestToolkit.runAndWait(page.date::show);
            FxTestToolkit.waitForEvents();
            var dialog = FxTestToolkit.runAndWait(() -> dialog(page));
            tap(page.scene, FxTestToolkit.runAndWait(() -> center(CalendarViewTest.day(dialog.calendar, 3))));
            FxTestToolkit.runAndWait(() -> assertEquals(LocalDate.of(2026, 10, 3), dialog.getValue(), way));
            switch (way) {
                case "Cancel" -> tap(page.scene, FxTestToolkit.runAndWait(() -> center(button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE))));
                case "back" -> FxTestToolkit.runAndWait(() -> assertTrue(page.root.back(), way));
                // the button under the scrim at the top of the page
                default -> tap(page.scene, FxTestToolkit.runAndWait(() -> center(page.under)));
            }
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(LocalDate.of(2026, 10, 12), page.date.getValue(), way + " leaves the date");
                assertFalse(page.date.isShowing(), way);
                assertNull(dialog(page), way);
                assertEquals(List.of(), page.fired, way + ": nothing under the scrim got the tap");
            });
        }
    }

    @FxTest
    public void inputModeParsesAndRejects() throws Exception {
        var page = page(MobileOs.ANDROID);
        FxTestToolkit.runAndWait(page.date::show);
        FxTestToolkit.waitForEvents();
        var dialog = FxTestToolkit.runAndWait(() -> dialog(page));
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.lookup(".mode"))));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(DatePickerDialog.DisplayMode.INPUT, dialog.getDisplayMode());
            assertNull(dialog.lookup(".calendar-view"), "the field in place of the calendar");
            var field = dialog.input.getEditor();
            assertSame(field, page.scene.getFocusOwner(), "the field takes the focus and the keyboard");
            assertEquals(InputTraits.KeyboardType.DATE, InputTraits.getKeyboardType(field), "a keyboard for a date");
            assertEquals("10/12/2026", field.getText(), "the date in the locale's pattern");
            assertEquals("MM/DD/YYYY", ((Label) dialog.input.lookup(".supporting")).getText());
            var ok = dialog.getDialogPane().lookupButton(ButtonType.OK);

            field.setText("11/3/2026");
            assertEquals(LocalDate.of(2026, 11, 3), dialog.getValue(), "one digit of the day");
            assertEquals("Nov 3, 2026", ((Label) dialog.lookup(".headline")).getText());
            assertFalse(ok.isDisabled());

            field.setText("13/45/2026");
            assertNull(dialog.getValue(), "no such date");
            assertEquals(Messages.format("date.invalid-pattern", "MM/DD/YYYY"), problem(dialog));
            assertTrue(ok.isDisabled(), "OK waits for a date");
            assertEquals(Messages.get("date.input-headline"), ((Label) dialog.lookup(".headline")).getText());

            field.setText("11/3");
            assertNull(dialog.getValue());
            assertEquals("", problem(dialog), "no complaint while it is shorter than the pattern");

            field.setText("01/01/1800");
            assertNull(dialog.getValue(), "before the calendar's years");
            assertEquals(Messages.format("date.not-allowed", "Jan 1, 1800"), problem(dialog));

            field.setText("ab");
            assertEquals("01/01/1800", field.getText(), "digits and the delimiter only");
            field.setText("01/01/20260");
            assertEquals("01/01/1800", field.getText(), "no longer than the pattern");

            field.setText("12/24/2026");
            ((Button) ok).fire();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalDate.of(2026, 12, 24), page.date.getValue(), "OK takes the entered date");
            assertFalse(page.date.isShowing());
        });

        FxTestToolkit.runAndWait(page.date::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(DatePickerDialog.DisplayMode.PICKER, dialog.getDisplayMode(), "the picker again at the next show");
            dialog.setDisplayMode(DatePickerDialog.DisplayMode.INPUT);
            dialog.input.getEditor().setText("12/25/2026");
            dialog.setDisplayMode(DatePickerDialog.DisplayMode.PICKER);
            assertEquals(LocalDate.of(2026, 12, 25), dialog.calendar.getValue(), "the entered date in the calendar");
            page.date.hide();
        });
    }

    // No keyboard shows over the dialog. The dialog takes the focus from the field and gives it back without the
    // keyboard. If there is no date yet, OK is disabled and the field keeps the focus, so the keyboard is hidden
    // through the hook of the host. A picker with a day cell factory keeps the stock calendar in a window.
    @FxTest
    public void androidKeyboardGoesAndAFactoryKeepsTheWindow() throws Exception {
        var page = page(MobileOs.ANDROID);
        var shown = new ArrayList<Node>();
        var hidden = new ArrayList<Node>();
        FxTestToolkit.runAndWait(() -> {
            // same as the host on a phone
            SystemServices.setOnShowKeyboard(node -> {
                shown.add(node);
                node.requestFocus();
            });
            SystemServices.setOnHideKeyboard(hidden::add);
            page.date.requestFocus();
            page.date.show();
        });
        try {
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertSame(dialog(page).getDialogPane().lookupButton(ButtonType.OK), page.scene.getFocusOwner(), "the dialog takes the focus");
                page.date.hide();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertSame(page.date, page.scene.getFocusOwner(), "back to the field");
                assertEquals(List.of(), shown, "without its keyboard");
                page.date.setValue(null);
                page.date.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertSame(page.date, page.scene.getFocusOwner(), "the field keeps the focus while OK waits");
                assertEquals(List.of(page.date), hidden, "and its keyboard goes");
                page.date.hide();
                page.date.setDayCellFactory(picker -> new DateCell());
                page.date.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertNull(dialog(page), "no dialog with a day cell factory");
                assertTrue(Window.getWindows().stream().anyMatch(window -> window instanceof PopupWindow && window.isShowing()),
                        "the stock calendar in its window");
                page.date.hide();
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                SystemServices.setOnShowKeyboard(null);
                SystemServices.setOnHideKeyboard(null);
            });
        }
    }

    @FxTest
    public void inputPatternOfTheLocale() {
        assertEquals("MM/dd/yyyy", DatePickerDialog.toInputPattern("M/d/yy"));
        assertEquals("dd.MM.yyyy", DatePickerDialog.toInputPattern("dd.MM.yy"));
        assertEquals("yyyy-MM-dd", DatePickerDialog.toInputPattern("y-MM-dd"));
        assertEquals("yyyy.MM.dd", DatePickerDialog.toInputPattern("yy. M. d."));
    }

    @FxTest
    public void iosKeepsTheCompactCalendar() throws Exception {
        var page = page(MobileOs.IOS);
        FxTestToolkit.runAndWait(page.date::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertNull(dialog(page), "no dialog");
            var calendar = (CalendarView) page.root.lookup(".scene-menu .calendar-view");
            assertNotNull(calendar, "the calendar in the scene's menu");
            assertEquals(320, calendar.getWidth(), 1, "UIKit's popover");
            assertEquals(332, calendar.getHeight(), 1, "UIKit's popover");
            page.date.hide();
        });
    }

    @FxTest
    public void iosButtonsKeepTheAlertsMargins() throws Exception {
        var page = page(MobileOs.IOS);
        var dialog = FxTestToolkit.runAndWait(() -> new DatePickerDialog(LocalDate.of(2026, 10, 12)));
        FxTestToolkit.runAndWait(() -> dialog.show(page.date, result -> {
        }));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var pane = dialog.getDialogPane();
            var card = pane.localToScene(pane.getLayoutBounds());
            var cancel = button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE);
            var ok = pane.lookupButton(ButtonType.OK);
            var left = cancel.localToScene(cancel.getLayoutBounds());
            var right = ok.localToScene(ok.getLayoutBounds());
            assertEquals(16, left.getMinX() - card.getMinX(), 0.5, "left of Cancel");
            assertEquals(16, card.getMaxX() - right.getMaxX(), 0.5, "right of OK");
            assertEquals(16, card.getMaxY() - right.getMaxY(), 0.5, "below the buttons");
            dialog.hide();
        });
    }

    // UIAlertController has 20 pt between the fields and the buttons, and here the hint of the field is in between
    @FxTest
    public void iosInputKeepsClearOfTheButtons() throws Exception {
        var page = page(MobileOs.IOS);
        var dialog = FxTestToolkit.runAndWait(() -> new DatePickerDialog(LocalDate.of(2026, 10, 12)));
        FxTestToolkit.runAndWait(() -> {
            dialog.setDisplayMode(DatePickerDialog.DisplayMode.INPUT);
            dialog.show(page.date, result -> {
            });
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var hint = Nodes.getSceneBounds(dialog.input.lookup(".footer"));
            var ok = Nodes.getSceneBounds(dialog.getDialogPane().lookupButton(ButtonType.OK));
            assertEquals(20.33, ok.getMinY() - hint.getMaxY(), 0.7);
            dialog.hide();
        });
    }

    // August 2026 has six weeks if the week starts on Sunday, and the circle in the last row used to touch the buttons
    @FxTest
    public void iosSixWeeksStayClearOfTheButtons() throws Exception {
        var page = page(MobileOs.IOS);
        var dialog = FxTestToolkit.runAndWait(() -> new DatePickerDialog(LocalDate.of(2026, 8, 31)));
        FxTestToolkit.runAndWait(() -> dialog.show(page.date, result -> {
        }));
        FxTestToolkit.waitForEvents();
        double height = FxTestToolkit.runAndWait(() -> {
            var day = Nodes.getSceneBounds(CalendarViewTest.day(dialog.calendar, 31));
            var calendar = Nodes.getSceneBounds(dialog.calendar);
            var ok = Nodes.getSceneBounds(dialog.getDialogPane().lookupButton(ButtonType.OK));
            assertTrue(day.getMaxY() <= calendar.getMaxY() - 8, "inside the calendar " + day + " " + calendar);
            assertTrue(calendar.getMaxY() <= ok.getMinY(), "above the buttons " + calendar + " " + ok);
            assertEquals(56, dialog.calendar.lookup(".title").getLayoutBounds().getHeight(), "the dialog's title row");
            dialog.calendar.setDisplayedMonth(YearMonth.of(2026, 9));
            return dialog.getDialogPane().getHeight();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(height, dialog.getDialogPane().getHeight(), "as tall with five weeks");
            dialog.hide();
        });
    }

    private static PickerPage page(MobileOs platform) throws Exception {
        var page = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            // the stock popup uses this stylesheet in its first CSS pass, before it copies the one of the scene
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return new PickerPage();
        });
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(page.root);
            // closes at once
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 412, 900);
        FxTestToolkit.runAndWait(() -> page.scene = page.root.getScene());
        FxTestToolkit.waitForEvents();
        return page;
    }

    private static final class PickerPage {

        PickerPage() {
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

    // On Android the DatePicker was 213 px wide in its first frame and 249 px afterwards. It has to be added to a page
    // that is already showing, because a root styles new content at once.
    @FxTest
    public void addedPickerIsSettledInItsFirstFrame() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var page = page(platform);
            var frames = new ArrayList<String>();
            var pickers = new ArrayList<DatePicker>();
            Runnable pulsed = () -> frames.add(widths(pickers));
            FxTestToolkit.runAndWait(() -> {
                page.scene.addPostLayoutPulseListener(pulsed);
                var readOnly = new DatePicker(LocalDate.of(2026, 10, 12));
                readOnly.setEditable(false);
                pickers.addAll(List.of(readOnly, new DatePicker(LocalDate.of(2026, 10, 12))));
                readOnly.relocate(20, 400);
                pickers.get(1).relocate(20, 460);
                ((Pane) page.root.getContent()).getChildren().addAll(pickers);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> page.scene.removePostLayoutPulseListener(pulsed));
            assertEquals(FxTestToolkit.runAndWait(() -> widths(pickers)), frames.getFirst(), platform + " first frame");
        }
    }

    private static String widths(List<DatePicker> pickers) {
        var widths = new StringBuilder();
        for (DatePicker picker : pickers) {
            widths.append(picker.getWidth()).append(" ").append(picker.getEditor().getFont()).append(" ");
        }
        return widths.toString();
    }

    private static DatePickerDialog dialog(PickerPage page) {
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
        return Nodes.getSceneBounds(node).getMinX();
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    // a tap of a finger through the scene, which picks the node under it
    private static void tap(Scene scene, Point2D at) {
        FxTestToolkit.runAndWait(() -> {
            glass(scene, MouseEvent.MOUSE_MOVED, at);
            FakeTouch.tap(scene, at.getX(), at.getY());
        });
        FxTestToolkit.waitForEvents();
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
