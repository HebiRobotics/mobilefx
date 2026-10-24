package us.hebi.mobile.ui.controls;

import javafx.animation.AnimationTimer;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.skin.SpinnerSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Spinner's own skin laid out as a UIStepper: the value at the start, the decrement and increment
 * buttons side by side at the end, sized by the theme, on Android too, where stacked arrows leave
 * no room for two 48 dp targets. The keys work as in SpinnerSkin. A button steps like UIStepper's
 * on iOS, when a tap lifts and for a held finger with UIStepper's delays, and as in SpinnerSkin on
 * Android, at the press and then with the spinner's own delays. A finger on a button leaves the
 * focus where it is, so the keyboard of an editable spinner stays down. A button is disabled while
 * the value sits at its bound and does not wrap around, for the value factories with a known range.
 * The spinner gets :editable while its value can be typed, and asks for the keys of a number
 * ({@link MobileTheme#setSystemKeyboard}), whose characters are all that its editor takes
 * unless the app gave it a formatter.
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
        getChildren().remove(buttons);
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + getSkinnable().getEditor().prefWidth(-1) + GAP + Skins.width(decrement) + Skins.width(increment) + rightInset;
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
        getSkinnable().getEditor().resizeRelocate(x, y, Math.max(0, buttonsX - GAP - x), height);
        buttons.resizeRelocate(snapPositionX(buttonsX), buttonY, decrementWidth + incrementWidth, buttonHeight);
        decrement.resizeRelocate(snapPositionX(buttonsX), buttonY, decrementWidth, buttonHeight);
        increment.resizeRelocate(snapPositionX(buttonsX + decrementWidth), buttonY, incrementWidth, buttonHeight);
    }

    private void pressed(MouseEvent event, boolean up) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        // a mouse's click focuses the spinner as in SpinnerSkin, a finger leaves the focus to a tap on the value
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
        return motion.get() == Motion.Style.ANDROID;
    }

    private static long nanos(Duration duration) {
        return (long) (duration.toMillis() * 1E6);
    }

    private void updateBounds() {
        var factory = getSkinnable().getValueFactory();
        boolean bounded = factory != null && !factory.isWrapAround();
        decrement.setDisable(bounded && isAtBound(factory, true));
        increment.setDisable(bounded && isAtBound(factory, false));
    }

    // the keys that the factory's own converter reads and no other characters, a list's items are text
    private void updateKeys() {
        MobileTheme.setKeys(getSkinnable(), switch (getSkinnable().getValueFactory()) {
            case SpinnerValueFactory.IntegerSpinnerValueFactory integers ->
                    integers.getMin() < 0 ? MobileTheme.Keys.SIGNED_DECIMAL : MobileTheme.Keys.NUMBER;
            case SpinnerValueFactory.DoubleSpinnerValueFactory doubles ->
                    doubles.getMin() < 0 ? MobileTheme.Keys.SIGNED_DECIMAL : MobileTheme.Keys.DECIMAL;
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
    };
    private SpinnerValueFactory<T> watched;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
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

    private static final double GAP = 12;
    private static final PseudoClass EDITABLE = PseudoClass.getPseudoClass("editable");
    private static final CssMetaData<Spinner<?>, Motion.Style> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof StepperSkin<?> skin ? skin.motion : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SpinnerSkin.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
