package us.hebi.mobile.ui.host.android;

import android.content.Context;
import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.Selection;
import android.view.KeyEvent;
import android.view.View;
import android.view.autofill.AutofillManager;
import android.view.autofill.AutofillValue;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.CompletionInfo;
import android.view.inputmethod.CorrectionInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * FxActivity's side of TextInput in the image: the editor that the software keyboard works on for the
 * node that takes text, which outlives a recreated activity, and the keyboard and autofill it asks for.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class FxTextInput {

    FxTextInput(FxActivity activity) {
        this.activity = activity;
    }

    void textInput(final int kind, final boolean multiLine) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                textKind = kind;
                textMultiLine = multiLine;
                backEndsSelection();
                offerAutofill();
                InputMethodManager keyboards = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (kind == TEXT_NONE) {
                    keyboards.hideSoftInputFromWindow(activity.view.getWindowToken(), 0);
                    return;
                }
                activity.view.requestFocus();
                keyboards.restartInput(activity.view);
                keyboards.showSoftInput(activity.view, 0);
            }
        });
    }

    void textShow() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (textKind != TEXT_NONE) {
                    activity.view.requestFocus();
                    ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(activity.view, 0);
                }
            }
        });
    }

    void textState(final int version, final String state, final int selectionStart, final int selectionEnd) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                textVersion = version;
                boolean kept = state.contentEquals(text) && BaseInputConnection.getComposingSpanStart(text) < 0;
                if (!kept) {
                    text.replace(0, text.length(), state);
                    BaseInputConnection.removeComposingSpans(text);
                }
                Selection.setSelection(text, Math.min(selectionStart, text.length()), Math.min(selectionEnd, text.length()));
                sentText = state;
                sentSelectionStart = Selection.getSelectionStart(text);
                sentSelectionEnd = Selection.getSelectionEnd(text);
                sentComposingStart = BaseInputConnection.getComposingSpanStart(text);
                sentComposingEnd = BaseInputConnection.getComposingSpanEnd(text);
                backEndsSelection();
                if (textKind == TEXT_NONE) {
                    return;
                }
                InputMethodManager keyboards = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (kept) {
                    tellKeyboard(keyboards);
                } else {
                    keyboards.restartInput(activity.view);
                }
            }
        });
    }

    InputConnection onCreateInputConnection(EditorInfo attributes) {
        if (textKind == TEXT_NONE) {
            return null;
        }
        extracting = false;
        attributes.inputType = inputType(textKind);
        // no editor of the keyboard's own over the app in landscape
        attributes.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN;
        // the action most apps have, Compose's default: Done on one line, a return key for a new line on more
        if (!textMultiLine) {
            attributes.imeOptions |= EditorInfo.IME_ACTION_DONE;
        } else if ((attributes.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT) {
            attributes.inputType |= InputType.TYPE_TEXT_FLAG_MULTI_LINE;
            attributes.imeOptions |= EditorInfo.IME_FLAG_NO_ENTER_ACTION;
        }
        attributes.initialSelStart = Selection.getSelectionStart(text);
        attributes.initialSelEnd = Selection.getSelectionEnd(text);
        // the keyboard suggests from the words around the caret before it asks for them, a long text only near the caret
        if (Build.VERSION.SDK_INT >= 30) {
            int from = Math.max(0, Math.min(attributes.initialSelStart, attributes.initialSelEnd) - SURROUNDING_CHARS);
            int to = Math.min(text.length(), Math.max(attributes.initialSelStart, attributes.initialSelEnd) + SURROUNDING_CHARS);
            attributes.setInitialSurroundingSubText(text.subSequence(from, to), from);
        }
        TextConnection connection = new TextConnection(activity.view);
        attributes.initialCapsMode = connection.getCursorCapsMode(attributes.inputType);
        return connection;
    }

    // Autofill only for a one-time code and a phone number, nothing else of the app is offered or saved
    int getAutofillType() {
        return autofilled() ? View.AUTOFILL_TYPE_TEXT : View.AUTOFILL_TYPE_NONE;
    }

    AutofillValue getAutofillValue() {
        return autofilled() ? AutofillValue.forText(text.toString()) : null;
    }

    void autofill(AutofillValue value) {
        if (autofilled() && value.isText()) {
            text.replace(0, text.length(), value.getTextValue());
            BaseInputConnection.removeComposingSpans(text);
            Selection.setSelection(text, text.length());
            sendText();
            ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(activity.view);
        }
    }

    private static int inputType(int kind) {
        switch (kind) {
            case TEXT_PASSWORD:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
            case TEXT_NUMBER:
            case TEXT_ONE_TIME_CODE:
                return InputType.TYPE_CLASS_NUMBER;
            case TEXT_DECIMAL:
                return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
            case TEXT_SIGNED_DECIMAL:
                return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
            case TEXT_PHONE:
                return InputType.TYPE_CLASS_PHONE;
            case TEXT_EMAIL:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
            case TEXT_URL:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI;
            case TEXT_DATE:
                // Samsung's date keypad has digits only, without the separator of the date (S20)
                return InputType.TYPE_CLASS_TEXT;
            case TEXT_CHARACTERS:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS;
            default:
                return InputType.TYPE_CLASS_TEXT;
        }
    }

    // The state the keyboard brought the editor to, for TextInput in the image to apply to the node
    void sendText() {
        String state = text.toString();
        int selectionStart = Selection.getSelectionStart(text);
        int selectionEnd = Selection.getSelectionEnd(text);
        int composingStart = BaseInputConnection.getComposingSpanStart(text);
        int composingEnd = BaseInputConnection.getComposingSpanEnd(text);
        if (state.equals(sentText) && selectionStart == sentSelectionStart && selectionEnd == sentSelectionEnd
                && composingStart == sentComposingStart && composingEnd == sentComposingEnd) {
            return;
        }
        sentText = state;
        sentSelectionStart = selectionStart;
        sentSelectionEnd = selectionEnd;
        sentComposingStart = composingStart;
        sentComposingEnd = composingEnd;
        FxActivity.nativeTextEdited(textVersion, state, Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd),
                Math.min(composingStart, composingEnd), Math.max(composingStart, composingEnd));
        tellKeyboard((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE));
        backEndsSelection();
    }

    // The autofill service's code from a message for a one-time code, the phone number from the contact card for a
    // phone number. The view keeps the focus from field to field, so it enters and leaves autofill itself
    private void offerAutofill() {
        AutofillManager autofill = activity.getSystemService(AutofillManager.class);
        if (autofill == null) {
            return;
        }
        if (autofilled()) {
            activity.view.setAutofillHints(textKind == TEXT_PHONE ? View.AUTOFILL_HINT_PHONE : AUTOFILL_HINT_SMS_OTP);
            autofill.notifyViewEntered(activity.view);
        } else {
            autofill.notifyViewExited(activity.view);
        }
    }

    private static boolean autofilled() {
        return textKind == TEXT_ONE_TIME_CODE || textKind == TEXT_PHONE;
    }

    // onKeyPreIme's on Android 13 and later, whose back reaches no key handler with enableOnBackInvokedCallback.
    // Above the keyboard's own callback, which hides it
    void backEndsSelection() {
        boolean selected = textKind != TEXT_NONE && Selection.getSelectionStart(text) != Selection.getSelectionEnd(text);
        if (Build.VERSION.SDK_INT < 33 || selected == (selectionBack != null)) {
            return;
        }
        if (selected) {
            selectionBack = new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    FxActivity.nativeTextBack();
                }
            };
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, selectionBack);
        } else {
            activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(selectionBack);
            selectionBack = null;
        }
    }

    // What an editor owes the keyboard after every change, whoever made it
    private void tellKeyboard(InputMethodManager keyboards) {
        keyboards.updateSelection(activity.view, sentSelectionStart, sentSelectionEnd, sentComposingStart, sentComposingEnd);
        if (extracting) {
            keyboards.updateExtractedText(activity.view, extractedToken, extractedText());
        }
    }

    private static ExtractedText extractedText() {
        ExtractedText extracted = new ExtractedText();
        extracted.text = text.toString();
        extracted.partialStartOffset = -1;
        extracted.partialEndOffset = -1;
        extracted.selectionStart = Selection.getSelectionStart(text);
        extracted.selectionEnd = Selection.getSelectionEnd(text);
        return extracted;
    }

    /**
     * The editor the software keyboard works on: the text, selection and composed text of the
     * node that has the focus in JavaFX, as TextInput in the image sent them. The keyboard edits
     * it with its predictions and corrections, and every state it leaves behind goes back to the
     * image, at the end of a batch if the keyboard makes one.
     */
    private final class TextConnection extends BaseInputConnection {

        TextConnection(View view) {
            super(view, true);
        }

        @Override
        public Editable getEditable() {
            return text;
        }

        // The whole text with the absolute place of the caret, which the keyboard can ask to be kept told of
        @Override
        public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
            if ((flags & GET_EXTRACTED_TEXT_MONITOR) != 0 && request != null) {
                extracting = true;
                extractedToken = request.token;
            }
            return extractedText();
        }

        @Override
        public boolean beginBatchEdit() {
            batches++;
            return true;
        }

        @Override
        public boolean endBatchEdit() {
            if (batches > 0 && --batches == 0) {
                sendText();
            }
            return batches > 0;
        }

        private boolean edited(boolean result) {
            if (batches == 0) {
                sendText();
            }
            return result;
        }

        // JavaFX takes a new line as the key, which is the action of a text field
        @Override
        public boolean commitText(CharSequence committed, int newCursorPosition) {
            if (committed != null && "\n".contentEquals(committed)) {
                sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
                sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
                return true;
            }
            return edited(super.commitText(committed, newCursorPosition));
        }

        // Done sends the key as before, then the keyboard goes, the focus stays in JavaFX and a tap on the node
        // brings the keyboard back
        @Override
        public boolean performEditorAction(int action) {
            boolean sent = super.performEditorAction(action);
            if (action == EditorInfo.IME_ACTION_DONE) {
                ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(activity.view.getWindowToken(), 0);
            }
            return sent;
        }

        @Override
        public boolean commitCompletion(CompletionInfo completion) {
            return edited(super.commitCompletion(completion));
        }

        @Override
        public boolean commitCorrection(CorrectionInfo correction) {
            return edited(super.commitCorrection(correction));
        }

        @Override
        public boolean setComposingText(CharSequence composing, int newCursorPosition) {
            return edited(super.setComposingText(composing, newCursorPosition));
        }

        @Override
        public boolean setComposingRegion(int start, int end) {
            return edited(super.setComposingRegion(start, end));
        }

        @Override
        public boolean finishComposingText() {
            return edited(super.finishComposingText());
        }

        @Override
        public boolean setSelection(int start, int end) {
            return edited(super.setSelection(start, end));
        }

        // A node that does not tell its text has more before the caret than the editor knows of
        @Override
        public boolean deleteSurroundingText(int beforeLength, int afterLength) {
            for (int i = Math.max(0, Selection.getSelectionStart(text)); i < beforeLength; i++) {
                FxActivity.nativeKey(FxActivity.KEY_PRESS, FxActivity.VK_BACKSPACE, FxActivity.NO_CHARS, 0);
                FxActivity.nativeKey(FxActivity.KEY_RELEASE, FxActivity.VK_BACKSPACE, FxActivity.NO_CHARS, 0);
            }
            return edited(super.deleteSurroundingText(beforeLength, afterLength));
        }

        @Override
        public boolean deleteSurroundingTextInCodePoints(int beforeLength, int afterLength) {
            return edited(super.deleteSurroundingTextInCodePoints(beforeLength, afterLength));
        }

        private int batches;

    }

    private final FxActivity activity;

    // UI thread only: the editor, the node's state it is based on and what the image knows of it
    static final Editable text = Editable.Factory.getInstance().newEditable("");
    static int textKind;
    private static boolean textMultiLine;
    private static int textVersion;
    private static String sentText = "";
    private static int sentSelectionStart;
    private static int sentSelectionEnd;
    private static int sentComposingStart = -1;
    private static int sentComposingEnd = -1;
    private static boolean extracting; // the keyboard asked to be kept told of the whole text
    private static int extractedToken;
    private OnBackInvokedCallback selectionBack; // while the editor has a selection, Android 13 and later

    private static final int SURROUNDING_CHARS = 1024; // each side of the selection, EditorInfo keeps no more for a long text

    // MobileTheme.Keys in the image, by its order
    static final int TEXT_NONE = 0;
    private static final int TEXT_PASSWORD = 2;
    private static final int TEXT_NUMBER = 3;
    private static final int TEXT_DECIMAL = 4;
    private static final int TEXT_SIGNED_DECIMAL = 5;
    private static final int TEXT_PHONE = 6;
    private static final int TEXT_EMAIL = 7;
    private static final int TEXT_URL = 8;
    private static final int TEXT_DATE = 9;
    private static final int TEXT_ONE_TIME_CODE = 10;
    private static final int TEXT_CHARACTERS = 11;
    private static final String AUTOFILL_HINT_SMS_OTP = "smsOTPCode"; // androidx HintConstants', the platform has none

}
