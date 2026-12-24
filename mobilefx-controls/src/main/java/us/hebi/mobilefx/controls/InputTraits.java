package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.TextArea;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Settings for the software keyboard of a node: the keys, the return key, corrections, capitalization, autofill, and
 * whether iOS shows a bar with a Done button above the keys. The host reads the settings each time the node gets the
 * focus, so a change takes effect the next time.
 * <p>
 * In FXML the settings are attributes of the node, like the ones of GridPane, for example
 * {@code <TextField InputTraits.keyboardType="NUMBER"/>}.
 * <p>
 * Similar to UITextInputTraits in UIKit.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_METHODS)
public final class InputTraits {

    /**
     * The keys a software keyboard offers for a node's text. They do not limit what the node accepts
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum KeyboardType {
        /**
         * No software keyboard, for a node with the app's own keys
         */
        NONE,
        TEXT,
        /**
         * Without predictions and corrections, the default for a password field
         */
        PASSWORD,
        /**
         * Digits
         */
        NUMBER,
        /**
         * Digits and the decimal separator
         */
        DECIMAL,
        /**
         * Digits, the decimal separator, and a sign. iOS has no number pad with a minus, so it uses the numbers page of
         * the full keyboard
         */
        SIGNED_DECIMAL,
        /**
         * The phone pad, which offers the number from the contact card: iOS's telephone number content type and
         * Android's phone autofill hint
         */
        PHONE,
        EMAIL,
        URL,
        /**
         * Digits and the separators of a date. Android uses the text keyboard, since Samsung's date keypad has digits
         * only, without the separator. iOS has no date pad, so it uses the numbers page of the full keyboard
         */
        DATE,
        /**
         * Digits of a code sent by message. The number pad offers the code from the message, through the content type
         * oneTimeCode on iOS and the autofill hint smsOTPCode on Android. The iPad shows the full keyboard, as its
         * number pad has no room for the code. Hosts that do not support it yet show the text keyboard
         */
        ONE_TIME_CODE,
        /**
         * Letters and digits without corrections, in upper case, as a code or IBAN
         */
        CHARACTERS

    }

    /**
     * The return key of a node's keyboard, as UIKit's UIReturnKeyType. Compose calls it ImeAction. Each sends Enter,
     * which fires a text field's action, and puts the keyboard down, except {@link #NEXT}. A text area's return key is
     * a new line by default. One set to an action fires an ActionEvent at the area instead, and a multiline FormField
     * runs its action for it. A text area keeps the keyboard for Go, Search, and Send. Only Done puts it down, as with
     * Compose's default actions
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ReturnKey {
        /**
         * The platform's: return on iOS, Done on Android
         */
        DEFAULT,
        DONE,
        GO,
        SEARCH,
        SEND,
        /**
         * Moves the focus on to the next node after the action, with the keyboard up, as in a form
         */
        NEXT
    }

    /**
     * What a node's keyboard starts in upper case, as UIKit's UITextAutocapitalizationType. Compose calls it
     * KeyboardCapitalization.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Capitalization {
        NONE,
        WORDS,
        SENTENCES,
        CHARACTERS
    }

    /**
     * What a node's text is, so the system can offer it from the user's passwords, contact card, and messages. These
     * are UIKit's UITextContentType and Android's autofill hints. Android has no hint for a web address
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ContentType {
        USERNAME,
        PASSWORD,
        /**
         * A new password chosen by the user, for which iOS suggests a strong one
         */
        NEW_PASSWORD,
        ONE_TIME_CODE,
        EMAIL,
        PHONE,
        URL,
        NAME,
        GIVEN_NAME,
        FAMILY_NAME,
        STREET_ADDRESS,
        POSTAL_CODE,
        CREDIT_CARD_NUMBER
    }

    /**
     * The keys a node's text is typed with, null for the default. The default is text, or the password keyboard for a
     * password field. A control whose text is a number, a date, or a code sets its own, such as an editable Spinner, a
     * DatePicker, a OneTimeCodeField, and a field with one of the InputMasks.
     */
    public static void setKeyboardType(Node node, KeyboardType keys) {
        if (keys != null) {
            node.getProperties().put(KeyboardType.class, keys);
        } else {
            node.getProperties().remove(KeyboardType.class);
        }
    }

    public static KeyboardType getKeyboardType(Node node) {
        return node.getProperties().get(KeyboardType.class) instanceof KeyboardType set ? set : null;
    }

    /**
     * The return key of a node's keyboard, null for the default. A SearchBar's field sets {@link ReturnKey#SEARCH}.
     */
    public static void setReturnKey(Node node, ReturnKey returnKey) {
        if (returnKey != null) {
            node.getProperties().put(ReturnKey.class, returnKey);
        } else {
            node.getProperties().remove(ReturnKey.class);
        }
    }

    public static ReturnKey getReturnKey(Node node) {
        return node.getProperties().get(ReturnKey.class) instanceof ReturnKey set ? set : null;
    }

    /**
     * Whether a node's keyboard corrects and predicts words, UIKit's autocorrectionType and Compose's
     * autoCorrectEnabled. Null for the default, which is on for {@link KeyboardType#TEXT} and off for all other keys. Off also
     * turns off iOS's spell checking, smart quotes, and dashes, and Android's suggestions.
     */
    public static void setAutocorrect(Node node, Boolean autocorrect) {
        if (autocorrect != null) {
            node.getProperties().put(AUTOCORRECT, autocorrect);
        } else {
            node.getProperties().remove(AUTOCORRECT);
        }
    }

    public static Boolean getAutocorrect(Node node) {
        return node.getProperties().get(AUTOCORRECT) instanceof Boolean set ? set : null;
    }

    /**
     * What a node's keyboard starts in upper case, null for the default. The default is
     * {@link Capitalization#CHARACTERS} for {@link KeyboardType#CHARACTERS}. For {@link KeyboardType#TEXT} it is the platform's:
     * sentences on iOS, and none on Android as in Compose. Android capitalizes the text keys only.
     */
    public static void setCapitalization(Node node, Capitalization capitalization) {
        if (capitalization != null) {
            node.getProperties().put(Capitalization.class, capitalization);
        } else {
            node.getProperties().remove(Capitalization.class);
        }
    }

    public static Capitalization getCapitalization(Node node) {
        return node.getProperties().get(Capitalization.class) instanceof Capitalization set ? set : null;
    }

    /**
     * What a node's text is, null for the default. The keys {@link KeyboardType#PASSWORD}, {@link KeyboardType#PHONE},
     * {@link KeyboardType#EMAIL}, {@link KeyboardType#URL}, and {@link KeyboardType#ONE_TIME_CODE} set their own, the others none. iOS offers
     * saved passwords only to an app with the associated domains entitlement of its website.
     */
    public static void setContentType(Node node, ContentType contentType) {
        if (contentType != null) {
            node.getProperties().put(ContentType.class, contentType);
        } else {
            node.getProperties().remove(ContentType.class);
        }
    }

    public static ContentType getContentType(Node node) {
        return node.getProperties().get(ContentType.class) instanceof ContentType set ? set : null;
    }

    /**
     * Sets whether the software keyboard on iOS has a bar with a Done button above the keys. Done closes the keyboard,
     * and {@link #setClearFocusOnKeyboardHide} sets whether the node also loses the focus. Android ignores this setting
     * because the keyboards already have an action key.
     * <p>
     * Null resets it to the default, which shows the bar for the keys without a return key:
     * {@link KeyboardType#NUMBER}, {@link KeyboardType#DECIMAL}, {@link KeyboardType#PHONE}, and
     * {@link KeyboardType#ONE_TIME_CODE}. The iPad shows the full keyboard for a one-time code, so there is no bar.
     */
    public static void setKeyboardDoneBar(Node node, Boolean accessory) {
        if (accessory != null) {
            node.getProperties().put(KEYBOARD_DONE_BAR, accessory);
        } else {
            node.getProperties().remove(KEYBOARD_DONE_BAR);
        }
    }

    public static Boolean getKeyboardDoneBar(Node node) {
        return node.getProperties().get(KEYBOARD_DONE_BAR) instanceof Boolean set ? set : null;
    }

    /**
     * Whether a node gives up the focus when its software keyboard goes down by the Done key, the system's back, or a
     * swipe, so that no caret is left. Null for the default. The default is on for iOS, where a field resigns first
     * responder with its keyboard. It is off for Android, where the field keeps the focus. A messenger's composer
     * on Android sets it to true, for example. Read when the keyboard goes down.
     */
    public static void setClearFocusOnKeyboardHide(Node node, Boolean blur) {
        if (blur != null) {
            node.getProperties().put(BLUR_ON_KEYBOARD_HIDE, blur);
        } else {
            node.getProperties().remove(BLUR_ON_KEYBOARD_HIDE);
        }
    }

    public static Boolean getClearFocusOnKeyboardHide(Node node) {
        return node.getProperties().get(BLUR_ON_KEYBOARD_HIDE) instanceof Boolean set ? set : null;
    }

    static boolean blursOnKeyboardHide(Node node) {
        Boolean set = getClearFocusOnKeyboardHide(node);
        return set != null ? set : MobileTheme.getPlatform().isIos();
    }

    /**
     * What a drag that scrolls a ScrollPane or a ListView does to the software keyboard, as UIScrollView's
     * keyboardDismissMode. ON_DRAG hands the focus of the field with the keyboard to the scene's root, and the field
     * keeps its text. Null for the default. On iOS that is ON_DRAG, as SwiftUI's scrollDismissesKeyboard automatic of
     * iOS 16 for its ScrollView and List. UIKit's default is none. On Android it is NONE, as in Compose's scrolling.
     * Read when the drag starts.
     */
    public static void setKeyboardDismissMode(Node node, KeyboardDismissMode mode) {
        if (mode != null) {
            node.getProperties().put(KEYBOARD_DISMISS_MODE, mode);
        } else {
            node.getProperties().remove(KEYBOARD_DISMISS_MODE);
        }
    }

    public static KeyboardDismissMode getKeyboardDismissMode(Node node) {
        return node.getProperties().get(KEYBOARD_DISMISS_MODE) instanceof KeyboardDismissMode set ? set : null;
    }

    static KeyboardDismissMode getEffectiveKeyboardDismissMode(Node node) {
        KeyboardDismissMode set = getKeyboardDismissMode(node);
        return set != null ? set : MobileTheme.getPlatform().isIos() ? KeyboardDismissMode.ON_DRAG : KeyboardDismissMode.NONE;
    }

    /**
     * The rows a text area grows to with its text before it scrolls, starting from its pref row count, as a chat
     * composer does. Compare the UITextView of iOS's Messages. Compose has maxLines for it. 0 for none, the default,
     * where it keeps its pref row count.
     */
    public static void setMaxRows(TextArea area, int rows) {
        if (rows > 0) {
            area.getProperties().put(MAX_ROWS, rows);
        } else {
            area.getProperties().remove(MAX_ROWS);
        }
        area.requestLayout();
    }

    public static int getMaxRows(TextArea area) {
        return area.getProperties().get(MAX_ROWS) instanceof Integer rows ? rows : 0;
    }

    /**
     * Gives a node the focus with its software keyboard up, for example for a reply started by a tap elsewhere. The
     * keyboard comes up by itself only for a tap on the node or a tap that moved the focus to it, and for the Next
     * key's move to the next field. When the app or JavaFX moves the focus, by requestFocus or to the first control
     * after the focus owner left the scene, the keyboard stays down. Neither platform moves the focus to a text
     * implicitly. On the desktop this is the node's requestFocus.
     */
    public static void showKeyboard(Node node) {
        MobileTheme.showKeyboard(node);
    }

    /**
     * Puts the software keyboard away if the node or a node in it has it, for example after sending a message. Does
     * nothing on the desktop.
     */
    public static void hideKeyboard(Node node) {
        MobileTheme.hideKeyboard(node);
    }

    /**
     * Moves the focus from the node or a node in it to its MobileRoot, which also puts the keyboard away.
     */
    public static void clearFocus(Node node) {
        MobileRoot root = MobileRoot.of(node);
        if (root == null || node.getScene() == null) {
            return;
        }
        for (Node at = node.getScene().getFocusOwner(); at != null; at = at.getParent()) {
            if (at == node) {
                root.requestFocus();
                return;
            }
        }
    }

    private InputTraits() {
    }

    private static final Object KEYBOARD_DONE_BAR = new Object(); // in the properties of a node
    private static final Object AUTOCORRECT = new Object();
    private static final Object BLUR_ON_KEYBOARD_HIDE = new Object();
    private static final Object KEYBOARD_DISMISS_MODE = new Object();
    private static final Object MAX_ROWS = new Object();

}
