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
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * TextField's own skin with the caret in the tint, blinking by -mobile-motion ({@link Caret}), the
 * phones' handles at the ends of a selection ({@link SelectionHandles}) and their touch editing with the
 * edit menu ({@link TextTouch}), and iOS's inline prediction like the placeholder ({@link PredictionPaint}).
 * PasswordField uses it too, with the phones' dot, and shows its text while it has the pseudo-class "revealed".
 * With -mobile-reveal-last-typed, which both themes set, it shows the last typed character for 1.5 s while the
 * system's Show passwords is on, as Compose's TextObfuscationMode.System and UIKit's secure entry. With
 * -mobile-reveal-over-selection false, as in iOS's theme, a character typed over a selection is not shown.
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
            control.textProperty().addListener(typedListener);
            handles.text().textProperty().bind(Bindings.createStringBinding(
                    () -> maskText(control.textProperty().getValueSafe()), control.textProperty(), revealed, lastTyped));
            // whose layout places the text anew, a change listener keeps the flag firing
            registerChangeListener(revealed, obs -> control.requestLayout());
            registerChangeListener(lastTyped, obs -> control.requestLayout());
            registerChangeListener(control.focusedProperty(), obs -> hideLastTyped());
            control.addEventFilter(KeyEvent.KEY_TYPED, startTyping);
            control.addEventHandler(KeyEvent.KEY_TYPED, endTyping);
        }
    }

    // TextInputControlSkin's input method handler, which runs after every added one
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
        if (!masked) {
            return text;
        }
        // per UTF-16 unit, TextFieldSkin maps the caret and hits by index. Null from TextFieldSkin's constructor
        int start = lastTyped == null ? -1 : lastTyped.get();
        if (start < 0 || start >= text.length()) {
            return DOT.repeat(text.length());
        }
        // the grapheme that starts there in the whole text, none for a mark typed onto the one before, as Compose's
        // OutputTransformationPerGlyph
        var graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(text);
        if (!graphemes.isBoundary(start)) {
            return DOT.repeat(text.length());
        }
        int end = graphemes.following(start);
        return DOT.repeat(start) + text.substring(start, end) + DOT.repeat(text.length() - end);
    }

    // Compose's BasicSecureTextField: only one grapheme typed at the caret or over the selection (UIKit's not over a
    // selection), with the field focused, and no setText or undo. Compose's paste reveals too, this one does not. The
    // selection is still the one before the change, TextInputControl selects after its content fires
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

    TextTouch touch() {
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
    private final PredictionPaint prediction;
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableBooleanProperty handlesCross = TextTouch.crossProperty(this, HANDLES_CROSS);
    private final BooleanProperty revealed = new SimpleBooleanProperty();
    private final SetChangeListener<PseudoClass> revealListener = change -> revealed.set(change.getSet().contains(REVEALED));
    private final StyleableBooleanProperty revealLastTyped = new SimpleStyleableBooleanProperty(REVEAL_LAST_TYPED, this, "revealLastTyped", false);
    private final StyleableBooleanProperty revealOverSelection = new SimpleStyleableBooleanProperty(REVEAL_OVER_SELECTION, this, "revealOverSelection", true);
    // the first UTF-16 unit of the grapheme shown, -1 for none
    private final IntegerProperty lastTyped = new SimpleIntegerProperty(-1);
    private final Delay hideTyped = new Delay(() -> lastTyped.set(-1));
    private final ChangeListener<String> typedListener = (obs, before, after) -> onTextChanged(
            Objects.requireNonNullElse(before, ""), Objects.requireNonNullElse(after, ""));
    // while a key or the keyboard's input method edits the text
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
    private static final CssMetaData<TextField, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.motion : null);
    private static final CssMetaData<TextField, Boolean> HANDLES_CROSS = TextTouch.crossMetaData(
            control -> control.getSkin() instanceof CaretTextFieldSkin skin ? skin.handlesCross : null);
    private static final CssMetaData<TextField, Boolean> REVEAL_LAST_TYPED = new CssMetaData<>("-mobile-reveal-last-typed",
            StyleConverter.getBooleanConverter(), false) {
        @Override
        public boolean isSettable(TextField control) {
            return control.getSkin() instanceof CaretTextFieldSkin skin && !skin.revealLastTyped.isBound();
        }

        @Override
        public StyleableProperty<Boolean> getStyleableProperty(TextField control) {
            return control.getSkin() instanceof CaretTextFieldSkin skin ? skin.revealLastTyped : Skins.detached(this);
        }
    };
    private static final CssMetaData<TextField, Boolean> REVEAL_OVER_SELECTION = new CssMetaData<>("-mobile-reveal-over-selection",
            StyleConverter.getBooleanConverter(), true) {
        @Override
        public boolean isSettable(TextField control) {
            return control.getSkin() instanceof CaretTextFieldSkin skin && !skin.revealOverSelection.isBound();
        }

        @Override
        public StyleableProperty<Boolean> getStyleableProperty(TextField control) {
            return control.getSkin() instanceof CaretTextFieldSkin skin ? skin.revealOverSelection : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(TextFieldSkin.getClassCssMetaData());
        list.add(MOTION);
        list.add(HANDLES_CROSS);
        list.add(REVEAL_LAST_TYPED);
        list.add(REVEAL_OVER_SELECTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
