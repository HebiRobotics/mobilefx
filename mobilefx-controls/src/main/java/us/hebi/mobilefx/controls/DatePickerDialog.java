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
 * DatePickerDialog as Compose Material 3's DatePickerDialog around its DatePicker on a phone: a {@link SceneDialog}
 * with a header ("header") that holds the supporting title ("title"), the date as the headline ("headline"), and the
 * button that switches the display mode ("mode"). A divider ("divider") follows, and under it a {@link CalendarView}
 * or, in input mode, a {@link FormField} ("input"). The field takes the date in the locale's numeric pattern with four
 * digits of the year, as Compose's DateInputFormat. A tap on a day only selects it. OK closes the dialog with the date
 * as {@link #getValue}, and stays disabled until there is one. Cancel, back, and a tap on the scrim close it without a
 * date. The Android theme's DatePicker opens this dialog instead of its calendar ({@link CalendarDatePickerSkin}).
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class DatePickerDialog extends SceneDialog {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum DisplayMode {
        /**
         * The month of days, Compose's default
         */
        PICKER,
        /**
         * A text field for the date
         */
        INPUT
    }

    /**
     * Today's month without a date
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
        // the title at the header's top, the headline at its bottom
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
        // the pane's title for a screen reader, while the header node shows in its place
        pane.setHeaderText(title.getText());
        pane.setContent(body);
        pane.getButtonTypes().addAll(new ButtonType(Messages.get("action.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE), ButtonType.OK);
        pane.lookupButton(ButtonType.OK).disableProperty().bind(this.value.isNull());
        this.value.addListener(obs -> updateHeadline());
        setValue(value);
        updateMode();
    }

    /**
     * The selected or entered date, null for none, which keeps OK disabled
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
     * The first day that can be picked or entered, null for none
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
     * The last day that can be picked or entered, null for none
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
     * The calendar or the text field, switched by the button in the header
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
     * Shows the dialog on the month of the date, or today's month without one. In input mode it shows the text field
     * with the keyboard
     *
     * @param onResult receives OK or the cancel button's type, null when another dialog replaced it
     *                 or it was shown from a page that has left
     */
    @Override
    public void show(Node from, Consumer<ButtonType> onResult) {
        calendar.setDisplayedMonth(getValue() == null ? YearMonth.now() : YearMonth.from(getValue()));
        super.show(from, onResult);
        if (getDisplayMode() == DisplayMode.INPUT) {
            MobileTheme.showKeyboard(input.getEditor());
        }
    }

    // A text field in the scene only in input mode, since the dialog's show looks for one to focus
    private void updateMode() {
        boolean picker = getDisplayMode() != DisplayMode.INPUT;
        mode.setIcon(picker ? Icons.EDIT : Icons.CALENDAR);
        mode.setAccessibleText(Messages.get(picker ? "date.to-input" : "date.to-calendar"));
        if (picker) {
            boolean typing = input.getEditor().isFocused();
            body.getChildren().setAll(calendar);
            // the keyboard goes with the field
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

    // inside min and max, or without them the calendar's years
    private boolean isAllowed(LocalDate date) {
        var min = getMin() != null ? getMin() : WheelDatePicker.DEFAULT_MIN;
        var max = getMax() != null ? getMax() : WheelDatePicker.DEFAULT_MAX;
        return !date.isBefore(min) && !date.isAfter(max);
    }

    /**
     * Compose's datePatternAsInputFormat: the numeric letters of the locale's short date with two digits of the
     * day and month and four of the year, such as "MM/dd/yyyy" or "dd.MM.yyyy"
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
