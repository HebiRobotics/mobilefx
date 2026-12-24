package us.hebi.mobilefx.controls;

import javafx.scene.text.Text;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Draws the {@link OnScreenKeyboard} like Gboard 18.6 with the default settings on a Galaxy S20. English (US) and
 * German were measured, and other languages mostly use the layouts of LatinIME. The letters are in lower case until
 * shift is on, the top row shows digits as hints, and the icon of the enter key depends on the return key.
 * <p>
 * The class is only public for the stylesheet and is not part of the API.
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
    KeyPage firstPage(KeyboardType keys) {
        return KeyPage.LETTERS;
    }

    // The same mapping that TextInput uses for the keyboards on Android. A date uses the text keyboard, because the
    // date keypad on Samsung phones has no separator.
    @Override
    List<List<Key>> rows(KeyboardType keys, KeyPage page, FormFactor form) {
        return switch (keys) {
            case NONE -> List.of();
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, DATE -> switch (page) {
                case LETTERS -> form.isTablet() ? createTabletLetterRows(keys, createLetterRows(), getLanguageLabel(), hasGlobeKey())
                        : createLetterRows(keys, createLetterRows(), getLanguageLabel(), hasGlobeKey());
                case NUMBERS -> form.isTablet() ? createTabletPage(createNumberRows(getCurrency())) : createNumberRows(getCurrency());
                case SYMBOLS -> form.isTablet() ? createTabletPage(createSymbolRows()) : createSymbolRows();
                case NUMPAD -> form.isTablet() ? createTabletPage(createNumpad()) : createNumpad();
            };
            case NUMBER, DECIMAL, SIGNED_DECIMAL, ONE_TIME_CODE -> createNumberPad();
            case PHONE -> page == KeyPage.LETTERS ? createPhonePad() : createPhoneSymbolRows();
        };
    }

    // [dp] The width of the system keyboard is 360 dp in portrait and 726 in landscape beside the navigation bar. The
    // strip of the toolbar is at the top.
    @Override
    Metrics metrics(KeyboardType keys, FormFactor form) {
        if (form.isTablet()) {
            return createTabletMetrics(keys);
        }
        boolean landscape = form.isLandscape();
        return switch (keys) {
            // 284 dp in portrait and 232 in landscape, with the number row at the top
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

    // unmeasured: taken from a landscape screenshot of the Tab S8 on 9to5Google (Gboard 12.9, 1024x640), times 1.5 for
    // a 1536x960 scene. The rows are a third of the height of the scene, and 41% together with the strip of the
    // toolbar. In portrait the same keys are narrower, like in the crops of 12.3 on XDA. The pads are widened to the
    // height of the letters.
    private static Metrics createTabletMetrics(KeyboardType keys) {
        return switch (keys) {
            case NUMBER, DECIMAL, SIGNED_DECIMAL, PHONE, ONE_TIME_CODE ->
                    new Metrics(67.5, 69, 15, 4.5, 13.5, 4, Double.MAX_VALUE, 15);
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, DATE, NONE ->
                    new Metrics(67.5, 69, 15, 4.5, 13.5, 12.4, Double.MAX_VALUE, 15);
        };
    }

    // the check mark for done was measured, the other icons use the same pill
    @Override
    String getReturnIcon(ReturnKey returnKey) {
        return switch (returnKey) {
            case DEFAULT, DONE -> "done";
            case GO -> "go";
            case SEARCH -> "search";
            case SEND -> "send";
            case NEXT -> "next";
        };
    }

    // Turkish uses the Türkçe-Q layout
    @Override
    LetterLayout getLetterLayout(Locale locale) {
        return locale.getLanguage().equals("tr") ? LetterLayout.TURKISH : super.getLetterLayout(locale);
    }

    @Override
    boolean shouldCachePanel() {
        return true;
    }

    @Override
    boolean fadesKeys() {
        return true;
    }

    // [s] measured: the card shows 307-337 ms after the touch
    @Override
    double accentHold() {
        return 0.32;
    }

    // the card reaches the full size ~40 ms after the first frame
    @Override
    Duration getAccentGrowDuration() {
        return Duration.millis(40);
    }

    // The lists of LatinIME. The digit of the key is where LatinIME puts the hint, or first in a list without a hint.
    // This was measured for German, French, Swedish, Spanish, and Turkish. findGboardAccents has the lists that differ in
    // Gboard.
    @Override
    List<String> accents(Key key) {
        var list = new ArrayList<>(findGboardAccents(key.text()));
        int hint = list.indexOf("%");
        if (hint >= 0) {
            list.remove(hint);
        }
        if (key.sub() != null) {
            list.add(Math.max(0, hint), key.sub());
        }
        return list;
    }

    // [s] measured: the first repeat ~430 ms after the touch, then one character every ~53 ms
    @Override
    double getDeleteRepeatDelay() {
        return 0.43;
    }

    @Override
    double getDeleteRepeatInterval() {
        return 0.053;
    }

    // Where Gboard differs from LatinIME: The English e also has an ė at the end. In Swiss German, a and u have two and
    // six more letters after the German ones. The Turkish i has no list, and ı is a separate key.
    private List<String> findGboardAccents(String letter) {
        var locale = getEffectiveLocale();
        String tag = getLanguage(locale) + "-" + locale.getCountry();
        return switch (tag.equals("de-CH") ? tag + " " + letter : getLanguage(locale) + " " + letter) {
            case "en e" -> join(getLatinAccents(letter), List.of("ė"));
            case "de-CH a" -> join(getLatinAccents(letter), List.of("ǟ", "ä\u0303"));
            case "de-CH u" -> join(getLatinAccents(letter), List.of("ǜ", "ụ", "ụ\u0308", "ụ\u0304", "ǖ", "ü\u0303"));
            case "tr i" -> List.of();
            default -> getLatinAccents(letter);
        };
    }

    // [dp] The 7 entries of e are in a card of 180 x 100 with rows of 4 and 3. So the cells are 40 dp, the size of the
    // circle of the highlight, with 10 dp around them. The card is ~6 above the key row. A row has at most 5 entries,
    // e.g., the 9 of the German o are in rows of 5 and 4.
    // unmeasured: other counts, which use the same cells, and landscape and the tablet, which are the same as portrait
    @Override
    AccentMetrics accentMetrics() {
        return new AccentMetrics(40, 40, 10, 10, 6, 5, false);
    }

    // the digit of a letter is in the top right corner, and the letters of a phone pad are beside the digit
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

    // The label of the space bar, which is empty if there is only one language. With several languages the current one
    // is first, and the others follow from the last added to the first. For example, two languages show "DE • EN", and
    // EN, DE, and FR show "EN • FR • DE" for English.
    // measured with three languages only
    private String getLanguageLabel() {
        if (!hasGlobeKey()) {
            return "";
        }
        var codes = new ArrayList<>(List.of(getLanguageCode(getEffectiveLocale())));
        getSkinnable().getLocales().reversed().stream().map(OnScreenKeyboardSkin::getLanguageCode)
                .filter(code -> !codes.contains(code)).forEach(codes::add);
        return String.join(" • ", codes);
    }

    // [pitch] Shift, delete, ?123, and enter are 1.5, and there is no gap between shift, the letters, and delete. The
    // space bar is 4. Beside it is the emoji key, or the globe if there are several languages. The key after ?123 is @
    // for email, / for URLs, and otherwise a comma. If the globe replaces the emoji key, the comma has a small emoji
    // icon.
    // Rows of eleven letters are the rows_nordic and rows_swiss of LatinIME. The letters are 0.909 on rows 1 and 2, and
    // 0.92 on row 3 with a gap of 0.28 to shift and delete. The twelve letters of Türkçe-Q are 0.833. The nine on row 3
    // are 0.862 (26.0 dp), and shift and delete share the rest (35.0 dp each).
    private static List<List<Key>> createLetterRows(KeyboardType keys, List<List<Key>> letters, String language, boolean globe) {
        var symbol = switch (keys) {
            case EMAIL -> createTextKey("@");
            case URL -> createTextKey("/");
            default -> globe ? createTextKey(",").withMark("emoji") : createTextKey(",");
        };
        var bottom = join(List.of(createPageKey(KeyPage.NUMBERS, "?123").withUnits(1.5).withLook("special pill"), symbol.withLook("special")),
                List.of(globe ? createGlobeKey() : createInertKey("emoji").withLook("letter"), createSpaceKey(language).withUnits(4)),
                List.of(createTextKey(".").withLook("special"), enter().withUnits(1.5).withLook("special pill")));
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
                join(List.of(createShiftKey().withUnits(side), createGapKey(gap)), widen(letters.get(2), third),
                        List.of(createGapKey(gap), createDeleteKey().withUnits(side))), bottom);
        return keys == KeyboardType.PASSWORD
                ? join(List.of(createTextKeys("1234567890"), first), middle)
                : join(List.of(addHints(first, "1234567890")), middle);
    }

    // unmeasured: taken from the docked keyboard of the Tab S8 on 9to5Google (Gboard 12.9, May 2023), which does not
    // show the number row for passwords. [pitch] A row has 12.4 units. Tab and delete are 1.2, caps lock (a shift key)
    // 1.4, enter 2, and the shifts 1.9 and 1.5. ?123 and emoji are 1.45, space 6.5, and the arrows and the second ?123
    // are 1.
    // Tab and emoji do nothing.
    // unmeasured: additional letters in a row, which share the room of the English letters, and the globe for several
    // languages, which replaces the emoji key like on the phone
    private static List<List<Key>> createTabletLetterRows(KeyboardType keys, List<List<Key>> letters, String language, boolean globe) {
        var symbol = switch (keys) {
            case EMAIL -> createTextKey("@");
            case URL -> createTextKey("/");
            default -> createTextKey(",");
        };
        return List.of(
                join(List.of(createInertKey("tab").withUnits(1.2)), addHints(fitToUnits(letters.get(0), 10), "1234567890"),
                        List.of(createDeleteKey().withUnits(1.2))),
                join(List.of(createShiftKey().withUnits(1.4)), fitToUnits(letters.get(1), 9),
                        List.of(enter().withUnits(2).withLook("special pill"))),
                join(List.of(createShiftKey().withUnits(1.9)), fitToUnits(letters.get(2), 7),
                        List.of(symbol, createTextKey("."), createShiftKey().withUnits(1.5))),
                List.of(createPageKey(KeyPage.NUMBERS, "?123").withUnits(1.45),
                        (globe ? createGlobeKey().withLook("special") : createInertKey("emoji")).withUnits(1.45),
                        createSpaceKey(language).withUnits(6.5), createTextKey("<"), createTextKey(">"), createPageKey(KeyPage.NUMBERS, "?123")));
    }

    // unmeasured: the symbol pages of Gboard on a tablet are not known. These are the keys of the phone in the same
    // order, widened to the 12.4 units of the letters. ABC is at the place of ?123.
    private static List<List<Key>> createTabletPage(List<List<Key>> rows) {
        return rows.stream().map(row -> {
            double units = row.stream().mapToDouble(Key::units).sum();
            return row.stream().map(key -> key.withUnits(key.units() * 12.4 / units)).toList();
        }).toList();
    }

    // The numbers with the currency of the locale on row 2. [pitch] In the bottom row ABC and enter are 1.5. The 1234
    // key is 1 and takes this room from the space bar.
    private static List<List<Key>> createNumberRows(String currency) {
        return List.of(createTextKeys("1234567890"), createTextKeys("@#" + currency + "_&-+()/"),
                join(List.of(createPageKey(KeyPage.SYMBOLS, "=\\<").withUnits(1.5).withLook("special")), createTextKeys("*\"':;!?"),
                        List.of(createDeleteKey().withUnits(1.5))),
                List.of(createPageKey(KeyPage.LETTERS, "ABC").withUnits(1.5).withLook("special pill"), createTextKey(",").withLook("special"),
                        createPageKey(KeyPage.NUMPAD, "12\n34").withLook("stacked"), createSpaceKey("").withUnits(4),
                        createTextKey(".").withLook("special"), enter().withUnits(1.5).withLook("special pill")));
    }

    // [pitch] The 1234 page. The operators and % are 1.5, and the digits share the rest. In the bottom row ABC, !?#, =,
    // and enter are 42.7 dp with the gap, and 0 takes the rest.
    // unmeasured: Gboard has a single strip with + - * / that scrolls over rows 1 to 3. Here each row has one operator,
    // and / is on the ?123 page. The page behind !?# is also the ?123 page here.
    private static List<List<Key>> createNumpad() {
        double side = (42.7 + 4.7) / 35.4;
        return List.of(
                withTallLook(join(List.of(createTextKey("+").withUnits(1.5).withLook("special")), createDigitRow("123"),
                        List.of(createTextKey("%").withUnits(1.5).withLook("special large")))),
                withTallLook(join(List.of(createTextKey("-").withUnits(1.5).withLook("special")), createDigitRow("456"),
                        List.of(createSpaceKey(null).withUnits(1.5).withLook("special")))),
                withTallLook(join(List.of(createTextKey("*").withUnits(1.5).withLook("special")), createDigitRow("789"),
                        List.of(createDeleteKey().withUnits(1.5)))),
                List.of(createPageKey(KeyPage.LETTERS, "ABC").withUnits(side).withLook("special pill"), createTextKey(",").withLook("special"),
                        createPageKey(KeyPage.NUMBERS, "!?#").withUnits(side).withLook("small"),
                        createTextKey("0").withUnits(8 - 4 * side).withLook("letter large"), createTextKey("=").withUnits(side), createTextKey(".").withLook("special"),
                        enter().withUnits(side).withLook("special pill")));
    }

    // the digits of the 1234 page, where 3 digits share 7 units
    private static List<Key> createDigitRow(String digits) {
        return widen(createTextKeys(digits), 7.0 / 3).stream().map(key -> key.withLook("letter large")).toList();
    }

    // the keys of a row on the 1234 page, which also cover the gap below the row
    private static List<Key> withTallLook(List<Key> keys) {
        return keys.stream().map(key -> key.withLook(key.look() + " tall")).toList();
    }

    // unmeasured: not captured, the =\< page of Gboard as of 2024
    private static List<List<Key>> createSymbolRows() {
        return List.of(createTextKeys("~`|•√π÷×¶∆"), createTextKeys("£¢€¥^°={}\\"),
                join(List.of(createPageKey(KeyPage.NUMBERS, "?123").withUnits(1.5).withLook("special")), createTextKeys("%©®™✓[]"),
                        List.of(createDeleteKey().withUnits(1.5))),
                createBottomRow(createTextKey("<"), createTextKey(">")));
    }

    // ABC and enter are 1.5, and the space bar between them is 5
    private static List<Key> createBottomRow(Key left, Key right) {
        return List.of(createPageKey(KeyPage.LETTERS, "ABC").withUnits(1.5).withLook("special pill"), left.withLook("special"),
                createSpaceKey("").withUnits(5), right.withLook("special"), enter().withUnits(1.5).withLook("special pill"));
    }

    // The digits are in pills, with the separators beside 0. Minus, space, delete, and enter are on the right side.
    private static List<List<Key>> createNumberPad() {
        return List.of(
                List.of(createDigitKey("1", null), createDigitKey("2", null), createDigitKey("3", null), createTextKey("-").withLook("special pad")),
                List.of(createDigitKey("4", null), createDigitKey("5", null), createDigitKey("6", null), createSpaceKey(null).withLook("special pad")),
                List.of(createDigitKey("7", null), createDigitKey("8", null), createDigitKey("9", null), createDeleteKey().withLook("special pad")),
                List.of(createDigitKey(",", null), createDigitKey("0", null), createDigitKey(".", null), enter().withLook("special pad")));
    }

    private static List<List<Key>> createPhonePad() {
        return List.of(
                List.of(createDigitKey("1", null), createDigitKey("2", "ABC"), createDigitKey("3", "DEF"), createTextKey("-").withLook("special pad")),
                List.of(createDigitKey("4", "GHI"), createDigitKey("5", "JKL"), createDigitKey("6", "MNO"), createSpaceKey(null).withLook("special pad")),
                List.of(createDigitKey("7", "PQRS"), createDigitKey("8", "TUV"), createDigitKey("9", "WXYZ"), createDeleteKey().withLook("special pad")),
                List.of(createPageKey(KeyPage.SYMBOLS, "* #").withLook("letter pad"), createDigitKey("0", "+"), createDigitKey(".", null),
                        enter().withLook("special pad")));
    }

    // not measured or captured: the symbols of the phone pad with pause and wait
    private static List<List<Key>> createPhoneSymbolRows() {
        return List.of(
                List.of(createDigitKey("*", null), createDigitKey("#", null), createDigitKey("+", null), createTextKey("-").withLook("special pad")),
                List.of(createDigitKey("(", null), createDigitKey(")", null), createDigitKey("/", null), createSpaceKey(null).withLook("special pad")),
                List.of(createDigitKey(",", "pause"), createDigitKey(";", "wait"), createDigitKey("N", null), createDeleteKey().withLook("special pad")),
                List.of(createPageKey(KeyPage.LETTERS, "123").withLook("letter pad"), createDigitKey("0", null), createDigitKey(".", null),
                        enter().withLook("special pad")));
    }

}
