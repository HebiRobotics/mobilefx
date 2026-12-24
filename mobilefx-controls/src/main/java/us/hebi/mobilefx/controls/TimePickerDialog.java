/*
 * Adapted in parts from Compose Material 3's TimePickerDialog, TimeInput and TimeInputTransformation in androidx
 * (compose/material3/.../TimePicker.kt and tokens/TimePickerTokens.kt),
 * Copyright 2023 The Android Open Source Project, licensed under the Apache License, Version 2.0,
 * http://www.apache.org/licenses/LICENSE-2.0
 */
package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.text.BreakIterator;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * TimePickerDialog as Compose Material 3's TimePickerDialog around its TimePicker on a phone. It is a
 * {@link SceneDialog} with these parts:
 * <ul>
 * <li>the title ("title")
 * <li>in picker mode, the hour and minute selectors ("hour", "minute") over a {@link ClockDial}
 * <li>in input mode, Compose's TimeInput with a text field each for the hour and the minute ("hour-field",
 * "minute-field")
 * <li>on a 12 hour clock, the AM/PM toggle ("period") beside them
 * <li>the button bottom left that switches the mode ("mode")
 * </ul>
 * On a screen wider than tall, the title, the selectors, and the toggle sit in a column ("side") beside the dial, as
 * in Compose's horizontal layout. After an hour the dial turns to the minutes. OK closes it with the time as
 * {@link #getValue}. Cancel, back, and a tap on the scrim close it without. The Android theme's TimePicker opens this
 * dialog ({@link DialTimePickerSkin}). iOS has no dial, so there this copies the Android idiom. The iOS theme's
 * TimePicker keeps the wheels.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class TimePickerDialog extends SceneDialog {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum DisplayMode {
        /**
         * The clock dial, Compose's default
         */
        PICKER,
        /**
         * A text field each for the hour and the minute
         */
        INPUT
    }

    /**
     * Now to the minute
     */
    public TimePickerDialog() {
        this(LocalTime.now().truncatedTo(ChronoUnit.MINUTES));
    }

    public TimePickerDialog(LocalTime value) {
        super(new ModePane());
        getStyleClass().add("time-picker-dialog");
        var locale = Locale.getDefault(Locale.Category.FORMAT);
        var periods = DateTimeFormatter.ofPattern("a", locale);
        // The capitals of the wheels' AM and PM (WheelTimePickerSkin). Compose's own words are uneven, such as "AM" and
        // "Nachmittags" in German.
        boolean english = "en".equals(locale.getLanguage());
        am.setText(english ? periods.format(LocalTime.MIDNIGHT).toUpperCase(locale) : periods.format(LocalTime.MIDNIGHT));
        pm.setText(english ? periods.format(LocalTime.NOON).toUpperCase(locale) : periods.format(LocalTime.NOON));

        title.getStyleClass().addAll("title", TextRole.CAPTION_1.getStyleClass());
        StackPane.setAlignment(title, Pos.TOP_LEFT);
        header.getChildren().setAll(title);
        header.getStyleClass().add("time-header");

        for (var selector : new ToggleButton[]{hour, minute}) {
            selector.getStyleClass().addAll("selector", TextRole.TIME.getStyleClass());
            selector.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        }
        hour.getStyleClass().add("hour");
        minute.getStyleClass().add("minute");
        hour.setOnAction(event -> setShowingMinutes(false));
        minute.setOnAction(event -> setShowingMinutes(true));
        for (var half : new ToggleButton[]{am, pm}) {
            half.getStyleClass().addAll("half", TextRole.LABEL_LARGE.getStyleClass());
            half.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
            half.setMaxWidth(Double.MAX_VALUE);
            half.setMaxHeight(Double.MAX_VALUE);
            VBox.setVgrow(half, Priority.ALWAYS);
            HBox.setHgrow(half, Priority.ALWAYS);
        }
        am.setOnAction(event -> setAfternoon(false));
        pm.setOnAction(event -> setAfternoon(true));
        for (var toggle : new Pane[]{period, periodRow}) {
            toggle.getStyleClass().add("period");
            toggle.setAccessibleText(Messages.get("time.period"));
        }
        display.getChildren().setAll(hour, separator(), minute);
        display.getStyleClass().add("display");
        clock.getChildren().setAll(display, dial);
        clock.getStyleClass().add("clock");
        column.getStyleClass().add("display-column");
        side.getStyleClass().add("side");
        landscape.getStyleClass().add("landscape");

        hourField.getStyleClass().addAll("hour-field", TextRole.TIME_INPUT.getStyleClass());
        minuteField.getStyleClass().addAll("minute-field", TextRole.TIME_INPUT.getStyleClass());
        hourField.setAccessibleText(Messages.get("time.hour-field"));
        minuteField.setAccessibleText(Messages.get("time.minute-field"));
        for (var field : new TextField[]{hourField, minuteField}) {
            field.getStyleClass().add("time-field");
            InputTraits.setKeyboardType(field, InputTraits.KeyboardType.NUMBER);
            field.setTextFormatter(new TextFormatter<String>(TimePickerDialog::filterTwoDigits));
        }
        hourField.textProperty().addListener((obs, old, text) -> onHourTyped(text, old));
        minuteField.textProperty().addListener((obs, old, text) -> typedMinute(text));
        hourField.focusedProperty().addListener((obs, old, focused) -> {
            if (focused) {
                dial.setShowingMinutes(false);
            }
        });
        minuteField.focusedProperty().addListener((obs, old, focused) -> {
            if (focused) {
                dial.setShowingMinutes(true);
            }
        });
        hourSupport.getStyleClass().addAll("supporting", TextRole.CAPTION_1.getStyleClass());
        minuteSupport.getStyleClass().addAll("supporting", TextRole.CAPTION_1.getStyleClass());
        var hourColumn = new VBox(hourField, hourSupport);
        var minuteColumn = new VBox(minuteField, minuteSupport);
        hourColumn.getStyleClass().add("field-column");
        minuteColumn.getStyleClass().add("field-column");
        input.getChildren().setAll(hourColumn, separator(), minuteColumn);
        input.getStyleClass().add("time-input");
        body.getStyleClass().add("time-body");

        mode.getStyleClass().add("mode");
        var pane = (ModePane) getDialogPane();
        pane.setMode(mode);
        pane.setHeader(header);
        pane.setContent(body);
        pane.getButtonTypes().addAll(new ButtonType(Messages.get("action.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE), ButtonType.OK);

        dial.hourProperty().addListener(obs -> updateValue());
        dial.minuteProperty().addListener(obs -> updateValue());
        dial.showingMinutesProperty().addListener(obs -> updateSelection());
        dial.use24HourProperty().bind(use24Hour);
        dial.minuteStepProperty().bind(minuteStep);
        use24Hour.addListener(obs -> update());
        this.value.addListener(obs -> update());
        // the screen's shape while it shows, which rotates before the pulse that lays it out
        sceneProperty().addListener((obs, previous, scene) -> {
            if (previous != null) {
                previous.widthProperty().removeListener(screenResized);
                previous.heightProperty().removeListener(screenResized);
            }
            if (scene != null) {
                scene.widthProperty().addListener(screenResized);
                scene.heightProperty().addListener(screenResized);
            }
        });
        setValue(value);
        updateMode();
    }

    /**
     * The picked time, never null. Setting null picks midnight.
     */
    public final ObjectProperty<LocalTime> valueProperty() {
        return value;
    }

    public final LocalTime getValue() {
        return value.get();
    }

    public final void setValue(LocalTime time) {
        value.set(time);
    }

    /**
     * The hours 0 to 23 on two rings without the AM/PM toggle, by default as {@link TimePicker#use24HourProperty}
     */
    public final BooleanProperty use24HourProperty() {
        return use24Hour;
    }

    public final boolean isUse24Hour() {
        return use24Hour.get();
    }

    public final void setUse24Hour(boolean value) {
        use24Hour.set(value);
    }

    /**
     * The minutes a drag on the dial steps by, as {@link TimePicker#minuteStepProperty}. A tap picks the nearest five
     * minutes in it. Typed minutes are taken as they are.
     */
    public final IntegerProperty minuteStepProperty() {
        return minuteStep;
    }

    public final int getMinuteStep() {
        return minuteStep.get();
    }

    public final void setMinuteStep(int value) {
        minuteStep.set(value);
    }

    /**
     * The dial or the text fields, switched by the button bottom left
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
     * Opens on the hours. In input mode the hour's text field gets the keyboard.
     *
     * @param onResult receives OK or the cancel button's type, null when another dialog replaced it
     *                 or it was shown from a page that has left
     */
    @Override
    public void show(Node from, Consumer<ButtonType> onResult) {
        dial.setShowingMinutes(false);
        super.show(from, onResult);
        // with its margins styled by the show. The pulse's CSS pass styles the parts it moved.
        if (arrange()) {
            update();
        }
        if (getDisplayMode() == DisplayMode.INPUT) {
            MobileTheme.showKeyboard(hourField);
        }
    }

    private void updateMode() {
        boolean picker = getDisplayMode() != DisplayMode.INPUT;
        title.setText(Messages.get(picker ? "time.title" : "time.input-title"));
        // the pane's title for a screen reader. The header node shows in its place.
        getDialogPane().setHeaderText(title.getText());
        mode.setIcon(picker ? Icons.KEYBOARD : Icons.SCHEDULE);
        mode.setAccessibleText(Messages.get(picker ? "time.to-input" : "time.to-clock"));
        if (picker) {
            boolean typing = hourField.isFocused() || minuteField.isFocused();
            arrange();
            // the keyboard goes with the field
            if (typing) {
                getDialogPane().requestFocus();
            }
        } else {
            hourError = false;
            minuteError = false;
            arrange();
            if (getParent() != null) {
                MobileTheme.showKeyboard(dial.isShowingMinutes() ? minuteField : hourField);
            }
        }
        update();
    }

    // Compose's TimePickerLayoutType.Horizontal on a screen wider than tall, in picker mode only, as
    // TimePickerCustomLayout has it. The title, the selectors, and the AM/PM toggle sit in a column beside the dial.
    // The dial is smaller on a lower screen (ClockFaceSizeModifier). It fills the root, so its shape is the scene's,
    // and the dial's room is the scene's height less its margins. Both sides are read each time, as a rotation sets
    // one after the other. True when the parts moved.
    private boolean arrange() {
        boolean picker = getDisplayMode() != DisplayMode.INPUT;
        var scene = getScene();
        horizontal = picker && scene != null && scene.getWidth() > scene.getHeight();
        double room = scene == null ? 0 : scene.getHeight() - snappedTopInset() - snappedBottomInset();
        pseudoClassStateChanged(HORIZONTAL, horizontal);
        pseudoClassStateChanged(MID_DIAL, horizontal && room < MAX_HEIGHT && room >= MID_HEIGHT);
        pseudoClassStateChanged(MIN_DIAL, horizontal && room < MID_HEIGHT);
        var shown = horizontal ? landscape : picker ? clock : input;
        if (body.getChildren().equals(List.of(shown))) {
            return false;
        }
        if (horizontal) {
            side.getChildren().setAll(title, column);
            column.getChildren().setAll(display);
            landscape.getChildren().setAll(side, dial);
        } else {
            header.getChildren().setAll(title);
            clock.getChildren().setAll(display, dial);
        }
        body.getChildren().setAll(shown);
        return true;
    }

    // The value on the selectors, the fields, the toggle, and the dial, as one of them changes it
    private void update() {
        var time = getValue() == null ? LocalTime.MIDNIGHT : getValue();
        syncing = true;
        dial.setHour(time.getHour());
        dial.setMinute(time.getMinute());
        syncing = false;
        boolean use24Hour = isUse24Hour();
        int shownHour = use24Hour ? time.getHour() : time.getHour() % 12 == 0 ? 12 : time.getHour() % 12;
        hour.setText(String.format("%02d", shownHour));
        minute.setText(String.format("%02d", time.getMinute()));
        hour.setAccessibleText(Messages.get("time.hour-selection") + ", "
                + Messages.format(use24Hour ? "time.hour-24h-suffix" : "time.hour-suffix", shownHour));
        minute.setAccessibleText(Messages.get("time.minute-selection") + ", " + Messages.format("time.minute-suffix", time.getMinute()));
        am.setSelected(time.getHour() < 12);
        pm.setSelected(time.getHour() >= 12);
        // at the end of the row, in the horizontal layout under the selectors with its halves side by side
        var toggle = horizontal ? periodRow : period;
        var row = getDisplayMode() == DisplayMode.INPUT ? input : horizontal ? column : display;
        for (var each : new Pane[]{period, periodRow}) {
            if ((use24Hour || each != toggle) && each.getParent() instanceof Pane parent) {
                parent.getChildren().remove(each);
            }
        }
        if (!use24Hour) {
            if (am.getParent() != toggle) {
                toggle.getChildren().setAll(am, pm);
            }
            if (toggle.getParent() != row) {
                row.getChildren().add(toggle);
            }
        }
        if (!typing) {
            syncing = true;
            if (!hourError) {
                hourField.setText(String.format("%02d", shownHour));
            }
            if (!minuteError) {
                minuteField.setText(String.format("%02d", time.getMinute()));
            }
            syncing = false;
        }
        hourSupport.setText(Messages.get(!hourError ? "time.hour" : use24Hour ? "time.hour-error-24h" : "time.hour-error"));
        minuteSupport.setText(Messages.get(minuteError ? "time.minute-error" : "time.minute"));
        hourSupport.getParent().pseudoClassStateChanged(ERROR, hourError);
        minuteSupport.getParent().pseudoClassStateChanged(ERROR, minuteError);
        updateSelection();
    }

    // a tap on the selected button would deselect it
    private void setShowingMinutes(boolean minutes) {
        dial.setShowingMinutes(minutes);
        updateSelection();
    }

    private void updateSelection() {
        hour.setSelected(!dial.isShowingMinutes());
        minute.setSelected(dial.isShowingMinutes());
    }

    private void updateValue() {
        if (!syncing) {
            setValue(LocalTime.of(dial.getHour(), dial.getMinute()));
        }
    }

    // Compose's PeriodToggleImpl: the other half of the day, in input mode only for a valid hour
    private void setAfternoon(boolean afternoon) {
        var time = getValue();
        if (!(getDisplayMode() == DisplayMode.INPUT && hourError) && time.getHour() >= 12 != afternoon) {
            setValue(time.plusHours(12));
        }
        update();
    }

    // As TimeInputTransformation in Compose for the hour. An empty field counts as the first hour of the half day, or
    // as 0 on a 24 hour clock. A valid hour sets the value, and any other hour shows an error. The focus moves on to
    // the minutes after two digits, or after a 2 to 9 on a 12 hour clock.
    private void onHourTyped(String text, String old) {
        if (syncing || typing) {
            return;
        }
        var time = getValue();
        boolean afternoon = time.getHour() >= 12;
        int hour;
        if (text.isEmpty()) {
            hour = afternoon && !isUse24Hour() ? 12 : 0;
        } else {
            int typed = Integer.parseInt(text);
            if (isUse24Hour()) {
                hour = typed <= 23 ? typed : -1;
            } else if (typed < 1 || typed > 12) {
                hour = -1;
            } else {
                hour = (typed == 12 ? 0 : typed) + (afternoon ? 12 : 0);
            }
        }
        hourError = hour < 0;
        typing = true;
        if (!hourError) {
            setValue(time.withHour(hour));
        }
        update();
        typing = false;
        boolean inserted = text.length() > (old == null ? 0 : old.length()) || text.length() == 1 && !text.equals(old);
        if (!hourError && !text.isEmpty() && (text.length() == 2 || inserted && !isUse24Hour() && Integer.parseInt(text) >= 2)) {
            MobileTheme.showKeyboard(minuteField);
        }
    }

    private void typedMinute(String text) {
        if (syncing || typing) {
            return;
        }
        int typed = text.isEmpty() ? 0 : Integer.parseInt(text);
        minuteError = typed > 59;
        typing = true;
        if (!minuteError) {
            setValue(getValue().withMinute(typed));
        }
        update();
        typing = false;
    }

    // Digits only, at most two, and a digit typed into a full field replaces it
    private static TextFormatter.Change filterTwoDigits(TextFormatter.Change change) {
        String text = change.getControlNewText();
        if (!text.chars().allMatch(Character::isDigit)) {
            return null;
        }
        if (text.length() == 3 && change.getControlText().length() == 2 && change.getText().length() == 1) {
            change.setRange(0, 2);
            change.setCaretPosition(1);
            change.setAnchor(1);
            return change;
        }
        return text.length() <= 2 ? change : null;
    }

    private static Label separator() {
        var separator = new Label(":");
        separator.getStyleClass().addAll("separator", TextRole.TIME.getStyleClass());
        return separator;
    }

    // The DialogPane with the mode's button at the start of the buttons' row, as Compose's dialog puts it there
    private static class ModePane extends DialogPane {

        void setMode(Node mode) {
            this.mode = mode;
            getChildren().add(mode);
        }

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            var bar = lookup(".button-bar");
            if (mode == null || bar == null) {
                return;
            }
            // the 48 dp target around the icon
            double width = Math.max(mode.minWidth(-1), mode.prefWidth(-1));
            double height = Math.max(mode.minHeight(-1), mode.prefHeight(-1));
            var bounds = bar.getBoundsInParent();
            mode.resizeRelocate(snapPositionX(bounds.getMinX() + ((Region) bar).snappedLeftInset()),
                    snapPositionY(bounds.getMinY() + (bounds.getHeight() - height) / 2), width, height);
        }

        private Node mode;

    }

    // A half of the AM/PM toggle with a single line of text, as PeriodToggleAutoSize in Compose. A label that does not
    // fit shrinks in steps of 1 sp down to 6 sp. If it is still too wide, only the start of the text shows, like the
    // first line in Compose. This is as many words as fit, or as many graphemes if the first word does not fit. The
    // label is a Text graphic, because the skin never clips or shortens a graphic.
    private static class PeriodButton extends ToggleButton {

        PeriodButton() {
            label.textProperty().bind(textProperty());
            label.fontProperty().bind(fontProperty());
            label.fillProperty().bind(textFillProperty());
            setGraphic(label);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setMinWidth(0);
        }

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            double room = getWidth() - snappedLeftInset() - snappedRightInset();
            double width = label.getLayoutBounds().getWidth();
            double size = getFont().getSize();
            double sp = MobileTheme.getFontScale();
            double fitted = size;
            while (width * fitted / size > room && fitted - sp >= MIN_SP * sp) {
                fitted -= sp;
            }
            double scale = fitted / size;
            label.setScaleX(scale);
            label.setScaleY(scale);
            if (width * scale <= room) {
                label.setClip(null);
                label.setTranslateX(0);
                return;
            }
            var bounds = label.getLayoutBounds();
            // the side of the first character, the right for a right-to-left script
            boolean fromRight = caretX(0) > bounds.getCenterX();
            double edge = fromRight ? bounds.getMaxX() - room / scale : bounds.getMinX() + room / scale;
            int end = lineEnd(label.getText(), label.hitTest(new Point2D(edge, bounds.getCenterY())).getCharIndex());
            double cut = caretX(end);
            clip.setX(fromRight ? cut : bounds.getMinX());
            clip.setY(bounds.getMinY());
            clip.setWidth(fromRight ? bounds.getMaxX() - cut : cut - bounds.getMinX());
            clip.setHeight(bounds.getHeight());
            label.setClip(clip);
            double shift = (width * scale - room) / 2;
            label.setTranslateX(fromRight ? -shift : shift);
        }

        private double caretX(int index) {
            return ((MoveTo) label.caretShape(index, true)[0]).getX();
        }

        // The end of the first line, where the character at limit no longer fits. That is after the last word that
        // fits, or in the first word after its last whole grapheme.
        private static int lineEnd(String text, int limit) {
            var lines = BreakIterator.getLineInstance();
            lines.setText(text);
            int word = lines.isBoundary(limit) ? limit : lines.preceding(limit);
            if (word > 0) {
                return word;
            }
            var graphemes = BreakIterator.getCharacterInstance();
            graphemes.setText(text);
            return graphemes.isBoundary(limit) ? limit : graphemes.preceding(limit);
        }

        private final Text label = new Text();
        private final Rectangle clip = new Rectangle();
        private static final double MIN_SP = 6;

    }

    private final Label title = new Label();
    // package-private for the tests
    final ToggleButton hour = new ToggleButton();
    final ToggleButton minute = new ToggleButton();
    final ToggleButton am = new PeriodButton();
    final ToggleButton pm = new PeriodButton();
    final VBox period = new VBox(am, pm);
    final HBox periodRow = new HBox();
    final ClockDial dial = new ClockDial();
    final TextField hourField = new TextField();
    final TextField minuteField = new TextField();
    final IconButton mode = new IconButton(Icons.KEYBOARD, () -> setDisplayMode(
            getDisplayMode() == DisplayMode.INPUT ? DisplayMode.PICKER : DisplayMode.INPUT));
    private final Label hourSupport = new Label();
    private final Label minuteSupport = new Label();
    private final VBox header = new VBox();
    private final HBox display = new HBox();
    private final VBox clock = new VBox();
    // the horizontal layout's selectors over the toggle, under the title beside the dial
    private final VBox column = new VBox();
    private final StackPane side = new StackPane();
    private final HBox landscape = new HBox();
    private final HBox input = new HBox();
    private final StackPane body = new StackPane();
    private boolean horizontal;
    private final ChangeListener<Number> screenResized = (obs, old, size) -> {
        if (arrange()) {
            update();
        }
    };
    private boolean syncing;
    // the fields keep what was typed while it sets the value
    private boolean typing;
    private boolean hourError;
    private boolean minuteError;
    private final ObjectProperty<LocalTime> value = new SimpleObjectProperty<>(this, "value") {
        @Override
        public void set(LocalTime time) {
            super.set(time == null ? LocalTime.MIDNIGHT : time.truncatedTo(ChronoUnit.MINUTES));
        }
    };
    private final BooleanProperty use24Hour = new SimpleBooleanProperty(this, "use24Hour", TimePicker.is24HourLocale());
    private final IntegerProperty minuteStep = new SimpleIntegerProperty(this, "minuteStep", 1);
    private final ObjectProperty<DisplayMode> displayMode = new ObjectPropertyBase<>(DisplayMode.PICKER) {
        @Override
        protected void invalidated() {
            updateMode();
        }

        @Override
        public Object getBean() {
            return TimePickerDialog.this;
        }

        @Override
        public String getName() {
            return "displayMode";
        }
    };

    private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");
    private static final PseudoClass HORIZONTAL = PseudoClass.getPseudoClass("horizontal");
    // ClockDialMidContainerSize and ClockDialMinContainerSize below Compose's TimePickerMaxHeight and MidHeight
    private static final PseudoClass MID_DIAL = PseudoClass.getPseudoClass("mid-dial");
    private static final PseudoClass MIN_DIAL = PseudoClass.getPseudoClass("min-dial");
    private static final double MAX_HEIGHT = 384;
    private static final double MID_HEIGHT = 330;

}
