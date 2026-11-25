package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.scene.control.TextField;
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
 * {@link FormField}'s with a prompt text, has the pseudo-class "placeholder" and shows the prompt under the floated floating.
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextField.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialTextFieldSkin extends CaretTextFieldSkin {

    public MaterialTextFieldSkin(TextField control) {
        super(control);
        registerInvalidationListener(floating.label.textProperty(), obs -> floating.updateLabeled());
        registerInvalidationListener(control.layoutXProperty(), obs -> floating.showLabel());
        registerInvalidationListener(control.focusedProperty(), obs -> floating.moveLabel());
        registerInvalidationListener(control.textProperty(), obs -> floating.moveLabel());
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
        floating.dispose();
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        floating.layout(x, y, width, height);
    }

    void setLabelText(String text) {
        floating.setLabelText(text);
    }

    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    // from the field's top to its outline, where the floated label's middle sits
    private final StyleableDoubleProperty overhang = new SimpleStyleableDoubleProperty(OVERHANG, this, "labelOverhang", 0.0) {
        @Override
        protected void invalidated() {
            floating.showLabel();
        }
    };
    // where the floated label's text starts in the field's parent, NaN at the field's text
    private final StyleableDoubleProperty floatX = new SimpleStyleableDoubleProperty(FLOAT_X, this, "labelFloatX", Double.NaN) {
        @Override
        protected void invalidated() {
            floating.showLabel();
        }
    };
    private final FloatingLabel floating = new FloatingLabel(getSkinnable(), getChildren(), scheme, overhang, floatX);
    final SpringTransition move = floating.move;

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
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(CaretTextFieldSkin.getClassCssMetaData());
        list.add(SCHEME);
        list.add(OVERHANG);
        list.add(FLOAT_X);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
