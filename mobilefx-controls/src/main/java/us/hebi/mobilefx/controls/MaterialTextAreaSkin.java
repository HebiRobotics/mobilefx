package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;

/**
 * The outlined text field of Material 3 for several lines. It has the same floating label as
 * {@link MaterialTextFieldSkin}, including the properties -mobile-label-overhang and -mobile-label-float-x. The label
 * rests on the first line of the text instead of in the middle.
 * <p>
 * Similar to OutlinedTextField without singleLine in Compose. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
@Reachable(condition = TextArea.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialTextAreaSkin extends CaretTextAreaSkin {

    public MaterialTextAreaSkin(TextArea control) {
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

    // The label rests on the first line, inside the paddings of the scroll pane and the content.
    // OutlinedTextFieldMeasurePolicy in Compose puts the label of a field without singleLine at the top padding of the
    // text (androidx 0fdef378, material3/internal/TextFieldImpl.kt:1805-1810).
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        if (getChildren().get(0) instanceof ScrollPane scrollPane && scrollPane.getContent() instanceof Region content) {
            double left = scrollPane.snappedLeftInset() + content.snappedLeftInset();
            double right = scrollPane.snappedRightInset() + content.snappedRightInset();
            double top = scrollPane.snappedTopInset() + content.snappedTopInset();
            floating.layout(x + left, y + top, width - left - right, computeRowHeight());
        } else {
            floating.layout(x, y, width, height);
        }
    }

    void setLabelText(String text) {
        floating.setLabelText(text);
    }

    final FloatingLabel floating = new FloatingLabel(this);
    final SpringTransition move = floating.move;

    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(CaretTextAreaSkin.getClassCssMetaData(),
            FloatingLabel.SCHEME, FloatingLabel.OVERHANG, FloatingLabel.FLOAT_X);

}
