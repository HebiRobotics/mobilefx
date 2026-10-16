package us.hebi.mobile.ui.controls;

import javafx.application.Platform;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.SkinBase;
import javafx.scene.control.skin.DatePickerSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.PopupWindow;
import javafx.util.StringConverter;
import javafx.util.converter.LocalDateStringConverter;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.chrono.Chronology;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DecimalStyle;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * DatePicker's own skin with a {@link CalendarView} in its popup instead of the stock calendar. A pick
 * closes the popup as the stock calendar's does. With a {@link MobileRoot} above the field it shows in the
 * scene ({@link SceneMenu}), below the field where it fits, else above it where it fits, else on the side
 * with more room, in the Android theme as Compose's phone picker instead, a {@link DatePickerDialog} that
 * takes the date on OK. Without a root it shows in the stock popup's window, where the stock skin puts it. A
 * DatePicker with a day cell factory or another chronology keeps the stock calendar in its window, which is
 * the one that knows them, and the calendar has no week numbers. The field asks for the keys of a date
 * ({@link MobileTheme#setSystemKeyboard}). In the Android theme the dialog takes the keyboard
 * down ({@link MobileTheme#setSystemFocusWithoutKeyboard}). In the iOS theme the skin makes the DatePicker not
 * editable, as UIDatePicker's compact style takes no text, and editable again when it goes; one that the app made
 * not editable stays so. A tap on its text opens the calendar there. One that is not editable is as wide as
 * -mobile-width says ({@link BoxWidth}), SELECTED its text. Its text is the system's medium date, as UIKit's
 * ({@link MobileTheme#setSystemDateTimePatterns}), unless the app set a converter.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = DatePicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CalendarDatePickerSkin extends DatePickerSkin {

    public CalendarDatePickerSkin(DatePicker control) {
        super(control);
        MobileTheme.setKeys(control, MobileTheme.Keys.DATE);
        compact = MobileTheme.getPlatform() == MobileOs.IOS;
        madeReadOnly = compact && control.isEditable();
        if (madeReadOnly) {
            control.setEditable(false);
        }
        // the text that takes no typing takes no touch either, a tap on it opens the calendar as one on the arrow does
        if (compact) {
            control.getEditor().mouseTransparentProperty().bind(control.editableProperty().not());
        }
        if (compact && isStock(control)) {
            replaced = control.getConverter();
            mediumConverter = mediumConverter(control.getChronology());
            control.setConverter(mediumConverter);
            control.getEditor().setText(mediumConverter.toString(control.getValue()));
        }
        registerChangeListener(control.getEditor().textProperty(), obs -> control.requestLayout());
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // The stock width with the field as wide as its text in place of its columns, for the selected value of a
    // DatePicker that takes no text
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double stock = super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        if (styleNewField()) {
            stock = super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        }
        var control = (DatePicker) getSkinnable();
        if (control.isEditable() || width.get() != BoxWidth.SELECTED) {
            return stock;
        }
        var editor = control.getEditor();
        measure.setFont(editor.getFont());
        var text = editor.getText();
        measure.setText(text == null || text.isEmpty() ? editor.getPromptText() : text);
        // TextFieldSkin keeps half its caret's width, 1 px, beside the text on either side
        double field = editor.snappedLeftInset() + Math.ceil(measure.getLayoutBounds().getWidth()) + 2 + editor.snappedRightInset();
        return stock - getDisplayNode().prefWidth(height) + snapSizeX(field);
    }

    // The stock skin adds its field at the first measure, after the frame's CSS pass: styled at once, so the first frame
    // has the field's font and width (Android's DatePicker was 213 px wide in its first frame, then 249). Twice, the
    // second pass styles what its -fx-skin skin added.
    private boolean styleNewField() {
        var field = getDisplayNode();
        if (fieldStyled || field.getScene() == null) {
            return false;
        }
        fieldStyled = true;
        field.applyCss();
        field.applyCss();
        return true;
    }

    @Override
    public void dispose() {
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
        if (dialog != null) {
            dialog.close(null);
        }
        if (compact) {
            var editor = ((DatePicker) getSkinnable()).getEditor();
            editor.mouseTransparentProperty().unbind();
            editor.setMouseTransparent(false);
        }
        if (madeReadOnly && !getSkinnable().isEditable()) {
            getSkinnable().setEditable(true);
        }
        var control = (DatePicker) getSkinnable();
        if (mediumConverter != null && control.getConverter() == mediumConverter) {
            control.setConverter(replaced);
            control.getEditor().setText(replaced.toString(control.getValue()));
        }
        super.dispose();
    }

    // the stock converter of a DatePicker formats the short date
    private static boolean isStock(DatePicker control) {
        var converter = control.getConverter();
        var stock = new LocalDateStringConverter(FormatStyle.SHORT, null, control.getChronology());
        var date = LocalDate.of(2000, 1, 2);
        return converter instanceof LocalDateStringConverter && converter.toString(date).equals(stock.toString(date));
    }

    // The medium date of the system's pattern, with the digits and the lenient parser of the JDK's converter, which
    // keeps another chronology
    private static LocalDateStringConverter mediumConverter(Chronology chronology) {
        if (!(chronology instanceof IsoChronology)) {
            return new LocalDateStringConverter(FormatStyle.MEDIUM, null, chronology);
        }
        var pattern = TimePicker.pattern(FormatStyle.MEDIUM, null);
        var digits = DecimalStyle.of(Locale.getDefault(Locale.Category.FORMAT));
        return new LocalDateStringConverter(DateTimeFormatter.ofPattern(pattern).withDecimalStyle(digits),
                new DateTimeFormatterBuilder().parseLenient().appendPattern(pattern).toFormatter().withDecimalStyle(digits));
    }

    @Override
    public Node getPopupContent() {
        var picker = (DatePicker) getSkinnable();
        if (picker.getDayCellFactory() != null || !(picker.getChronology() instanceof IsoChronology)) {
            return super.getPopupContent();
        }
        if (calendar == null) {
            calendar = new CalendarView(null);
            calendar.setOnAction(event -> {
                picker.setValue(calendar.getValue());
                picker.hide();
            });
            // the popup hides on a click that nothing consumed, as on one beside it (JDK-8117556)
            calendar.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);
        }
        return calendar;
    }

    @Override
    public void show() {
        boolean own = getPopupContent() == calendar;
        if (own) {
            var value = getSkinnable().getValue();
            calendar.setValue(value);
            calendar.setDisplayedMonth(value == null ? YearMonth.now() : YearMonth.from(value));
            // as wide as it asks again, the menu in the scene caps it to its room
            calendar.setMinWidth(Region.USE_COMPUTED_SIZE);
            calendar.setPrefWidth(Region.USE_COMPUTED_SIZE);
            var root = MobileRoot.of(getSkinnable());
            if (root != null && compact) {
                showInScene(root);
                return;
            }
            if (root != null) {
                showDialog();
                return;
            }
            // back from the menu in the scene, a popup that showed before no longer has the calendar
            if (bridge != null && calendar.getParent() != bridge) {
                bridge.getChildren().setAll(calendar);
            }
        }
        // DatePickerSkin.show() clears the focus of its own calendar, so one stays built per picker, never seen
        super.getPopupContent();
        super.show();
        if (own && calendar.getScene() != null && calendar.getScene().getWindow() instanceof PopupWindow && calendar.getParent() instanceof Pane pane) {
            bridge = pane;
        }
    }

    @Override
    public void hide() {
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
        if (dialog != null) {
            dialog.close(null);
        }
        super.hide();
    }

    // With a MobileRoot above the field the calendar shows in the scene, in place of the stock popup's window, and
    // takes no focus there either. Below the field or above it, as its window.
    private void showInScene(MobileRoot root) {
        var control = getSkinnable();
        if (sceneMenu == null) {
            sceneMenu = new SceneMenu(control, false, control::hide);
        }
        if (!sceneMenu.isShowing()) {
            sceneMenu.show(root, calendar, false);
        }
    }

    // Compose's DatePickerDialog in DisplayMode.Picker on the date of the field, which a day only selects and OK takes
    private void showDialog() {
        var control = (DatePicker) getSkinnable();
        if (dialog == null) {
            dialog = new DatePickerDialog();
        }
        if (dialog.getParent() != null) {
            return;
        }
        dialog.setDisplayMode(DatePickerDialog.DisplayMode.PICKER);
        dialog.setValue(control.getValue());
        var owner = control.getScene() == null ? null : control.getScene().getFocusOwner();
        dialog.show(control, result -> {
            if (result == ButtonType.OK) {
                control.setValue(dialog.getValue());
            }
            control.hide();
        });
        // No keyboard shows over Material's date picker: where the field kept the focus, as while OK waits for a date,
        // its keyboard goes. After the touch that opened it, whose click on the field's button asks for the keyboard.
        if (owner != null) {
            Platform.runLater(() -> {
                if (dialog.getParent() != null && owner.getScene() != null && owner.getScene().getFocusOwner() == owner) {
                    MobileTheme.focusWithoutKeyboard(owner);
                }
            });
        }
    }

    private final StyleableObjectProperty<BoxWidth> width = BoxWidth.property(this, getSkinnable(), WIDTH);
    private final Text measure = new Text();
    // UIDatePicker's compact style, in the iOS theme
    private final boolean compact;
    // made not editable by this skin
    private final boolean madeReadOnly;
    // the converter that the skin replaced with the medium date, and the one it set
    private StringConverter<LocalDate> replaced;
    private StringConverter<LocalDate> mediumConverter;
    private CalendarView calendar;
    // the menu in the scene, once the calendar showed there
    private SceneMenu sceneMenu;
    // Material's dialog in the scene, once it showed
    private DatePickerDialog dialog;
    // the root of the stock popup, once the calendar showed in its window
    private Pane bridge;
    private boolean fieldStyled;

    // the property is the skin's, which only the current skin of a control has
    private static final CssMetaData<DatePicker, BoxWidth> WIDTH = BoxWidth.metaData(
            control -> control.getSkin() instanceof CalendarDatePickerSkin skin ? skin.width : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SkinBase.getClassCssMetaData());
        list.add(WIDTH);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
