package us.hebi.mobilefx.host;

import javafx.animation.Interpolator;
import javafx.event.EventTarget;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.input.KeyCode;
import javafx.util.Duration;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.host.MobileFx.KeyboardOverlap;
import us.hebi.mobilefx.host.internal.HostApplication;

import java.text.BreakIterator;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The software keyboard drawn by JavaFX for the desktop. It is on with -Dmobilefx.keyboard=true, and in kiosk mode
 * unless the property is false.
 * <p>
 * This class does in Java what the native hosts do for TextInput on the phones. It keeps a copy of the text and the
 * selection of the node, edits the copy with the keys of the view, and sends the new state and Enter back. It reports
 * the keyboard overlap with the duration and curve of the phone that the theme shows, so the root, the sheets, and the
 * scrolling to the field move like on the phone. A hardware keyboard still types into the node.
 * <p>
 * The keys use the language of the app, or the languages in -Dmobilefx.keyboard.locale, which the globe key cycles
 * through.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
final class DesktopKeyboard {

    static boolean isEnabled() {
        String enabled = System.getProperty(ENABLE_PROPERTY);
        return !MobilePlatform.isAndroid() && !MobilePlatform.isIos()
                && (enabled == null ? HostApplication.isKiosk() : Boolean.parseBoolean(enabled));
    }

    // The language tags in -Dmobilefx.keyboard.locale, e.g. de-CH for a kiosk or de,en for the globe key. Also accepts
    // the format of LANG, such as de_CH. An empty list means the language of the app
    static List<Locale> getLocales() {
        String tags = System.getProperty(LOCALE_PROPERTY, "");
        return Arrays.stream(tags.split(","))
                .map(String::strip)
                .filter(tag -> !tag.isEmpty())
                .map(tag -> Locale.forLanguageTag(tag.replace('_', '-')))
                .toList();
    }

    // Called by TextInput.setKeyboardType0, NONE hides the keys
    static void setKeyboardType(int keys, int returnKey, int capitalization, int accessory) {
        KeyboardType type = toKeyboardType(keys);
        dismissed = false;
        if (type == KeyboardType.NONE) {
            hide();
            return;
        }
        layout = type;
        DesktopKeyboard.returnKey = toReturnKey(returnKey);
        DesktopKeyboard.capitalization = toCapitalization(capitalization);
        DesktopKeyboard.accessory = accessory != 0;
        show();
    }

    // Called by TextInput.reopenKeyboard0. After a tap outside the popover pad of the iPad, the docked keys show the numbers
    // page, as in UIKit. This was not measured for the phone pad and the decimal pad
    static void reopenKeyboard() {
        if (layout != KeyboardType.NONE) {
            show(dismissed ? KeyboardType.SIGNED_DECIMAL : layout);
        }
    }

    // Called by TextInput.setKeyboardText0
    static void setKeyboardText(int version, String text, int start, int end) {
        DesktopKeyboard.version = version;
        DesktopKeyboard.text = text;
        DesktopKeyboard.start = start;
        DesktopKeyboard.end = end;
        if (shown) {
            view.onTextChanged();
        }
    }

    // Replaces the selection, like a key tap
    static void type(String typed) {
        edit(text.substring(0, start) + typed + text.substring(end), start + typed.length());
    }

    // Deletes the selection, or the character before the caret. At the start of the text the node receives Backspace,
    // like from the editors of Android and iOS, e.g. to go back to a previous field
    static void delete() {
        if (start < end) {
            edit(text.substring(0, start) + text.substring(end), start);
        } else if (start > 0) {
            var characters = BreakIterator.getCharacterInstance();
            characters.setText(text);
            int from = characters.preceding(start);
            edit(text.substring(0, from) + text.substring(start), from);
        } else {
            TextInput.pressKey(KeyCode.BACK_SPACE);
        }
    }

    // The return key. TextInput then hides the keys on a single line unless the key is Next, and in a text area only
    // for Done
    static void enter() {
        TextInput.pressKey(KeyCode.ENTER);
    }

    // Done in the accessory bar of iOS, as in mobilefx_host.m: hides the keys, and the root decides about the focus. A
    // tap outside the popover pad of the iPad keeps the focus, also if the tap is on another field. A tap on the node
    // then shows the docked keys until the node loses the focus and gets it again, as in UIKit
    static void dismiss() {
        dismissed = shown && view.isPopover();
        hide();
    }

    // Escape works like the system back of Android and hides the keys before the app sees it. Returns false if no keys
    // are shown. A tap on the node shows the popover pad of the iPad again, since only a tap outside the pad was
    // measured to keep it away
    static boolean back() {
        if (!shown) {
            return false;
        }
        hide();
        return true;
    }

