package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.scene.control.TextField;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;

/**
 * The outlined text field of Material 3, with a floating label and a caret in the tint.
 * <p>
 * The prompt text is the label (style class "floating-label"). It is inside the field while the field is empty and does
 * not have the focus. Otherwise it shrinks from 16 dp to 12 dp and moves onto the outline, where the background of the
 * label covers the line. With the standard and expressive schemes it moves on FastSpatial, like TextField in Compose.
 * With the Views scheme it moves on the emphasized curve in about 400 ms, like the Views version on the phones.
 * <p>
 * The stylesheet can use these states and properties:
 * <ul>
 * <li>:labeled is set for a field with a label</li>
 * <li>:placeholder is set if the label is not the prompt, such as in a {@link FormField} with a prompt text. The prompt
 * then shows below the floating label.</li>
 * <li>-mobile-label-overhang is the distance from the top of the field to the outline. It keeps the upper half of the
 * label inside the bounds, like topPaddingForLabelCutout in Compose.</li>
 * <li>-mobile-label-float-x is where the text of the floating label starts in the parent of the field. This is for
 * fields with an outline that the parent draws, because in Compose the label slides from after a leading icon to the
 * start padding of the outline.</li>
 * </ul>
 * With the style class "filled" it looks like the filled TextField in Compose. The label rests in the middle of the
 * container and floats inside it, -mobile-label-overhang below the top.
 * <p>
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
