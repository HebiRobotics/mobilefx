package us.hebi.mobilefx.controls;

import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.util.ArrayList;
import java.util.List;

/**
 * OnScreenKeyboard as Gboard 18.6 on the S20 with its default settings, English (US): the letters in lower case
 * until shifted, the top row's digits as hints, the enter key's icon by the return key. Public for the stylesheet, not
 * API.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
@Reachable(condition = OnScreenKeyboard.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialOnScreenKeyboardSkin extends OnScreenKeyboardSkin {

    public MaterialOnScreenKeyboardSkin(OnScreenKeyboard control) {
        super(control);
    }

    @Override
    Page firstPage(Keys keys) {
        return Page.LETTERS;
    }

    // as TextInput hands the keys to Android: a date on the text keyboard, as Samsung's date keypad has no separator
    @Override
    List<List<Key>> rows(Keys keys, Page page, boolean landscape) {
        return switch (keys) {
            case NONE -> List.of();
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, DATE -> switch (page) {
                case LETTERS -> letters(keys);
                case NUMBERS -> numbers();
                case SYMBOLS -> symbols();
            };
            case NUMBER, DECIMAL, SIGNED_DECIMAL, ONE_TIME_CODE -> numberPad();
            case PHONE -> page == Page.LETTERS ? phonePad() : phoneSymbols();
        };
    }

    // [dp] native-reference.md 2026-11-23 system keyboards, measure.md for the rows' tops: 360 dp wide in portrait, 726
    // in landscape beside the navigation bar, the toolbar's strip on top
    @Override
    Metrics metrics(Keys keys, boolean landscape) {
        return switch (keys) {
            // the number row on top, 284 dp in portrait and 232 in landscape
            case PASSWORD -> landscape
                    ? new Metrics(43.3, 33.9, 3.3, 6, 0, 10, Double.MAX_VALUE, 4.7)
                    : new Metrics(52, 38, 8, 10, 2, 10, Double.MAX_VALUE, 4.7);
            // 255 dp in portrait, 200 in landscape
            case TEXT, CHARACTERS, EMAIL, URL, DATE, NONE -> landscape
                    ? new Metrics(40, 34.3, 6.3, 3.9, 0, 10, Double.MAX_VALUE, 4.7)
                    : new Metrics(52, 40.4, 10, 11.4, 2, 10, Double.MAX_VALUE, 4.7);
            // the same heights in four columns
            case NUMBER, DECIMAL, SIGNED_DECIMAL, PHONE, ONE_TIME_CODE -> landscape
                    ? new Metrics(40, 36.7, 3.3, 3.3, 0, 4, Double.MAX_VALUE, 6)
                    : new Metrics(52, 44.7, 6, 6.2, 2, 4, Double.MAX_VALUE, 6);
        };
    }

    // the check of done measured, the others by the same pill
    @Override
    String returnIcon(ReturnKey returnKey) {
        return switch (returnKey) {
            case DEFAULT, DONE -> "done";
            case GO -> "go";
            case SEARCH -> "search";
            case SEND -> "send";
            case NEXT -> "next";
        };
    }

    @Override
    boolean showsLowerCase() {
        return true;
    }

    @Override
    boolean cachesPanel() {
        return true;
    }

    // a letter's digit in its top right corner, a phone pad's letters beside its digit
    @Override
    void layoutSub(Key key, Text glyph, Text sub, double width, double height) {
        var bounds = sub.getLayoutBounds();
        if (key.kind() == Kind.LETTER) {
            center(glyph, width, height / 2);
            sub.setLayoutX(snapPositionX(width - bounds.getMaxX() - 3));
            sub.setLayoutY(snapPositionY(bounds.getHeight() / 2 + 1));
            return;
        }
        var digit = glyph.getLayoutBounds();
        double x = (width - digit.getWidth() - 6 - bounds.getWidth()) / 2;
        glyph.setLayoutX(snapPositionX(x - digit.getMinX()));
        glyph.setLayoutY(snapPositionY(height / 2));
        sub.setLayoutX(snapPositionX(x + digit.getWidth() + 6 - bounds.getMinX()));
        sub.setLayoutY(snapPositionY(height / 2));
    }

    // [pitch] shift, delete, ?123 and enter 1.5, space 4, the row between shift and delete without a gap; the key
    // after ?123 is email's @, url's / and else the emoji key's comma
    private static List<List<Key>> letters(Keys keys) {
        var symbol = switch (keys) {
            case EMAIL -> text("@");
            case URL -> text("/");
            default -> text(",");
        };
        var bottom = List.of(page(Page.NUMBERS, "?123").wide(1.5).look("special pill"), symbol.look("special"), globe(),
                space("English").wide(4), text(".").look("special"), enter().wide(1.5).look("special pill"));
        var middle = List.of(letters("asdfghjkl"),
                join(List.of(shift().wide(1.5)), letters("zxcvbnm"), List.of(delete().wide(1.5))), bottom);
        return keys == Keys.PASSWORD
                ? join(List.of(texts("1234567890"), letters("qwertyuiop")), middle)
                : join(List.of(digitHints(letters("qwertyuiop"))), middle);
    }

    // unmeasured: not captured, Gboard's ?123 page as of 2024
    private static List<List<Key>> numbers() {
        return List.of(texts("1234567890"), texts("@#$_&-+()/"),
                join(List.of(page(Page.SYMBOLS, "=\\<").wide(1.5).look("special")), texts("*\"':;!?"),
                        List.of(delete().wide(1.5))),
                bottom(text(","), text(".")));
    }

    // unmeasured: not captured, Gboard's =\< page as of 2024
    private static List<List<Key>> symbols() {
        return List.of(texts("~`|•√π÷×¶∆"), texts("£¢€¥^°={}\\"),
                join(List.of(page(Page.NUMBERS, "?123").wide(1.5).look("special")), texts("%©®™✓[]"),
                        List.of(delete().wide(1.5))),
                bottom(text("<"), text(">")));
    }

    // ABC and enter 1.5 around a space of 5
    private static List<Key> bottom(Key left, Key right) {
        return List.of(page(Page.LETTERS, "ABC").wide(1.5).look("special pill"), left.look("special"),
                space("").wide(5), right.look("special"), enter().wide(1.5).look("special pill"));
    }

    // the digits in pills, the separators beside 0, minus, space, delete and enter down the right
    private static List<List<Key>> numberPad() {
        return List.of(
                List.of(digit("1", null), digit("2", null), digit("3", null), text("-").look("special pad")),
                List.of(digit("4", null), digit("5", null), digit("6", null), space(null).look("special pad")),
                List.of(digit("7", null), digit("8", null), digit("9", null), delete().look("special pad")),
                List.of(digit(",", null), digit("0", null), digit(".", null), enter().look("special pad")));
    }

    private static List<List<Key>> phonePad() {
        return List.of(
                List.of(digit("1", null), digit("2", "ABC"), digit("3", "DEF"), text("-").look("special pad")),
                List.of(digit("4", "GHI"), digit("5", "JKL"), digit("6", "MNO"), space(null).look("special pad")),
                List.of(digit("7", "PQRS"), digit("8", "TUV"), digit("9", "WXYZ"), delete().look("special pad")),
                List.of(page(Page.SYMBOLS, "* #").look("letter pad"), digit("0", "+"), digit(".", null),
                        enter().look("special pad")));
    }

    // unmeasured: not captured, the phone pad's symbols with pause and wait
    private static List<List<Key>> phoneSymbols() {
        return List.of(
                List.of(digit("*", null), digit("#", null), digit("+", null), text("-").look("special pad")),
                List.of(digit("(", null), digit(")", null), digit("/", null), space(null).look("special pad")),
                List.of(digit(",", "pause"), digit(";", "wait"), digit("N", null), delete().look("special pad")),
                List.of(page(Page.LETTERS, "123").look("letter pad"), digit("0", null), digit(".", null),
                        enter().look("special pad")));
    }

    // the digits 1 to 9 and 0 as hints on the keys
    private static List<Key> digitHints(List<Key> keys) {
        var hinted = new ArrayList<Key>();
        for (int i = 0; i < keys.size(); i++) {
            hinted.add(keys.get(i).sub(Integer.toString((i + 1) % 10)));
        }
        return hinted;
    }

}