    // Whether a press on the target keeps the keys open. A tap anywhere else hides the keys like Done, also in a text
    // area. The edit menu, the selection handles, and all buttons and other touch targets keep the keys, e.g. the send
    // button of a chat. UIButton does not change the first responder, and buttons on Android take no focus in touch
    // mode. The target of the press decides, because a send button may swap the icon before the click, and the click
    // then goes to the scene
    static boolean keepsKeys(EventTarget target) {
        return target instanceof Node node && (view.isPartOfKeys(node) || isOnTextLayer(node) || isOnControl(node));
    }

    static void dismissOnTapOutside() {
        if (shown) {
            dismiss();
        }
    }

    // a ButtonBase or a node with a tap target from Gestures.install, e.g. an IconButton or a row
    private static boolean isOnControl(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at instanceof ButtonBase || at.getStyleClass().contains("tappable")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOnTextLayer(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at.getStyleClass().contains("text-menu") || at.getStyleClass().contains("text-handle")) {
                return true;
            }
        }
        return false;
    }

    private static void edit(String target, int caret) {
        text = target;
        start = caret;
        end = caret;
        TextInput.applyEdit(version, target, caret, caret, -1, -1);
    }

    // The text before the caret, which decides the automatic shift in the view
    static String getTextBeforeCaret() {
        return text.substring(0, start);
    }

    // Called when the height of the view changes, e.g. in the first layout or when the window rotates
    static void onViewResized() {
        if (shown) {
            sendOverlap();
        }
    }

    private static void show() {
        show(layout);
    }

    private static void show(KeyboardType keys) {
        if (!shown) {
            shown = true;
            shownOverlap = 0;
            ios = MobileTheme.getPlatform().isIos();
        }
        view.show(keys, returnKey, capitalization, accessory);
        sendOverlap();
    }

    // A view without a height has no layout yet and calls resized once it has one. A popover overlaps nothing
    private static void sendOverlap() {
        boolean popover = view.isPopover();
        double height = popover ? 0 : view.getHeight();
        // the measured frames on iOS reach the bottom of the screen, but the keys of Gboard end above the navigation
        // bar
        Insets safeArea = MobileTheme.getSystemSafeArea();
        double overlap = popover ? 0 : height + (ios || safeArea == null ? 0 : safeArea.getBottom());
        if ((height > 0 || popover) && overlap != shownOverlap) {
            shownOverlap = overlap;
            setKeyboardOverlap(overlap, ios ? IOS_SECONDS : ANDROID_SECONDS);
        }
    }

    private static void hide() {
        if (shown) {
            shown = false;
            view.hide();
            // the iPad sends no keyboard notifications for a popover, so there is no overlap to reset
            if (shownOverlap > 0) {
                setKeyboardOverlap(0, ios ? IOS_SECONDS : ANDROID_SECONDS);
            }
        }
    }

    // same values as in mobilefx_host.m and FxActivity
    private static void setKeyboardOverlap(double overlap, double seconds) {
        Interpolator curve = ios ? Interpolator.SPLINE(0.38, 0.7, 0.125, 1.0) : Interpolator.SPLINE(0.2, 0, 0, 1);
        MobileFx.keyboard.set(new KeyboardOverlap(overlap, Duration.seconds(seconds), curve));
    }

    private static KeyboardType toKeyboardType(int code) {
        for (KeyboardType type : KeyboardType.values()) {
            if (TextInput.toCode(type) == code) {
                return type;
            }
        }
        throw new IllegalArgumentException("no keys " + code);
    }

    private static ReturnKey toReturnKey(int code) {
        for (ReturnKey key : ReturnKey.values()) {
            if (TextInput.toCode(key) == code) {
                return key;
            }
        }
        throw new IllegalArgumentException("no return key " + code);
    }

    private static Capitalization toCapitalization(int code) {
        for (Capitalization capitalization : Capitalization.values()) {
            if (TextInput.toCode(capitalization) == code) {
                return capitalization;
            }
        }
        throw new IllegalArgumentException("no capitalization " + code);
    }

    private DesktopKeyboard() {
    }

    static final String ENABLE_PROPERTY = "mobilefx.keyboard";
    static final String LOCALE_PROPERTY = "mobilefx.keyboard.locale";
    // [s] measured: the keyboard notification of the iPhone and iPad, and the ime inset of Gboard on Android 13, where
    // show and hide were fitted with its curve
    private static final double IOS_SECONDS = 0.3833;
    private static final double ANDROID_SECONDS = 0.285;

    // FX thread only
    static KeyboardView view = new OnScreenKeyboardView();
    private static KeyboardType layout = KeyboardType.NONE; // the last one requested by a node
    private static ReturnKey returnKey = ReturnKey.DEFAULT;
    private static Capitalization capitalization = Capitalization.NONE;
    private static boolean accessory;
    private static boolean shown;
    private static boolean dismissed; // closed by a tap outside of the popover pad, until the next setKeyboardType
    private static double shownOverlap; // [scene px] the last value posted since the keys were shown
    private static boolean ios; // the platform of the theme when the keys were shown
    private static int version; // of the state in the copy
    private static String text = "";
    private static int start;
    private static int end;

}
