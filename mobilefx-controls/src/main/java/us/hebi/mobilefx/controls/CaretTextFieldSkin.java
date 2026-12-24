package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.SetChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableObjectProperty;
import javafx.event.EventHandler;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.TextFieldSkin;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.KeyEvent;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.text.BreakIterator;
import java.util.List;
import java.util.Objects;

/**
 * TextFieldSkin with the features of the text fields on the phones:
 * <ul>
 * <li>a caret in the tint that blinks as set by -mobile-motion ({@link Caret})</li>
 * <li>handles at the ends of a selection ({@link SelectionHandles})</li>
 * <li>touch editing with the edit menu ({@link TextTouch})</li>
 * <li>the inline predictions of iOS, drawn like the placeholder ({@link PredictionPainter})</li>
 * </ul>
 * PasswordField uses this skin too. It shows the same dots as the phones, or the text while it has the pseudo-class
 * "revealed". Two CSS properties control whether the last typed character is visible for a moment:
 * <ul>
 * <li>-mobile-reveal-last-typed shows the character for 1.5 s if Show passwords is on in the system. Both themes set
 * it. TextObfuscationMode.System in Compose and the secure entry in UIKit do the same.</li>
 * <li>-mobile-reveal-over-selection is false in the iOS theme, so a character that replaces a selection is not
 * shown</li>
 * </ul>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextField.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CaretTextFieldSkin extends TextFieldSkin {

    public CaretTextFieldSkin(TextField control) {
        super(control);
        caret = Objects.requireNonNull(Caret.create(control, getChildren(), motion), "TextFieldSkin has no caret path");
        handles = Objects.requireNonNull(SelectionHandles.create(control, getChildren(), motion), "TextFieldSkin has no text");
        touch = new TextTouch(control, handles, this::getIndex, motion, handlesCross);
        // the same fill that TextFieldSkin uses for selected text
        prediction = new PredictionPainter(control, handles.getTextNode(), Bindings.createObjectBinding(
                () -> control.isFocused() ? highlightTextFillProperty().get() : textFillProperty().get(),
                highlightTextFillProperty(), textFillProperty(), control.focusedProperty()), promptTextFillProperty());
        if (control instanceof PasswordField) {
            // TextFieldSkin masks the text only when it changes
            control.getPseudoClassStates().addListener(revealListener);
            revealed.set(control.getPseudoClassStates().contains(REVEALED));
            control.textProperty().addListener(typedListener);
            handles.getTextNode().textProperty().bind(Bindings.createStringBinding(
                    () -> maskText(control.textProperty().getValueSafe()), control.textProperty(), revealed, lastTyped));
            // the layout has to place the text again, and a change listener reads the value so that every change is
            // reported
            registerChangeListener(revealed, obs -> control.requestLayout());
            registerChangeListener(lastTyped, obs -> control.requestLayout());
            registerChangeListener(control.focusedProperty(), obs -> hideLastTyped());
            control.addEventFilter(KeyEvent.KEY_TYPED, startTyping);
            control.addEventHandler(KeyEvent.KEY_TYPED, endTyping);
        }
    }

    // wraps the input method handler of TextInputControlSkin, which runs after all added handlers
    @Override
    public void install() {
        super.install();
        var control = getSkinnable();
        if (control instanceof PasswordField) {
            wrappedInputMethod = control.getOnInputMethodTextChanged();
            control.setOnInputMethodTextChanged(typedInputMethod);
        }
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // The class Caret does the blinking instead. The Timeline of TextInputControlSkin starts whenever the caret moves,
    // even without the focus, and pulses in every frame.
    @Override
    public void setCaretAnimating(boolean value) {
        super.setCaretAnimating(false);
    }

    // UIKit's secure text entry and Android's PasswordTransformationMethod both mask with U+2022. The fonts of Android
    // have no glyph for the stock U+25CF.
    @Override
    protected String maskText(String text) {
        boolean masked = getSkinnable() instanceof PasswordField && !getSkinnable().getPseudoClassStates().contains(REVEALED);
        if (!masked) {
            return text;
        }
        // One dot per UTF-16 unit, because TextFieldSkin maps the caret and hits by index. The property is null when
        // the constructor of TextFieldSkin calls this.
        int start = lastTyped == null ? -1 : lastTyped.get();
        if (start < 0 || start >= text.length()) {
            return DOT.repeat(text.length());
        }
        // The grapheme that starts at this index. A mark that was typed onto the character before does not start one,
        // so nothing is shown, as with OutputTransformationPerGlyph in Compose.
        var graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(text);
        if (!graphemes.isBoundary(start)) {
            return DOT.repeat(text.length());
        }
        int end = graphemes.following(start);
        return DOT.repeat(start) + text.substring(start, end) + DOT.repeat(text.length() - end);
    }

    // As BasicSecureTextField in Compose. The character only shows if a single grapheme was typed at the caret or over
    // the selection (not over a selection in UIKit) while the field has the focus. It does not show after setText or
    // undo. Compose also shows it after a paste, but this skin does not. The selection is still the one from before the
    // change, because TextInputControl selects after the content has fired.
    private void onTextChanged(String before, String after) {
        var selection = getSkinnable().getSelection();
        int at = selection.getStart();
        int end = selection.getEnd();
        int added = after.length() - (before.length() - (end - at));
        boolean typed = typing && added > 0
                && after.regionMatches(0, before, 0, at) && after.regionMatches(at + added, before, end, before.length() - end)
                && isOneGrapheme(after.substring(at, at + added));
        if (typed && revealLastTyped.get() && (end == at || revealOverSelection.get())
                && getSkinnable().isFocused() && MobileTheme.isSystemShowPasswords()) {
            if (lastTyped.get() != at) {
                lastTyped.set(at);
                hideTyped.start(REVEAL_DURATION);
            }
        } else {
            hideLastTyped();
        }
    }

    private static boolean isOneGrapheme(String inserted) {
        var graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(inserted);
        return graphemes.following(0) == inserted.length();
    }

    private void hideLastTyped() {
        hideTyped.stop();
        lastTyped.set(-1);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        handles.invalidate();
    }

    TextTouch getTextTouch() {
        return touch;
    }

    @Override
    public void dispose() {
        getSkinnable().getPseudoClassStates().removeListener(revealListener);
        getSkinnable().textProperty().removeListener(typedListener);
        getSkinnable().removeEventFilter(KeyEvent.KEY_TYPED, startTyping);
        getSkinnable().removeEventHandler(KeyEvent.KEY_TYPED, endTyping);
        if (getSkinnable().getOnInputMethodTextChanged() == typedInputMethod) {
            getSkinnable().setOnInputMethodTextChanged(wrappedInputMethod);
        }
        hideTyped.stop();
        prediction.dispose();
        touch.dispose();
        handles.dispose();
        caret.dispose();
        super.dispose();
    }

    private final Caret caret;
    private final SelectionHandles handles;
    private final TextTouch touch;
    private final PredictionPainter prediction;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableBooleanProperty handlesCross = TextTouch.createHandlesCrossProperty(this, HANDLES_CROSS);
    private final BooleanProperty revealed = new SimpleBooleanProperty();
    private final SetChangeListener<PseudoClass> revealListener = change -> revealed.set(change.getSet().contains(REVEALED));
    private final StyleableBooleanProperty revealLastTyped = new SimpleStyleableBooleanProperty(REVEAL_LAST_TYPED, this, "revealLastTyped", false);
    private final StyleableBooleanProperty revealOverSelection = new SimpleStyleableBooleanProperty(REVEAL_OVER_SELECTION, this, "revealOverSelection", true);
    // the first UTF-16 unit of the grapheme shown, -1 for none
    private final IntegerProperty lastTyped = new SimpleIntegerProperty(-1);
    private final Delay hideTyped = new Delay(() -> lastTyped.set(-1));
    private final ChangeListener<String> typedListener = (obs, before, after) -> onTextChanged(
            Objects.requireNonNullElse(before, ""), Objects.requireNonNullElse(after, ""));
    // while a key or the input method of the keyboard edits the text
    private boolean typing;
    private final EventHandler<KeyEvent> startTyping = event -> typing = true;
    private final EventHandler<KeyEvent> endTyping = event -> typing = false;
    private EventHandler<? super InputMethodEvent> wrappedInputMethod;
    private final EventHandler<InputMethodEvent> typedInputMethod = event -> {
        typing = true;
        try {
            wrappedInputMethod.handle(event);
        } finally {
            typing = false;
        }
    };

    private static final String DOT = "\u2022";
    // Compose's LAST_TYPED_CHARACTER_REVEAL_DURATION_MILLIS
    private static final Duration REVEAL_DURATION = Duration.millis(1500);
    static final PseudoClass REVEALED = PseudoClass.getPseudoClass("revealed");
    private static final CssMetaData<TextField, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.motion : null);
    private static final CssMetaData<TextField, Boolean> HANDLES_CROSS = TextTouch.createCrossMetaData(
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.handlesCross : null);
    private static final CssMetaData<TextField, Boolean> REVEAL_LAST_TYPED = Css.createBoolean("-mobile-reveal-last-typed", false,
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.revealLastTyped : null);
    private static final CssMetaData<TextField, Boolean> REVEAL_OVER_SELECTION = Css.createBoolean("-mobile-reveal-over-selection", true,
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.revealOverSelection : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(TextFieldSkin.getClassCssMetaData(),
            MOTION, HANDLES_CROSS, REVEAL_LAST_TYPED, REVEAL_OVER_SELECTION);

}
