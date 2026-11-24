package us.hebi.mobilefx.controls;

import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.text.DecimalFormatSymbols;
import java.util.List;

/**
 * OnScreenKeyboard as the iPhone 14 Pro's keyboard on iOS 27, English (US): the letters in upper case, the keys inset to
 * the landscape's safe area. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
@Reachable(condition = OnScreenKeyboard.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoOnScreenKeyboardSkin extends OnScreenKeyboardSkin {

    public CupertinoOnScreenKeyboardSkin(OnScreenKeyboard control) {
        super(control);
    }

    // iOS has no pad with a minus or a date's separators, there it is the full keyboard's numbers
    @Override
    Page firstPage(Keys keys) {
        return keys == Keys.SIGNED_DECIMAL || keys == Keys.DATE ? Page.NUMBERS : Page.LETTERS;
    }

    @Override
    List<List<Key>> rows(Keys keys, Page page, boolean landscape) {
        return switch (keys) {
            case NONE -> List.of();
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE -> switch (page) {
                case LETTERS -> letters(keys, landscape);
                case NUMBERS -> numbers(landscape);
                case SYMBOLS -> symbols(landscape);
            };
            case NUMBER, ONE_TIME_CODE -> pad(gap(1));
            // the locale's separator in the number pad's empty corner
            case DECIMAL -> pad(digit(String.valueOf(DecimalFormatSymbols.getInstance().getDecimalSeparator()), "")
                    .look("letter pad bare"));
            case PHONE -> page == Page.LETTERS ? pad(page(Page.SYMBOLS, "+*#").look("special pad bare")) : phoneSymbols();
        };
    }

    // [pt] native-reference.md 2026-11-23 system keyboards, measure.md for the rows' tops: 393 pt wide in portrait,
    // 852 in landscape with the keys in the middle 702
    @Override
    Metrics metrics(Keys keys, boolean landscape) {
        return switch (keys) {
            // no prediction bar, 301 pt in portrait
            // unmeasured: landscape secure, the portrait's 27 pt less
            case PASSWORD -> landscape
                    ? new Metrics(49.7 - 27, 32, 8, 22.3, 75 + 1, 10, Double.MAX_VALUE, 6)
                    : new Metrics(52 - 27, 43, 11, 71, 3, 10, Double.MAX_VALUE, 6);
            // 328 pt in portrait, 224 in landscape, with the 44 pt prediction bar on top and the emoji and dictation
            // keys under the rows in portrait
            case TEXT, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE, NONE -> landscape
                    ? new Metrics(49.7, 32, 8, 22.3, 75 + 1, 10, Double.MAX_VALUE, 6)
                    : new Metrics(52, 43, 11, 71, 3, 10, Double.MAX_VALUE, 6);
            // 302 pt in portrait, 171 in landscape with 130 pt keys in the middle
            case NUMBER, DECIMAL, PHONE, ONE_TIME_CODE -> landscape
                    ? new Metrics(7.7, 34, 6, 9.3, 0, 3, 136, 6)
                    : new Metrics(24, 48, 6, 68, 2.5, 3, Double.MAX_VALUE, 6);
        };
    }

    // icons, no labels: done, go, search and send on a blue key
    @Override
    String returnIcon(ReturnKey returnKey) {
        return switch (returnKey) {
            case DEFAULT -> "return";
            case DONE -> "done";
            case GO -> "go";
            case SEARCH -> "search";
            case SEND -> "send";
            case NEXT -> "next";
        };
    }

    // [pt] the accessory's strip over the number and decimal pads, no fill of its own
    // unmeasured: over the phone and one-time code pads and the text keyboards, the same strip
    @Override
    double accessoryHeight() {
        return getSkinnable().isAccessory() ? 48 : 0;
    }

    @Override
    boolean showsLowerCase() {
        return false;
    }

    // a pad's letters under its digit, the digit raised for them also where there are none
    @Override
    void layoutSub(Key key, Text glyph, Text sub, double width, double height) {
        center(glyph, width, height * 0.4);
        center(sub, width, height * 0.78);
    }

    // [pitch] shift and delete 1.3 with 0.2 to the letters, 123 and return 2.5 in portrait and 2 in landscape, email's
    // @ and . 1.24 and 1, url's three keys in thirds of the rest
    private static List<List<Key>> letters(Keys keys, boolean landscape) {
        double side = landscape ? 2 : 2.5;
        double email = landscape ? 1 : 1.24;
        var numbers = page(Page.NUMBERS, "123").wide(side);
        var bottom = switch (keys) {
            case EMAIL -> List.of(numbers, space("").wide(10 - 2 * side - 2 * email), text("@").wide(email),
                    text(".").wide(email), enter().wide(side));
            case URL -> List.of(numbers, text(".").wide((10 - 2 * side) / 3), text("/").wide((10 - 2 * side) / 3),
                    text(".com").wide((10 - 2 * side) / 3), enter().wide(side));
            default -> List.of(numbers, space("").wide(10 - 2 * side), enter().wide(side));
        };
        return List.of(letters("qwertyuiop"), letters("asdfghjkl"),
                join(List.of(shift().wide(1.3), gap(0.2)), letters("zxcvbnm"), List.of(gap(0.2), delete().wide(1.3))),
                bottom);
    }

    // [pitch] as the letters' shift row: #+= and delete 1.3, five keys of 1.4 between them
    private static List<List<Key>> numbers(boolean landscape) {
        return List.of(texts("1234567890"), texts("-/:;()$&@\""),
                join(List.of(page(Page.SYMBOLS, "#+=").wide(1.3), gap(0.2)), widen(texts(".,?!'"), 1.4),
                        List.of(gap(0.2), delete().wide(1.3))),
                bottom(landscape));
    }

    // unmeasured: not captured, the symbols as iOS 26 lays them out
    private static List<List<Key>> symbols(boolean landscape) {
        return List.of(texts("[]{}#%^*+="), texts("_\\|~<>€£¥•"),
                join(List.of(page(Page.NUMBERS, "123").wide(1.3), gap(0.2)), widen(texts(".,?!'"), 1.4),
                        List.of(gap(0.2), delete().wide(1.3))),
                bottom(landscape));
    }

    private static List<Key> bottom(boolean landscape) {
        double side = landscape ? 2 : 2.5;
        return List.of(page(Page.LETTERS, "ABC").wide(side), space("").wide(10 - 2 * side), enter().wide(side));
    }

    // the digits with their letters over the corner's key, 0 and delete
    private static List<List<Key>> pad(Key corner) {
        return List.of(
                List.of(digit("1", ""), digit("2", "ABC"), digit("3", "DEF")),
                List.of(digit("4", "GHI"), digit("5", "JKL"), digit("6", "MNO")),
                List.of(digit("7", "PQRS"), digit("8", "TUV"), digit("9", "WXYZ")),
                List.of(corner, digit("0", ""), delete().look("special pad bare")));
    }

    // unmeasured: not captured, the phone pad's symbols with pause and wait
    private static List<List<Key>> phoneSymbols() {
        return List.of(
                List.of(digit("*", ""), digit("#", ""), digit("+", "")),
                List.of(digit("(", ""), digit(")", ""), digit("/", "")),
                List.of(digit(",", "pause"), digit(";", "wait"), digit(".", "")),
                List.of(page(Page.LETTERS, "123").look("special pad bare"), digit("0", ""), delete().look("special pad bare")));
    }

    private static List<Key> widen(List<Key> keys, double units) {
        return keys.stream().map(key -> key.wide(units)).toList();
    }

}
