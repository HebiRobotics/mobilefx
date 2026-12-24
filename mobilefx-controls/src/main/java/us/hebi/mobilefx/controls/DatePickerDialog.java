package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * A {@link SceneDialog} that picks a date from a calendar or from a text field, see {@link DisplayMode}. A tap on a day
 * only selects the day. OK closes the dialog, and {@link #getValue} returns the date. OK is disabled as long as there
 * is no date.
 * <p>
 * Cancel, back, and a tap on the scrim (Android) also close the dialog. The value keeps the last selection in this
 * case, so the date should only be used if the result is OK.
 * <p>
 * The text field takes the date in the numeric format of the locale with four digits for the year, like DateInputFormat
 * in Compose. The DatePicker of the Android theme opens this dialog instead of a calendar popup
 * ({@link CalendarDatePickerSkin}).
 * <p>
 * The header ("header") contains the title ("title"), the date as the headline ("headline"), and the button that
 * switches the display mode ("mode"). A divider ("divider") separates the header from the {@link CalendarView} or the
 * {@link FormField} ("input").
 * <p>
 * Similar to DatePickerDialog with a DatePicker in Compose Material 3.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class DatePickerDialog extends SceneDialog {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum DisplayMode {
        /**
         * A calendar that shows one month, the default as in Compose
         */
        PICKER,
        /**
         * A text field for the date
         */
        INPUT
    }

    /**
     * Creates a dialog without a date, which shows the current month
     */
    public DatePickerDialog() {
        this(null);
    }

    public DatePickerDialog(LocalDate value) {
        super(new DialogPane());
        getStyleClass().add("date-picker-dialog");
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        headlineFormat = DateTimeFormatter.ofLocalizedPattern("yMMMd").withLocale(locale);
        inputPattern = toInputPattern(TimePicker.getPatternWithoutQuotes(FormatStyle.SHORT, null));
        inputFormat = DateTimeFormatter.ofPattern(inputPattern, locale);
        // one or two digits of the day and month as typed, and four of the year
        inputParser = DateTimeFormatter.ofPattern(inputPattern.replace("dd", "d").replace("MM", "M").replace("yyyy", "uuuu"), locale)
                .withResolverStyle(ResolverStyle.STRICT);
        var delimiter = DELIMITER.matcher(inputPattern);
        var allowed = Pattern.compile("[0-9" + (delimiter.find() ? Pattern.quote(delimiter.group()) : "") + "]*");

        title.setText(Messages.get("date.title"));
        title.getStyleClass().addAll("title", TextRole.LABEL_LARGE.getStyleClass());
        headline.getStyleClass().addAll("headline", TextRole.TITLE_1.getStyleClass());
        headline.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(headline, Priority.ALWAYS);
        mode.getStyleClass().add("mode");
        var headlineRow = new HBox(headline, mode);
        headlineRow.getStyleClass().add("headline-row");
        headlineRow.setAlignment(Pos.CENTER_LEFT);
        // the title at the top of the header, the headline at the bottom
        var between = new Region();
        VBox.setVgrow(between, Priority.ALWAYS);
        var header = new VBox(title, between, headlineRow);
        header.getStyleClass().add("header");
        var divider = new Region();
        divider.getStyleClass().add("divider");
        var top = new VBox(header, divider);
        top.getStyleClass().add("date-header");

        calendar.valueProperty().bindBidirectional(this.value);
        input.setLabel(Messages.get("date.input-label"));
        input.setSupportingText(inputPattern.toUpperCase(Locale.ROOT));
        input.getStyleClass().add("input");
        var field = input.getEditor();
        InputTraits.setKeyboardType(field, InputTraits.KeyboardType.DATE);
        field.setTextFormatter(new TextFormatter<String>(change -> change.getControlNewText().length() <= inputPattern.length()
                && allowed.matcher(change.getControlNewText()).matches() ? change : null));
        field.textProperty().addListener((obs, old, text) -> updateValue(text));
        body.getStyleClass().add("date-body");

        var pane = getDialogPane();
        pane.setHeader(top);
        // the title of the pane for a screen reader, while the header node shows in its place
        pane.setHeaderText(title.getText());
        pane.setContent(body);
        pane.getButtonTypes().addAll(new ButtonType(Messages.get("action.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE), ButtonType.OK);
        pane.lookupButton(ButtonType.OK).disableProperty().bind(this.value.isNull());
        this.value.addListener(obs -> updateHeadline());
        setValue(value);
        updateMode();
    }

    /**
     * The selected or entered date. OK is disabled while the value is null.
     */
    public final ObjectProperty<LocalDate> valueProperty() {
        return value;
    }

    public final LocalDate getValue() {
        return value.get();
    }

    public final void setValue(LocalDate date) {
        value.set(date);
    }

    /**
     * The first day that can be picked or entered. If this is null, the text field accepts dates from 1 Jan 1900, and
     * the calendar has no limit.
     */
    public final ObjectProperty<LocalDate> minProperty() {
        return calendar.minProperty();
    }

    public final LocalDate getMin() {
        return calendar.getMin();
    }

    public final void setMin(LocalDate date) {
        calendar.setMin(date);
    }

    /**
     * The last day that can be picked or entered. If this is null, the text field accepts dates up to 31 Dec 2100, and
     * the calendar has no limit.
     */
    public final ObjectProperty<LocalDate> maxProperty() {
        return calendar.maxProperty();
    }

    public final LocalDate getMax() {
        return calendar.getMax();
    }

    public final void setMax(LocalDate date) {
        calendar.setMax(date);
    }

    /**
     * Whether the dialog shows the calendar or the text field. The button in the header switches between them.
     */
    public final ObjectProperty<DisplayMode> displayModeProperty() {
        return displayMode;
    }

    public final DisplayMode getDisplayMode() {
        return displayMode.get();
    }

    public final void setDisplayMode(DisplayMode mode) {
        displayMode.set(mode);
    }

    /**
     * Shows the dialog with the month of the date, or with the current month if there is no date. In input mode the
     * text field gets the focus and opens the software keyboard.
     *
     * @param onResult receives OK or the type of the cancel button, or null if another dialog replaced this one or
     *                 the node was removed before the dialog could be shown
     */
    @Override
    public void show(Node from, Consumer<ButtonType> onResult) {
        calendar.setDisplayedMonth(getValue() == null ? YearMonth.now() : YearMonth.from(getValue()));
        super.show(from, onResult);
        if (getDisplayMode() == DisplayMode.INPUT) {
            MobileTheme.showKeyboard(input.getEditor());
        }
    }

    // The text field is only in the scene in input mode, because show() of the dialog looks for a text field to focus
    private void updateMode() {
        boolean picker = getDisplayMode() != DisplayMode.INPUT;
        mode.setIcon(picker ? Icons.EDIT : Icons.CALENDAR);
        mode.setAccessibleText(Messages.get(picker ? "date.to-input" : "date.to-calendar"));
        if (picker) {
            boolean typing = input.getEditor().isFocused();
            body.getChildren().setAll(calendar);
            // the text field is gone, so the keyboard has to close too
            if (typing) {
                getDialogPane().requestFocus();
            }
            if (getValue() != null) {
                calendar.setDisplayedMonth(YearMonth.from(getValue()));
            }
        } else {
            var date = getValue();
            input.setText(date == null ? "" : inputFormat.format(date));
            body.getChildren().setAll(input);
            if (getParent() != null) {
                MobileTheme.showKeyboard(input.getEditor());
            }
        }
        updateHeadline();
    }

    private void updateHeadline() {
        var date = getValue();
        boolean picker = getDisplayMode() != DisplayMode.INPUT;
        headline.setText(date != null ? headlineFormat.format(date) : Messages.get(picker ? "date.headline" : "date.input-headline"));
    }

    // Compose's DateInputValidator: a date that does not parse is wrong once it is as long as the pattern
    private void updateValue(String text) {
        LocalDate date = null;
        String problem = null;
        if (text != null && !text.isEmpty()) {
            try {
                date = LocalDate.parse(text, inputParser);
            } catch (DateTimeParseException e) {
                if (text.length() >= inputPattern.length()) {
                    problem = Messages.format("date.invalid-pattern", inputPattern.toUpperCase(Locale.ROOT));
                }
            }
            if (date != null && !isAllowed(date)) {
                problem = Messages.format("date.not-allowed", headlineFormat.format(date));
                date = null;
            }
        }
        input.setProblem(problem);
        setValue(date);
    }

    // between min and max, which default to the years of the calendar
    private boolean isAllowed(LocalDate date) {
        var min = getMin() != null ? getMin() : WheelDatePicker.DEFAULT_MIN;
        var max = getMax() != null ? getMax() : WheelDatePicker.DEFAULT_MAX;
        return !date.isBefore(min) && !date.isAfter(max);
    }

    /**
     * Converts the short date pattern of the locale to two digits for the day and the month, and four digits for the
     * year, e.g., "MM/dd/yyyy" or "dd.MM.yyyy". Same as datePatternAsInputFormat in Compose.
     */
    static String toInputPattern(String shortDate) {
        var pattern = shortDate.replaceAll("[^dMy/\\-.]", "")
                .replaceAll("d{1,2}", "dd")
                .replaceAll("M{1,2}", "MM")
                .replaceAll("y{1,4}", "yyyy")
                .replace("My", "M/y");
        return pattern.endsWith(".") ? pattern.substring(0, pattern.length() - 1) : pattern;
    }

    private final DateTimeFormatter headlineFormat;
    private final String inputPattern;
    private final DateTimeFormatter inputFormat;
    private final DateTimeFormatter inputParser;
    private final Label title = new Label();
    private final Label headline = new Label();
    private final IconButton mode = new IconButton(Icons.EDIT, () -> setDisplayMode(
            getDisplayMode() == DisplayMode.INPUT ? DisplayMode.PICKER : DisplayMode.INPUT));
    private final StackPane body = new StackPane();
    // package-private for the tests
    final CalendarView calendar = new CalendarView(null);
    final FormField input = new FormField();
    private final ObjectProperty<LocalDate> value = new SimpleObjectProperty<>(this, "value");
    private final ObjectProperty<DisplayMode> displayMode = new ObjectPropertyBase<>(DisplayMode.PICKER) {
        @Override
        protected void invalidated() {
            updateMode();
        }

        @Override
        public Object getBean() {
            return DatePickerDialog.this;
        }

        @Override
        public String getName() {
            return "displayMode";
        }
    };

    private static final Pattern DELIMITER = Pattern.compile("[/\\-.]");

}
