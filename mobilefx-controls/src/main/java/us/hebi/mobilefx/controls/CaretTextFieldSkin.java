package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.SetChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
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
 * edit menu ({@link TextTouch}), and iOS's inline prediction like the placeholder ({@link PredictionPaint}).
 * PasswordField uses it too, with the phones' dot, and shows its text while it has the pseudo-class "revealed".
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextField.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CaretTextFieldSkin extends TextFieldSkin {

    public CaretTextFieldSkin(TextField control) {
        super(control);
        caret = Objects.requireNonNull(Caret.find(control, getChildren(), motion), "TextFieldSkin has no caret path");
        handles = Objects.requireNonNull(SelectionHandles.find(control, getChildren(), motion), "TextFieldSkin has no text");
        touch = new TextTouch(control, handles, this::getIndex, motion, handlesCross);
        // TextFieldSkin's own selection fill
        prediction = new PredictionPaint(control, handles.text(), Bindings.createObjectBinding(
                () -> control.isFocused() ? highlightTextFillProperty().get() : textFillProperty().get(),
                highlightTextFillProperty(), textFillProperty(), control.focusedProperty()), promptTextFillProperty());
        if (control instanceof PasswordField) {
            // TextFieldSkin masks the text only when it changes
            control.getPseudoClassStates().addListener(revealListener);
            revealed.set(control.getPseudoClassStates().contains(REVEALED));
            handles.text().textProperty().bind(Bindings.createStringBinding(
                    () -> maskText(control.textProperty().getValueSafe()), control.textProperty(), revealed));
            // whose layout places the text anew, a change listener keeps the flag firing
            registerChangeListener(revealed, obs -> control.requestLayout());
        }
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // Caret blinks instead. TextInputControlSkin's own Timeline started with every move of the caret, also without the
    // focus, and pulsed in every frame for a caret that Caret draws
    @Override
    public void setCaretAnimating(boolean value) {
        super.setCaretAnimating(false);
    }

    // UIKit's secure text entry and Android's PasswordTransformationMethod both mask with U+2022, the
    // stock U+25CF is tofu in Android's fonts
    @Override
    protected String maskText(String text) {
        boolean masked = getSkinnable() instanceof PasswordField && !getSkinnable().getPseudoClassStates().contains(REVEALED);
        return masked ? DOT.repeat(text.length()) : text;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        handles.invalidate();
    }

    TextTouch touch() {
        return touch;
    }

    @Override
    public void dispose() {
        getSkinnable().getPseudoClassStates().removeListener(revealListener);
        prediction.dispose();
        touch.dispose();
        handles.dispose();
        caret.dispose();
        super.dispose();
    }

    private final Caret caret;
    private final SelectionHandles handles;
    private final TextTouch touch;
    private final PredictionPaint prediction;
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableBooleanProperty handlesCross = TextTouch.crossProperty(this, HANDLES_CROSS);
    private final BooleanProperty revealed = new SimpleBooleanProperty();
    private final SetChangeListener<PseudoClass> revealListener = change -> revealed.set(change.getSet().contains(REVEALED));

    private static final String DOT = "\u2022";
    static final PseudoClass REVEALED = PseudoClass.getPseudoClass("revealed");
    private static final CssMetaData<TextField, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.motion : null);
    private static final CssMetaData<TextField, Boolean> HANDLES_CROSS = TextTouch.crossMetaData(
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.handlesCross : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(TextFieldSkin.getClassCssMetaData());
        list.add(MOTION);
        list.add(HANDLES_CROSS);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
