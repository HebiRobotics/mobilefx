package us.hebi.mobile.ui.host;

/**
 * Which of the system's software keyboards a node gets, set with MobileFxPlatform.setKeyboardType.
 * It is the keys the user is offered, not a limit on what the node takes.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public enum KeyboardType {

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

    PHONE,

    EMAIL,

    URL,

    /**
     * Digits and the separators of a date. iOS has no date pad, there it is the numbers page of the full keyboard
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

    // FxActivity and mobile_jfx.m know these by their order

}
