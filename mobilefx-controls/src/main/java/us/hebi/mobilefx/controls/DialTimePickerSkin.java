package us.hebi.mobilefx.controls;

import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.SkinBase;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

/**
 * Skin of a {@link TimePicker} in the Android theme. It shows the time in a field ("field") with a clock icon at the
 * end. A tap on the field opens a {@link TimePickerDialog} with the clock dial, and OK sets the time. Without a
 * {@link MobileRoot} above the picker, a tap does nothing.
 * <p>
 * The time has the short format of the system if the picker uses the 12 or 24 hour clock of the locale. Otherwise it
 * has the format of the locale for the clock of the picker.
 * <p>
 * Compose has no field for a time, so this one looks like a read-only OutlinedTextField. Public for the stylesheet, not
 * API.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = TimePicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class DialTimePickerSkin extends SkinBase<TimePicker> {

    public DialTimePickerSkin(TimePicker control) {
        super(control);
        field.getStyleClass().add("field");
        text.getStyleClass().add("text");
        var between = new Region();
        HBox.setHgrow(between, Priority.ALWAYS);
        field.getChildren().setAll(text, between, Icons.SCHEDULE.create());
        field.setAlignment(Pos.CENTER_LEFT);
        field.setAccessibleRole(AccessibleRole.BUTTON);
        field.accessibleTextProperty().bind(text.textProperty());
        field.setFocusTraversable(true);
        field.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                event.consume();
                open();
            }
        });
        Gestures.install(field).onTap(this::open);
        getChildren().setAll(field);
        updateText();
        registerChangeListener(control.valueProperty(), obs -> updateText());
        registerChangeListener(control.use24HourProperty(), obs -> updateText());
    }

    @Override
    public void dispose() {
        if (dialog != null) {
            dialog.close(null);
        }
        super.dispose();
    }

    // no wider than the pref width, like the field of a DatePicker in a column
    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    private void updateText() {
        var control = getSkinnable();
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        var format = control.isUse24Hour() == TimePicker.is24HourLocale()
                ? DateTimeFormatter.ofPattern(TimePicker.getDateTimePattern(null, FormatStyle.SHORT), locale)
                : DateTimeFormatter.ofLocalizedPattern(control.isUse24Hour() ? "Hm" : "hm").withLocale(locale);
        text.setText(format.format(control.getValue() == null ? LocalTime.MIDNIGHT : control.getValue()));
    }

    // As TimePickerDialog in Compose with DisplayMode.Picker. It starts with the time and the clock of the picker, and
    // OK sets the time.
    private void open() {
        var control = getSkinnable();
        if (MobileRoot.of(control) == null) {
            return;
        }
        if (dialog == null) {
            dialog = new TimePickerDialog();
        }
        if (dialog.getParent() != null) {
            return;
        }
        dialog.setDisplayMode(TimePickerDialog.DisplayMode.PICKER);
        dialog.setUse24Hour(control.isUse24Hour());
        dialog.setMinuteStep(control.getMinuteStep());
        dialog.setValue(control.getValue());
        dialog.show(control, result -> {
            if (result == ButtonType.OK) {
                control.setValue(dialog.getValue());
            }
        });
    }

    // package-private for the tests
    // Compose's read-only OutlinedTextField with a trailing icon, which is a button for a screen reader
    final HBox field = new HBox() {
        @Override
        public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
            if (action == AccessibleAction.FIRE) {
                open();
            } else {
                super.executeAccessibleAction(action, parameters);
            }
        }
    };
    final Label text = new Label();
    // the dialog in the scene, once it showed
    TimePickerDialog dialog;

}
