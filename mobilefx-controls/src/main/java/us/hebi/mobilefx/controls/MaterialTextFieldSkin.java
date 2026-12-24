package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.scene.control.TextField;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;

/**
 * Material 3's outlined text field. The prompt text is the label (style class "floating-label"). It sits inside the
 * field while the field is empty and unfocused. Otherwise it shrinks to 12 of 16 dp on the outline, whose line its
 * background covers. It moves on FastSpatial as Compose's TextField does with the standard and expressive schemes.
 * With the Views scheme it moves on the emphasized curve in about 400 ms, as Views' does on the phones. The caret is
 * in the tint. A field with a label has the pseudo-class "labeled" and keeps the label's upper half inside its
 * bounds, -mobile-label-overhang above the outline, as Compose's topPaddingForLabelCutout. -mobile-label-float-x is
 * where the floated label's text starts in the field's parent, for a field whose outline the parent draws. Compose
 * slides the label from after a leading icon to the outline's start padding. With the style class "filled" it is
 * Compose's filled TextField. The label floats inside the container, -mobile-label-overhang below its top, and rests
 * in its middle. A field whose label is not its prompt, such as a {@link FormField}'s with a prompt text, has the
 * pseudo-class "placeholder" and shows the prompt under the floated label.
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
        registerInvalidationListener(control.layoutXProperty(), obs -> floating.updateTransforms());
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

    final FloatingLabel floating = new FloatingLabel(this);
    final SpringTransition move = floating.move;

    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(CaretTextFieldSkin.getClassCssMetaData(),
            FloatingLabel.SCHEME, FloatingLabel.OVERHANG, FloatingLabel.FLOAT_X);

}
