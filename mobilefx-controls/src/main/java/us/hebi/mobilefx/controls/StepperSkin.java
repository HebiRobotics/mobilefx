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
import javafx.util.Duration;
import javafx.util.StringConverter;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Shows a Spinner as a value with two buttons next to each other. On iOS it looks like a UIStepper next to the value.
 * Android has no stepper, so there it looks like an OutlinedTextField in Compose with two IconButtons (Remove and Add)
 * at the end.
 * <p>
 * The value is at the start, and the decrement and increment buttons are at the end. The theme sets the size of the
 * buttons. With a numeric value factory, the value is as wide as the widest formatted bound. JavaFX has no monospaced
 * digits, so each digit is measured as a zero.
 * <p>
 * The keys work the same way as in SpinnerSkin. The buttons work like on the platform:
 * <ul>
 * <li>iOS: a tap steps when the finger lifts, and holding a button repeats the step with the delays of UIStepper</li>
 * <li>Android: a press steps immediately, and holding a button repeats the step with the delays of the spinner, as in
 * SpinnerSkin</li>
 * </ul>
 * A touch on a button does not move the focus, so it does not open the keyboard of an editable spinner. If the value
 * factory has a known range and does not wrap around, the button at the bound is disabled and has the pseudo-class
 * :at-bound.
 * <p>
 * The spinner has the pseudo-class :editable while the value can be typed. For numbers it asks for a number keyboard
 * ({@link InputTraits#setKeyboardType}), and the editor only accepts the characters of a number unless the app has set a
 * formatter.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Spinner.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class StepperSkin<T> extends SpinnerSkin<T> {

    public StepperSkin(Spinner<T> control) {
        super(control);
        increment = Skins.findPart(this, "increment-arrow-button");
        decrement = Skins.findPart(this, "decrement-arrow-button");
        buttons.getStyleClass().add("arrow-buttons");
        buttons.setMouseTransparent(true);
        getChildren().addFirst(buttons);
        numbers = new NumberFilter<>(control);
        // replaces the handlers of SpinnerSkin, which focus the spinner at the press
        increment.setOnMousePressed(event -> onMousePressed(event, true));
        decrement.setOnMousePressed(event -> onMousePressed(event, false));
        increment.setOnMouseReleased(event -> onMouseReleased(event, increment));
        decrement.setOnMouseReleased(event -> onMouseReleased(event, decrement));
        registerChangeListener(control.sceneProperty(), obs -> stopHold());
        control.pseudoClassStateChanged(EDITABLE, control.isEditable());
        registerChangeListener(control.editableProperty(), obs -> control.pseudoClassStateChanged(EDITABLE, control.isEditable()));
        setObservedFactory(control.getValueFactory());
        updateBounds();
        updateKeys();
        registerChangeListener(control.valueProperty(), obs -> updateBounds());
        registerChangeListener(control.valueFactoryProperty(), obs -> {
            setObservedFactory(control.getValueFactory());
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
        setObservedFactory(null);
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
        return leftInset + computeEditorWidth() + gap.get() + Skins.computeWidth(decrement) + Skins.computeWidth(increment) + rightInset;
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        var editor = getSkinnable().getEditor();
        // room for two digits of the value, as with a UILabel beside a UIStepper
        double value = Math.min(computeEditorWidth(), computeFieldWidth(editor, measureWidth("00")));
        return leftInset + value + gap.get() + Skins.computeWidth(decrement) + Skins.computeWidth(increment) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double buttons = Math.max(Skins.computeHeight(decrement), Skins.computeHeight(increment));
        return topInset + Math.max(getSkinnable().getEditor().prefHeight(-1), buttons) + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double decrementWidth = snapSizeX(Skins.computeWidth(decrement));
        double incrementWidth = snapSizeX(Skins.computeWidth(increment));
        double buttonHeight = snapSizeY(Math.max(Skins.computeHeight(decrement), Skins.computeHeight(increment)));
        double buttonY = snapPositionY(y + (height - buttonHeight) / 2);
        double buttonsX = x + width - decrementWidth - incrementWidth;
        getSkinnable().getEditor().resizeRelocate(x, y, Math.max(0, buttonsX - gap.get() - x), height);
        buttons.resizeRelocate(snapPositionX(buttonsX), buttonY, decrementWidth + incrementWidth, buttonHeight);
        decrement.resizeRelocate(snapPositionX(buttonsX), buttonY, decrementWidth, buttonHeight);
        increment.resizeRelocate(snapPositionX(buttonsX + decrementWidth), buttonY, incrementWidth, buttonHeight);
    }

    // The widest formatted bound of a numeric factory with all digits as "0". For other values, and for an editor with
    // a size set by the app, the pref width of the TextField, which counts columns of 'W'.
    private double computeEditorWidth() {
        var editor = getSkinnable().getEditor();
        List<String> bounds = formatBounds(getSkinnable().getValueFactory());
        if (bounds.isEmpty() || editor.getPrefColumnCount() != TextField.DEFAULT_PREF_COLUMN_COUNT
                || editor.getPrefWidth() != Region.USE_COMPUTED_SIZE) {
            return editor.prefWidth(-1);
        }
        double width = measureWidth("00");
        for (String bound : bounds) {
            width = Math.max(width, measureWidth(bound));
        }
        return computeFieldWidth(editor, width);
    }

    // TextFieldSkin keeps 1 px, half the caret width, beside the text on either side
    private double computeFieldWidth(TextField editor, double textWidth) {
        return snapSizeX(editor.snappedLeftInset() + Math.ceil(textWidth) + 2 + editor.snappedRightInset());
    }

    // the advance of a text with every digit as wide as "0", since JavaFX has no monospaced digits
    private double measureWidth(String text) {
        return TextUtils.getWidth(getSkinnable().getEditor().getFont(), text.replaceAll("\\d", "0"));
    }

    // the formatted values at the bounds with their minus signs and suffixes, none for other factories
    private static List<String> formatBounds(SpinnerValueFactory<?> factory) {
        return switch (factory) {
            case SpinnerValueFactory.IntegerSpinnerValueFactory integers ->
                    formatBounds(integers.getConverter(), integers.getMin(), integers.getMax());
            // also the values one step inside of the bounds because they can have more decimals, e.g., 9.5 for 0 to 10
            // by 0.5
            case SpinnerValueFactory.DoubleSpinnerValueFactory doubles -> formatBounds(doubles.getConverter(),
                    doubles.getMin(), doubles.getMax(),
                    doubles.getMin() + doubles.getAmountToStepBy(), doubles.getMax() - doubles.getAmountToStepBy());
            case null, default -> List.of();
        };
    }

    @SafeVarargs
    private static <T> List<String> formatBounds(StringConverter<T> converter, T... bounds) {
        var texts = new ArrayList<String>();
        for (T bound : bounds) {
            String text = converter == null ? String.valueOf(bound) : converter.toString(bound);
            if (text != null && !text.isEmpty()) {
                texts.add(text);
            }
        }
        return texts;
    }

    private void onMousePressed(MouseEvent event, boolean up) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        // A mouse click focuses the spinner as in SpinnerSkin. With a finger, only a tap on the value does.
        if (!event.isSynthesized()) {
            getSkinnable().requestFocus();
        }
        incrementing = up;
        holding = true;
        repeats = 0;
        pressNanos = nanoTime.getAsLong();
        if (isMaterial()) {
            step();
            dueNanos = toNanos(getSkinnable().getInitialDelay());
        } else {
            dueNanos = toNanos(Motion.STEPPER_HOLD);
        }
        hold.start();
    }

    // every pulse while a button is held, one step at most
    void stepIfDue() {
        if (!holding || nanoTime.getAsLong() - pressNanos < dueNanos) {
            return;
        }
        repeats++;
        dueNanos += toNanos(isMaterial() ? getSkinnable().getRepeatDelay()
                : repeats <= Motion.STEPPER_REPEATS ? Motion.STEPPER_REPEAT : Motion.STEPPER_REPEAT_FAST);
        step();
    }

    private void onMouseReleased(MouseEvent event, Region button) {
        if (!holding || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        stopHold();
        // a tap on UIStepper steps when the finger lifts on the button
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
        return motion.get().isAndroid();
    }

    private static long toNanos(Duration duration) {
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

    // Only the keys that the converter of the factory can read. The items of a list are text.
    private void updateKeys() {
        InputTraits.setKeyboardType(getSkinnable(), switch (getSkinnable().getValueFactory()) {
            case SpinnerValueFactory.IntegerSpinnerValueFactory integers ->
                    integers.getMin() < 0 ? InputTraits.KeyboardType.SIGNED_DECIMAL : InputTraits.KeyboardType.NUMBER;
            case SpinnerValueFactory.DoubleSpinnerValueFactory doubles ->
                    doubles.getMin() < 0 ? InputTraits.KeyboardType.SIGNED_DECIMAL : InputTraits.KeyboardType.DECIMAL;
            case null, default -> null;
        });
        numbers.update();
    }

    // the range and the wrap around, which can change while the value stays the same
    private void setObservedFactory(SpinnerValueFactory<T> factory) {
        getRangeProperties(watched).forEach(property -> property.removeListener(onRangeChanged));
        watched = factory;
        getRangeProperties(factory).forEach(property -> property.addListener(onRangeChanged));
    }

    private static List<Observable> getRangeProperties(SpinnerValueFactory<?> factory) {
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
    // a region under both buttons, so the theme can fill them as one
    private final Region buttons = new Region();
    private final NumberFilter<T> numbers;
    private final InvalidationListener onRangeChanged = obs -> {
        updateBounds();
        updateKeys();
        getSkinnable().requestLayout();
    };
    private SpinnerValueFactory<T> watched;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    // [px] between the value and the decrement button, for a theme that shows the value outside of the box of the
    // buttons
    private final StyleableDoubleProperty gap = new SimpleStyleableDoubleProperty(GAP, this, "valueGap", 0.0) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    private final AnimationTimer hold = new AnimationTimer() {
        @Override
        public void handle(long now) {
            stepIfDue();
        }
    };
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;
    private boolean holding;
    private boolean incrementing;
    // [ns] the time of the press, and the delay from the press to the next step
    private long pressNanos;
    private long dueNanos;
    // number of steps since the press, without the one at the press
    private int repeats;

    private static final PseudoClass EDITABLE = PseudoClass.getPseudoClass("editable");
    private static final PseudoClass AT_BOUND = PseudoClass.getPseudoClass("at-bound");
    private static final CssMetaData<Spinner<?>, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof StepperSkin<?> skin ? skin.motion : null);
    private static final CssMetaData<Spinner<?>, Number> GAP = Css.createSize("-mobile-value-gap", 0.0,
            control -> control.getSkin() instanceof StepperSkin<?> skin ? skin.gap : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(SpinnerSkin.getClassCssMetaData(),
            MOTION, GAP);

}
