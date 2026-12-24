package us.hebi.mobilefx.controls;

import javafx.event.EventHandler;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextFormatter;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodTextRun;

import java.text.DecimalFormatSymbols;
import java.util.function.UnaryOperator;

/**
 * Limits the text that is typed or pasted into the editor of a Spinner to the characters of a number. These are digits,
 * one decimal separator of the format locale for doubles, and a leading minus if the minimum is negative. Other
 * characters of a pasted text are dropped, and a text without any allowed characters changes nothing. An editor with a
 * formatter from the app is left alone.
 * <p>
 * Text that is being composed by an input method always passes, because the skin of the editor relies on it. The
 * composed text is removed if the committed text is not a number.
 * <p>
 * Similar to DigitsKeyListener on an Android EditText for numbers.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class NumberFilter<T> implements UnaryOperator<TextFormatter.Change> {

    NumberFilter(Spinner<T> spinner) {
        this.spinner = spinner;
        spinner.getEditor().addEventFilter(InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, onComposed);
    }

    // after a change of the value factory
    void update() {
        var editor = spinner.getEditor();
        boolean numeric = isNumeric(spinner.getValueFactory());
        if (numeric && editor.getTextFormatter() == null) {
            editor.setTextFormatter(formatter);
        } else if (!numeric && editor.getTextFormatter() == formatter) {
            editor.setTextFormatter(null);
        }
    }

    void dispose() {
        var editor = spinner.getEditor();
        editor.removeEventFilter(InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, onComposed);
        if (editor.getTextFormatter() == formatter) {
            editor.setTextFormatter(null);
        }
    }

    @Override
    public TextFormatter.Change apply(TextFormatter.Change change) {
        String text = change.getText();
        // the spinner writes its value with a converter that the app may have replaced
        if (text.isEmpty() || text.equals(composed) || !isNumeric(spinner.getValueFactory())
                || change.getControlNewText().equals(getValueText())) {
            return change;
        }
        String kept = filterText(change);
        if (kept.length() == text.length()) {
            return change;
        }
        String replaced = change.getControlText().substring(change.getRangeStart(), change.getRangeEnd());
        if (kept.isEmpty() && (replaced.isEmpty() || !replaced.equals(wasComposed))) {
            return null;
        }
        int end = change.getRangeStart() + kept.length();
        int anchor = Math.min(change.getAnchor(), end);
        int caret = Math.min(change.getCaretPosition(), end);
        change.setText(kept);
        change.selectRange(anchor, caret);
        return change;
    }

    private String filterText(TextFormatter.Change change) {
        var factory = spinner.getValueFactory();
        boolean decimal = factory instanceof SpinnerValueFactory.DoubleSpinnerValueFactory;
        boolean signed = factory instanceof SpinnerValueFactory.IntegerSpinnerValueFactory integers ? integers.getMin() < 0
                : ((SpinnerValueFactory.DoubleSpinnerValueFactory) factory).getMin() < 0;
        // The converter of the factory uses the symbols of its DecimalFormat. Integer.valueOf only reads the ASCII
        // minus.
        var symbols = DecimalFormatSymbols.getInstance();
        char separator = symbols.getDecimalSeparator();
        char minus = decimal ? symbols.getMinusSign() : '-';
        String before = change.getControlText().substring(0, change.getRangeStart());
        String after = change.getControlText().substring(change.getRangeEnd());
        // nothing goes in front of a sign
        if (before.isEmpty() && !after.isEmpty() && (after.charAt(0) == '-' || after.charAt(0) == minus)) {
            return "";
        }
        boolean separated = before.indexOf(separator) >= 0 || after.indexOf(separator) >= 0;
        var kept = new StringBuilder();
        for (char c : change.getText().toCharArray()) {
            if (Character.isDigit(c)) {
                kept.append(c);
            } else if (decimal && c == separator && !separated) {
                kept.append(c);
                separated = true;
            } else if (signed && (c == '-' || c == minus) && before.isEmpty() && kept.isEmpty()) {
                kept.append(c);
            }
        }
        return kept.toString();
    }

    // the same text that Spinner writes for the value
    private String getValueText() {
        var converter = spinner.getValueFactory().getConverter();
        T value = spinner.getValue();
        String text = converter == null ? null : converter.toString(value);
        return text != null ? text : value == null ? "" : value.toString();
    }

    private static boolean isNumeric(SpinnerValueFactory<?> factory) {
        return factory instanceof SpinnerValueFactory.IntegerSpinnerValueFactory
                || factory instanceof SpinnerValueFactory.DoubleSpinnerValueFactory;
    }

    private final Spinner<T> spinner;
    private final TextFormatter<Object> formatter = new TextFormatter<>(this);
    // the text that the input method is composing, and the composed text before the last event
    private String composed = "";
    private String wasComposed = "";
    private final EventHandler<InputMethodEvent> onComposed = event -> {
        var text = new StringBuilder();
        for (InputMethodTextRun run : event.getComposed()) {
            text.append(run.getText());
        }
        wasComposed = composed;
        composed = text.toString();
    };

}
