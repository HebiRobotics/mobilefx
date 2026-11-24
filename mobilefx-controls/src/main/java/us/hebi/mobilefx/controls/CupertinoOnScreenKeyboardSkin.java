package us.hebi.mobilefx.controls;

import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OnScreenKeyboard as the iPhone 14 Pro's keyboard on iOS 27, English (US) and German, other languages as LatinIME's:
 * the letters in lower case until shifted, the keys inset to the landscape's safe area; on a tablet the iPad 11"'s,
 * its number, decimal and phone pads in a popover at the field. Public for the stylesheet, not API.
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
    List<List<Key>> rows(Keys keys, Page page, Form form) {
        boolean landscape = form.landscape();
        return switch (keys) {
            case NONE -> List.of();
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE -> switch (page) {
                case LETTERS -> form.tablet() ? tabletLetters(keys, landscape, letterRows(), domain(), language())
                        : letters(keys, landscape, letterRows(), domain(), language());
                // unmeasured: the iPad's, the iPhone's
                case NUMBERS -> numbers(landscape, currency());
                case SYMBOLS -> symbols(landscape, currency());
            };
            // the iPad's popover the same pad
            case NUMBER -> pad(gap(1));
            // the iPad's docked letters, round 5's t-otc-1
            case ONE_TIME_CODE -> form.tablet() ? rows(Keys.TEXT, page, form) : pad(gap(1));
            // the locale's separator in the number pad's empty corner
            case DECIMAL -> pad(digit(String.valueOf(DecimalFormatSymbols.getInstance().getDecimalSeparator()), "")
                    .look("letter pad bare"));
            case PHONE -> page == Page.LETTERS ? pad(page(Page.SYMBOLS, "+*#").look("special pad bare")) : phoneSymbols();
        };
    }

    // [pt] round 5's hold-3.png: with several languages the globe in the strip below the rows, 26 pt at 42.3 from the
    // left edge and 31.2 below the last row; the dictation key opposite is left out
    // unmeasured: its touch area; in landscape, in the left margin beside the bottom row
    @Override
    Under under(Keys keys, Form form) {
        if (!switchesLanguage() || form.tablet()) {
            return null;
        }
        return switch (keys) {
            case TEXT, PASSWORD, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE -> form.landscape()
                    ? new Under(globe().look("bare under"), 38, -16, 44)
                    : new Under(globe().look("bare under"), 42.3, 31.2, 44);
            default -> null;
        };
    }

    // [pt] native-reference.md 2026-11-23 system keyboards, measure.md for the rows' tops: 393 pt wide in portrait,
    // 852 in landscape with the keys in the middle 702
    @Override
    Metrics metrics(Keys keys, Form form) {
        boolean landscape = form.landscape();
        return switch (keys) {
            // no prediction bar, 301 pt in portrait
            // unmeasured: landscape secure, the portrait's 27 pt less
            // unmeasured: the iPad's secure, as its text
            case PASSWORD -> form.tablet() ? tablet(landscape)
                    : landscape ? new Metrics(49.7 - 27, 32, 8, 22.3, 75 + 1, 10, Double.MAX_VALUE, 6)
                    : new Metrics(52 - 27, 43, 11, 71, 3, 10, Double.MAX_VALUE, 6);
            // 328 pt in portrait, 224 in landscape, with the 44 pt prediction bar on top and the emoji and dictation
            // keys under the rows in portrait
            case TEXT, CHARACTERS, EMAIL, URL, SIGNED_DECIMAL, DATE, NONE -> form.tablet() ? tablet(landscape)
                    : landscape ? new Metrics(49.7, 32, 8, 22.3, 75 + 1, 10, Double.MAX_VALUE, 6)
                    : new Metrics(52, 43, 11, 71, 3, 10, Double.MAX_VALUE, 6);
            // the iPad's docked letters, the iPhone's number pad
            // unmeasured: the iPhone's one-time code, as the number pad's
            case ONE_TIME_CODE -> form.tablet() ? tablet(landscape)
                    : landscape ? new Metrics(7.7, 34, 6, 9.3, 0, 3, 136, 6)
                    : new Metrics(24, 48, 6, 68, 2.5, 3, Double.MAX_VALUE, 6);
            // 302 pt in portrait, 171 in landscape with 130 pt keys in the middle; round 5's iPad popover 267.5 x 243 pt
            // without its arrow in both, 75 x 50 pt keys 6 apart, 12.5 from its top and bottom and 15 and 15.5 from its
            // sides, here 15.25 each
            case NUMBER, DECIMAL, PHONE -> form.tablet() ? new Metrics(12.5, 50, 6, 12.5, 12.25, 3, 81, 6)
                    : landscape ? new Metrics(7.7, 34, 6, 9.3, 0, 3, 136, 6)
                    : new Metrics(24, 48, 6, 68, 2.5, 3, Double.MAX_VALUE, 6);
        };
    }

    // the iPad's number, decimal and phone pads (scratch/parity/keyboard/ipad/02..04, ipad-portrait/02, round5/t-*): no
    // keyboard notifications, so nothing lifts
    @Override
    boolean popover(Keys keys, Form form) {
        return form.tablet() && switch (keys) {
            case NUMBER, DECIMAL, PHONE -> true;
            default -> false;
        };
    }

    // icons, no labels: done, go, search and send on a blue key, the iPad's return for each
    @Override
    String returnIcon(ReturnKey returnKey) {
        return form().tablet() ? "return" : switch (returnKey) {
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

    // German's dedicated Ü Ö Ä, as LatinIME's swiss
    // unverified: the other languages, as LatinIME's
    @Override
    Family family(Locale locale) {
        return locale.getLanguage().equals("de") ? Family.SWISS : super.family(locale);
    }

    // round 5's French without LatinIME's apostrophe after the n
    // unverified: Belgian Dutch, as French
    @Override
    List<List<Key>> letterRows() {
        var rows = super.letterRows();
        return family(locale()) == Family.AZERTY ? List.of(rows.get(0), rows.get(1), letters("wxcvbn")) : rows;
    }

    // rounds 4 and 5's lists with the letter among them, measured in English, German, French and Spanish; English a's
    // two rows from the bottom
    // unverified: the other letters and languages, LatinIME's lists after the letter
    @Override
    List<String> accents(Key key) {
        String letter = key.text();
        return switch (locale().getLanguage() + " " + letter) {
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
                var latin = latinAccents(letter).stream().filter(entry -> !entry.equals("%")).toList();
                yield latin.isEmpty() ? latin : join(List.of(letter), latin);
            }
        };
    }

    // [s] between 0.35 and 0.40, measured
    @Override
    double accentHold() {
        return 0.375;
    }

    // [s] measured round 5: 1, 1, 1 and 5, 7, 10, 15 and 27 deleted after holds of 0.6, 0.8, 1.0, 1.2, 1.5, 2 and 3 s
    // (~0.2 s jitter), least squares of "1 at the touch, the first repeat after d, one each i": d 0.827-0.872 and
    // i 0.082-0.087 equally good, residuals 0, 0, +2 and -2, -1, -1, 0, 0
    @Override
    double deleteRepeatDelay() {
        return 0.85;
    }

    @Override
    double deleteRepeatInterval() {
        return 0.085;
    }

    // [pt] round 4: a bar of 10 entries 374.7 x 67.7 at a pitch of 36.3 under a 36.3 x 47.3 highlight, 3.3 above the
    // key row; round 5: 11 entries across the keyboard's width, English a's 12 in two rows of 6
    // unmeasured: other counts at the same pitch, the rows' height, landscape and the iPad as portrait
    @Override
    AccentMetrics accentMetrics() {
        return new AccentMetrics(36.3, 47.3, (374.7 - 10 * 36.3) / 2, (67.7 - 47.3) / 2, 3.3, 11, true);
    }

    // a pad's letters under its digit, the digit raised for them also where there are none, and the iPad's hint over
    // its letter, both measured at 0.26 and 0.68 of the key; the space's language in its corner, round 5's "EN" 5.7 pt
    // from its right and 6 from its bottom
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

    // [pt] native-reference.md 2026-11-23 system keyboards and measure.md: the iPad 11"'s, 1210 pt wide in landscape and
    // 834 in portrait, 428 pt with the 55 pt QuickType bar on top and 340 with its 49, the keys 15 and 9 from the sides
    private static Metrics tablet(boolean landscape) {
        return landscape
                ? new Metrics(66, 74, 12, 30, 8, 12.5, Double.MAX_VALUE, 14)
                : new Metrics(63, 55.5, 9, 28, 4, 12.5, Double.MAX_VALUE, 10);
    }

    // the url keys' domain, measured with German (Germany) on the iPhone
    private String domain() {
        return locale().getLanguage().equals("de") ? ".de" : ".com";
    }

    // the space's gray language with several, round 4's "DE", none alone
    // unmeasured: the iPad's, as the iPhone's
    private String language() {
        return switchesLanguage() ? code(locale()) : null;
    }

    // [pitch] the iPad's, 12.5 to a row: tab and delete 1.25, caps 1.55 and return 1.95, the shifts 2 and 1.5, the
    // digits and symbols as hints; the bottom row's globe, .?123 and dictation 1 in landscape and 1.05 in portrait, its
    // right .?123 and hide 1.425 and 1.5, email's hide and url's globe, .?123 and domain 1.5 and 1.58
    // unmeasured: a row's extra letters, in the room of its English letters and without hints
    private static List<List<Key>> tabletLetters(Keys keys, boolean landscape, List<List<Key>> letters, String domain,
            String language) {
        double small = landscape ? 1 : 1.05;
        double wide = landscape ? 1.5 : 1.58;
        double right = landscape ? 1.425 : 1.5;
        var numbers = page(Page.NUMBERS, ".?123");
        var bottom = switch (keys) {
            case EMAIL -> List.of(globe().look("special").wide(small), numbers.wide(small), inert("dictate").wide(small),
                    space("").sub(language).wide(12.5 - 5 * small - wide), text("_").wide(small), text("-").wide(small),
                    inert("hide").wide(wide));
            case URL -> join(List.of(globe().look("special").wide(wide), numbers.wide(wide)),
                    widen(texts(":/_-"), (12.5 - 3 * wide - 2 * right) / 4),
                    List.of(text(domain).wide(wide), numbers.wide(right), inert("hide").wide(right)));
            default -> List.of(globe().look("special").wide(small), numbers.wide(small), inert("dictate").wide(small),
                    space("").sub(language).wide(12.5 - 3 * small - 2 * right), numbers.wide(right),
                    inert("hide").wide(right));
        };
        var punctuation = keys == Keys.EMAIL
                ? List.of(text("@").sub(","), text(".").sub("?"))
                : List.of(text(",").sub("!"), text(".").sub("?"));
        return List.of(join(List.of(inert("tab").wide(1.25)), hints(share(letters.get(0), 10), "1234567890"),
                        List.of(delete().wide(1.25))),
                join(List.of(shift().wide(1.55)), hints(share(letters.get(1), 9), "@#€&*()'\""),
                        List.of(enter().wide(1.95))),
                join(List.of(shift().wide(2)), hints(share(letters.get(2), 7), "%-+=/;:"), punctuation,
                        List.of(shift().wide(1.5))),
                bottom);
    }

    // [pitch] shift and delete 1.3 with the rest of the row to the letters, 0.2 in English and 0.52 (26 pt) in German,
    // 123 and return 2.5 in portrait and 2 in landscape, email's @ and . 1.24 and 1, url's three keys in thirds of the
    // rest; the letters of a row of eleven share its 10, 29.0 pt keys in German; with several languages, a language on
    // space, the inert emoji key and 123 halves of its room, round 5's 1.25 each in portrait
    // unmeasured: the halves in landscape
    private static List<List<Key>> letters(Keys keys, boolean landscape, List<List<Key>> letters, String domain,
            String language) {
        double side = landscape ? 2 : 2.5;
        double email = landscape ? 1 : 1.24;
        var page = page(Page.NUMBERS, "123");
        var numbers = language == null ? List.of(page.wide(side))
                : List.of(page.wide(side / 2), inert("emoji").wide(side / 2));
        var bottom = switch (keys) {
            case EMAIL -> join(numbers, List.of(space("").sub(language).wide(10 - 2 * side - 2 * email),
                    text("@").wide(email), text(".").wide(email), enter().wide(side)));
            case URL -> join(numbers, List.of(text(".").wide((10 - 2 * side) / 3), text("/").wide((10 - 2 * side) / 3),
                    text(domain).wide((10 - 2 * side) / 3), enter().wide(side)));
            default -> join(numbers, List.of(space("").sub(language).wide(10 - 2 * side), enter().wide(side)));
        };
        double letter = 10.0 / Math.max(10, Math.max(letters.get(0).size(), letters.get(1).size()));
        double gap = (10 - 2 * 1.3 - letters.get(2).size() * letter) / 2;
        return List.of(widen(letters.get(0), letter), widen(letters.get(1), letter),
                join(List.of(shift().wide(1.3), gap(gap)), widen(letters.get(2), letter),
                        List.of(gap(gap), delete().wide(1.3))),
                bottom);
    }

    // [pitch] as the letters' shift row: #+= and delete 1.3, five keys of 1.4 between them
    private static List<List<Key>> numbers(boolean landscape, String currency) {
        return List.of(texts("1234567890"), texts("-/:;()" + currency + "&@\""),
                join(List.of(page(Page.SYMBOLS, "#+=").wide(1.3), gap(0.2)), widen(texts(".,?!'"), 1.4),
                        List.of(gap(0.2), delete().wide(1.3))),
                bottom(landscape));
    }

    // unmeasured: not captured, the symbols as iOS 26 lays them out; German's $ in place of € measured, another
    // currency's $ as German's
    private static List<List<Key>> symbols(boolean landscape, String currency) {
        return List.of(texts("[]{}#%^*+="), texts("_\\|~<>" + (currency.equals("$") ? "€" : "$") + "£¥•"),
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

    // the hints' characters on the keys in turn, none on the keys after them
    private static List<Key> hints(List<Key> keys, String hints) {
        var hinted = new ArrayList<Key>();
        for (int i = 0; i < keys.size(); i++) {
            hinted.add(i < hints.length() ? keys.get(i).sub(hints.substring(i, i + 1)) : keys.get(i));
        }
        return hinted;
    }

}
