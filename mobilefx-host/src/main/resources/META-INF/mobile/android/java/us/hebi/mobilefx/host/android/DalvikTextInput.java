package us.hebi.mobilefx.host.android;

import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.Selection;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.method.TextKeyListener;
import android.util.Log;
import android.util.SparseArray;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewStructure;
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
import android.widget.EditText;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.ArrayList;
import java.util.List;

/**
 * FxActivity's side of TextInput in the image: the editor that the software keyboard works on for the
 * node that takes text, which outlives a recreated activity, and the keyboard it asks for. The fields of
 * its form, which AutofillForm in the image sends, are virtual views of the surface for the autofill service.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class DalvikTextInput {

    DalvikTextInput(FxActivity activity) {
        this.activity = activity;
    }

    void setKeyboardType(final int kind, final int returnKey, final boolean autocorrect, final int capitalization, final int contentType,
                   final boolean multiLine) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                textKind = kind;
                textReturnKey = returnKey;
                textAutocorrect = autocorrect;
                textCapitalization = capitalization;
                textMultiLine = multiLine;
                setBackEndsSelection(hasSelection());
                requestAutofill();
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

    void reopenKeyboard() {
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

    void setKeyboardText(final int version, final String state, final int selectionStart, final int selectionEnd) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                textVersion = version;
                boolean kept = state.contentEquals(text) && BaseInputConnection.getComposingSpanStart(text) < 0;
                if (!kept) {
                    text.replace(0, text.length(), state);
                    BaseInputConnection.removeComposingSpans(text);
                    notifyAutofillValueChanged();
                }
                Selection.setSelection(text, Math.min(selectionStart, text.length()), Math.min(selectionEnd, text.length()));
                sentText = state;
                sentSelectionStart = Selection.getSelectionStart(text);
                sentSelectionEnd = Selection.getSelectionEnd(text);
                sentComposingStart = BaseInputConnection.getComposingSpanStart(text);
                sentComposingEnd = BaseInputConnection.getComposingSpanEnd(text);
                setBackEndsSelection(hasSelection());
                if (textKind == TEXT_NONE) {
                    return;
                }
                InputMethodManager keyboards = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (kept) {
                    notifyKeyboard(keyboards);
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
        attributes.inputType = getInputType(textKind);
        if ((attributes.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT) {
            attributes.inputType |= getCapitalizationFlag(textCapitalization);
            // the variations for email, web address, and password already have no corrections, and their suggestion
            // strip offers autofill
            if (textAutocorrect) {
                attributes.inputType |= InputType.TYPE_TEXT_FLAG_AUTO_CORRECT;
            } else if ((attributes.inputType & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_NORMAL) {
                attributes.inputType |= InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
            }
        }
        // no editor of the keyboard's own over the app in landscape
        attributes.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN;
        // the node's action, by default the one most apps have, Compose's: Done on one line, a return key for a new
        // line on more, whose set action is the key as Compose's imeAction without singleLine
        if (!textMultiLine || textReturnKey != RETURN_DEFAULT) {
            attributes.imeOptions |= getImeAction(textReturnKey);
        }
        if (textMultiLine && (attributes.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT) {
            attributes.inputType |= InputType.TYPE_TEXT_FLAG_MULTI_LINE;
            if (textReturnKey == RETURN_DEFAULT) {
                attributes.imeOptions |= EditorInfo.IME_FLAG_NO_ENTER_ACTION;
            }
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

    // AutofillForm in the image, from its FX thread: the fields of the node's form, before its state and keyboard
    void setAutofillForm(final String encoded) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                List<FormField> taken = new ArrayList<FormField>();
                for (String line : encoded.split("\n")) {
                    String[] fields = line.split("\t", 8);
                    if (fields.length == 8 && getAutofillHint(Integer.parseInt(fields[1])) != null) {
                        taken.add(new FormField(fields));
                    }
                }
                form = taken;
            }
        });
    }

    // AutofillForm in the image, from its FX thread: the form was submitted or went, the service may offer to save it
    void commitAutofill() {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                AutofillManager autofill = activity.getSystemService(AutofillManager.class);
                if (autofill != null) {
                    autofill.commit();
                }
            }
        });
    }

    // Autofill only for the fields of a form, nothing else of the app is offered or saved. Their texts go to the
    // service as an EditText's do, a password's too, marked as the user's
    void onProvideAutofillVirtualStructure(ViewStructure structure) {
        int index = structure.addChildCount(form.size());
        for (FormField field : form) {
            ViewStructure child = structure.newChild(index++);
            Rect bounds = getBoundsInView(field);
            child.setAutofillId(structure.getAutofillId(), field.id);
            child.setAutofillHints(new String[]{getAutofillHint(field.contentType)});
            child.setAutofillType(View.AUTOFILL_TYPE_TEXT);
            child.setAutofillValue(AutofillValue.forText(field.value));
            child.setDataIsSensitive(true);
            child.setClassName(EditText.class.getName());
            child.setInputType(field.contentType == CONTENT_PASSWORD || field.contentType == CONTENT_NEW_PASSWORD
                    ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT);
            child.setDimens(bounds.left, bounds.top, 0, 0, bounds.width(), bounds.height());
            child.setVisibility(View.VISIBLE);
            child.setEnabled(true);
            child.setFocusable(true);
            child.setFocused(field.focused);
        }
    }

    // The service's values, which the image puts into the fields of those ids
    void autofill(SparseArray<AutofillValue> values) {
        for (int i = 0; i < values.size(); i++) {
            AutofillValue value = values.valueAt(i);
            if (value.isText() && findField(values.keyAt(i)) != null) {
                FxActivity.nativeAutofilled(values.keyAt(i), value.getTextValue().toString());
            }
        }
    }

    private static int getImeAction(int returnKey) {
        switch (returnKey) {
            case RETURN_GO:
                return EditorInfo.IME_ACTION_GO;
            case RETURN_SEARCH:
                return EditorInfo.IME_ACTION_SEARCH;
            case RETURN_SEND:
                return EditorInfo.IME_ACTION_SEND;
            case RETURN_NEXT:
                return EditorInfo.IME_ACTION_NEXT;
            default:
                return EditorInfo.IME_ACTION_DONE;
        }
    }

    private static int getInputType(int kind) {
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
            default:
                return InputType.TYPE_CLASS_TEXT;
        }
    }

    private static int getCapitalizationFlag(int capitalization) {
        switch (capitalization) {
            case CAPS_WORDS:
                return InputType.TYPE_TEXT_FLAG_CAP_WORDS;
            case CAPS_SENTENCES:
                return InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
            case CAPS_CHARACTERS:
                return InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS;
            default:
                return 0;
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
        notifyAutofillValueChanged();
        FxActivity.nativeTextEdited(textVersion, state, Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd),
                Math.min(composingStart, composingEnd), Math.max(composingStart, composingEnd));
        notifyKeyboard((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE));
        setBackEndsSelection(hasSelection());
    }

    // Requests suggestions from the autofill service for the form of the node, e.g. a saved username and password
    // together, a one-time code from a message, or the phone number from the contact card. The view keeps the focus
    // when the user moves to another field, so entering and leaving a field has to be reported here
    private void requestAutofill() {
        AutofillManager autofill = activity.getSystemService(AutofillManager.class);
        if (autofill == null) {
            return;
        }
        FormField field = textKind == TEXT_NONE ? null : findFocusedField();
        if (entered != NO_FIELD && (field == null || field.id != entered)) {
            autofill.notifyViewExited(activity.view, entered);
        }
        entered = field == null ? NO_FIELD : field.id;
        if (field != null) {
            int[] origin = new int[2];
            activity.view.getLocationOnScreen(origin);
            Rect bounds = getBoundsInView(field);
            bounds.offset(origin[0], origin[1]);
            autofill.notifyViewEntered(activity.view, field.id, bounds);
        }
    }

    // Reports what the user typed into the field, which the service saves at the end
    private void notifyAutofillValueChanged() {
        FormField field = findFocusedField();
        String now = text.toString();
        if (field == null || now.equals(field.value)) {
            return;
        }
        field.value = now;
        AutofillManager autofill = activity.getSystemService(AutofillManager.class);
        if (autofill != null) {
            autofill.notifyValueChanged(activity.view, field.id, AutofillValue.forText(now));
        }
    }

    private static FormField findFocusedField() {
        for (FormField field : form) {
            if (field.focused) {
                return field;
            }
        }
        return null;
    }

    private static FormField findField(int id) {
        for (FormField field : form) {
            if (field.id == id) {
                return field;
            }
        }
        return null;
    }

    // [view px]
    private Rect getBoundsInView(FormField field) {
        float density = activity.density;
        return new Rect(Math.round(field.x * density), Math.round(field.y * density),
                Math.round((field.x + field.width) * density), Math.round((field.y + field.height) * density));
    }

    // The hints from View, otherwise from HintConstants in androidx. Null for a web address, which has no hint
    private static String getAutofillHint(int contentType) {
        switch (contentType) {
            case CONTENT_USERNAME:
                return View.AUTOFILL_HINT_USERNAME;
            case CONTENT_PASSWORD:
                return View.AUTOFILL_HINT_PASSWORD;
            case CONTENT_NEW_PASSWORD:
                return AUTOFILL_HINT_NEW_PASSWORD;
            case CONTENT_ONE_TIME_CODE:
                return AUTOFILL_HINT_SMS_OTP;
            case CONTENT_EMAIL:
                return View.AUTOFILL_HINT_EMAIL_ADDRESS;
            case CONTENT_PHONE:
                return View.AUTOFILL_HINT_PHONE;
            case CONTENT_NAME:
                return View.AUTOFILL_HINT_NAME;
            case CONTENT_GIVEN_NAME:
                return AUTOFILL_HINT_PERSON_GIVEN_NAME;
            case CONTENT_FAMILY_NAME:
                return AUTOFILL_HINT_PERSON_FAMILY_NAME;
            case CONTENT_STREET_ADDRESS:
                return AUTOFILL_HINT_STREET_ADDRESS;
            case CONTENT_POSTAL_CODE:
                return View.AUTOFILL_HINT_POSTAL_CODE;
            case CONTENT_CREDIT_CARD_NUMBER:
                return View.AUTOFILL_HINT_CREDIT_CARD_NUMBER;
            default:
                return null;
        }
    }

    // onKeyPreIme's on Android 13 and later, whose back reaches no key handler with enableOnBackInvokedCallback.
    // Above the keyboard's own callback, which hides it
    void setBackEndsSelection(boolean selected) {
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

    // Selected text in a node that takes text
    boolean hasSelection() {
        return textKind != TEXT_NONE && Selection.getSelectionStart(text) != Selection.getSelectionEnd(text);
    }

    // Reports the new state, which the keyboard expects after every change regardless of the source
    private void notifyKeyboard(InputMethodManager keyboards) {
        keyboards.updateSelection(activity.view, sentSelectionStart, sentSelectionEnd, sentComposingStart, sentComposingEnd);
        if (extracting) {
            keyboards.updateExtractedText(activity.view, extractedToken, createExtractedText());
        }
    }

    private static ExtractedText createExtractedText() {
        ExtractedText extracted = new ExtractedText();
        extracted.text = text.toString();
        extracted.partialStartOffset = -1;
        extracted.partialEndOffset = -1;
        extracted.selectionStart = Selection.getSelectionStart(text);
        extracted.selectionEnd = Selection.getSelectionEnd(text);
        return extracted;
    }

    // The start of the text that a backspace at the caret deletes, from the same key listener as in EditText. Deletes a
    // whole emoji sequence, flag, or keycap, but only the mark of a combined character
    static int findBackspaceStart(View view, CharSequence text, int caret) {
        Editable before = new SpannableStringBuilder(TextUtils.substring(text, 0, caret));
        Selection.setSelection(before, caret);
        TextKeyListener.getInstance().backspace(view, before, KeyEvent.KEYCODE_DEL, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
        return before.length();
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
            return createExtractedText();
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

        private boolean sendUnlessInBatch(boolean result) {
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
            return sendUnlessInBatch(super.commitText(committed, newCursorPosition));
        }

        // The action sends the key as before, then the keyboard goes, the focus stays in JavaFX and a tap on the node
        // brings the keyboard back. After Next the image moves the focus with the keyboard up. A multi-line node keeps
        // it for Go, Search and Send, as Compose's default keyboard actions
        @Override
        public boolean performEditorAction(int action) {
            if (Log.isLoggable("mobilefx-host", Log.VERBOSE)) {
                Log.v("mobilefx-host", "editor action " + action + ", Enter down and up to the image");
            }
            boolean sent = super.performEditorAction(action);
            if (action == EditorInfo.IME_ACTION_DONE || !textMultiLine && (action == EditorInfo.IME_ACTION_GO
                    || action == EditorInfo.IME_ACTION_SEARCH || action == EditorInfo.IME_ACTION_SEND)) {
                ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(activity.view.getWindowToken(), 0);
            }
            return sent;
        }

        @Override
        public boolean commitCompletion(CompletionInfo completion) {
            return sendUnlessInBatch(super.commitCompletion(completion));
        }

        @Override
        public boolean commitCorrection(CorrectionInfo correction) {
            return sendUnlessInBatch(super.commitCorrection(correction));
        }

        @Override
        public boolean setComposingText(CharSequence composing, int newCursorPosition) {
            return sendUnlessInBatch(super.setComposingText(composing, newCursorPosition));
        }

        @Override
        public boolean setComposingRegion(int start, int end) {
            return sendUnlessInBatch(super.setComposingRegion(start, end));
        }

        @Override
        public boolean finishComposingText() {
            return sendUnlessInBatch(super.finishComposingText());
        }

        @Override
        public boolean setSelection(int start, int end) {
            return sendUnlessInBatch(super.setSelection(start, end));
        }

        // A node that does not tell its text has more before the caret than the editor knows of
        @Override
        public boolean deleteSurroundingText(int beforeLength, int afterLength) {
            for (int i = Math.max(0, Selection.getSelectionStart(text)); i < beforeLength; i++) {
                FxActivity.nativeKey(FxActivity.KEY_PRESS, FxActivity.VK_BACKSPACE, FxActivity.NO_CHARS, 0);
                FxActivity.nativeKey(FxActivity.KEY_RELEASE, FxActivity.VK_BACKSPACE, FxActivity.NO_CHARS, 0);
            }
            return sendUnlessInBatch(super.deleteSurroundingText(Math.max(beforeLength, computeBackspaceLength(beforeLength, afterLength)), afterLength));
        }

        @Override
        public boolean deleteSurroundingTextInCodePoints(int beforeLength, int afterLength) {
            int backspace = computeBackspaceLength(beforeLength, afterLength);
            return sendUnlessInBatch(backspace > 0 ? super.deleteSurroundingText(backspace, 0)
                    : super.deleteSurroundingTextInCodePoints(beforeLength, afterLength));
        }

        // Some keyboards send a backspace as one char or code point before the selection. This deletes a whole emoji
        // instead, like the backspace key. Returns 0 for any other edit, and while text is composed, since that deletes
        // text before the composition
        private int computeBackspaceLength(int beforeLength, int afterLength) {
            int end = Math.min(Selection.getSelectionStart(text), Selection.getSelectionEnd(text));
            if (beforeLength != 1 || afterLength != 0 || end <= 0 || getComposingSpanStart(text) >= 0) {
                return 0;
            }
            return end - findBackspaceStart(activity.view, text, end);
        }

        private int batches;

    }

    // A field of the form as AutofillForm in the image encodes it
    private static final class FormField {

        FormField(String[] fields) {
            id = Integer.parseInt(fields[0]);
            contentType = Integer.parseInt(fields[1]);
            focused = fields[2].equals("1");
            x = Float.parseFloat(fields[3]);
            y = Float.parseFloat(fields[4]);
            width = Float.parseFloat(fields[5]);
            height = Float.parseFloat(fields[6]);
            value = unescape(fields[7]);
        }

        private static String unescape(String escaped) {
            StringBuilder out = new StringBuilder(escaped.length());
            for (int i = 0; i < escaped.length(); i++) {
                char c = escaped.charAt(i);
                if (c == '\\' && i + 1 < escaped.length()) {
                    c = escaped.charAt(++i) == 'n' ? '\n' : escaped.charAt(i);
                }
                out.append(c);
            }
            return out.toString();
        }

        final int id;
        final int contentType;
        final boolean focused;
        final float x; // [screen px] of the image
        final float y;
        final float width;
        final float height;
        String value; // as the image sent it, then as the user typed it

    }

    private final FxActivity activity;

    // UI thread only: the editor, the node's state it is based on and what the image knows of it
    static final Editable text = Editable.Factory.getInstance().newEditable("");
    static int textKind;
    private static int textReturnKey;
    private static boolean textAutocorrect;
    private static int textCapitalization;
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
    private static List<FormField> form = new ArrayList<FormField>(); // of the node, empty for one without a content type
    private static int entered; // the field the autofill service was told of last, NO_FIELD for none

    private static final int SURROUNDING_CHARS = 1024; // each side of the selection, EditorInfo keeps no more for a long text
    private static final int NO_FIELD = 0; // AutofillForm's ids start at 1

    // same values as TextInput.toCode in the image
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
    private static final int RETURN_DEFAULT = 0;
    private static final int RETURN_GO = 2;
    private static final int RETURN_SEARCH = 3;
    private static final int RETURN_SEND = 4;
    private static final int RETURN_NEXT = 5;
    private static final int CAPS_WORDS = 1;
    private static final int CAPS_SENTENCES = 2;
    private static final int CAPS_CHARACTERS = 3;
    private static final int CONTENT_USERNAME = 1;
    private static final int CONTENT_PASSWORD = 2;
    private static final int CONTENT_NEW_PASSWORD = 3;
    private static final int CONTENT_ONE_TIME_CODE = 4;
    private static final int CONTENT_EMAIL = 5;
    private static final int CONTENT_PHONE = 6;
    private static final int CONTENT_NAME = 8;
    private static final int CONTENT_GIVEN_NAME = 9;
    private static final int CONTENT_FAMILY_NAME = 10;
    private static final int CONTENT_STREET_ADDRESS = 11;
    private static final int CONTENT_POSTAL_CODE = 12;
    private static final int CONTENT_CREDIT_CARD_NUMBER = 13;
    // androidx HintConstants', the platform has none
    private static final String AUTOFILL_HINT_NEW_PASSWORD = "newPassword";
    private static final String AUTOFILL_HINT_SMS_OTP = "smsOTPCode";
    private static final String AUTOFILL_HINT_PERSON_GIVEN_NAME = "personGivenName";
    private static final String AUTOFILL_HINT_PERSON_FAMILY_NAME = "personFamilyName";
    private static final String AUTOFILL_HINT_STREET_ADDRESS = "streetAddress";

}
