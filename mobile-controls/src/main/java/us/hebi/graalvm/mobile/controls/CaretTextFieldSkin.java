package us.hebi.graalvm.mobile.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.TextFieldSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * TextField's own skin with the caret in the tint, blinking by -mobile-motion ({@link Caret}), the
 * phones' handles at the ends of a selection ({@link SelectionHandles}) and their touch editing with the
 * edit menu ({@link TextTouch}). PasswordField uses it too, with the phones' dot.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextField.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CaretTextFieldSkin extends TextFieldSkin {

    public CaretTextFieldSkin(TextField control) {
        super(control);
        // TODO remove after the phone check
        if (control.getSkin() != null) {
            TextTouch.log("skin of " + control + " replaces " + control.getSkin());
        }
        caret = Objects.requireNonNull(Caret.find(control, getChildren(), motion), "TextFieldSkin has no caret path");
        handles = Objects.requireNonNull(SelectionHandles.find(control, getChildren(), motion), "TextFieldSkin has no text");
        touch = new TextTouch(control, handles, this::getIndex, motion, handlesCross);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // UIKit's secure text entry and Android's PasswordTransformationMethod both mask with U+2022, the
    // stock U+25CF is tofu in Android's fonts
    @Override
    protected String maskText(String text) {
        return getSkinnable() instanceof PasswordField ? DOT.repeat(text.length()) : text;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        handles.layout();
    }

    TextTouch touch() {
        return touch;
    }

    @Override
    public void dispose() {
        touch.dispose();
        handles.dispose();
        caret.dispose();
        super.dispose();
    }

    private final Caret caret;
    private final SelectionHandles handles;
    private final TextTouch touch;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private final StyleableBooleanProperty handlesCross = TextTouch.crossProperty(this, HANDLES_CROSS);

    private static final String DOT = "\u2022";
    private static final CssMetaData<TextField, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((CaretTextFieldSkin) control.getSkin()).motion);
    private static final CssMetaData<TextField, Boolean> HANDLES_CROSS = TextTouch.crossMetaData(
            control -> ((CaretTextFieldSkin) control.getSkin()).handlesCross);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(TextFieldSkin.getClassCssMetaData());
        list.add(MOTION);
        list.add(HANDLES_CROSS);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
