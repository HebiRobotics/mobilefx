package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.TextArea;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The software keyboard's settings of a node, after UIKit's UITextInputTraits: which keys it offers, its return key,
 * corrections, capitalization, what the system fills in and whether iOS shows a bar with Done over them. The host reads them each time the node gets the focus, so a change takes effect
 * from the next time. In FXML they are attributes of the node, as GridPane's, e.g.
 * {@code <TextField InputTraits.keyboard="NUMBER"/>}.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_METHODS)
public final class InputTraits {

    /**
     * What a node's text is typed with, for a software keyboard that offers those keys. It is the keys the user
     * is offered, not a limit on what the node takes
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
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
         * type oneTimeCode, on Android the autofill hint smsOTPCode. The iPad shows the full keyboard, as its number
         * pad has no room for the code. Hosts that do not know it yet show the text keyboard
         */
        ONE_TIME_CODE,
        /**
         * Letters and digits without corrections, in upper case, as a code or IBAN
         */
        CHARACTERS

    }

    /**
     * The return key of a node's keyboard, UIKit's UIReturnKeyType and Compose's ImeAction. Each sends Enter, which
     * fires a text field's action, and puts the keyboard down, except {@link #NEXT}. A text area's is a new line by default,
     * one set to an action fires an ActionEvent at the area instead, which a multiline FormField runs its action for. A
     * text area keeps the keyboard for Go, Search and Send, only Done puts it down, as Compose's default actions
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
     * What a node's keyboard starts in upper case, UIKit's UITextAutocapitalizationType and Compose's
     * KeyboardCapitalization
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Capitalization {
        NONE,
        WORDS,
        SENTENCES,
        CHARACTERS
    }

    /**
     * What a node's text is, for the system to offer it from the user's passwords, contact card and messages:
     * UIKit's UITextContentType and Android's autofill hints. Android has no hint for a web address
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ContentType {
        USERNAME,
        PASSWORD,
        /**
         * A password the user makes up, for which iOS suggests a strong one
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
     * autoCorrectEnabled. Null for the default: on for {@link Keys#TEXT}, off for every other keys. Off also takes
     * away iOS's spell checking, smart quotes and dashes and Android's suggestions.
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
     * What a node's keyboard starts in upper case, null for the default: {@link Capitalization#CHARACTERS} for
     * {@link Keys#CHARACTERS}, and for {@link Keys#TEXT} the platform's, sentences on iOS and none on Android
     * as Compose's. Android capitalizes the text keys only.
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
     * What a node's text is, null for the default: that of the keys {@link Keys#PASSWORD}, {@link Keys#PHONE},
     * {@link Keys#EMAIL}, {@link Keys#URL} and {@link Keys#ONE_TIME_CODE}, none for the others. iOS offers saved
     * passwords only to an app with the associated domains entitlement of its website.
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
     * A bar over a node's software keyboard with Done, which puts the keyboard down and leaves the focus as
     * {@link #setBlurOnKeyboardHide} says. On iOS only, Android's keyboards have their action key. Null for the
     * default: the bar for the keys without a return key, {@link Keys#NUMBER}, {@link Keys#DECIMAL},
     * {@link Keys#PHONE} and {@link Keys#ONE_TIME_CODE}, which has the full keyboard on the iPad and no bar there.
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

    /**
     * Whether a node gives up the focus when its software keyboard goes down, by the Done key, the system's back or a
     * swipe, so that no caret is left. Null for the default: on iOS, where a field resigns first responder with its
     * keyboard, not on Android, where the field keeps the focus, e.g. true for a messenger's composer on Android. Read
     * when the keyboard goes down.
     */
    public static void setBlurOnKeyboardHide(Node node, Boolean blur) {
        if (blur != null) {
            node.getProperties().put(BLUR_ON_KEYBOARD_HIDE, blur);
        } else {
            node.getProperties().remove(BLUR_ON_KEYBOARD_HIDE);
        }
    }

    public static Boolean getBlurOnKeyboardHide(Node node) {
        return node.getProperties().get(BLUR_ON_KEYBOARD_HIDE) instanceof Boolean set ? set : null;
    }

    static boolean blursOnKeyboardHide(Node node) {
        Boolean set = getBlurOnKeyboardHide(node);
        return set != null ? set : MobileTheme.getPlatform() == MobileOs.IOS;
    }

    /**
     * What a finger that scrolls a ScrollPane or a ListView does to the software keyboard, as UIScrollView's
     * keyboardDismissMode. ON_DRAG hands the focus of the field with the keyboard to the scene's root, which keeps its
     * text. Null for the default: ON_DRAG on iOS, as SwiftUI's scrollDismissesKeyboard automatic of iOS 16 for its
     * ScrollView and List, where UIKit's default is none; NONE on Android, as Compose's scrolling. Read when the drag
     * starts.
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

    static KeyboardDismissMode keyboardDismissMode(Node node) {
        KeyboardDismissMode set = getKeyboardDismissMode(node);
        return set != null ? set : MobileTheme.getPlatform() == MobileOs.IOS ? KeyboardDismissMode.ON_DRAG : KeyboardDismissMode.NONE;
    }

    /**
     * The rows a text area grows to with its text before it scrolls, from its pref row count, as a chat composer: the
     * UITextView of iOS's Messages, Compose's maxLines. 0 for none, the default, where it keeps its pref row count.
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
     * Gives a node the focus with its software keyboard up, e.g. for a reply that a tap elsewhere starts. The keyboard
     * comes up by itself only for a tap on the node or a tap that moved the focus to it, and for the Next key's move to
     * the next field. A focus that the app or JavaFX moves, by requestFocus or to the first control once the focus
     * owner left the scene, leaves it down, as both platforms never move the focus to a text implicitly. On the
     * desktop the node's requestFocus.
     */
    public static void showKeyboard(Node node) {
        MobileTheme.showKeyboard(node);
    }

    /**
     * Puts the software keyboard away if the node or a node in it has it, e.g. after sending a message. Does nothing on
     * the desktop.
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

    private static final Object KEYBOARD_ACCESSORY = new Object(); // in a node's properties
    private static final Object AUTOCORRECT = new Object();
    private static final Object BLUR_ON_KEYBOARD_HIDE = new Object();
    private static final Object KEYBOARD_DISMISS_MODE = new Object();
    private static final Object MAX_ROWS = new Object();

}
