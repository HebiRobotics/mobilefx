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
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.host.MobileFx.Keyboard;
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
                && (enabled == null ? HostApplication.kiosk() : Boolean.parseBoolean(enabled));
    }

    // -Dmobilefx.keyboard.locale's language tags, e.g. de-CH for a kiosk or de,en for the globe, also as LANG's de_CH,
    // or none for the app's
    static List<Locale> locales() {
        String tags = System.getProperty(LOCALE_PROPERTY, "");
        return Arrays.stream(tags.split(","))
                .map(String::strip)
                .filter(tag -> !tag.isEmpty())
                .map(tag -> Locale.forLanguageTag(tag.replace('_', '-')))
                .toList();
    }

    // textInput0's, NONE hides it
    static void textInput(int keys, int returnKey, int capitalization, int accessory) {
        Keys type = keysOf(keys);
        dismissed = false;
        if (type == Keys.NONE) {
            hide();
            return;
        }
        layout = type;
        DesktopKeyboard.returnKey = returnKeyOf(returnKey);
        DesktopKeyboard.capitalization = capitalizationOf(capitalization);
        DesktopKeyboard.accessory = accessory != 0;
        show();
    }

    // As textShow0. After a tap outside the iPad's popover pad, the docked keys on their numbers page, as in UIKit.
    // Unmeasured: the phone pad's and the decimal pad's
    static void textShow() {
        if (layout != Keys.NONE) {
            show(dismissed ? Keys.SIGNED_DECIMAL : layout);
        }
    }

    // textState0's
    static void textState(int version, String text, int start, int end) {
        DesktopKeyboard.version = version;
        DesktopKeyboard.text = text;
        DesktopKeyboard.start = start;
        DesktopKeyboard.end = end;
        if (shown) {
            view.textChanged();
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
            TextInput.key(KeyCode.BACK_SPACE);
        }
    }

    // The return key, after which TextInput puts the keys down on a single line unless it is Next, as iOS's host does
    static void enter() {
        TextInput.key(KeyCode.ENTER);
    }

    // iOS's accessory Done, as in mobilefx_host.m: the keyboard goes, and the root decides about the focus. A tap
    // outside the iPad's popover pad keeps the focus, also on another field, and a tap on the node shows the docked
    // keys until the focus left and came back, as in UIKit
    static void done() {
        dismissed = shown && view.popover();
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
        return target instanceof Node node && (view.holds(node) || isOnTextLayer(node) || isOnControl(node));
    }

    static void tapOutside() {
        if (shown) {
            done();
        }
    }

    // a ButtonBase or Gestures.target's tappable, e.g. an IconButton or a row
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
        TextInput.edited(version, target, caret, caret, -1, -1);
    }

    // The text before the caret, which the view's shift follows
    static String beforeCaret() {
        return text.substring(0, start);
    }

    // Again when the view's height changes, e.g. in its first layout or as the window turns
    static void resized() {
        if (shown) {
            lift();
        }
    }

    private static void show() {
        show(layout);
    }

    private static void show(Keys keys) {
        if (!shown) {
            shown = true;
            shownOverlap = 0;
            ios = MobileTheme.getPlatform() == MobileOs.IOS;
        }
        view.show(keys, returnKey, capitalization, accessory);
        lift();
    }

    // A view without a height has not been laid out yet, and calls resized once it is. A popover overlaps nothing
    private static void lift() {
        boolean popover = view.popover();
        double height = popover ? 0 : view.height();
        // iOS's measured frames reach the screen's bottom edge, Gboard's keys end above the navigation bar
        Insets safeArea = MobileTheme.getSystemSafeArea();
        double overlap = popover ? 0 : height + (ios || safeArea == null ? 0 : safeArea.getBottom());
        if ((height > 0 || popover) && overlap != shownOverlap) {
            shownOverlap = overlap;
            post(overlap, ios ? IOS_SECONDS : ANDROID_SECONDS);
        }
    }

    private static void hide() {
        if (shown) {
            shown = false;
            view.hide();
            // none after a popover's show, since the iPad sends no keyboard notifications for it
            if (shownOverlap > 0) {
                post(0, ios ? IOS_SECONDS : ANDROID_SECONDS);
            }
        }
    }

    // as mobilefx_host.m and FxActivity send it
    private static void post(double overlap, double seconds) {
        Interpolator curve = ios ? Interpolator.SPLINE(0.38, 0.7, 0.125, 1.0) : Interpolator.SPLINE(0.2, 0, 0, 1);
        MobileFx.keyboard.set(new Keyboard(overlap, Duration.seconds(seconds), curve));
    }

    private static Keys keysOf(int code) {
        for (Keys type : Keys.values()) {
            if (TextInput.code(type) == code) {
                return type;
            }
        }
        throw new IllegalArgumentException("no keys " + code);
    }

    private static ReturnKey returnKeyOf(int code) {
        for (ReturnKey key : ReturnKey.values()) {
            if (TextInput.code(key) == code) {
                return key;
            }
        }
        throw new IllegalArgumentException("no return key " + code);
    }

    private static Capitalization capitalizationOf(int code) {
        for (Capitalization capitalization : Capitalization.values()) {
            if (TextInput.code(capitalization) == code) {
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
    private static Keys layout = Keys.NONE; // the last one a node asked for
    private static ReturnKey returnKey = ReturnKey.DEFAULT;
    private static Capitalization capitalization = Capitalization.NONE;
    private static boolean accessory;
    private static boolean shown;
    private static boolean dismissed; // the popover pad by a tap outside it, until the next textInput
    private static double shownOverlap; // [scene px] the last posted since the show
    private static boolean ios; // the theme's platform at the show
    private static int version; // of the state the copy is
    private static String text = "";
    private static int start;
    private static int end;

}
