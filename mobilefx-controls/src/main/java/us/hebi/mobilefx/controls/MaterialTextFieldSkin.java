package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Material 3's outlined text field: the prompt text is the label (style class "floating-label"),
 * inside the field while it is empty and unfocused, otherwise shrunk to 12 of 16 dp on the outline,
 * whose line its background covers. It moves on FastSpatial as Compose's TextField with the standard and
 * expressive schemes, with the Views scheme on the emphasized curve in about 400 ms as Views' on the phones. The
 * caret is in the tint. A field with a label has the pseudo-class "labeled" and keeps the label's upper half
 * inside its bounds, -mobile-label-overhang above the outline, as Compose's topPaddingForLabelCutout.
 * -mobile-label-float-x is where the floated label's text starts in the field's parent, for a field whose outline
 * the parent draws: Compose slides the label from after a leading icon to the outline's start padding.
 * With the style class "filled" it is Compose's filled TextField: the label floats inside the container,
 * -mobile-label-overhang below its top, and rests in its middle. A field whose label is not its prompt, as a
 * {@link FormField}'s with a placeholder, has the pseudo-class "placeholder" and shows the prompt under the floated label.
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextField.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialTextFieldSkin extends CaretTextFieldSkin {

    public MaterialTextFieldSkin(TextField control) {
        super(control);
        label.getStyleClass().add("floating-label");
        label.textProperty().bind(Bindings.when(labelText.isNull()).then(control.promptTextProperty()).otherwise(labelText));
        label.visibleProperty().bind(label.textProperty().isNotEmpty());
        label.setManaged(false);
        label.setMouseTransparent(true);
        getChildren().add(label);
        move.set(isFloating() ? 1 : 0);
        updateLabeled();
        registerInvalidationListener(label.textProperty(), obs -> updateLabeled());
        registerInvalidationListener(control.layoutXProperty(), obs -> showLabel());
        registerInvalidationListener(control.focusedProperty(), obs -> moveLabel());
        registerInvalidationListener(control.textProperty(), obs -> moveLabel());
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
        move.stop();
        getSkinnable().pseudoClassStateChanged(LABELLED, false);
        getSkinnable().pseudoClassStateChanged(PLACEHOLDER, false);
        getChildren().remove(label);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        double labelWidth = snapSizeX(Math.min(label.prefWidth(-1), width + label.snappedLeftInset() + label.snappedRightInset()));
        double labelHeight = snapSizeY(label.prefHeight(-1));
        // the text where the field's text starts, the background's padding before it; at rest on the text's line, in
        // the middle of a filled field (style class "filled"), whose text lies under the floated label, as Compose's TextField
        var field = getSkinnable();
        double restY = field.getStyleClass().contains("filled") ? (field.getHeight() - labelHeight) / 2 : y + (height - labelHeight) / 2;
        label.resizeRelocate(snapPositionX(x - label.snappedLeftInset()), snapPositionY(restY), labelWidth, labelHeight);
        showLabel();
    }

    // CSS cannot see the prompt, a field without one is as tall as its outline
    private void updateLabeled() {
        String text = label.getText();
        getSkinnable().pseudoClassStateChanged(LABELLED, text != null && !text.isEmpty());
    }

    // the floating label's text when the prompt is a placeholder, null for the prompt, empty for no label
    void setLabelText(String text) {
        labelText.set(text);
        getSkinnable().pseudoClassStateChanged(PLACEHOLDER, text != null);
    }

    private boolean isFloating() {
        var control = getSkinnable();
        return control.isFocused() || (control.getText() != null && !control.getText().isEmpty());
    }

    private void moveLabel() {
        double target = isFloating() ? 1 : 0;
        if (target == move.getValue() && move.getStatus() != Animation.Status.RUNNING) {
            return;
        }
        var spring = Motion.Token.FAST_SPATIAL.spring(scheme.get(), getSkinnable());
        if (!Motion.isOn(getSkinnable())) {
            move.set(target);
        } else if (spring != null) {
            move.animateTo(spring, target);
        } else {
            move.animateTo(target, MOVE, Motion.EMPHASIZED);
        }
    }

    // scaled from its left edge, its middle on the outline at the top
    private void showLabel() {
        double progress = move.getValue();
        double scale = 1 - (1 - FLOATING_SCALE) * progress;
        label.setScaleX(scale);
        label.setScaleY(scale);
        double translateX = -label.getWidth() * (1 - scale) / 2;
        if (!Double.isNaN(floatX.get())) {
            // its text there, the padding before it as in the field
            translateX += (floatX.get() - label.snappedLeftInset() - getSkinnable().getLayoutX() - label.getLayoutX()) * progress;
        }
        label.setTranslateX(translateX);
        label.setTranslateY(-(label.getLayoutY() + label.getHeight() / 2 - overhang.get()) * progress);
    }

    private final Label label = new Label();
    private final StringProperty labelText = new SimpleStringProperty();
    // 0 in the field, 1 on the outline
    final SpringTransition move = new SpringTransition(PRECISION, progress -> showLabel());
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    // from the field's top to its outline, where the floated label's middle sits
    private final StyleableDoubleProperty overhang = new SimpleStyleableDoubleProperty(OVERHANG, this, "labelOverhang", 0.0) {
        @Override
        protected void invalidated() {
            showLabel();
        }
    };
    // where the floated label's text starts in the field's parent, NaN at the field's text
    private final StyleableDoubleProperty floatX = new SimpleStyleableDoubleProperty(FLOAT_X, this, "labelFloatX", Double.NaN) {
        @Override
        protected void invalidated() {
            showLabel();
        }
    };

    // bodySmall over bodyLarge
    private static final double FLOATING_SCALE = 12.0 / 16;
    // measured on the S20 and the Android 16 phone, emphasized in about 403 ms both ways
    private static final Duration MOVE = Duration.millis(400);
    private static final double PRECISION = 0.001;
    private static final CssMetaData<TextField, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof MaterialTextFieldSkin skin ? skin.scheme : null);
    private static final CssMetaData<TextField, Number> OVERHANG = new CssMetaData<>("-mobile-label-overhang",
            StyleConverter.getSizeConverter(), 0.0) {
        @Override
        public boolean isSettable(TextField control) {
            return control.getSkin() instanceof MaterialTextFieldSkin skin && !skin.overhang.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(TextField control) {
            return control.getSkin() instanceof MaterialTextFieldSkin skin ? skin.overhang : Skins.detached(this);
        }
    };
    private static final CssMetaData<TextField, Number> FLOAT_X = new CssMetaData<>("-mobile-label-float-x",
            StyleConverter.getSizeConverter(), Double.NaN) {
        @Override
        public boolean isSettable(TextField control) {
            return control.getSkin() instanceof MaterialTextFieldSkin skin && !skin.floatX.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(TextField control) {
            return control.getSkin() instanceof MaterialTextFieldSkin skin ? skin.floatX : Skins.detached(this);
        }
    };
    private static final PseudoClass LABELLED = PseudoClass.getPseudoClass("labeled");
    private static final PseudoClass PLACEHOLDER = PseudoClass.getPseudoClass("placeholder");
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(CaretTextFieldSkin.getClassCssMetaData());
        list.add(SCHEME);
        list.add(OVERHANG);
        list.add(FLOAT_X);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
