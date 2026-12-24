package us.hebi.mobilefx.controls;

import javafx.collections.FXCollections;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.skin.SpinnerSkin;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodHighlight;
import javafx.scene.input.InputMethodTextRun;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.util.StringConverter;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The editor of a Spinner of integers or doubles keeps typed and pasted text to the characters of its
 * number. A paste is the editor's replaceSelection, which is what its paste() calls with the clipboard's
 * text, so that the tests leave the system's clipboard alone.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class NumberFilterTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void integersTakeDigits() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var spinner = new Spinner<Integer>(0, 100, 3);
                var editor = layOut(spinner, platform);
                editor.end();
                type(spinner, "a");
                assertEquals("3", editor.getText(), platform + " a letter");
                type(spinner, "-");
                type(spinner, ".");
                type(spinner, " ");
                assertEquals("3", editor.getText(), platform + " no sign without a negative min, no separator");
                type(spinner, "7");
                assertEquals("37", editor.getText(), platform + " a digit");

                editor.selectAll();
                editor.replaceSelection("abc");
                assertEquals("37", editor.getText(), platform + " pasted letters change nothing");
                assertEquals("37", editor.getSelectedText(), platform + " and leave the selection");
                editor.replaceSelection("1a2 b");
                assertEquals("12", editor.getText(), platform + " the digits of a pasted text");
                assertEquals(2, editor.getCaretPosition(), platform + " the caret behind them");
                editor.insertText(1, "x9y");
                assertEquals("192", editor.getText(), platform + " pasted into the middle");
                spinner.commitValue();
                assertEquals(100, spinner.getValue(), platform + " the converter reads it, the factory keeps its range");
                assertEquals("100", editor.getText(), platform + " the spinner's own text");
            }
        });
    }

    @FxTest
    public void negativeMinimumTakesOneMinusInFront() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(-10, 10, 3);
            var editor = layOut(spinner, MobileOs.ANDROID);
            editor.end();
            type(spinner, "-");
            assertEquals("3", editor.getText(), "not behind a digit");
            editor.home();
            type(spinner, "-");
            assertEquals("-3", editor.getText(), "in front");
            editor.home();
            type(spinner, "-");
            type(spinner, "1");
            assertEquals("-3", editor.getText(), "nothing in front of a sign");
            editor.end();
            type(spinner, ".");
            assertEquals("-3", editor.getText(), "no separator for integers, whose keys have one on the phones");
            editor.selectAll();
            editor.replaceSelection("x-5-1");
            assertEquals("-51", editor.getText(), "a pasted sign");
            spinner.commitValue();
            assertEquals(-10, spinner.getValue());

            ((SpinnerValueFactory.IntegerSpinnerValueFactory) spinner.getValueFactory()).setMin(0);
            assertEquals("0", editor.getText());
            editor.home();
            type(spinner, "-");
            assertEquals("0", editor.getText(), "the minimum of now");
        });
    }

    @FxTest
    public void doublesTakeTheLocalesSeparator() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            Locale before = Locale.getDefault(Locale.Category.FORMAT);
            try {
                Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY);
                var german = new Spinner<Double>(-10, 10, 0.5, 0.1);
                var editor = layOut(german, MobileOs.IOS);
                assertEquals("0,5", editor.getText());
                editor.end();
                type(german, ".");
                type(german, ",");
                type(german, "e");
                assertEquals("0,5", editor.getText(), "one separator, the locale's");
                editor.selectAll();
                editor.replaceSelection("-1,2,5 m");
                assertEquals("-1,25", editor.getText(), "pasted");
                german.commitValue();
                assertEquals(-1.25, german.getValue());
                editor.selectAll();
                type(german, ",");
                assertEquals(",", editor.getText(), "in place of the one that is replaced");

                Locale.setDefault(Locale.Category.FORMAT, Locale.US);
                var english = new Spinner<Double>(0, 10, 0.5, 0.1);
                editor = layOut(english, MobileOs.ANDROID);
                assertEquals("0.5", editor.getText());
                editor.end();
                type(english, ",");
                type(english, "-");
                type(english, "7");
                assertEquals("0.57", editor.getText());
                editor.home();
                type(english, "-");
                assertEquals("0.57", editor.getText(), "no sign without a negative min");
            } finally {
                Locale.setDefault(Locale.Category.FORMAT, before);
            }
        });
    }

    @FxTest
    public void appsFormatterStays() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var formatter = new TextFormatter<>(change -> change);
            var spinner = new Spinner<Integer>(0, 100, 3);
            spinner.getEditor().setTextFormatter(formatter);
            var editor = layOut(spinner, MobileOs.IOS);
            assertSame(formatter, editor.getTextFormatter());
            editor.end();
            type(spinner, "a");
            assertEquals("3a", editor.getText(), "the app's rules");
            spinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 5, 1));
            assertSame(formatter, editor.getTextFormatter(), "with another factory");
            spinner.setSkin(new SpinnerSkin<>(spinner));
            assertSame(formatter, editor.getTextFormatter(), "also without the skin");

            var later = new Spinner<Integer>(0, 100, 3);
            editor = layOut(later, MobileOs.IOS);
            assertNotNull(editor.getTextFormatter());
            var own = new TextFormatter<>(change -> change);
            editor.setTextFormatter(own);
            editor.end();
            type(later, "a");
            assertEquals("3a", editor.getText(), "set after the skin");
            later.setSkin(new SpinnerSkin<>(later));
            assertSame(own, editor.getTextFormatter());
        });
    }

    @FxTest
    public void onlyForNumbers() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<String>(FXCollections.observableArrayList("Low", "Mid", "High"));
            var editor = layOut(spinner, MobileOs.ANDROID);
            assertNull(editor.getTextFormatter(), "a list's items are text");
            editor.end();
            type(spinner, "x");
            assertEquals("Lowx", editor.getText());

            var numbers = new Spinner<Integer>(0, 10, 3);
            editor = layOut(numbers, MobileOs.ANDROID);
            assertNotNull(editor.getTextFormatter());
            numbers.setSkin(new SpinnerSkin<>(numbers));
            assertNull(editor.getTextFormatter(), "gone with the skin");
            editor.end();
            type(numbers, "x");
            assertEquals("3x", editor.getText());

            var field = new TextField("3");
            new Scene(new StackPane(field)).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            field.applyCss();
            assertNull(field.getTextFormatter(), "a text field");
        });
    }

    // the spinner writes its value through the filter
    @FxTest
    public void appsConverterWritesItsText() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            var editor = layOut(spinner, MobileOs.IOS);
            spinner.getValueFactory().setConverter(new StringConverter<>() {
                @Override
                public String toString(Integer value) {
                    return value + " kg";
                }

                @Override
                public Integer fromString(String text) {
                    return Integer.valueOf(text.replace(" kg", "").trim());
                }
            });
            assertEquals("3 kg", editor.getText());
            spinner.increment();
            assertEquals("4 kg", editor.getText());
            editor.home();
            type(spinner, "1");
            type(spinner, "x");
            assertEquals("14 kg", editor.getText());
            spinner.cancelEdit();
            assertEquals("4 kg", editor.getText());
        });
    }

    // the phones' keyboards write with the events of an input method (ControlText of mobilefx-host)
    @FxTest
    public void composedTextPassesUntilItIsCommitted() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 100, 3);
            var editor = layOut(spinner, MobileOs.ANDROID);
            editor.end();
            inputMethod(editor, "", "a");
            inputMethod(editor, "", "ab");
            assertEquals("3ab", editor.getText(), "the editor's skin counts on the composed text");
            inputMethod(editor, "ab", "");
            assertEquals("3", editor.getText(), "letters are not committed");
            inputMethod(editor, "", "4");
            inputMethod(editor, "4", "5");
            assertEquals("345", editor.getText());
            inputMethod(editor, "5", "");
            inputMethod(editor, "x", "");
            inputMethod(editor, "6", "");
            assertEquals("3456", editor.getText(), "committed without composing");
            assertEquals(4, editor.getCaretPosition());
        });
    }

    @FxTest
    public void undoSkipsWhatWasKeptOut() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 100, 3);
            var editor = layOut(spinner, MobileOs.IOS);
            editor.end();
            assertFalse(editor.isUndoable());
            type(spinner, "a");
            assertFalse(editor.isUndoable(), "nothing to undo");
            type(spinner, "7");
            type(spinner, "b");
            editor.undo();
            assertEquals("3", editor.getText());
            editor.redo();
            assertEquals("37", editor.getText());
        });
    }

    private static TextField layOut(Spinner<?> spinner, MobileOs platform) {
        spinner.setEditable(true);
        var root = new StackPane(spinner);
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.applyCss();
        root.layout();
        assertInstanceOf(StepperSkin.class, spinner.getSkin());
        return spinner.getEditor();
    }

    // a key of a hardware keyboard, which the spinner hands to its editor
    private static void type(Spinner<?> spinner, String character) {
        Event.fireEvent(spinner, new KeyEvent(spinner, spinner, KeyEvent.KEY_TYPED, character, "", KeyCode.UNDEFINED, false, false, false, false));
    }

    private static void inputMethod(TextField editor, String committed, String composed) {
        List<InputMethodTextRun> runs = composed.isEmpty() ? List.of()
                : List.of(new InputMethodTextRun(composed, InputMethodHighlight.UNSELECTED_RAW));
        Event.fireEvent(editor, new InputMethodEvent(editor, editor, InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, runs, committed, -1));
    }

}
