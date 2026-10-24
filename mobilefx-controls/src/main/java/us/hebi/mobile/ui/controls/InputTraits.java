package us.hebi.mobile.ui.controls;

import javafx.scene.Node;

/**
 * The software keyboard's settings of a node, after UIKit's UITextInputTraits: which keys it offers and whether iOS
 * shows a bar with Done over them. The host reads them each time the node gets the focus, so a change takes effect
 * from the next time.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public final class InputTraits {

    /**
     * What a node's text is typed with, for a software keyboard that offers those keys. It is the keys the user
     * is offered, not a limit on what the node takes
     */
    public enum Keys {
        /**
         * No software keyboard, for a node that the app has its own keys for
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
         * Digits, the decimal separator and a sign. iOS has no number pad with a minus, there it is
         * the numbers page of the full keyboard
         */
        SIGNED_DECIMAL,
        /**
         * The phone pad, with the number from the contact card offered: iOS's telephone number content type,
         * Android's phone autofill hint
         */
        PHONE,
        EMAIL,
        URL,
        /**
         * Digits and the separators of a date. On Android the text keyboard, Samsung's date keypad has digits only,
         * without the separator. iOS has no date pad, there it is the numbers page of the full keyboard
         */
        DATE,
        /**
         * Digits of a code sent by message, the number pad with the code offered from the message: on iOS the content
         * type oneTimeCode, on Android the autofill hint smsOTPCode. Hosts that do not know it yet show the text keyboard
         */
        ONE_TIME_CODE,
        /**
         * Letters and digits without corrections, in upper case, as a code or IBAN
         */
        CHARACTERS

    }

    /**
     * The keys a node's text is typed with, null for the default: text, or the password keyboard for a password
     * field. A control whose text is a number, a date or a code sets its own, e.g. an editable Spinner, a DatePicker,
     * a OneTimeCodeField and a field with one of the InputMasks.
     */
    public static void setKeyboard(Node node, Keys keys) {
        if (keys != null) {
            node.getProperties().put(Keys.class, keys);
        } else {
            node.getProperties().remove(Keys.class);
        }
    }

    public static Keys getKeyboard(Node node) {
        return node.getProperties().get(Keys.class) instanceof Keys set ? set : null;
    }

    /**
     * A bar over a node's software keyboard with Done, which puts the keyboard down and leaves the focus where it
     * is. On iOS only, Android's keyboards have their action key. Null for the default: the bar for the keys
     * without a return key, {@link Keys#NUMBER}, {@link Keys#DECIMAL}, {@link Keys#PHONE} and
     * {@link Keys#ONE_TIME_CODE}.
     */
    public static void setKeyboardAccessory(Node node, Boolean accessory) {
        if (accessory != null) {
            node.getProperties().put(KEYBOARD_ACCESSORY, accessory);
        } else {
            node.getProperties().remove(KEYBOARD_ACCESSORY);
        }
    }

    public static Boolean getKeyboardAccessory(Node node) {
        return node.getProperties().get(KEYBOARD_ACCESSORY) instanceof Boolean set ? set : null;
    }

    private InputTraits() {
    }

    private static final Object KEYBOARD_ACCESSORY = new Object(); // in a node's properties

}
