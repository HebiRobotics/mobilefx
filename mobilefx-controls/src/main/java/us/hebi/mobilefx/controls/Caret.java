package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.TextInputControl;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Path;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * The caret of a text skin as the themes style it (style class "caret", fill and stroke in the tint), blinking by
 * -mobile-motion. UIKit's 1 s cycle is 500 ms on, four steps down over 150 ms, 200 ms off, and four steps up.
 * Android's is 500 ms on and off. Every change turns it back on. It is hidden while a range is selected, which
 * {@link SelectionHandles} mark. On the phones it is also hidden while the software keyboard is down, as a native
 * field that is not the first responder has none ({@link SystemServices#setSystemKeyboardOwner}). TextFieldSkin
 * and TextAreaSkin keep the caret private and bind its color to the text fill. It is the only path whose stroke they
 * bind.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class Caret {

    /**
     * The caret under the skin's nodes, or null while there is none yet. TextAreaSkin's comes with the skin of its
     * scroll pane
     */
    static Caret create(TextInputControl control, List<Node> skinNodes, ObservableValue<Motion.Style> motion) {
        Path path = findPath(skinNodes);
        return path == null ? null : new Caret(control, path, motion);
    }

    @SuppressWarnings("unchecked")
    private Caret(TextInputControl control, Path path, ObservableValue<Motion.Style> motion) {
        this.control = control;
        this.path = path;
        this.motion = motion;
        path.fillProperty().unbind();
        path.strokeProperty().unbind();
        // the binding left the user origin, which a user-agent stylesheet does not override
        ((StyleableProperty<Paint>) path.fillProperty()).applyStyle(null, path.getFill());
        ((StyleableProperty<Paint>) path.strokeProperty()).applyStyle(null, path.getStroke());
        path.getStyleClass().add("caret");
        control.getProperties().put(Caret.class, path);
        var displayed = findDisplayCaretProperty(control);
        List<Observable> dependencies = new ArrayList<>(List.of(control.focusedProperty(), control.anchorProperty(),
                control.caretPositionProperty(), control.disabledProperty(), control.editableProperty(), blink));
        if (displayed != null) {
            dependencies.add(displayed);
        }
        if (keyboard != null) {
            dependencies.add(keyboard);
        }
        // TextInputControlSkin's conditions without its own blink
        path.opacityProperty().bind(Bindings.createDoubleBinding(() -> isEditing()
                && control.getCaretPosition() == control.getAnchor() && !control.isDisabled() && control.isEditable()
                && (displayed == null || displayed.get()) ? blink.get() : 0, dependencies.toArray(Observable[]::new)));
        motion.addListener(restart);
        control.focusedProperty().addListener(focusChanged);
        control.caretPositionProperty().addListener(restart);
        control.anchorProperty().addListener(restart);
        control.textProperty().addListener(restart);
        onFocusChanged();
    }

    void dispose() {
        stopBlink();
        control.focusedProperty().removeListener(focusChanged);
        control.caretPositionProperty().removeListener(restart);
        control.anchorProperty().removeListener(restart);
        control.textProperty().removeListener(restart);
        motion.removeListener(restart);
        if (keyboard != null) {
            keyboard.removeListener(restart);
        }
        path.getStyleClass().remove("caret");
        control.getProperties().remove(Caret.class, path);
    }

    // The caret of a text control with a mobile skin, or of the editor in an editable box. The property avoids a
    // selector lookup in every pulse of the keyboard.
    static Node findCaretPath(Node focused) {
        return focused instanceof TextInputControl ? (Node) focused.getProperties().get(Caret.class) : focused.lookup(".caret");
    }

    // The keyboard owner is static on the phones, so listening only while focused keeps it from holding on to the page
    private void onFocusChanged() {
        if (keyboard != null) {
            keyboard.removeListener(restart);
            if (control.isFocused()) {
                keyboard.addListener(restart);
            }
        }
        restart();
    }

    private void restart() {
        stopBlink();
        blink.set(1);
        if (isEditing()) {
            steps = motion.getValue().isAndroid() ? ANDROID_BLINK : IOS_BLINK;
            step = 0;
            cycleStart = ControlClock.nanos();
            schedule();
        }
    }

    // Focused, and on the phones with the keyboard up
    private boolean isEditing() {
        return control.isFocused() && (keyboard == null || MobileTheme.hasKeyboard(control));
    }

    // From a Delay, since a Timeline pulses in every frame between its key frames: 120 pulses/s on the iPhone for a
    // caret that drew twice a second. Timed from the cycle's start, so late steps do not add up
    private void schedule() {
        long delay = cycleStart + TimeUnit.MICROSECONDS.toNanos(Math.round(steps[step][0] * 1000)) - ControlClock.nanos();
        blinkStep.start(Duration.millis(delay / 1e6));
    }

    private void showNextBlinkStep() {
        blink.set(steps[step][1]);
        if (++step == steps.length) {
            step = 0;
            cycleStart += TimeUnit.MICROSECONDS.toNanos(Math.round(steps[steps.length - 1][0] * 1000));
        }
        schedule();
    }

    private void stopBlink() {
        blinkStep.stop();
    }

    // TextInputControlSkin's -fx-display-caret, through the CSS the control merges from the skin
    @SuppressWarnings("unchecked")
    static ObservableBooleanValue findDisplayCaretProperty(TextInputControl control) {
        for (CssMetaData<? extends Styleable, ?> metaData : control.getCssMetaData()) {
            if (metaData.getProperty().equals("-fx-display-caret")) {
                var property = ((CssMetaData<TextInputControl, Boolean>) metaData).getStyleableProperty(control);
                return property instanceof ObservableBooleanValue value ? value : null;
            }
        }
        return null;
    }

    // the last one, after the nodes of a skin that this one replaces
    private static Path findPath(List<Node> nodes) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            Node node = nodes.get(i);
            if (node instanceof Path path && path.strokeProperty().isBound()) {
                return path;
            }
            if (node instanceof Parent parent) {
                var found = findPath(parent.getChildrenUnmodifiable());
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private final TextInputControl control;
    private final Path path;
    private final ObservableValue<Motion.Style> motion;
    private final ObservableValue<Node> keyboard = MobileTheme.getSystemKeyboardOwner(); // null on the desktop
    private final DoubleProperty blink = new SimpleDoubleProperty(1);
    // FX thread only, the platform's blink steps and the current position in them
    private double[][] steps;
    private int step;
    private long cycleStart;
    private final Delay blinkStep = new Delay(this::showNextBlinkStep);
    private final InvalidationListener restart = obs -> restart();
    private final InvalidationListener focusChanged = obs -> onFocusChanged();

    // the time in ms from the start of a cycle and the opacity from then on. The last one ends the cycle
    private static final double[][] ANDROID_BLINK = {{500, 0}, {1000, 1}};
    private static final double[][] IOS_BLINK = createIosBlinkSteps();

    private static double[][] createIosBlinkSteps() {
        double on = 500, off = 200, step = 150.0 / 4;
        var steps = new double[10][];
        for (int i = 0; i <= 4; i++) {
            steps[i] = new double[]{on + step * i, 1 - i / 4.0};
            steps[5 + i] = new double[]{on + 4 * step + off + step * i, i / 4.0};
        }
        return steps;
    }

}
