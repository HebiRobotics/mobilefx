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
     * The keys of the software keyboard. They do not limit the text that the node accepts.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum KeyboardType {
        /**
         * No software keyboard, for apps that show the keys themselves
         */
        NONE,
        TEXT,
        /**
         * Text without predictions and corrections, the default for a password field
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
         * Digits, the decimal separator, and a sign. iOS has no number pad with a minus, so it shows the numbers page
         * of the full keyboard.
         */
        SIGNED_DECIMAL,
        /**
         * A phone pad that offers the number from the contact card. This uses the content type for telephone numbers on
         * iOS and the autofill hint for phone numbers on Android.
         */
        PHONE,
        EMAIL,
        URL,
        /**
         * Digits and the separators of a date. iOS has no date pad, so it shows the numbers page of the full keyboard.
         * Android shows the text keyboard, because the date keypad of Samsung only has digits and no separator.
         */
        DATE,
        /**
         * Digits of a code that was sent in a message. The number pad offers the code from the message, with the
         * content type oneTimeCode on iOS and the autofill hint smsOTPCode on Android. The iPad shows the full
         * keyboard, because the number pad has no room for the code. Hosts that do not support this type yet show the
         * text keyboard.
         */
        ONE_TIME_CODE,
        /**
         * Upper case letters and digits without corrections, for example for a code or an IBAN
         */
        CHARACTERS

    }

    /**
     * The return key of the software keyboard. All keys send Enter, which fires the action of a text field. They also
     * close the keyboard, except for {@link #NEXT}.
     * <p>
     * In a text area the return key adds a new line by default. If it is set to an action, it fires an ActionEvent on
     * the text area instead, and a multiline FormField runs its action. Only Done closes the keyboard of a text area.
     * Go, Search, and Send keep it open, like the default actions in Compose.
     * <p>
     * Similar to UIReturnKeyType in UIKit and ImeAction in Compose.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ReturnKey {
        /**
         * The default of the platform: return on iOS, and Done on Android
         */
        DEFAULT,
        DONE,
        GO,
        SEARCH,
        SEND,
        /**
         * Runs the action, and then moves the focus to the next text field with the keyboard still open, as in a form
         */
        NEXT
    }

    /**
     * Which letters the software keyboard starts in upper case. Similar to UITextAutocapitalizationType in UIKit and
     * KeyboardCapitalization in Compose.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Capitalization {
        NONE,
        WORDS,
        SENTENCES,
        CHARACTERS
    }

    /**
     * The kind of text in a node, so that the system can offer the matching text from the passwords, the contact card,
     * and the messages of the user. This uses UITextContentType in UIKit and the autofill hints on Android. Android has
     * no hint for web addresses.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ContentType {
        USERNAME,
        PASSWORD,
        /**
         * A new password that the user chooses. iOS suggests a strong one.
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
     * Sets the keys for the text of a node. Null resets them to the default, which is the password keyboard for a
     * password field and the text keyboard for any other node.
     * <p>
     * Controls for numbers, dates, and codes already set the matching keys. Examples are an editable Spinner, a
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
     * Sets the return key for a node. Null resets it to the default. The field of a SearchBar uses
     * {@link ReturnKey#SEARCH}.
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
     * Sets whether the software keyboard corrects and predicts words for a node. Null resets it to the default, which
     * is on for {@link KeyboardType#TEXT} and off for all other keys. Turning it off also disables the spell checking,
     * smart quotes, and smart dashes on iOS, and the suggestions on Android.
     * <p>
     * Similar to autocorrectionType in UIKit and autoCorrectEnabled in Compose.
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
     * Sets which letters the software keyboard starts in upper case for a node. Null resets it to the default:
     * <ul>
     * <li>{@link KeyboardType#CHARACTERS}: {@link Capitalization#CHARACTERS}</li>
     * <li>{@link KeyboardType#TEXT} on iOS: sentences</li>
     * <li>{@link KeyboardType#TEXT} on Android: none, as in Compose</li>
     * </ul>
     * Android only capitalizes the text keys.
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
     * Sets the kind of text in a node. Null resets it to the default. {@link KeyboardType#PASSWORD},
     * {@link KeyboardType#PHONE}, {@link KeyboardType#EMAIL}, {@link KeyboardType#URL}, and
     * {@link KeyboardType#ONE_TIME_CODE} have a matching default, and the other keys have none.
     * <p>
     * iOS only offers saved passwords to an app that has the associated domains entitlement for the website.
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
     * Sets whether a node loses the focus when users close the software keyboard with the Done key, the back action, or
     * a swipe. Without the focus the node shows no caret. The setting is read when the keyboard closes. Null resets it
     * to the default:
     * <ul>
     * <li>iOS: on, because a native field resigns first responder together with the keyboard</li>
     * <li>Android: off, because a native field keeps the focus. Some apps turn it on, for example for the text field of
     * a messenger.</li>
     * </ul>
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
     * Sets what happens to the software keyboard when a drag scrolls a ScrollPane or a ListView. ON_DRAG moves the
     * focus from the text field to the root of the scene, and the field keeps its text. The setting is read when the
     * drag starts. Null resets it to the default:
     * <ul>
     * <li>iOS: ON_DRAG, like the automatic mode of scrollDismissesKeyboard in SwiftUI for ScrollView and List since iOS
     * 16. The default in UIKit is none.</li>
     * <li>Android: NONE, as in Compose</li>
     * </ul>
     * Similar to keyboardDismissMode of UIScrollView in UIKit.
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
     * Sets the number of rows up to which a text area grows with the text before it scrolls, for example for the text
     * field of a chat. The area starts with the pref row count. The default is 0, which keeps the area at the pref row
     * count.
     * <p>
     * Similar to the UITextView in the Messages app on iOS, and to maxLines in Compose.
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
     * Moves the focus to a node and opens the software keyboard, for example when a tap on a button starts a reply.
     * <p>
     * The keyboard only opens automatically when users tap on the node, when a tap moves the focus to the node, or when
     * the Next key moves to the next field. It stays closed if the app calls requestFocus, or if JavaFX moves the focus
     * to the first control because the focused node has left the scene. This matches the native platforms, which never
     * move the focus to a text field by themselves.
     * <p>
     * On the desktop this is the same as requestFocus on the node.
     */
    public static void showKeyboard(Node node) {
        MobileTheme.showKeyboard(node);
    }

    /**
     * Closes the software keyboard if it is open for the node or for a node inside it, for example after sending a
     * message. Does nothing on the desktop.
     */
    public static void hideKeyboard(Node node) {
        MobileTheme.hideKeyboard(node);
    }

    /**
     * Moves the focus from the node or a node inside it to the MobileRoot, which also closes the software keyboard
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
