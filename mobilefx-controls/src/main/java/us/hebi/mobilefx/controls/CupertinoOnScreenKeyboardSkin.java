package us.hebi.mobilefx.controls;

import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

/**
 * Draws the {@link OnScreenKeyboard} like the keyboard of an iPhone 14 Pro with iOS 27. English (US) and German were
 * measured, and other languages mostly use the layouts of LatinIME. The letters are in lower case until shift is on,
 * and in landscape the keys stay inside the safe area.
 * <p>
 * On a tablet it looks like the keyboard of the 11" iPad, with the number, decimal, and phone pads in a popover at the
 * field. The class is only public for the stylesheet and is not part of the API.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
@Reachable(condition = OnScreenKeyboard.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoOnScreenKeyboardSkin extends OnScreenKeyboardSkin {

    public CupertinoOnScreenKeyboardSkin(OnScreenKeyboard control) {
        super(control);
    }

    // iOS has no pad with a minus or with the separators of a date, so these use the numbers page of the full keyboard
    @Override
    KeyPage firstPage(KeyboardType keys) {
        return keys == KeyboardType.SIGNED_DECIMAL || keys == KeyboardType.DATE ? KeyPage.NUMBERS : KeyPage.LETTERS;
    }

    @Override
    List<List<Key>> rows(KeyboardType keys, KeyPage page, FormFactor form) {
        boolean landscape = form.isLandscape();
        return switch (keys) {
            case NONE -> List.of();
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE -> switch (page) {
                case LETTERS -> form.isTablet() ? createTabletLetterRows(keys, landscape, createLetterRows(), getTopLevelDomain(), getLanguageLabel())
                        : createLetterRows(keys, landscape, createLetterRows(), getTopLevelDomain(), getLanguageLabel());
                // unmeasured: the numbers page of the iPad, which uses the one of the iPhone
                case NUMBERS, NUMPAD -> createNumberRows(landscape, getCurrency());
                case SYMBOLS -> createSymbolRows(landscape, getCurrency());
            };
            // also used in the popover of the iPad
            case NUMBER -> createDigitPad(createGapKey(1));
            // the iPad shows the docked letters
            case ONE_TIME_CODE -> form.isTablet() ? rows(KeyboardType.TEXT, page, form) : createDigitPad(createGapKey(1));
            // the decimal separator of the locale is in the corner that is empty in the number pad
            case DECIMAL -> createDigitPad(createDigitKey(String.valueOf(DecimalFormatSymbols.getInstance().getDecimalSeparator()), "")
                    .withLook("letter pad bare"));
            case PHONE -> page == KeyPage.LETTERS ? createDigitPad(createPageKey(KeyPage.SYMBOLS, "+*#").withLook("special pad bare")) : createPhoneSymbolRows();
        };
    }

    // [pt] With several languages the globe is in the strip below the rows. It is 26 pt wide, and the center is 42.3
    // from the left edge and 31.2 below the last row. The dictation key on the opposite side is left out. In landscape
    // the globe is in the left margin beside the bottom row.
    // unmeasured: the touch area of the globe
    @Override
    KeyBelowRows getKeyBelowRows(KeyboardType keys, FormFactor form) {
        if (!hasGlobeKey() || form.isTablet()) {
            return null;
        }
        return switch (keys) {
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE -> form.isLandscape()
                    ? new KeyBelowRows(createGlobeKey().withLook("bare under"), 38, -16, 44)
                    : new KeyBelowRows(createGlobeKey().withLook("bare under"), 42.3, 31.2, 44);
            default -> null;
        };
    }

    // [pt] The width of the system keyboard is 393 pt in portrait and 852 in landscape, where the keys use the 702 in
    // the middle.
    @Override
    Metrics metrics(KeyboardType keys, FormFactor form) {
        boolean landscape = form.isLandscape();
        return switch (keys) {
            // no prediction bar, 301 pt in portrait
            // unmeasured: a password in landscape, which is 27 pt less, like in portrait
            // unmeasured: a password on the iPad, which is the same as text
            case PASSWORD -> form.isTablet() ? createTabletMetrics(landscape)
                    : landscape ? new Metrics(49.7 - 27, 32, 8, 22.3, 75 + 1, 10, Double.MAX_VALUE, 6)
                    : new Metrics(52 - 27, 43, 11, 71, 3, 10, Double.MAX_VALUE, 6);
            // 328 pt in portrait, 224 in landscape. This includes the 44 pt prediction bar at the top, and in portrait
            // also the emoji and dictation keys below the rows.
            case TEXT, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE, NONE -> form.isTablet() ? createTabletMetrics(landscape)
                    : landscape ? new Metrics(49.7, 32, 8, 22.3, 75 + 1, 10, Double.MAX_VALUE, 6)
                    : new Metrics(52, 43, 11, 71, 3, 10, Double.MAX_VALUE, 6);
            // the docked letters on the iPad, the number pad on the iPhone
            // unmeasured: a one-time code on the iPhone, which is the same as the number pad
            case ONE_TIME_CODE -> form.isTablet() ? createTabletMetrics(landscape)
                    : landscape ? new Metrics(7.7, 34, 6, 9.3, 0, 3, 136, 6)
                    : new Metrics(24, 48, 6, 68, 2.5, 3, Double.MAX_VALUE, 6);
            // 302 pt in portrait, 171 in landscape with 130 pt keys in the middle. The popover of the iPad is 267.5 x
            // 243 pt without the arrow in both orientations. The keys are 75 x 50 pt with a gap of 6. They are 12.5
            // from the top and bottom of the popover, and 15 and 15.5 from the sides, which are both 15.25 here.
            case NUMBER, DECIMAL, PHONE -> form.isTablet() ? new Metrics(12.5, 50, 6, 12.5, 12.25, 3, 81, 6)
                    : landscape ? new Metrics(7.7, 34, 6, 9.3, 0, 3, 136, 6)
                    : new Metrics(24, 48, 6, 68, 2.5, 3, Double.MAX_VALUE, 6);
        };
    }

    // The number, decimal, and phone pads of the iPad. iOS sends no keyboard notifications for them, so the content
    // does not move up.
    @Override
    boolean isPopover(KeyboardType keys, FormFactor form) {
        return form.isTablet() && switch (keys) {
            case NUMBER, DECIMAL, PHONE -> true;
            default -> false;
        };
    }

    // Icons instead of labels. The keys for done, go, search, and send are blue. The iPad always shows the return icon.
    @Override
    String getReturnIcon(ReturnKey returnKey) {
        return getFormFactor().isTablet() ? "return" : switch (returnKey) {
            case DEFAULT -> "return";
            case DONE -> "done";
            case GO -> "go";
            case SEARCH -> "search";
            case SEND -> "send";
            case NEXT -> "next";
        };
    }

    // [pt] the strip of the accessory above the number and decimal pads, which has no background
    // unmeasured: above the phone pad, the one-time code pad, and the text keyboards, which use the same strip
    @Override
    double getAccessoryHeight() {
        return getSkinnable().isDoneBarShowing() ? 48 : 0;
    }

    // German has separate keys for Ü Ö Ä, like the SWISS layout of LatinIME
    // unverified: the other languages, which use the layouts of LatinIME
    @Override
    LetterLayout getLetterLayout(Locale locale) {
        return locale.getLanguage().equals("de") ? LetterLayout.SWISS : super.getLetterLayout(locale);
    }

    // French has no apostrophe after the n, unlike in LatinIME
    // unverified: Belgian Dutch, which is the same as French
    @Override
    List<List<Key>> createLetterRows() {
        var rows = super.createLetterRows();
        return getLetterLayout(getEffectiveLocale()) == LetterLayout.AZERTY ? List.of(rows.get(0), rows.get(1), createLetterKeys("wxcvbn")) : rows;
    }

    // The lists include the letter itself. They were measured in English, German, French, and Spanish. The two rows of
    // the English a are listed from the bottom.
    // unverified: the other letters and languages, which use the lists of LatinIME after the letter
    @Override
    List<String> accents(Key key) {
        String letter = key.text();
        return switch (getEffectiveLocale().getLanguage() + " " + letter) {
            case "en a" -> List.of("a", "à", "á", "â", "ä", "ǎ", "æ", "ã", "å", "ā", "ă", "ą");
            case "en c" -> List.of("c", "ç", "ć", "č", "ċ");
            case "en e" -> List.of("ë", "é", "e", "è", "ê", "ě", "ẽ", "ē", "ė", "ę");
            case "en i" -> List.of("į", "ı", "ī", "ĩ", "ï", "í", "ì", "i", "î", "ǐ");
            case "en l" -> List.of("ľ", "ļ", "ł", "l");
            case "en n" -> List.of("ň", "ņ", "ń", "ñ", "n");
            case "en o" -> List.of("ő", "ō", "õ", "ø", "œ", "ǒ", "ö", "ó", "ò", "o", "ô");
            case "en s" -> List.of("s", "ß", "ş", "ș", "ś", "š");
            case "en u" -> List.of("ų", "ů", "ű", "ũ", "ü", "ú", "ù", "u", "û", "ǔ", "ū");
            case "en y" -> List.of("ÿ", "ŷ", "ý", "y");
            case "en z" -> List.of("z", "ź", "ž", "ż");
            case "de a" -> List.of("a", "á", "à", "â", "ă", "ą", "æ", "ã", "å", "ā");
            case "de s" -> List.of("s", "ß", "ş", "ș", "ś", "š");
            case "de o" -> List.of("ō", "ø", "œ", "õ", "ő", "ô", "ò", "ó", "o");
            case "de u" -> List.of("ū", "ů", "ű", "û", "ù", "ú", "u");
            case "fr c" -> List.of("c", "ç", "ć", "č");
            case "fr e" -> List.of("e", "é", "è", "ê", "ë", "ę", "ė", "ē");
            case "es a" -> List.of("a", "á", "à", "ä", "â", "ã", "å", "ą", "æ", "ā", "ª");
            case "es n" -> List.of("ń", "n");
            default -> {
                var latin = getLatinAccents(letter).stream().filter(entry -> !entry.equals("%")).toList();
                yield latin.isEmpty() ? latin : join(List.of(letter), latin);
            }
        };
    }

    // [s] between 0.35 and 0.40, measured
    @Override
    double accentHold() {
        return 0.375;
    }

    // [s] measured: the first repeat after ~0.85, then one every ~0.085
    @Override
    double getDeleteRepeatDelay() {
        return 0.85;
    }

    @Override
    double getDeleteRepeatInterval() {
        return 0.085;
    }

    // measured: iPhone 14 Pro, iOS 27
    @Override
    boolean keepsCapsLock() {
        return true;
    }

    // [pt] A bar with 10 entries is 374.7 x 67.7 with a pitch of 36.3. The highlight is 36.3 x 47.3, and the bar is 3.3
    // above the key row. 11 entries fill the width of the keyboard, and the 12 of the English a are in two rows of 6.
    // unmeasured: other counts, which use the same pitch, the height of the rows, and landscape and the iPad, which are
    // the same as portrait
    @Override
    AccentMetrics accentMetrics() {
        return new AccentMetrics(36.3, 47.3, (374.7 - 10 * 36.3) / 2, (67.7 - 47.3) / 2, 3.3, 11, true);
    }

    // On a pad the letters are below the digit. The digit is raised for them, even if there are none. On the iPad the
    // hint is above the letter, both measured at 0.26 and 0.68 of the key. The space bar shows the language in the
    // corner, where "EN" is 5.7 pt from the right and 6 from the bottom.
    @Override
    void layoutSub(Key key, Text glyph, Text sub, double width, double height) {
        if (key.kind() == Kind.SPACE) {
            var bounds = sub.getLayoutBounds();
            center(glyph, width, height / 2);
            sub.setLayoutX(snapPositionX(width - 5.7 - bounds.getMaxX()));
            sub.setLayoutY(snapPositionY(height - 6 - bounds.getHeight() / 2));
            return;
        }
        boolean pad = key.look().contains("pad");
        center(glyph, width, height * (pad ? 0.4 : 0.68));
        center(sub, width, height * (pad ? 0.78 : 0.26));
    }

    // [pt] The system keyboard of the 11" iPad. In landscape it is 1210 pt wide and 428 pt high, including the 55 pt
    // QuickType bar at the top. In portrait it is 834 pt wide and 340 high, including a 49 pt bar. The keys are 15 pt
    // from the sides in landscape and 9 in portrait.
    private static Metrics createTabletMetrics(boolean landscape) {
        return landscape
                ? new Metrics(66, 74, 12, 30, 8, 12.5, Double.MAX_VALUE, 14)
                : new Metrics(63, 55.5, 9, 28, 4, 12.5, Double.MAX_VALUE, 10);
    }

    // the domain on the URL keyboard, measured with German (Germany) on the iPhone
    private String getTopLevelDomain() {
        return getEffectiveLocale().getLanguage().equals("de") ? ".de" : ".com";
    }

    // The gray language code on the space bar, such as "DE". Only shown if there are several languages.
    // unmeasured: the iPad, which is the same as the iPhone
    private String getLanguageLabel() {
        return hasGlobeKey() ? getLanguageCode(getEffectiveLocale()) : null;
    }

    // [pitch] The iPad has 12.5 units per row. Tab and delete are 1.25, caps lock 1.55, return 1.95, and the shifts 2
    // and 1.5. The digits and symbols are hints. In the bottom row the globe, .?123, and dictation are 1 in landscape
    // and 1.05 in portrait. The right .?123 and hide are 1.425 and 1.5. For email the hide key, and for URLs the globe,
    // .?123, and the domain are 1.5 and 1.58.
    // unmeasured: additional letters in a row, which share the room of the English letters and have no hints
    private static List<List<Key>> createTabletLetterRows(KeyboardType keys, boolean landscape, List<List<Key>> letters, String domain,
            String language) {
        double small = landscape ? 1 : 1.05;
        double wide = landscape ? 1.5 : 1.58;
        double right = landscape ? 1.425 : 1.5;
        var numbers = createPageKey(KeyPage.NUMBERS, ".?123");
        var bottom = switch (keys) {
            case EMAIL -> List.of(createGlobeKey().withLook("special").withUnits(small), numbers.withUnits(small), createInertKey("dictate").withUnits(small),
                    createSpaceKey("").withSubText(language).withUnits(12.5 - 5 * small - wide), createTextKey("_").withUnits(small), createTextKey("-").withUnits(small),
                    createInertKey("hide").withUnits(wide));
            case URL -> join(List.of(createGlobeKey().withLook("special").withUnits(wide), numbers.withUnits(wide)),
                    widen(createTextKeys(":/_-"), (12.5 - 3 * wide - 2 * right) / 4),
                    List.of(createTextKey(domain).withUnits(wide), numbers.withUnits(right), createInertKey("hide").withUnits(right)));
            default -> List.of(createGlobeKey().withLook("special").withUnits(small), numbers.withUnits(small), createInertKey("dictate").withUnits(small),
                    createSpaceKey("").withSubText(language).withUnits(12.5 - 3 * small - 2 * right), numbers.withUnits(right),
                    createInertKey("hide").withUnits(right));
        };
        var punctuation = keys == KeyboardType.EMAIL
                ? List.of(createTextKey("@").withSubText(","), createTextKey(".").withSubText("?"))
                : List.of(createTextKey(",").withSubText("!"), createTextKey(".").withSubText("?"));
        return List.of(join(List.of(createInertKey("tab").withUnits(1.25)), addHints(fitToUnits(letters.get(0), 10), "1234567890"),
                        List.of(createDeleteKey().withUnits(1.25))),
                join(List.of(createShiftKey().withUnits(1.55)), addHints(fitToUnits(letters.get(1), 9), "@#€&*()'\""),
                        List.of(enter().withUnits(1.95))),
                join(List.of(createShiftKey().withUnits(2)), addHints(fitToUnits(letters.get(2), 7), "%-+=/;:"), punctuation,
                        List.of(createShiftKey().withUnits(1.5))),
                bottom);
    }

    // [pitch] Shift and delete are 1.3. The remaining gap to the letters is 0.2 in English and 0.52 (26 pt) in German.
    // 123 and return are 2.5 in portrait and 2 in landscape. For email the @ and . keys are 1.24 and 1, and for URLs
    // three keys share the rest equally. A row of eleven letters shares the 10 units, which gives 29.0 pt keys in
    // German. With several languages the space bar shows the language, and an emoji key without a function shares the
    // room of 123, with 1.25 for each in portrait.
    // unmeasured: the two halves in landscape
    private static List<List<Key>> createLetterRows(KeyboardType keys, boolean landscape, List<List<Key>> letters, String domain,
            String language) {
        double side = landscape ? 2 : 2.5;
        double email = landscape ? 1 : 1.24;
        var page = createPageKey(KeyPage.NUMBERS, "123");
        var numbers = language == null ? List.of(page.withUnits(side))
                : List.of(page.withUnits(side / 2), createInertKey("emoji").withUnits(side / 2));
        var bottom = switch (keys) {
            case EMAIL -> join(numbers, List.of(createSpaceKey("").withSubText(language).withUnits(10 - 2 * side - 2 * email),
                    createTextKey("@").withUnits(email), createTextKey(".").withUnits(email), enter().withUnits(side)));
            case URL -> join(numbers, List.of(createTextKey(".").withUnits((10 - 2 * side) / 3), createTextKey("/").withUnits((10 - 2 * side) / 3),
                    createTextKey(domain).withUnits((10 - 2 * side) / 3), enter().withUnits(side)));
            default -> join(numbers, List.of(createSpaceKey("").withSubText(language).withUnits(10 - 2 * side), enter().withUnits(side)));
        };
        double letter = 10.0 / Math.max(10, Math.max(letters.get(0).size(), letters.get(1).size()));
        double gap = (10 - 2 * 1.3 - letters.get(2).size() * letter) / 2;
        return List.of(widen(letters.get(0), letter), widen(letters.get(1), letter),
                join(List.of(createShiftKey().withUnits(1.3), createGapKey(gap)), widen(letters.get(2), letter),
                        List.of(createGapKey(gap), createDeleteKey().withUnits(1.3))),
                bottom);
    }

    // [pitch] like the row with shift: #+= and delete are 1.3, with five keys of 1.4 between them
    private static List<List<Key>> createNumberRows(boolean landscape, String currency) {
        return List.of(createTextKeys("1234567890"), createTextKeys("-/:;()" + currency + "&@\""),
                join(List.of(createPageKey(KeyPage.SYMBOLS, "#+=").withUnits(1.3), createGapKey(0.2)), widen(createTextKeys(".,?!'"), 1.4),
                        List.of(createGapKey(0.2), createDeleteKey().withUnits(1.3))),
                createBottomRow(landscape));
    }

    // unmeasured: the page was not captured and uses the symbols of iOS 26. The $ in place of € was measured in German,
    // and other currencies do the same.
    private static List<List<Key>> createSymbolRows(boolean landscape, String currency) {
        return List.of(createTextKeys("[]{}#%^*+="), createTextKeys("_\\|~<>" + (currency.equals("$") ? "€" : "$") + "£¥•"),
                join(List.of(createPageKey(KeyPage.NUMBERS, "123").withUnits(1.3), createGapKey(0.2)), widen(createTextKeys(".,?!'"), 1.4),
                        List.of(createGapKey(0.2), createDeleteKey().withUnits(1.3))),
                createBottomRow(landscape));
    }

    private static List<Key> createBottomRow(boolean landscape) {
        double side = landscape ? 2 : 2.5;
        return List.of(createPageKey(KeyPage.LETTERS, "ABC").withUnits(side), createSpaceKey("").withUnits(10 - 2 * side), enter().withUnits(side));
    }

    // the digits with their letters, and a bottom row with the corner key, 0, and delete
    private static List<List<Key>> createDigitPad(Key corner) {
        return List.of(
                List.of(createDigitKey("1", ""), createDigitKey("2", "ABC"), createDigitKey("3", "DEF")),
                List.of(createDigitKey("4", "GHI"), createDigitKey("5", "JKL"), createDigitKey("6", "MNO")),
                List.of(createDigitKey("7", "PQRS"), createDigitKey("8", "TUV"), createDigitKey("9", "WXYZ")),
                List.of(corner, createDigitKey("0", ""), createDeleteKey().withLook("special pad bare")));
    }

    // not measured or captured: the symbols of the phone pad with pause and wait
    private static List<List<Key>> createPhoneSymbolRows() {
        return List.of(
                List.of(createDigitKey("*", ""), createDigitKey("#", ""), createDigitKey("+", "")),
                List.of(createDigitKey("(", ""), createDigitKey(")", ""), createDigitKey("/", "")),
                List.of(createDigitKey(",", "pause"), createDigitKey(";", "wait"), createDigitKey(".", "")),
                List.of(createPageKey(KeyPage.LETTERS, "123").withLook("special pad bare"), createDigitKey("0", ""), createDeleteKey().withLook("special pad bare")));
    }

}
