package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Dimension2D;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.shape.MoveTo;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The TimePicker on Android is a field that opens a dialog like TimePickerDialog in Compose. A tap on the dial picks an
 * hour and turns to the minutes, and a drag picks any minute in the step. The afternoon hours of a 24 hour clock are on
 * the inner ring. The AM/PM toggle and the text fields of the input mode change the time as well. OK takes the time.
 * Cancel, back, and the scrim leave it. iOS keeps the wheels.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class TimePickerDialogTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void useEnglishLocale() {
        format = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.Category.FORMAT, Locale.US);
        // an earlier test class may have installed the theme, which then sets the reduced motion of the scenes
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterEach
    public void restore() {
        Locale.setDefault(Locale.Category.FORMAT, format);
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setOnPlayHaptic(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
        });
    }

    @FxTest
    public void androidFieldOpensTheDialog() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        FxTestToolkit.runAndWait(() -> {
            assertInstanceOf(DialTimePickerSkin.class, page.time.getSkin());
            // CLDR has a narrow space before AM
            assertEquals("9:41 AM", fieldText(page));
            assertEquals(fieldText(page), field(page).getAccessibleText(), "a button for a screen reader");
            assertEquals(280, field(page).getLayoutBounds().getWidth(), 0.5, "Compose's TextFieldDefaults.MinWidth");
            var icon = field(page).lookup(".icon");
            assertEquals(field(page).getLayoutBounds().getWidth() - 12, icon.getLayoutX() + icon.getLayoutBounds().getWidth(), 0.5, "the icon at the end");
        });
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(field(page))));
        FxTestToolkit.runAndWait(() -> {
            var dialog = dialog(page);
            assertNotNull(dialog, "a dialog on the root's dialog layer");
            assertEquals(Messages.get("time.title"), ((Label) dialog.lookup(".title")).getText());
            assertEquals("09", dialog.hour.getText());
            assertEquals("41", dialog.minute.getText());
            assertTrue(dialog.hour.isSelected(), "the hour first");
            assertFalse(dialog.minute.isSelected());
            assertTrue(dialog.am.isSelected());
            assertFalse(dialog.dial.isShowingMinutes());
            var pane = dialog.getDialogPane();
            assertEquals(320, pane.getWidth(), 1, "Compose's 272 dp of a 12 hour picker and 24 dp on either side");
            assertEquals(256, dialog.dial.getWidth(), 0.5, "Compose's dial");
            assertEquals(96, dialog.hour.getWidth(), 0.5);
            assertEquals(80, dialog.hour.getHeight(), 0.5);
            assertEquals(52, dialog.am.getWidth(), 0.5, "the toggle's width");
            var cancel = button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE);
            var ok = pane.lookupButton(ButtonType.OK);
            assertTrue(sceneX(dialog.mode) < sceneX(cancel), "the mode's button at the start");
            assertTrue(sceneX(cancel) < sceneX(ok), "Cancel before OK");
            assertEquals(center(ok).getY(), center(dialog.mode).getY(), 1, "in one row");
        });
    }

    @FxTest
    public void hourTapTurnsToMinutesAndOkCommits() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        var dialog = open(page);
        tap(page.scene, FxTestToolkit.runAndWait(() -> onDial(dialog, 90, OUTER)));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalTime.of(3, 41), dialog.getValue(), "3 in the morning");
            assertTrue(dialog.dial.isShowingMinutes(), "the minutes after an hour");
            assertTrue(dialog.minute.isSelected());
            assertEquals(LocalTime.of(9, 41), page.time.getValue(), "not yet taken");
        });
        // a tap picks the nearest five minutes
        tap(page.scene, FxTestToolkit.runAndWait(() -> onDial(dialog, 183, OUTER)));
        FxTestToolkit.runAndWait(() -> assertEquals(LocalTime.of(3, 30), dialog.getValue()));
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.getDialogPane().lookupButton(ButtonType.OK))));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalTime.of(3, 30), page.time.getValue(), "OK takes it");
            assertEquals("3:30 AM", fieldText(page));
            assertNull(dialog(page));
        });
    }

    @FxTest
    public void dragPicksAnyMinuteInTheStepWithoutTicks() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        var ticks = new ArrayList<MobileTheme.Haptic>();
        FxTestToolkit.runAndWait(() -> SystemServices.setOnPlayHaptic(ticks::add));
        var dialog = open(page);
        // an hour by a drag, which turns to the minutes as it lifts
        drag(page.scene, FxTestToolkit.runAndWait(() -> List.of(onDial(dialog, 270, OUTER), onDial(dialog, 300, OUTER), onDial(dialog, 330, OUTER))));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalTime.of(11, 41), dialog.getValue());
            assertTrue(dialog.dial.isShowingMinutes(), "the minutes once the finger lifts");
            assertEquals(List.of(), ticks, "Compose's dial plays no haptic for 10 and 11");
            assertEquals(List.of("0", "5", "10", "55"), numbers(dialog, 0, 1, 2, 11), "unpadded minutes");
            assertEquals("41", dialog.minute.getText(), "the selector keeps two digits");
        });
        drag(page.scene, FxTestToolkit.runAndWait(() -> List.of(onDial(dialog, 10, OUTER), onDial(dialog, 30, OUTER), onDial(dialog, 42, OUTER))));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalTime.of(11, 7), dialog.getValue(), "any minute by a drag");
            dialog.setMinuteStep(5);
        });
        drag(page.scene, FxTestToolkit.runAndWait(() -> List.of(onDial(dialog, 10, OUTER), onDial(dialog, 30, OUTER), onDial(dialog, 42, OUTER))));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalTime.of(11, 5), dialog.getValue(), "the nearest of the step");
            page.root.back();
        });
    }

    @FxTest
    public void inner24HourRing() throws Exception {
        var page = page(MobileOs.ANDROID, true);
        var dialog = open(page);
        FxTestToolkit.runAndWait(() -> {
            assertEquals("09:41", fieldText(page));
            assertFalse(dialog.period.isVisible() && dialog.period.getParent() != null, "no AM/PM on a 24 hour clock");
            assertEquals(304, dialog.getDialogPane().getWidth(), 1, "the dial's 256 dp and 24 dp on either side");
            assertEquals(List.of("0", "1", "11", "12", "13", "23"), numbers(dialog, 0, 1, 11, 12, 13, 23), "unpadded on both rings");
        });
        for (var check : List.of(new int[]{0, OUTER, 0}, new int[]{0, INNER, 12}, new int[]{90, INNER, 15}, new int[]{270, OUTER, 9})) {
            FxTestToolkit.runAndWait(() -> dialog.dial.setShowingMinutes(false));
            tap(page.scene, FxTestToolkit.runAndWait(() -> onDial(dialog, check[0], check[1])));
            FxTestToolkit.runAndWait(() -> assertEquals(check[2], dialog.getValue().getHour(), check[0] + " degrees at " + check[1]));
        }
        FxTestToolkit.runAndWait(() -> {
            dialog.dial.setShowingMinutes(false);
            dialog.setValue(LocalTime.of(15, 0));
            var number = (Label) dialog.dial.lookupAll(".numbers > .number").stream()
                    .filter(node -> "15".equals(((Label) node).getText()))
                    .findFirst()
                    .orElseThrow();
            assertEquals(Messages.format("time.hour-24h-suffix", 15), number.getAccessibleText());
            assertEquals(Boolean.TRUE, number.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            page.root.back();
        });
    }

    // as the row in the sampler shows it, without a TimePicker
    @FxTest
    public void shownByItself() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        var dialog = FxTestToolkit.runAndWait(() -> {
            var shown = new TimePickerDialog(LocalTime.of(21, 45));
            shown.setUse24Hour(true);
            shown.show(page.under, result -> {
            });
            return shown;
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals("21", dialog.hour.getText());
            assertEquals(304, dialog.getDialogPane().getWidth(), 1);
            assertEquals(256, dialog.dial.getWidth(), 0.5);
            assertEquals(48, dialog.mode.getWidth(), 0.5, "the icon button's target");
            page.root.back();
        });
    }

    // on iOS a pressed hour, minute, or period gets the fill and label color of a pressed button, selected or not
    @FxTest
    public void iosSelectorsAndPeriodShowAPress() throws Exception {
        var page = page(MobileOs.IOS, false);
        var dialog = FxTestToolkit.runAndWait(() -> {
            var shown = new TimePickerDialog(LocalTime.of(9, 41));
            shown.show(page.under, result -> {
            });
            return shown;
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            for (ToggleButton toggle : new ToggleButton[]{dialog.hour, dialog.minute, dialog.am, dialog.pm}) {
                String name = toggle.getText() + (toggle.isSelected() ? " selected" : "");
                var fill = toggle.getBackground().getFills().get(0).getFill();
                var text = toggle.getTextFill();
                toggle.arm();
                toggle.applyCss();
                assertNotEquals(fill, toggle.getBackground().getFills().get(0).getFill(), name + " fill");
                assertNotEquals(text, toggle.getTextFill(), name + " label");
                assertEquals(1, toggle.getOpacity(), name + " by its colors");
                toggle.disarm();
                toggle.applyCss();
            }
            page.root.back();
        });
    }

    // a long period like the German "Nachmittags" shrinks to fit inside the padding of its half, a short one keeps its
    // size
    @FxTest
    public void longPeriodShrinksIntoItsHalf() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        var dialog = open(page);
        FxTestToolkit.runAndWait(() -> dialog.am.setText("Nachmittags"));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var half = Nodes.getSceneBounds(dialog.am);
            var label = Nodes.getSceneBounds(dialog.am.getGraphic());
            assertTrue(label.getMinX() >= half.getMinX() + 4 - 0.5 && label.getMaxX() <= half.getMaxX() - 4 + 0.5,
                    label + " in " + half);
            assertTrue(dialog.am.getGraphic().getScaleX() < 1, "shrunk");
            assertEquals(1, dialog.pm.getGraphic().getScaleX(), "PM at the role's size");
            page.root.back();
        });
    }

    // At twice the text size, the label shrinks in steps of 2 px down to 12 px. If it still does not fit, the start
    // shows like in the first line of Compose: the graphemes of one long word, the words that fit, or the right end of
    // a right-to-left word.
    @FxTest
    public void longPeriodShowsItsStartAtTwiceTheTextSize() throws Exception {
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        try {
            FxTestToolkit.runAndWait(() -> host.setFontScale(2));
            var page = page(MobileOs.ANDROID, false);
            FxTestToolkit.runAndWait(() -> page.scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 2)));
            var dialog = open(page);
            FxTestToolkit.runAndWait(() -> dialog.am.setText("Nachmittags"));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var half = Nodes.getSceneBounds(dialog.am);
                var label = shown(dialog.am);
                double size = dialog.am.getFont().getSize();
                assertTrue(size > 20, "the role at twice the text size, " + size);
                double fitted = size * dialog.am.getGraphic().getScaleX();
                assertEquals(12, fitted, 1e-6, "6 sp of " + size);
                assertEquals(Math.rint((size - fitted) / 2), (size - fitted) / 2, 1e-6, "1 sp steps");
                assertEquals(half.getMinX() + 4, label.getMinX(), 0.5, "from the start");
                assertTrue(label.getWidth() > 0 && label.getMaxX() <= half.getMaxX() - 4 + 0.5, label + " in " + half);
                assertNull(dialog.pm.getGraphic().getClip());
                dialog.am.setText("de la tarde");
                dialog.am.layout();
                var words = (Text) dialog.am.getGraphic();
                assertEquals(((MoveTo) words.caretShape(6, true)[0]).getX() * words.getScaleX(), shown(dialog.am).getWidth(), 0.5,
                        "de la");
                dialog.am.setText("אחריהצהריים");
                dialog.am.layout();
                label = shown(dialog.am);
                assertEquals(half.getMaxX() - 4, label.getMaxX(), 0.5, "from the right");
                var rtl = (Text) dialog.am.getGraphic();
                var first = rtl.localToScene(((MoveTo) rtl.caretShape(0, true)[0]).getX(), rtl.getLayoutBounds().getCenterY());
                assertTrue(label.contains(first.getX() - 1, label.getCenterY()), "the first letter shows, " + first + " in " + label);
                assertTrue(label.getWidth() > 0 && label.getMinX() >= half.getMinX() + 4 - 0.5, label + " in " + half);
                page.root.back();
            });
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    // bounds after the clip
    private static Bounds shown(ToggleButton half) {
        var graphic = half.getGraphic();
        return graphic.localToScene(graphic.getBoundsInLocal());
    }

    @FxTest
    public void periodToggleAndScreenReaderNumbers() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        var dialog = open(page);
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.pm)));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalTime.of(21, 41), dialog.getValue());
            assertTrue(dialog.pm.isSelected());
            assertFalse(dialog.am.isSelected());
            assertEquals("09", dialog.hour.getText(), "the same hour on the selector");
            assertEquals(List.of("12", "1", "11"), numbers(dialog, 0, 1, 11), "12 for the first hour");
        });
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.pm)));
        FxTestToolkit.runAndWait(() -> assertTrue(dialog.pm.isSelected(), "a tap on the selected half keeps it"));
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.am)));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(LocalTime.of(9, 41), dialog.getValue());
            var four = (Label) dialog.dial.lookupAll(".numbers > .number").stream()
                    .filter(node -> "4".equals(((Label) node).getText()))
                    .findFirst()
                    .orElseThrow();
            assertEquals(Messages.format("time.hour-suffix", 4), four.getAccessibleText());
            assertEquals(Boolean.FALSE, four.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            four.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(LocalTime.of(4, 41), dialog.getValue());
            assertEquals(Boolean.TRUE, four.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            page.root.back();
        });
    }

    @FxTest
    public void inputModeRoundTrip() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        var dialog = open(page);
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.mode)));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(TimePickerDialog.DisplayMode.INPUT, dialog.getDisplayMode());
            assertEquals(Messages.get("time.input-title"), ((Label) dialog.lookup(".title")).getText());
            assertNull(dialog.lookup(".clock-dial"), "the fields in place of the dial");
            assertSame(dialog.hourField, page.scene.getFocusOwner(), "the hour's field takes the focus");
            assertEquals("09", dialog.hourField.getText());
            assertEquals("41", dialog.minuteField.getText());
            assertEquals(96, dialog.hourField.getWidth(), 0.5);
            assertEquals(72, dialog.hourField.getHeight(), 0.5);

            dialog.hourField.setText("3");
            assertEquals(LocalTime.of(3, 41), dialog.getValue());
            assertEquals("3", dialog.hourField.getText(), "as typed");
            assertSame(dialog.minuteField, page.scene.getFocusOwner(), "3 can only be an hour, on to the minutes");

            dialog.minuteField.setText("75");
            assertEquals(LocalTime.of(3, 41), dialog.getValue(), "no such minute");
            assertEquals(Messages.get("time.minute-error"), support(dialog.minuteField));
            dialog.minuteField.setText("ab");
            assertEquals("75", dialog.minuteField.getText(), "digits only");
            dialog.minuteField.setText("07");
            assertEquals(LocalTime.of(3, 7), dialog.getValue());
            assertEquals(Messages.get("time.minute"), support(dialog.minuteField));

            dialog.hourField.setText("13");
            assertEquals(LocalTime.of(3, 7), dialog.getValue(), "no 13 on a 12 hour clock");
            assertEquals(Messages.get("time.hour-error"), support(dialog.hourField));
            dialog.hourField.setText("12");
            assertEquals(LocalTime.of(0, 7), dialog.getValue(), "12 in the morning is midnight's hour");
            dialog.hourField.replaceText(0, 0, "5");
            assertEquals("5", dialog.hourField.getText(), "a digit typed into a full field replaces it");
            assertEquals(LocalTime.of(5, 7), dialog.getValue());
        });
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.mode)));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(TimePickerDialog.DisplayMode.PICKER, dialog.getDisplayMode());
            assertNotNull(dialog.lookup(".clock-dial"));
            assertEquals("05", dialog.hour.getText());
            assertEquals("07", dialog.minute.getText());
            ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).fire();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(LocalTime.of(5, 7), page.time.getValue(), "OK takes the typed time"));
    }

    @FxTest
    public void cancelBackAndScrimDiscard() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        for (String way : List.of("Cancel", "back", "scrim")) {
            var dialog = open(page);
            tap(page.scene, FxTestToolkit.runAndWait(() -> onDial(dialog, 90, OUTER)));
            FxTestToolkit.runAndWait(() -> assertEquals(LocalTime.of(3, 41), dialog.getValue(), way));
            switch (way) {
                case "Cancel" -> tap(page.scene, FxTestToolkit.runAndWait(() -> center(button(dialog, ButtonBar.ButtonData.CANCEL_CLOSE))));
                case "back" -> FxTestToolkit.runAndWait(() -> assertTrue(page.root.back(), way));
                default -> tap(page.scene, FxTestToolkit.runAndWait(() -> center(page.under)));
            }
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(LocalTime.of(9, 41), page.time.getValue(), way + " leaves the time");
                assertNull(dialog(page), way);
                assertEquals(List.of(), page.fired, way + ": nothing under the scrim got the tap");
            });
        }
    }

    @FxTest
    public void landscapePutsTheSelectorsBesideTheDial() throws Exception {
        var page = page(MobileOs.ANDROID, false, 800, 360);
        var dialog = open(page);
        FxTestToolkit.runAndWait(() -> {
            var pane = dialog.getDialogPane();
            var card = Nodes.getSceneBounds(pane);
            assertTrue(card.getMinY() >= 0 && card.getMaxY() <= 360, "on a screen 360 dp high: " + card);
            assertEquals(200, dialog.dial.getWidth(), 0.5, "ClockDialMinContainerSize below 330 dp");
            assertEquals(24 + 216 + 36 + 200 + 24, pane.getWidth(), 1, "the column, 36 dp, the dial and 24 dp on either side");
            var hour = Nodes.getSceneBounds(dialog.hour);
            var minute = Nodes.getSceneBounds(dialog.minute);
            var am = Nodes.getSceneBounds(dialog.am);
            var pm = Nodes.getSceneBounds(dialog.pm);
            var dial = Nodes.getSceneBounds(dialog.dial);
            var title = Nodes.getSceneBounds(dialog.lookup(".title"));
            assertEquals(hour.getMinY(), minute.getMinY(), 0.5, "the selectors in a row");
            assertEquals(minute.getMaxX() + 36, dial.getMinX(), 0.5, "the dial beside them");
            assertEquals(hour.getMaxY() + 16, am.getMinY(), 0.5, "the toggle under them");
            assertEquals(am.getMinY(), pm.getMinY(), 0.5, "AM beside PM");
            assertEquals(am.getMaxX() + 4, pm.getMinX(), 0.5);
            assertEquals(106, am.getWidth(), 0.5, "half of the 216 dp toggle");
            assertEquals(38, am.getHeight(), 0.5);
            assertEquals(dial.getCenterY(), (hour.getMinY() + am.getMaxY()) / 2, 0.5, "the column centered on the dial");
            assertEquals(hour.getMinX(), title.getMinX(), 0.5, "the title over the column");
            assertTrue(title.getMaxY() <= hour.getMinY(), "above the selectors");
            assertTrue(Nodes.getSceneBounds(dialog.mode).getMinY() >= dial.getMaxY(), "the buttons under the dial");
        });
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(dialog.mode)));
        FxTestToolkit.runAndWait(() -> {
            assertNull(dialog.lookup(".side"), "input mode keeps its layout");
            var title = Nodes.getSceneBounds(dialog.lookup(".title"));
            var field = Nodes.getSceneBounds(dialog.hourField);
            assertTrue(title.getMaxY() <= field.getMinY(), "the title over the fields");
            assertTrue(Nodes.getSceneBounds(dialog.am).getMaxY() <= Nodes.getSceneBounds(dialog.pm).getMinY(), "AM over PM beside the fields");
            page.root.back();
        });
    }

    @Test
    public void rotationRearrangesInTheFirstFrame() throws Exception {
        var page = page(MobileOs.ANDROID, false);
        var dialog = open(page);
        FxTestToolkit.waitForEvents();
        var portrait = FxTestToolkit.runAndWait(() -> arrangement(dialog));
        assertTrue(portrait.startsWith("under"), portrait);
        // a rotation sets the width and the height one after the other, in either order
        assertEquals("beside 200", rotate(page, dialog, 800, 360, true), "landscape, width first");
        assertEquals(portrait, rotate(page, dialog, 412, 900, false), "portrait, height first");
        assertEquals("beside 200", rotate(page, dialog, 800, 360, false), "landscape, height first");
        assertEquals(portrait, rotate(page, dialog, 412, 900, true), "portrait, width first");
        FxTestToolkit.runAndWait(() -> page.root.back());
    }

    @FxTest
    public void iosKeepsTheWheels() throws Exception {
        var page = page(MobileOs.IOS, false);
        FxTestToolkit.runAndWait(() -> {
            assertInstanceOf(WheelTimePickerSkin.class, page.time.getSkin());
            assertNotNull(page.time.lookup(".wheel-picker"));
        });
    }

    private static Page page(MobileOs platform, boolean use24Hour) throws Exception {
        return page(platform, use24Hour, 412, 900);
    }

    private static Page page(MobileOs platform, boolean use24Hour, double width, double height) throws Exception {
        var page = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            return new Page(use24Hour);
        });
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(page.root);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            // closes at once, and the dial turns to the minutes at once
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, width, height);
        FxTestToolkit.runAndWait(() -> page.scene = page.root.getScene());
        FxTestToolkit.waitForEvents();
        return page;
    }

    private static TimePickerDialog open(Page page) throws Exception {
        tap(page.scene, FxTestToolkit.runAndWait(() -> center(field(page))));
        var dialog = FxTestToolkit.runAndWait(() -> dialog(page));
        assertNotNull(dialog);
        return dialog;
    }

    private static final class Page {

        Page(boolean use24Hour) {
            time = new TimePicker(LocalTime.of(9, 41));
            time.setUse24Hour(use24Hour);
            time.relocate(20, 300);
            under = new Button("Under");
            under.relocate(20, 20);
            under.setOnAction(event -> fired.add(under.getText()));
            root = new MobileRoot(new Pane(under, time));
        }

        final TimePicker time;
        final Button under;
        final MobileRoot root;
        final List<String> fired = new ArrayList<>();
        Scene scene;

    }

    private static Node field(Page page) {
        return ((DialTimePickerSkin) page.time.getSkin()).field;
    }

    private static String fieldText(Page page) {
        return ((DialTimePickerSkin) page.time.getSkin()).text.getText();
    }

    private static TimePickerDialog dialog(Page page) {
        return (TimePickerDialog) page.root.lookup(".time-picker-dialog");
    }

    // a point of the dial, the angle clockwise from 12 o'clock and the distance from its middle in dp
    private static Point2D onDial(TimePickerDialog dialog, double degrees, double radius) {
        var dial = dialog.dial;
        var middle = dial.localToScene(dial.getWidth() / 2, dial.getHeight() / 2);
        double angle = Math.toRadians(degrees);
        return new Point2D(middle.getX() + radius * Math.sin(angle), middle.getY() - radius * Math.cos(angle));
    }

    // the texts of the numbers on the visible face at these indices, where the inner ring starts at 12
    private static List<String> numbers(TimePickerDialog dialog, int... indices) {
        var face = dialog.dial.lookupAll(".numbers").stream()
                .filter(Node::isVisible)
                .findFirst()
                .orElseThrow();
        var all = ((Group) face).getChildren();
        return Arrays.stream(indices).mapToObj(i -> ((Label) all.get(i)).getText()).toList();
    }

    private static String support(Node field) {
        return ((Label) field.getParent().lookup(".supporting")).getText();
    }

    private static Node button(TimePickerDialog dialog, ButtonBar.ButtonData data) {
        var pane = dialog.getDialogPane();
        return pane.getButtonTypes().stream()
                .filter(type -> type.getButtonData() == data)
                .map(pane::lookupButton)
                .findFirst()
                .orElseThrow();
    }


    // the dial beside the selectors or under them and its size, as laid out
    private static String arrangement(TimePickerDialog dialog) {
        var minute = Nodes.getSceneBounds(dialog.minute);
        var dial = Nodes.getSceneBounds(dialog.dial);
        String place = Math.abs(minute.getMaxX() + 36 - dial.getMinX()) < 0.5 ? "beside"
                : dial.getMinY() >= minute.getMaxY() ? "under" : "neither " + minute + " " + dial;
        return place + " " + Math.round(dial.getWidth());
    }

    // Resizes the window while the dialog shows and returns the arrangement in the first frame at the final size, which
    // must already be the final arrangement. The headless window resizes late, under load after more than a couple of
    // pulses.
    private static String rotate(Page page, TimePickerDialog dialog, double width, double height, boolean widthFirst) throws Exception {
        var firsts = new HashMap<Dimension2D, String>();
        Runnable pulsed = () -> firsts.putIfAbsent(new Dimension2D(page.scene.getWidth(), page.scene.getHeight()), arrangement(dialog));
        FxTestToolkit.runAndWait(() -> {
            var window = page.scene.getWindow();
            page.scene.addPostLayoutPulseListener(pulsed);
            if (widthFirst) {
                window.setWidth(width);
                window.setHeight(height);
            } else {
                window.setHeight(height);
                window.setWidth(width);
            }
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> page.scene.getWidth() == width && page.scene.getHeight() == height));
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> {
            page.scene.removePostLayoutPulseListener(pulsed);
            var size = new Dimension2D(page.scene.getWidth(), page.scene.getHeight());
            String settled = arrangement(dialog);
            assertEquals(settled, firsts.get(size), "the first frame at " + size + " for " + width + " x " + height);
            return settled;
        });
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

    // down at the first point, through the others in steps and up at the last
    private static void drag(Scene scene, List<Point2D> points) {
        FxTestToolkit.runAndWait(() -> {
            glass(scene, MouseEvent.MOUSE_MOVED, points.get(0));
            FakeTouch.press(scene, points.get(0).getX(), points.get(0).getY());
            for (int i = 1; i < points.size(); i++) {
                for (int step = 1; step <= 4; step++) {
                    var at = points.get(i - 1).interpolate(points.get(i), step / 4.0);
                    FakeTouch.moveTo(scene, at.getX(), at.getY());
                }
            }
            var last = points.get(points.size() - 1);
            FakeTouch.release(scene, last.getX(), last.getY());
        });
        FxTestToolkit.waitForEvents();
    }

    private static void glass(Scene scene, EventType<MouseEvent> type, Point2D at) {
        boolean button = type != MouseEvent.MOUSE_MOVED;
        boolean down = type == MouseEvent.MOUSE_PRESSED || type == MouseEvent.MOUSE_DRAGGED;
        double screenX = scene.getWindow().getX() + scene.getX() + at.getX();
        double screenY = scene.getWindow().getY() + scene.getY() + at.getY();
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), screenX, screenY,
                button ? MouseButton.PRIMARY : MouseButton.NONE, 1, false, false, false, false,
                down, false, false, true, false, false, null));
    }

    private Locale format;

    // Compose's rings of the 256 dp dial
    private static final int OUTER = 101;
    private static final int INNER = 69;

}
