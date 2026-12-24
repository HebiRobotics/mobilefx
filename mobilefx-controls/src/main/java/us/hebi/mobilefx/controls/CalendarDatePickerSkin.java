package us.hebi.mobilefx.controls;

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
import java.util.List;
import java.util.Locale;

/**
 * Skin for a DatePicker that shows a {@link CalendarView} instead of the stock calendar. A picked day closes the
 * calendar, the same as in the stock popup. Where the calendar shows depends on the theme:
 * <ul>
 * <li>iOS theme with a {@link MobileRoot} above the field: in the scene ({@link SceneMenu}). It is below the field if
 * it fits there, otherwise above it, or on the side with more room if it fits on neither.</li>
 * <li>Android theme with a MobileRoot above the field: in a {@link DatePickerDialog} like the phone picker in Compose.
 * The field takes the date on OK.</li>
 * <li>Without a MobileRoot: in the window of the stock popup</li>
 * </ul>
 * A DatePicker with a day cell factory or another chronology keeps the stock calendar in a window, because only the
 * stock calendar supports those. The calendar has no week numbers.
 * <p>
 * The field asks for the keyboard for dates ({@link InputTraits#setKeyboardType}), and in the Android theme the dialog
 * hides the keyboard ({@link SystemServices#setOnHideKeyboard}).
 * <p>
 * In the iOS theme the skin makes the DatePicker not editable, because the compact style of UIDatePicker takes no text.
 * A tap on the text opens the calendar. The text is the medium date of the system like in UIKit
 * ({@link SystemServices#setSystemDateTimePatterns}), unless the app set a converter. The DatePicker is editable again
 * after the skin is disposed, unless the app made it not editable.
 * <p>
 * -mobile-sizing-strategy sets the width of a DatePicker that is not editable ({@link SizingStrategy}), and SELECTED sizes it to the
 * text.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = DatePicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CalendarDatePickerSkin extends DatePickerSkin {

    public CalendarDatePickerSkin(DatePicker control) {
        super(control);
        InputTraits.setKeyboardType(control, InputTraits.KeyboardType.DATE);
        compact = MobileTheme.getPlatform().isIos();
        madeReadOnly = compact && control.isEditable();
        if (madeReadOnly) {
            control.setEditable(false);
        }
        // Text that can't be edited ignores touches, so a tap on it reaches the DatePicker, which opens the calendar.
        if (compact) {
            control.getEditor().mouseTransparentProperty().bind(control.editableProperty().not());
        }
        if (compact && hasStockConverter(control)) {
            replaced = control.getConverter();
            mediumConverter = createMediumDateConverter(control.getChronology());
            control.setConverter(mediumConverter);
            control.getEditor().setText(mediumConverter.toString(control.getValue()));
        }
        registerChangeListener(control.getEditor().textProperty(), obs -> control.requestLayout());
        // Both themes set this skin, so CSS keeps it when the platform changes, but the compact style is only set up in
        // the constructor. The popup has to close first, because the constructor of DatePickerSkin shows an open popup
        // before this constructor is done.
        registerChangeListener(MobileTheme.platformProperty(), obs -> {
            control.hide();
            control.setSkin(new CalendarDatePickerSkin(control));
        });
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // The stock width, but with the field as wide as the text instead of the columns. This is for the selected value of
    // a DatePicker that is not editable.
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double stock = super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        var control = (DatePicker) getSkinnable();
        if (control.isEditable() || width.get() != SizingStrategy.SELECTED) {
            return stock;
        }
        var editor = control.getEditor();
        var text = editor.getText();
        double textWidth = TextUtils.getWidth(editor.getFont(), text == null || text.isEmpty() ? editor.getPromptText() : text);
        // TextFieldSkin keeps half of the caret width, 1 px, on either side of the text
        double field = editor.snappedLeftInset() + Math.ceil(textWidth) + 2 + editor.snappedRightInset();
        return stock - getDisplayNode().prefWidth(height) + snapSizeX(field);
    }

    @Override
    public void dispose() {
        if (sceneMenu != null) {
            sceneMenu.close();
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
    private static boolean hasStockConverter(DatePicker control) {
        var converter = control.getConverter();
        var stock = new LocalDateStringConverter(FormatStyle.SHORT, null, control.getChronology());
        var date = LocalDate.of(2000, 1, 2);
        return converter instanceof LocalDateStringConverter && converter.toString(date).equals(stock.toString(date));
    }

    // The medium date in the pattern of the system, with the digits and the lenient parser of the JDK converter. Other
    // chronologies use the JDK converter directly.
    private static LocalDateStringConverter createMediumDateConverter(Chronology chronology) {
        if (!(chronology instanceof IsoChronology)) {
            return new LocalDateStringConverter(FormatStyle.MEDIUM, null, chronology);
        }
        var pattern = TimePicker.getDateTimePattern(FormatStyle.MEDIUM, null);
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
            // a click that nothing consumed hides the popup, the same as a click outside (JDK-8117556)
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
            // use the preferred width again. The menu in the scene limits the calendar to the available room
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
            // takes the calendar back from the menu in the scene, because a popup that was open before no longer has it
            if (bridge != null && calendar.getParent() != bridge) {
                bridge.getChildren().setAll(calendar);
            }
        }
        // DatePickerSkin.show() clears the focus of the stock calendar, so each picker creates one that is never
        // visible
        super.getPopupContent();
        super.show();
        if (own && calendar.getScene() != null && calendar.getScene().getWindow() instanceof PopupWindow && calendar.getParent() instanceof Pane pane) {
            bridge = pane;
        }
    }

    @Override
    public void hide() {
        if (sceneMenu != null) {
            sceneMenu.close();
        }
        if (dialog != null) {
            dialog.close(null);
        }
        super.hide();
    }

    // Shows the calendar in the scene instead of in the window of the stock popup. As in the stock popup, the calendar
    // does not take the focus and is below or above the field.
    private void showInScene(MobileRoot root) {
        var control = getSkinnable();
        if (sceneMenu == null) {
            sceneMenu = new SceneMenu(control, false, control::hide);
        }
        if (!sceneMenu.isShowing()) {
            sceneMenu.show(root, calendar, false);
        }
    }

    // Shows DatePickerDialog in the picker mode like in Compose, with the date of the field. A tap on a day only
    // selects it, and OK takes the date.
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
        // If the field kept the focus, such as while OK waits for a date, the keyboard is hidden, because the dialog
        // covers the field. This runs after the touch that opened the dialog, because the click on the button of the
        // field asks for the keyboard.
        if (owner != null) {
            Platform.runLater(() -> {
                if (dialog.getParent() != null && owner.getScene() != null && owner.getScene().getFocusOwner() == owner) {
                    MobileTheme.hideKeyboard(owner);
                }
            });
        }
    }

    private final StyleableObjectProperty<SizingStrategy> width = SizingStrategy.createProperty(this, getSkinnable(), WIDTH);
    // whether to use the compact style of UIDatePicker, which is the case in the iOS theme
    private final boolean compact;
    // whether this skin made the DatePicker not editable
    private final boolean madeReadOnly;
    // the previous converter, and the converter for the medium date that replaced it
    private StringConverter<LocalDate> replaced;
    private StringConverter<LocalDate> mediumConverter;
    private CalendarView calendar;
    // the menu in the scene, once the calendar showed there
    private SceneMenu sceneMenu;
    // Material's dialog in the scene, once it showed
    private DatePickerDialog dialog;
    // the root of the stock popup, once the calendar was open in the window
    private Pane bridge;

    // the property belongs to the skin, and only the current skin of a control has it
    private static final CssMetaData<DatePicker, SizingStrategy> WIDTH = SizingStrategy.createMetaData(
            control -> control.getSkin() instanceof CalendarDatePickerSkin skin ? skin.width : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(SkinBase.getClassCssMetaData(),
            WIDTH);

}
