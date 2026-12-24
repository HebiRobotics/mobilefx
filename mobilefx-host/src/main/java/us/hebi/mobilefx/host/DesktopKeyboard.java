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
 * The desktop's software keyboard with -Dmobilefx.keyboard=true, or in kiosk mode unless that is false. It is
 * TextInput's native section in Java. It keeps a copy of the node's text and selection as the phones' editors do,
 * edits the copy with the keys of its view, and sends the states and Enter back as they do. It reports its overlap
 * with the duration and curve of the theme's phone, so the root, the sheets, and the scroll to the field move as on
 * the phone. A hardware keyboard still types into the node. Its keys use the app's language, or the languages of
 * -Dmobilefx.keyboard.locale, which the globe key cycles through.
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

    // Over the selection, as a key tap
    static void type(String typed) {
        edit(text.substring(0, start) + typed + text.substring(end), start + typed.length());
    }

    // The selection, or else the character before the caret. At the start the node gets Backspace, as from the editors
    // of Android and iOS, e.g. to go back to a previous field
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

    // The return key, after which TextInput puts the keys down on a single line unless it is Next, as iOS's host does
    static void enter() {
        TextInput.pressKey(KeyCode.ENTER);
    }

    // iOS's accessory Done, as in mobilefx_host.m: the keyboard goes, and the root decides about the focus. A tap
    // outside the iPad's popover pad keeps the focus, also on another field, and a tap on the node shows the docked
    // keys until the focus left and came back, as in UIKit
    static void dismiss() {
        dismissed = shown && view.isPopover();
        hide();
    }

    // Escape as Android's system back, which puts the keys down before the app sees it. False with no keys up. The
    // iPad's popover pad comes back for a tap on the node, since only a tap outside it was measured to keep it away
    static boolean back() {
        if (!shown) {
            return false;
        }
        hide();
        return true;
    }

    // A still tap beside the node and its keys puts the keys down as Done does, also in a text area, whose Return
    // types a new line. The node's edit menu and handles on the root's layers keep them, as a context menu over the
    // text does. A button or another touch target, such as a chat's send button, keeps them too, since UIButton leaves
    // the first responder and Android's buttons take no focus in touch mode. The press's target decides, since a
    // chat's send button can swap its icon before the click, which then goes to the scene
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

    // A view without a height has not been laid out yet, and calls resized once it is. A popover overlaps nothing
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
            // none after a popover's show, since the iPad sends no keyboard notifications for it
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
    // [s] measured: the iPhone's and iPad's notification; Gboard's ime inset on the S20, show and hide fitted with its
    // curve
    private static final double IOS_SECONDS = 0.3833;
    private static final double ANDROID_SECONDS = 0.285;

    // FX thread only
    static KeyboardView view = new OnScreenKeyboardView();
    private static KeyboardType layout = KeyboardType.NONE; // the last one a node asked for
    private static ReturnKey returnKey = ReturnKey.DEFAULT;
    private static Capitalization capitalization = Capitalization.NONE;
    private static boolean accessory;
    private static boolean shown;
    private static boolean dismissed; // the popover pad by a tap outside it, until the next setKeyboardType
    private static double shownOverlap; // [scene px] the last posted since the show
    private static boolean ios; // the theme's platform at the show
    private static int version; // of the state the copy is
    private static String text = "";
    private static int start;
    private static int end;

}
