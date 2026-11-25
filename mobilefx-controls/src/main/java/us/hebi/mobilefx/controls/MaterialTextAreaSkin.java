package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Material 3's outlined text field with several lines, as Compose's OutlinedTextField without singleLine: the floating
 * label of {@link MaterialTextFieldSkin} with the same -mobile-label-overhang and -mobile-label-float-x, at rest on the
 * first line of the text instead of the middle. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
@Reachable(condition = TextArea.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialTextAreaSkin extends CaretTextAreaSkin {

    public MaterialTextAreaSkin(TextArea control) {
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

    // at rest in the first line, inside the scroll pane's and the content's paddings: Compose's
    // OutlinedTextFieldMeasurePolicy starts the label of a field without singleLine at the text's top padding
    // (androidx 0fdef378, material3/internal/TextFieldImpl.kt:1805-1810)
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        if (getChildren().get(0) instanceof ScrollPane scrollPane && scrollPane.getContent() instanceof Region content) {
            double left = scrollPane.snappedLeftInset() + content.snappedLeftInset();
            double right = scrollPane.snappedRightInset() + content.snappedRightInset();
            double top = scrollPane.snappedTopInset() + content.snappedTopInset();
            floating.layout(x + left, y + top, width - left - right, rowHeight());
        } else {
            floating.layout(x, y, width, height);
        }
    }

    void setLabelText(String text) {
        floating.setLabelText(text);
    }

    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    // from the area's top to its outline, where the floated label's middle sits
    private final StyleableDoubleProperty overhang = new SimpleStyleableDoubleProperty(OVERHANG, this, "labelOverhang", 0.0) {
        @Override
        protected void invalidated() {
            floating.showLabel();
        }
    };
    // where the floated label's text starts in the area's parent, NaN at the area's text
    private final StyleableDoubleProperty floatX = new SimpleStyleableDoubleProperty(FLOAT_X, this, "labelFloatX", Double.NaN) {
        @Override
        protected void invalidated() {
            floating.showLabel();
        }
    };
    private final FloatingLabel floating = new FloatingLabel(getSkinnable(), getChildren(), scheme, overhang, floatX);
    final SpringTransition move = floating.move;

    private static final CssMetaData<TextArea, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof MaterialTextAreaSkin skin ? skin.scheme : null);
    private static final CssMetaData<TextArea, Number> OVERHANG = new CssMetaData<>("-mobile-label-overhang",
            StyleConverter.getSizeConverter(), 0.0) {
        @Override
        public boolean isSettable(TextArea control) {
            return control.getSkin() instanceof MaterialTextAreaSkin skin && !skin.overhang.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(TextArea control) {
            return control.getSkin() instanceof MaterialTextAreaSkin skin ? skin.overhang : Skins.detached(this);
        }
    };
    private static final CssMetaData<TextArea, Number> FLOAT_X = new CssMetaData<>("-mobile-label-float-x",
            StyleConverter.getSizeConverter(), Double.NaN) {
        @Override
        public boolean isSettable(TextArea control) {
            return control.getSkin() instanceof MaterialTextAreaSkin skin && !skin.floatX.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(TextArea control) {
            return control.getSkin() instanceof MaterialTextAreaSkin skin ? skin.floatX : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(CaretTextAreaSkin.getClassCssMetaData());
        list.add(SCHEME);
        list.add(OVERHANG);
        list.add(FLOAT_X);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
