package us.hebi.mobilefx.controls;

import javafx.animation.AnimationTimer;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.SpinnerSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.util.Duration;
import javafx.util.StringConverter;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Spinner as UIStepper beside its value on iOS. Android has no stepper, so there it copies Compose's
 * OutlinedTextField with Remove and Add trailing IconButtons. The value sits at the start, and the decrement and
 * increment buttons sit side by side at the end, sized by the theme. The value is as wide as the widest formatted
 * bound of a numeric value factory, with its digits measured as zeros of its font, as JavaFX has no monospaced
 * digits. The keys work as in SpinnerSkin. On iOS a button steps like UIStepper's, when a tap lifts and for a held
 * finger with UIStepper's delays. On Android it steps as in SpinnerSkin, at the press and then with the spinner's
 * own delays. A finger on a button leaves the focus where it is, so the keyboard of an editable spinner stays down.
 * For the value factories with a known range, a button is disabled and has :at-bound while the value sits at its
 * bound and does not wrap around. The spinner gets :editable while its value can be typed. It asks for the keys of
 * a number ({@link InputTraits#setKeyboard}), and its editor takes only those characters unless the app gave it a
 * formatter. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Spinner.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class StepperSkin<T> extends SpinnerSkin<T> {

    public StepperSkin(Spinner<T> control) {
        super(control);
        increment = Skins.part(this, "increment-arrow-button");
        decrement = Skins.part(this, "decrement-arrow-button");
        buttons.getStyleClass().add("arrow-buttons");
        buttons.setMouseTransparent(true);
        getChildren().addFirst(buttons);
        numbers = new NumberFilter<>(control);
        // in place of SpinnerSkin's, which focus the spinner at the press
        increment.setOnMousePressed(event -> pressed(event, true));
        decrement.setOnMousePressed(event -> pressed(event, false));
        increment.setOnMouseReleased(event -> released(event, increment));
        decrement.setOnMouseReleased(event -> released(event, decrement));
        registerChangeListener(control.sceneProperty(), obs -> stopHold());
        control.pseudoClassStateChanged(EDITABLE, control.isEditable());
        registerChangeListener(control.editableProperty(), obs -> control.pseudoClassStateChanged(EDITABLE, control.isEditable()));
        watch(control.getValueFactory());
        updateBounds();
        updateKeys();
        registerChangeListener(control.valueProperty(), obs -> updateBounds());
        registerChangeListener(control.valueFactoryProperty(), obs -> {
            watch(control.getValueFactory());
            updateBounds();
            updateKeys();
            control.requestLayout();
        });
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        stopHold();
        getSkinnable().pseudoClassStateChanged(EDITABLE, false);
        watch(null);
        numbers.dispose();
        increment.setDisable(false);
        decrement.setDisable(false);
        increment.pseudoClassStateChanged(AT_BOUND, false);
        decrement.pseudoClassStateChanged(AT_BOUND, false);
        getChildren().remove(buttons);
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + editorWidth() + gap.get() + Skins.width(decrement) + Skins.width(increment) + rightInset;
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        var editor = getSkinnable().getEditor();
        measure.setFont(editor.getFont());
        // room for two digits of the value, as with a UILabel beside a UIStepper
        double value = Math.min(editorWidth(), fieldWidth(editor, width("00")));
        return leftInset + value + gap.get() + Skins.width(decrement) + Skins.width(increment) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double buttons = Math.max(Skins.height(decrement), Skins.height(increment));
        return topInset + Math.max(getSkinnable().getEditor().prefHeight(-1), buttons) + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double decrementWidth = snapSizeX(Skins.width(decrement));
        double incrementWidth = snapSizeX(Skins.width(increment));
        double buttonHeight = snapSizeY(Math.max(Skins.height(decrement), Skins.height(increment)));
        double buttonY = snapPositionY(y + (height - buttonHeight) / 2);
        double buttonsX = x + width - decrementWidth - incrementWidth;
        getSkinnable().getEditor().resizeRelocate(x, y, Math.max(0, buttonsX - gap.get() - x), height);
        buttons.resizeRelocate(snapPositionX(buttonsX), buttonY, decrementWidth + incrementWidth, buttonHeight);
        decrement.resizeRelocate(snapPositionX(buttonsX), buttonY, decrementWidth, buttonHeight);
        increment.resizeRelocate(snapPositionX(buttonsX + decrementWidth), buttonY, incrementWidth, buttonHeight);
    }

    // The widest formatted bound of a numeric factory with its digits as "0". TextField's columns of 'W' for other
    // values and for an editor whose size the app set.
    private double editorWidth() {
        var editor = getSkinnable().getEditor();
        List<String> bounds = bounds(getSkinnable().getValueFactory());
        if (bounds.isEmpty() || editor.getPrefColumnCount() != TextField.DEFAULT_PREF_COLUMN_COUNT
                || editor.getPrefWidth() != Region.USE_COMPUTED_SIZE) {
            return editor.prefWidth(-1);
        }
        measure.setFont(editor.getFont());
        double width = width("00");
        for (String bound : bounds) {
            width = Math.max(width, width(bound));
        }
        return fieldWidth(editor, width);
    }

    // TextFieldSkin keeps 1 px, half the caret width, beside the text on either side
    private double fieldWidth(TextField editor, double textWidth) {
        return snapSizeX(editor.snappedLeftInset() + Math.ceil(textWidth) + 2 + editor.snappedRightInset());
    }

    // a text's advance with every digit as wide as "0", as JavaFX has no monospaced digits
    private double width(String text) {
        measure.setText(text.replaceAll("\\d", "0"));
        return measure.getLayoutBounds().getWidth();
    }

    // the formatted values at the bounds with their minus signs and suffixes, none for other factories
    private static List<String> bounds(SpinnerValueFactory<?> factory) {
        return switch (factory) {
            case SpinnerValueFactory.IntegerSpinnerValueFactory integers ->
                    texts(integers.getConverter(), integers.getMin(), integers.getMax());
            // the steps beside the bounds for their fraction, 9.5 of 0 to 10 by 0.5
            case SpinnerValueFactory.DoubleSpinnerValueFactory doubles -> texts(doubles.getConverter(),
                    doubles.getMin(), doubles.getMax(),
                    doubles.getMin() + doubles.getAmountToStepBy(), doubles.getMax() - doubles.getAmountToStepBy());
            case null, default -> List.of();
        };
    }

    @SafeVarargs
    private static <T> List<String> texts(StringConverter<T> converter, T... bounds) {
        var texts = new ArrayList<String>();
        for (T bound : bounds) {
            String text = converter == null ? String.valueOf(bound) : converter.toString(bound);
            if (text != null && !text.isEmpty()) {
                texts.add(text);
            }
        }
        return texts;
    }

    private void pressed(MouseEvent event, boolean up) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        // A mouse's click focuses the spinner as in SpinnerSkin. A finger leaves the focus to a tap on the value.
        if (!event.isSynthesized()) {
            getSkinnable().requestFocus();
        }
        incrementing = up;
        holding = true;
        repeats = 0;
        pressNanos = nanoTime.getAsLong();
        if (isMaterial()) {
            step();
            dueNanos = nanos(getSkinnable().getInitialDelay());
        } else {
            dueNanos = nanos(Motion.STEPPER_HOLD);
        }
        hold.start();
    }

    // every pulse while a button is held, one step at most
    void held() {
        if (!holding || nanoTime.getAsLong() - pressNanos < dueNanos) {
            return;
        }
        repeats++;
        dueNanos += nanos(isMaterial() ? getSkinnable().getRepeatDelay()
                : repeats <= Motion.STEPPER_REPEATS ? Motion.STEPPER_REPEAT : Motion.STEPPER_REPEAT_FAST);
        step();
    }

    private void released(MouseEvent event, Region button) {
        if (!holding || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        stopHold();
        // UIStepper's tap steps when the finger lifts on the button
        if (!isMaterial() && repeats == 0 && button.getBoundsInLocal().contains(event.getX(), event.getY())) {
            step();
        }
    }

    private void stopHold() {
        holding = false;
        hold.stop();
    }

    private void step() {
        var spinner = getSkinnable();
        if (spinner.getValueFactory() == null) {
            return;
        }
        if (incrementing) {
            spinner.increment();
        } else {
            spinner.decrement();
        }
    }

    private boolean isMaterial() {
        return motion.get() == Motion.Scheme.ANDROID;
    }

    private static long nanos(Duration duration) {
        return (long) (duration.toMillis() * 1E6);
    }

    private void updateBounds() {
        var factory = getSkinnable().getValueFactory();
        boolean bounded = factory != null && !factory.isWrapAround();
        boolean atMin = bounded && isAtBound(factory, true);
        boolean atMax = bounded && isAtBound(factory, false);
        decrement.setDisable(atMin);
        increment.setDisable(atMax);
        decrement.pseudoClassStateChanged(AT_BOUND, atMin);
        increment.pseudoClassStateChanged(AT_BOUND, atMax);
    }

    // the keys read by the factory's own converter and no other characters. A list's items are text.
    private void updateKeys() {
        InputTraits.setKeyboard(getSkinnable(), switch (getSkinnable().getValueFactory()) {
            case SpinnerValueFactory.IntegerSpinnerValueFactory integers ->
                    integers.getMin() < 0 ? InputTraits.Keys.SIGNED_DECIMAL : InputTraits.Keys.NUMBER;
            case SpinnerValueFactory.DoubleSpinnerValueFactory doubles ->
                    doubles.getMin() < 0 ? InputTraits.Keys.SIGNED_DECIMAL : InputTraits.Keys.DECIMAL;
            case null, default -> null;
        });
        numbers.update();
    }

    // the range and the wrap around, which change without a change of the value
    private void watch(SpinnerValueFactory<T> factory) {
        rangeOf(watched).forEach(property -> property.removeListener(onRangeChanged));
        watched = factory;
        rangeOf(factory).forEach(property -> property.addListener(onRangeChanged));
    }

    private static List<Observable> rangeOf(SpinnerValueFactory<?> factory) {
        return switch (factory) {
            case null -> List.of();
            case SpinnerValueFactory.IntegerSpinnerValueFactory integers ->
                    List.of(integers.wrapAroundProperty(), integers.minProperty(), integers.maxProperty());
            case SpinnerValueFactory.DoubleSpinnerValueFactory doubles ->
                    List.of(doubles.wrapAroundProperty(), doubles.minProperty(), doubles.maxProperty());
            default -> List.of(factory.wrapAroundProperty());
        };
    }

    // other factories have no range to compare with
    private static boolean isAtBound(SpinnerValueFactory<?> factory, boolean min) {
        Object value = factory.getValue();
        return switch (factory) {
            case SpinnerValueFactory.IntegerSpinnerValueFactory integers when value instanceof Integer number ->
                    min ? number <= integers.getMin() : number >= integers.getMax();
            case SpinnerValueFactory.DoubleSpinnerValueFactory doubles when value instanceof Double number ->
                    min ? number <= doubles.getMin() : number >= doubles.getMax();
            case SpinnerValueFactory.ListSpinnerValueFactory<?> list when list.getItems() != null -> {
                int index = list.getItems().indexOf(value);
                yield index >= 0 && (min ? index == 0 : index == list.getItems().size() - 1);
            }
            default -> false;
        };
    }

    private final Region increment;
    private final Region decrement;
    // under both buttons, where the theme fills them as one
    private final Region buttons = new Region();
    private final NumberFilter<T> numbers;
    private final InvalidationListener onRangeChanged = obs -> {
        updateBounds();
        updateKeys();
        getSkinnable().requestLayout();
    };
    private SpinnerValueFactory<T> watched;
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    // [px] between the value and the decrement button, where the value is outside the buttons' box
    private final StyleableDoubleProperty gap = new SimpleStyleableDoubleProperty(GAP, this, "valueGap", 0.0) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    private final Text measure = new Text();
    private final AnimationTimer hold = new AnimationTimer() {
        @Override
        public void handle(long now) {
            held();
        }
    };
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    private boolean holding;
    private boolean incrementing;
    // [ns] the press on the clock, and from the press to the next step
    private long pressNanos;
    private long dueNanos;
    // steps of the hold after the press
    private int repeats;

    private static final PseudoClass EDITABLE = PseudoClass.getPseudoClass("editable");
    private static final PseudoClass AT_BOUND = PseudoClass.getPseudoClass("at-bound");
    private static final CssMetaData<Spinner<?>, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof StepperSkin<?> skin ? skin.motion : null);
    private static final CssMetaData<Spinner<?>, Number> GAP = Css.size("-mobile-value-gap", 0.0,
            control -> control.getSkin() instanceof StepperSkin<?> skin ? skin.gap : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(SpinnerSkin.getClassCssMetaData(),
            MOTION, GAP);

}
