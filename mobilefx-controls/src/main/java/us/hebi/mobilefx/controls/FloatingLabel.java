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
 * The floating label of Material 3 for the skin of a text field or a text area, see {@link MaterialTextFieldSkin}
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
class FloatingLabel {

    FloatingLabel(SkinBase<? extends TextInputControl> skin) {
        control = skin.getSkinnable();
        children = skin.getChildren();
        scheme = Motion.createSchemeProperty(skin, SCHEME);
        overhang = createLabelProperty(OVERHANG, skin, "labelOverhang", 0.0);
        floatX = createLabelProperty(FLOAT_X, skin, "labelFloatX", Double.NaN);
        label.getStyleClass().add("floating-label");
        label.textProperty().bind(Bindings.when(labelText.isNull()).then(control.promptTextProperty()).otherwise(labelText));
        label.visibleProperty().bind(label.textProperty().isNotEmpty());
        label.setManaged(false);
        label.setMouseTransparent(true);
        children.add(label);
        move.setValue(isFloating() ? 1 : 0);
        updateLabeled();
    }

    void dispose() {
        move.stop();
        control.pseudoClassStateChanged(LABELED, false);
        control.pseudoClassStateChanged(PLACEHOLDER, false);
        children.remove(label);
    }

    void layout(double x, double y, double width, double height) {
        double labelWidth = control.snapSizeX(Math.min(label.prefWidth(-1), width + label.snappedLeftInset() + label.snappedRightInset()));
        double labelHeight = control.snapSizeY(label.prefHeight(-1));
        // the text of the label starts where the text of the field starts, so the padding of the label goes before it
        label.resizeRelocate(control.snapPositionX(x - label.snappedLeftInset()), control.snapPositionY(computeRestY(y, height, labelHeight)), labelWidth, labelHeight);
        updateTransforms();
    }

    // The label rests on the line of the text. In a filled field (style class "filled") the text is below the floating
    // label, so the label rests in the middle of the field, as in TextField in Compose.
    double computeRestY(double y, double height, double labelHeight) {
        return control.getStyleClass().contains("filled") ? (control.getHeight() - labelHeight) / 2 : y + (height - labelHeight) / 2;
    }

    // CSS can't see whether there is a prompt, and a field without one is only as tall as the outline
    void updateLabeled() {
        String text = label.getText();
        control.pseudoClassStateChanged(LABELED, text != null && !text.isEmpty());
    }

    // Sets the text of the floating label if the prompt is a placeholder. Null uses the prompt, and an empty text shows
    // no label.
    void setLabelText(String text) {
        labelText.set(text);
        control.pseudoClassStateChanged(PLACEHOLDER, text != null);
    }

    private StyleableDoubleProperty createLabelProperty(CssMetaData<TextInputControl, Number> metaData, Object bean, String name, double initial) {
        return new SimpleStyleableDoubleProperty(metaData, bean, name, initial) {
            @Override
            protected void invalidated() {
                updateTransforms();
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
        var spring = Motion.Token.FAST_SPATIAL.getSpring(scheme.get(), control);
        if (!Motion.isAnimated(control)) {
            move.setValue(target);
        } else if (spring != null) {
            move.animateTo(target, spring);
        } else {
            move.animateTo(target, MOVE, Motion.EMPHASIZED);
        }
    }

    // scaled from its left edge, with its middle on the outline at the top
    void updateTransforms() {
        double progress = move.getValue();
        double scale = 1 - (1 - FLOATING_SCALE) * progress;
        label.setScaleX(scale);
        label.setScaleY(scale);
        double translateX = -label.getWidth() * (1 - scale) / 2;
        if (!Double.isNaN(floatX.get())) {
            // the text starts at floatX, after the padding of the label, as in the field
            translateX += (floatX.get() - label.snappedLeftInset() - control.getLayoutX() - label.getLayoutX()) * progress;
        }
        label.setTranslateX(translateX);
        label.setTranslateY(-(label.getLayoutY() + label.getHeight() / 2 - overhang.get()) * progress);
    }

    private final TextInputControl control;
    private final List<Node> children;
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme;
    // from the top of the field to the outline, where the middle of the floating label sits
    private final StyleableDoubleProperty overhang;
    // where the text of the floating label starts in the parent of the field, or NaN for the start of the text in the
    // field
    private final StyleableDoubleProperty floatX;
    final Label label = new Label();
    private final StringProperty labelText = new SimpleStringProperty();
    // 0 in the field, 1 on the outline
    final SpringTransition move = new SpringTransition(PRECISION, progress -> updateTransforms());

    // bodySmall over bodyLarge
    private static final double FLOATING_SCALE = 12.0 / 16;
    // measured on Android 13 and 16, emphasized in about 403 ms both ways
    private static final Duration MOVE = Duration.millis(400);
    private static final double PRECISION = 0.001;
    private static final PseudoClass LABELED = PseudoClass.getPseudoClass("labeled");
    private static final PseudoClass PLACEHOLDER = PseudoClass.getPseudoClass("placeholder");

    private static FloatingLabel of(TextInputControl control) {
        if (control.getSkin() instanceof MaterialTextFieldSkin skin) {
            return skin.floating;
        }
        return control.getSkin() instanceof MaterialTextAreaSkin skin ? skin.floating : null;
    }

    static final CssMetaData<TextInputControl, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(
            control -> of(control) instanceof FloatingLabel label ? label.scheme : null);
    static final CssMetaData<TextInputControl, Number> OVERHANG = Css.createSize("-mobile-label-overhang", 0.0,
            control -> of(control) instanceof FloatingLabel label ? label.overhang : null);
    static final CssMetaData<TextInputControl, Number> FLOAT_X = Css.createSize("-mobile-label-float-x", Double.NaN,
            control -> of(control) instanceof FloatingLabel label ? label.floatX : null);

}
