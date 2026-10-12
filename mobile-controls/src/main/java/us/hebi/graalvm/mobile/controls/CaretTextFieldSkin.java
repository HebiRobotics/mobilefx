package us.hebi.graalvm.mobile.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.TextFieldSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * TextField's own skin with the caret in the tint, blinking by -mobile-motion ({@link Caret}).
 * PasswordField uses it too.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextField.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CaretTextFieldSkin extends TextFieldSkin {

    public CaretTextFieldSkin(TextField control) {
        super(control);
        caret = Objects.requireNonNull(Caret.find(control, getChildren(), motion), "TextFieldSkin has no caret path");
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
        caret.dispose();
        super.dispose();
    }

    private final Caret caret;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);

    private static final CssMetaData<TextField, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((CaretTextFieldSkin) control.getSkin()).motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(TextFieldSkin.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
