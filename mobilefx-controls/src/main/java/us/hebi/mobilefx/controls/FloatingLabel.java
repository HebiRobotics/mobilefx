package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.SkinBase;
import javafx.scene.control.TextInputControl;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;

/**
 * Material 3's floating label of a text input skin, as in {@link MaterialTextFieldSkin}, with its rest position
 * overridable.
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
class FloatingLabel {

    FloatingLabel(SkinBase<? extends TextInputControl> skin) {
        control = skin.getSkinnable();
        children = skin.getChildren();
        scheme = Motion.schemeProperty(skin, SCHEME);
        overhang = labelProperty(OVERHANG, skin, "labelOverhang", 0.0);
        floatX = labelProperty(FLOAT_X, skin, "labelFloatX", Double.NaN);
        label.getStyleClass().add("floating-label");
        label.textProperty().bind(Bindings.when(labelText.isNull()).then(control.promptTextProperty()).otherwise(labelText));
        label.visibleProperty().bind(label.textProperty().isNotEmpty());
        label.setManaged(false);
        label.setMouseTransparent(true);
        children.add(label);
        move.set(isFloating() ? 1 : 0);
        updateLabeled();
    }

    void dispose() {
        move.stop();
        control.pseudoClassStateChanged(LABELLED, false);
        control.pseudoClassStateChanged(PLACEHOLDER, false);
        children.remove(label);
    }

    void layout(double x, double y, double width, double height) {
        double labelWidth = control.snapSizeX(Math.min(label.prefWidth(-1), width + label.snappedLeftInset() + label.snappedRightInset()));
        double labelHeight = control.snapSizeY(label.prefHeight(-1));
        // the text where the field's text starts, with the background's padding before it
        label.resizeRelocate(control.snapPositionX(x - label.snappedLeftInset()), control.snapPositionY(restY(y, height, labelHeight)), labelWidth, labelHeight);
        showLabel();
    }

    // at rest on the text's line, or in the middle of a filled field (style class "filled"), whose text lies under the
    // floated label, as in Compose's TextField
    double restY(double y, double height, double labelHeight) {
        return control.getStyleClass().contains("filled") ? (control.getHeight() - labelHeight) / 2 : y + (height - labelHeight) / 2;
    }

    // CSS cannot see the prompt. A field without one is as tall as its outline
    void updateLabeled() {
        String text = label.getText();
        control.pseudoClassStateChanged(LABELLED, text != null && !text.isEmpty());
    }

    // the floating label's text when the prompt is a placeholder, null for the prompt, empty for no label
    void setLabelText(String text) {
        labelText.set(text);
        control.pseudoClassStateChanged(PLACEHOLDER, text != null);
    }

    private StyleableDoubleProperty labelProperty(CssMetaData<TextInputControl, Number> metaData, Object bean, String name, double initial) {
        return new SimpleStyleableDoubleProperty(metaData, bean, name, initial) {
            @Override
            protected void invalidated() {
                showLabel();
            }
        };
    }

    private boolean isFloating() {
        return control.isFocused() || (control.getText() != null && !control.getText().isEmpty());
    }

    void moveLabel() {
        double target = isFloating() ? 1 : 0;
        if (target == move.getValue() && move.getStatus() != Animation.Status.RUNNING) {
            return;
        }
        var spring = Motion.Token.FAST_SPATIAL.spring(scheme.get(), control);
        if (!Motion.isOn(control)) {
            move.set(target);
        } else if (spring != null) {
            move.animateTo(spring, target);
        } else {
            move.animateTo(target, MOVE, Motion.EMPHASIZED);
        }
    }

    // scaled from its left edge, with its middle on the outline at the top
    void showLabel() {
        double progress = move.getValue();
        double scale = 1 - (1 - FLOATING_SCALE) * progress;
        label.setScaleX(scale);
        label.setScaleY(scale);
        double translateX = -label.getWidth() * (1 - scale) / 2;
        if (!Double.isNaN(floatX.get())) {
            // the label's text at floatX, with the label's padding before the text as in the field
            translateX += (floatX.get() - label.snappedLeftInset() - control.getLayoutX() - label.getLayoutX()) * progress;
        }
        label.setTranslateX(translateX);
        label.setTranslateY(-(label.getLayoutY() + label.getHeight() / 2 - overhang.get()) * progress);
    }

    private final TextInputControl control;
    private final List<Node> children;
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme;
    // from the field's top to its outline, where the floated label's middle sits
    private final StyleableDoubleProperty overhang;
    // where the floated label's text starts in the field's parent, NaN at the field's text
    private final StyleableDoubleProperty floatX;
    final Label label = new Label();
    private final StringProperty labelText = new SimpleStringProperty();
    // 0 in the field, 1 on the outline
    final SpringTransition move = new SpringTransition(PRECISION, progress -> showLabel());

    // bodySmall over bodyLarge
    private static final double FLOATING_SCALE = 12.0 / 16;
    // measured on the S20 and the Android 16 phone, emphasized in about 403 ms both ways
    private static final Duration MOVE = Duration.millis(400);
    private static final double PRECISION = 0.001;
    private static final PseudoClass LABELLED = PseudoClass.getPseudoClass("labeled");
    private static final PseudoClass PLACEHOLDER = PseudoClass.getPseudoClass("placeholder");

    private static FloatingLabel of(TextInputControl control) {
        if (control.getSkin() instanceof MaterialTextFieldSkin skin) {
            return skin.floating;
        }
        return control.getSkin() instanceof MaterialTextAreaSkin skin ? skin.floating : null;
    }

    static final CssMetaData<TextInputControl, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> of(control) instanceof FloatingLabel label ? label.scheme : null);
    static final CssMetaData<TextInputControl, Number> OVERHANG = Css.size("-mobile-label-overhang", 0.0,
            control -> of(control) instanceof FloatingLabel label ? label.overhang : null);
    static final CssMetaData<TextInputControl, Number> FLOAT_X = Css.size("-mobile-label-float-x", Double.NaN,
            control -> of(control) instanceof FloatingLabel label ? label.floatX : null);

}
