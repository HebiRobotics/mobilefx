package us.hebi.mobilefx.controls;

import javafx.scene.text.Text;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OnScreenKeyboard as Gboard 18.6 on the S20 with its default settings, English (US) and German, other languages as
 * LatinIME's: the letters in lower case until shifted, the top row's digits as hints, the enter key's icon by the
 * return key. Public for the stylesheet, not API.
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
    List<List<Key>> rows(Keys keys, Page page, Form form) {
        return switch (keys) {
            case NONE -> List.of();
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, DATE -> switch (page) {
                case LETTERS -> form.tablet() ? tabletLetters(keys, letterRows(), language(), switchesLanguage())
                        : letters(keys, letterRows(), language(), switchesLanguage());
                case NUMBERS -> form.tablet() ? tabletPage(numbers(currency())) : numbers(currency());
                case SYMBOLS -> form.tablet() ? tabletPage(symbols()) : symbols();
                case NUMPAD -> form.tablet() ? tabletPage(numpad()) : numpad();
            };
            case NUMBER, DECIMAL, SIGNED_DECIMAL, ONE_TIME_CODE -> numberPad();
            case PHONE -> page == Page.LETTERS ? phonePad() : phoneSymbols();
        };
    }

    // [dp] native-reference.md 2026-11-23 system keyboards, measure.md for the rows' tops: 360 dp wide in portrait, 726
    // in landscape beside the navigation bar, the toolbar's strip on top
    @Override
    Metrics metrics(Keys keys, Form form) {
        if (form.tablet()) {
            return tabletMetrics(keys);
        }
        boolean landscape = form.landscape();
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

    // unmeasured: the Tab S8's landscape shot on 9to5Google (Gboard 12.9, 1024x640) times 1.5 for a 1536x960 scene, the
    // rows a third of its height and with the toolbar's strip 41%; the same keys narrower in portrait as XDA's crops
    // of 12.3, and the pads widened to the letters' height
    private static Metrics tabletMetrics(Keys keys) {
        return switch (keys) {
            case NUMBER, DECIMAL, SIGNED_DECIMAL, PHONE, ONE_TIME_CODE ->
                    new Metrics(67.5, 69, 15, 4.5, 13.5, 4, Double.MAX_VALUE, 15);
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, DATE, NONE ->
                    new Metrics(67.5, 69, 15, 4.5, 13.5, 12.4, Double.MAX_VALUE, 15);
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

    // round 5's Türkçe-Q for Turkish
    @Override
    Family family(Locale locale) {
        return locale.getLanguage().equals("tr") ? Family.TURKISH : super.family(locale);
    }

    @Override
    boolean cachesPanel() {
        return true;
    }

    @Override
    boolean fadesKeys() {
        return true;
    }

    // [s] measured, round 5: the card 307-337 ms after the touch
    @Override
    double accentHold() {
        return 0.32;
    }

    // round 5: full size ~40 ms after its first frame
    @Override
    Duration accentGrow() {
        return Duration.millis(40);
    }

    // LatinIME's lists with the key's digit where LatinIME puts its hint, first without one, which rounds 4 and 5 show
    // for German, French, Swedish, Spanish and Turkish; Gboard's own where they differ
    @Override
    List<String> accents(Key key) {
        var list = new ArrayList<>(gboardAccents(key.text()));
        int hint = list.indexOf("%");
        if (hint >= 0) {
            list.remove(hint);
        }
        if (key.sub() != null) {
            list.add(Math.max(0, hint), key.sub());
        }
        return list;
    }

    // [s] measured, round 5: the first repeat ~430 ms after the touch, then a character each ~53 ms, steady
    @Override
    double deleteRepeatDelay() {
        return 0.43;
    }

    @Override
    double deleteRepeatInterval() {
        return 0.053;
    }

    // round 4's English e with an ė after LatinIME's, round 5's Swiss German a and u with two and six more letters
    // after LatinIME's German ones (read off ch-hold-a.png and ch-hold-u.png), and no list on Turkish's i beside its ı
    // key
    private List<String> gboardAccents(String letter) {
        var locale = locale();
        String tag = language(locale) + "-" + locale.getCountry();
        return switch (tag.equals("de-CH") ? tag + " " + letter : language(locale) + " " + letter) {
            case "en e" -> join(latinAccents(letter), List.of("ė"));
            case "de-CH a" -> join(latinAccents(letter), List.of("ǟ", "ä\u0303"));
            case "de-CH u" -> join(latinAccents(letter), List.of("ǜ", "ụ", "ụ\u0308", "ụ\u0304", "ǖ", "ü\u0303"));
            case "tr i" -> List.of();
            default -> latinAccents(letter);
        };
    }

    // [dp] round 4: e's 7 entries in a 180 x 100 card of 4 and 3, so 40 dp cells (the highlight's circle) with 10 dp
    // around, ~6 above the key row; at most 5 to a row as German's o of 9 in 5 and 4
    // unmeasured: other counts at the same cells, landscape and the tablet as portrait
    @Override
    AccentMetrics accentMetrics() {
        return new AccentMetrics(40, 40, 10, 10, 6, 5, false);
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

    // the space bar's label: none for one language as round 5's English, with several the code before the others'
    // from the last added as round 4's "DE • EN" and round 5's "EN • FR • DE" of EN, DE and FR
    // measured with three only
    private String language() {
        if (!switchesLanguage()) {
            return "";
        }
        var codes = new ArrayList<>(List.of(code(locale())));
        getSkinnable().getLocales().reversed().stream().map(OnScreenKeyboardSkin::code)
                .filter(code -> !codes.contains(code)).forEach(codes::add);
        return String.join(" • ", codes);
    }

    // [pitch] shift, delete, ?123 and enter 1.5, space 4 beside the globe of several languages and round 5's emoji key
    // of one, the row between shift and delete without a gap; the key after ?123 is email's @, url's / and else the
    // emoji key's comma, with several languages marked with the emoji key the globe displaces (round 5). Eleven letters
    // to a row as LatinIME's rows_nordic and rows_swiss: 0.909 each on rows 1 and 2, 0.92 on row 3 with 0.28 to shift
    // and delete; Türkçe-Q's twelve 0.833 each, its nine on row 3 0.862 (26.0 dp) with shift and delete in the rest
    // (35.0 dp, round 5)
    private static List<List<Key>> letters(Keys keys, List<List<Key>> letters, String language, boolean globe) {
        var symbol = switch (keys) {
            case EMAIL -> text("@");
            case URL -> text("/");
            default -> globe ? text(",").mark("emoji") : text(",");
        };
        var bottom = join(List.of(page(Page.NUMBERS, "?123").wide(1.5).look("special pill"), symbol.look("special")),
                List.of(globe ? globe() : inert("emoji").look("letter"), space(language).wide(4)),
                List.of(text(".").look("special"), enter().wide(1.5).look("special pill")));
        int most = Math.max(letters.get(0).size(), letters.get(1).size());
        double letter = Math.min(1, 10.0 / most);
        double third = switch (most) {
            case 11 -> 0.92;
            case 12 -> 0.862;
            default -> 1;
        };
        double side = Math.min(1.5, (10 - letters.get(2).size() * third) / 2);
        double gap = (10 - 2 * side - letters.get(2).size() * third) / 2;
        var first = widen(letters.get(0), letter);
        var middle = List.of(widen(letters.get(1), letter),
                join(List.of(shift().wide(side), gap(gap)), widen(letters.get(2), third),
                        List.of(gap(gap), delete().wide(side))), bottom);
        return keys == Keys.PASSWORD
                ? join(List.of(texts("1234567890"), first), middle)
                : join(List.of(digitHints(first)), middle);
    }

    // unmeasured: the Tab S8's docked keyboard on 9to5Google (Gboard 12.9, May 2023), a password's number row not shown
    // there. [pitch] 12.4 a row: tab and delete 1.2, caps lock (a shift) 1.4 and enter 2, the shifts 1.9 and 1.5, ?123
    // and emoji 1.45, space 6.5, the arrows and the second ?123 1; tab and emoji show the letters again, as no kind
    // shows a label and types nothing
    // unmeasured: a row's extra letters, in the room of its English letters, and the globe of several languages where
    // the emoji key is, as on the phone
    private static List<List<Key>> tabletLetters(Keys keys, List<List<Key>> letters, String language, boolean globe) {
        var symbol = switch (keys) {
            case EMAIL -> text("@");
            case URL -> text("/");
            default -> text(",");
        };
        return List.of(
                join(List.of(inert("tab").wide(1.2)), digitHints(share(letters.get(0), 10)),
                        List.of(delete().wide(1.2))),
                join(List.of(shift().wide(1.4)), share(letters.get(1), 9),
                        List.of(enter().wide(2).look("special pill"))),
                join(List.of(shift().wide(1.9)), share(letters.get(2), 7),
                        List.of(symbol, text("."), shift().wide(1.5))),
                List.of(page(Page.NUMBERS, "?123").wide(1.45),
                        (globe ? globe().look("special") : inert("emoji")).wide(1.45),
                        space(language).wide(6.5), text("<"), text(">"), page(Page.NUMBERS, "?123")));
    }

    // unmeasured: Gboard's tablet symbol pages are unconfirmed (scratch/parity/keyboard/gboard-tablet-survey.md), so
    // the phone's keys in their order, widened to the letters' 12.4 a row, ABC where the letters' ?123 is
    private static List<List<Key>> tabletPage(List<List<Key>> rows) {
        return rows.stream().map(row -> {
            double units = row.stream().mapToDouble(Key::units).sum();
            return row.stream().map(key -> key.wide(key.units() * 12.4 / units)).toList();
        }).toList();
    }

    // round 5's rows with the locale's currency on row 2; [pitch] round 6's bottom row with ABC and enter 1.5 and the
    // 1234 key 1 in the space's room
    private static List<List<Key>> numbers(String currency) {
        return List.of(texts("1234567890"), texts("@#" + currency + "_&-+()/"),
                join(List.of(page(Page.SYMBOLS, "=\\<").wide(1.5).look("special")), texts("*\"':;!?"),
                        List.of(delete().wide(1.5))),
                List.of(page(Page.LETTERS, "ABC").wide(1.5).look("special pill"), text(",").look("special"),
                        page(Page.NUMPAD, "12\n34").look("stacked"), space("").wide(4),
                        text(".").look("special"), enter().wide(1.5).look("special pill")));
    }

    // [pitch] round 6's 1234 page: the operators and % 1.5, the digits the rest; ABC, !?#, = and enter 42.7 dp with
    // the gap, 0 the rest of the row
    // unmeasured: natively the operators are one strip over rows 1 to 3 with + - * / that scrolls, here a key a row and
    // / on the ?123 page; !?#'s page, the ?123 one here
    private static List<List<Key>> numpad() {
        double side = (42.7 + 4.7) / 35.4;
        return List.of(
                tall(join(List.of(text("+").wide(1.5).look("special")), digits("123"),
                        List.of(text("%").wide(1.5).look("special large")))),
                tall(join(List.of(text("-").wide(1.5).look("special")), digits("456"),
                        List.of(space(null).wide(1.5).look("special")))),
                tall(join(List.of(text("*").wide(1.5).look("special")), digits("789"),
                        List.of(delete().wide(1.5)))),
                List.of(page(Page.LETTERS, "ABC").wide(side).look("special pill"), text(",").look("special"),
                        page(Page.NUMBERS, "!?#").wide(side).look("small"),
                        text("0").wide(8 - 4 * side).look("letter large"), text("=").wide(side), text(".").look("special"),
                        enter().wide(side).look("special pill")));
    }

    // the 1234 page's digits, 7 over 3 units each
    private static List<Key> digits(String digits) {
        return widen(texts(digits), 7.0 / 3).stream().map(key -> key.look("letter large")).toList();
    }

    // a row of the 1234 page's keys over the room of the gap below them
    private static List<Key> tall(List<Key> keys) {
        return keys.stream().map(key -> key.look(key.look() + " tall")).toList();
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

    // the digits 1 to 9 and 0 as hints on the keys, none on an eleventh
    private static List<Key> digitHints(List<Key> keys) {
        var hinted = new ArrayList<Key>();
        for (int i = 0; i < keys.size(); i++) {
            hinted.add(i < 10 ? keys.get(i).sub(Integer.toString((i + 1) % 10)) : keys.get(i));
        }
        return hinted;
    }

}
