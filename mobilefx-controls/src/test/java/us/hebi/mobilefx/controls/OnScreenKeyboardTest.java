package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchPoint.State;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.OnScreenKeyboardSkin.KeyNode;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The on-screen keyboard on a root's system overlay: the rows of each text layout and pad on both platforms, the pages
 * its keys switch to and a new layout's or owner node's first page, nothing and no height for no keys, a letter typed in the shift's
 * case that takes an unlocked shift off, a double tap on shift that locks it, CHARACTERS caps locked, delete and return to their callbacks, the held delete repeated, a key typed at the next finger's touch, capitals while a finger holds the shift, the touches between the keys kept from the
 * app and the ones above it let through, no layout asked for by its own, the measured heights in portrait and
 * landscape, the held key drawn again in a layer above the keys with the callout above it, the iPhone pad's delete
 * held without a fill, the page keys switched at the touch and clicking the keyboard, Gboard's keys cached, the iPhone's return key icons, its
 * accessory over the keys, the letters and currency of the locale, the globe through several, iOS German's key
 * widths, the iPhone's French, Spanish and emoji key with several languages and Gboard's Türkçe-Q, a held letter's
 * long-press list and the iPhone's English ones, Gboard's after its measured hold and growing in; on
 * an iPad the pads in a popover at the owner node, below or above it, that takes no room, grows in, squares the corner
 * under its arrow in the frame it moves, and calls onDone for a tap outside it
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class OnScreenKeyboardTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void showsTheRowsOfEachTextLayout() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        assertInstanceOf(CupertinoOnScreenKeyboardSkin.class, ios.getSkin());
        ios.setKeys(Keys.TEXT);
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete"),
                List.of("123", "", "return")), rows(ios));
        ios.setKeys(Keys.EMAIL);
        assertEquals(List.of("123", "", "@", ".", "return"), rows(ios).get(3));
        ios.setKeys(Keys.URL);
        assertEquals(List.of("123", ".", "/", ".com", "return"), rows(ios).get(3));
        ios.setKeys(Keys.PASSWORD);
        assertEquals(4, rows(ios).size());

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        assertInstanceOf(MaterialOnScreenKeyboardSkin.class, android.getSkin());
        android.setKeys(Keys.TEXT);
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete"),
                List.of("?123", ",", "emoji", "", ".", "done")), rows(android));
        android.setKeys(Keys.EMAIL);
        assertEquals("@", rows(android).get(3).get(1));
        android.setKeys(Keys.URL);
        assertEquals("/", rows(android).get(3).get(1));
        android.setKeys(Keys.PASSWORD);
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), rows(android).get(0));
        assertEquals(5, rows(android).size());
    }

    // LatinIME's families on Gboard, iOS German's dedicated umlauts, the locale's letters as it changes
    @FxTest
    public void showsTheLettersOfTheLocale() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        android.setLocale(Locale.GERMANY);
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "z", "u", "i", "o", "p"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                List.of("shift", "y", "x", "c", "v", "b", "n", "m", "delete"),
                List.of("?123", ",", "emoji", "", ".", "done")), rows(android));
        android.setLocale(Locale.FRANCE);
        assertEquals(List.of(
                List.of("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"),
                List.of("q", "s", "d", "f", "g", "h", "j", "k", "l", "m"),
                List.of("shift", "w", "x", "c", "v", "b", "n", "'", "delete")), rows(android).subList(0, 3));
        assertEquals("", rows(android).get(3).get(3));
        var apostrophe = new ArrayList<String>();
        android.setOnType(apostrophe::add);
        Touch.tap(key(android, "'"));
        android.setShifted(true);
        FxTester.layoutPulse(android.getScene());
        Touch.tap(key(android, "?"));
        assertEquals(List.of("'", "?"), apostrophe);
        android.setOnType(null);
        android.setLocale(Locale.forLanguageTag("sv-SE"));
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p", "å"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete")), rows(android).subList(0, 3));
        assertNull(key(android, "å").key().sub(), "no digit on the eleventh key");
        android.setLocale(Locale.forLanguageTag("no"));
        assertEquals(List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ø", "æ"), rows(android).get(1), "as nb");
        assertEquals(List.of("å", "æ", "ä", "à", "á", "â", "ã", "ā"),
                OnScreenKeyboardSkin.latinAccents(android.getLocale()).get("a"));
        android.setLocale(Locale.forLanguageTag("de-CH"));
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "z", "u", "i", "o", "p", "ü"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"),
                List.of("shift", "y", "x", "c", "v", "b", "n", "m", "delete")), rows(android).subList(0, 3));
        android.setLocale(Locale.forLanguageTag("es-ES"));
        assertEquals(List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"), rows(android).get(1));

        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setLocale(Locale.GERMANY);
        ios.setKeys(Keys.TEXT);
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "z", "u", "i", "o", "p", "ü"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"),
                List.of("shift", "y", "x", "c", "v", "b", "n", "m", "delete"),
                List.of("123", "", "return")), rows(ios));
        ios.setKeys(Keys.URL);
        assertEquals(List.of("123", ".", "/", ".de", "return"), rows(ios).get(3));
        ios.setLocale(Locale.FRANCE);
        assertEquals(List.of("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"), rows(ios).get(0));
        assertEquals(".com", rows(ios).get(3).get(3));
        var typed = new ArrayList<String>();
        ios.setOnType(typed::add);
        ios.setLocale(Locale.forLanguageTag("sv"));
        Touch.tap(key(ios, "ö"));
        assertEquals(List.of("ö"), typed);
    }

    // [pt] native-reference.md round 4: German's 29.0 pt letters in rows as wide as the first, English's 32.7, shift
    // 44 with 26 to Y
    @FxTest
    public void givesTheIPhonesGermanLettersTheMeasuredWidths() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        assertEquals(32.7, key(ios, "q").getWidth(), 1);
        ios.setLocale(Locale.GERMANY);
        assertEquals(29.0, key(ios, "q").getWidth(), 1);
        assertEquals(29.0, key(ios, "ä").getWidth(), 1);
        assertEquals(29.0, key(ios, "y").getWidth(), 1);
        assertEquals(key(ios, "q").getLayoutX(), key(ios, "a").getLayoutX());
        assertEquals(key(ios, "ü").getLayoutX(), key(ios, "ä").getLayoutX());
        var shift = shift(ios);
        assertEquals(44, shift.getWidth(), 1);
        assertEquals(44 + 26, key(ios, "y").getLayoutX() - shift.getLayoutX(), 1);
        assertEquals(44, key(ios, "delete").getWidth(), 1);
    }

    // [pt] round 5's French AZERTY and Spanish ñ on the iPhone: 32.7 pt letters, shift and delete 44, the French row 3
    // between them centered without an apostrophe, "FR" and "ES" on space, the euro on the numbers and their lists
    @FxTest
    public void showsTheIPhonesFrenchAndSpanish() {
        ControlClock.step(true);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeys(Keys.TEXT);
            ios.setLocale(Locale.FRANCE);
            ios.getLocales().setAll(Locale.FRANCE, Locale.US);
            assertEquals(List.of(
                    List.of("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"),
                    List.of("q", "s", "d", "f", "g", "h", "j", "k", "l", "m"),
                    List.of("shift", "w", "x", "c", "v", "b", "n", "delete")), rows(ios).subList(0, 3));
            assertEquals(32.7, key(ios, "m").getWidth(), 1);
            assertEquals(32.7, key(ios, "w").getWidth(), 1);
            assertEquals(44, shift(ios).getWidth(), 1);
            assertEquals(44, key(ios, "delete").getWidth(), 1);
            assertEquals(key(ios, "e").getLayoutX(), key(ios, "w").getLayoutX(), 0.5);
            assertEquals(key(ios, "i").getLayoutX(), key(ios, "n").getLayoutX(), 0.5);
            assertEquals("FR", key(ios, "").key().sub());
            hold(ios, key(ios, "e"));
            assertEquals(List.of("e", "é", "è", "ê", "ë", "ę", "ė", "ē"), accents(ios));
            release(ios, key(ios, "e"));
            hold(ios, key(ios, "c"));
            assertEquals(List.of("c", "ç", "ć", "č"), accents(ios));
            release(ios, key(ios, "c"));
            Touch.tap(key(ios, "123"));
            assertEquals(List.of("-", "/", ":", ";", "(", ")", "€", "&", "@", "\""), rows(ios).get(1));

            Touch.tap(key(ios, "ABC"));
            ios.setLocale(Locale.forLanguageTag("es-ES"));
            ios.getLocales().setAll(Locale.forLanguageTag("es-ES"), Locale.US);
            assertEquals(List.of(
                    List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                    List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"),
                    List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete")), rows(ios).subList(0, 3));
            assertEquals(32.7, key(ios, "ñ").getWidth(), 1);
            assertEquals("ES", key(ios, "").key().sub());
            hold(ios, key(ios, "n"));
            assertEquals(List.of("ń", "n"), accents(ios));
            assertEquals("n", highlighted(ios));
            release(ios, key(ios, "n"));
            hold(ios, key(ios, "a"));
            assertEquals(List.of("a", "á", "à", "ä", "â", "ã", "å", "ą", "æ", "ā", "ª"), accents(ios));
            release(ios, key(ios, "a"));
            Touch.tap(key(ios, "123"));
            assertEquals(List.of("-", "/", ":", ";", "(", ")", "€", "&", "@", "\""), rows(ios).get(1));
        } finally {
            ControlClock.step(false);
        }
    }

    // [dp] round 5's Türkçe-Q on Gboard: 25.0 letters, 26.0 on row 3 between shift and delete of 35.0; shifted the dotted
    // İ for i and I for the dotless ı
    @FxTest
    public void showsGboardsTurkishQ() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        android.setLocale(Locale.forLanguageTag("tr-TR"));
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "ı", "o", "p", "ğ", "ü"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ş", "i"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "ö", "ç", "delete")), rows(android).subList(0, 3));
        assertEquals(25.0, key(android, "q").getWidth(), 1);
        assertEquals(25.0, key(android, "ş").getWidth(), 1);
        assertEquals(26.0, key(android, "z").getWidth(), 1);
        assertEquals(35.0, shift(android).getWidth(), 1);
        assertEquals(35.0, key(android, "delete").getWidth(), 1);

        var typed = new ArrayList<String>();
        android.setOnType(typed::add);
        for (var letter : List.of("İ", "I")) {
            android.setShifted(true);
            FxTester.layoutPulse(android.getScene());
            Touch.tap(keys(android).stream().filter(node -> node.label().equals(letter)).findFirst().orElseThrow());
        }
        assertEquals(List.of("İ", "I"), typed);
        assertEquals(List.of("ı", "i"), keys(android).stream().map(KeyNode::label)
                .filter(label -> label.equals("ı") || label.equals("i")).toList());
    }

    // € for $ on German's number pages
    @FxTest
    public void showsTheEuroOnGermansNumbers() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        Touch.tap(key(ios, "123"));
        assertTrue(rows(ios).get(1).contains("$"));
        ios.setLocale(Locale.GERMANY);
        assertEquals(List.of("-", "/", ":", ";", "(", ")", "€", "&", "@", "\""), rows(ios).get(1));
        Touch.tap(key(ios, "#+="));
        assertTrue(rows(ios).get(1).contains("$"));
        assertFalse(rows(ios).get(1).contains("€"));

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        Touch.tap(key(android, "?123"));
        assertTrue(rows(android).get(1).contains("$"));
        android.setLocale(Locale.GERMANY);
        assertEquals(List.of("@", "#", "€", "_", "&", "-", "+", "(", ")", "/"), rows(android).get(1));
    }

    // round 5's ?123 pages: the euro in France, Spain and Austria, the dollar in Sweden and Switzerland, the lira in Turkey
    @FxTest
    public void showsTheLocalesCurrencyOnTheNumbers() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        Touch.tap(key(android, "?123"));
        var currencies = new LinkedHashMap<String, String>();
        for (var tag : List.of("fr-FR", "es-ES", "de-AT", "sv-SE", "de-CH", "tr-TR", "en-US")) {
            android.setLocale(Locale.forLanguageTag(tag));
            currencies.put(tag, rows(android).get(1).get(2));
        }
        assertEquals(Map.of("fr-FR", "€", "es-ES", "€", "de-AT", "€", "sv-SE", "$", "de-CH", "$", "tr-TR", "₺",
                "en-US", "$"), currencies);

        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setLocale(Locale.FRANCE);
        ios.setKeys(Keys.TEXT);
        Touch.tap(key(ios, "123"));
        assertEquals("€", rows(ios).get(1).get(6));
    }

    @FxTest
    public void showsThePadsAndSwitchesPages() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.NUMBER);
        assertEquals(List.of(List.of("1", "2", "3"), List.of("4", "5", "6"), List.of("7", "8", "9"), List.of("0", "delete")),
                rows(ios));
        ios.setKeys(Keys.DECIMAL);
        assertEquals(List.of(String.valueOf(DecimalFormatSymbols.getInstance().getDecimalSeparator()), "0", "delete"),
                rows(ios).get(3));
        ios.setKeys(Keys.PHONE);
        Touch.tap(key(ios, "+*#"));
        assertEquals(List.of("*", "#", "+"), rows(ios).get(0));
        Touch.tap(key(ios, "123"));
        assertEquals(List.of("1", "2", "3"), rows(ios).get(0));
        ios.setKeys(Keys.SIGNED_DECIMAL);
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), rows(ios).get(0));
        Touch.tap(key(ios, "#+="));
        assertEquals("[", rows(ios).get(0).get(0));
        Touch.tap(key(ios, "ABC"));
        assertEquals("q", rows(ios).get(0).get(0));
        ios.setKeys(Keys.TEXT);
        Touch.tap(key(ios, "123"));
        assertEquals("1", rows(ios).get(0).get(0));
        ios.setKeys(Keys.EMAIL);
        assertEquals("q", rows(ios).get(0).get(0), "a new layout opens on its first page");

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        for (var keys : List.of(Keys.NUMBER, Keys.DECIMAL, Keys.SIGNED_DECIMAL, Keys.ONE_TIME_CODE)) {
            android.setKeys(keys);
            assertEquals(List.of(List.of("1", "2", "3", "-"), List.of("4", "5", "6", "space"),
                    List.of("7", "8", "9", "delete"), List.of(",", "0", ".", "done")), rows(android), keys.name());
        }
        android.setKeys(Keys.PHONE);
        assertEquals(List.of("* #", "0", ".", "done"), rows(android).get(3));
        Touch.tap(key(android, "* #"));
        assertEquals(List.of("*", "#", "+", "-"), rows(android).get(0));
        android.setKeys(Keys.DATE);
        assertEquals("q", rows(android).get(0).get(0));
        Touch.tap(key(android, "?123"));
        assertEquals("1", rows(android).get(0).get(0));
        Touch.tap(key(android, "=\\<"));
        assertEquals("~", rows(android).get(0).get(0));
        Touch.tap(key(android, "ABC"));
        assertEquals("q", rows(android).get(0).get(0));
    }

    // round 6: Gboard's 1234 key on the ?123 page, its page of digits and operators across the same width, and ABC back
    @FxTest
    public void showsGboardsNumberPadFromTheNumbers() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        Touch.tap(key(android, "?123"));
        assertEquals(List.of("ABC", ",", "12\n34", "", ".", "done"), rows(android).get(3));
        Touch.tap(key(android, "12\n34"));
        assertEquals(List.of(List.of("+", "1", "2", "3", "%"), List.of("-", "4", "5", "6", "space"),
                List.of("*", "7", "8", "9", "delete"), List.of("ABC", ",", "!?#", "0", "=", ".", "done")), rows(android));
        assertSpansTheRows(android, edges(android).get(0));
        Touch.tap(key(android, "ABC"));
        assertEquals("q", rows(android).get(0).get(0));
    }

    // round 6: the 1234 page's rows 1 to 3 44.5 dp high at the letters' row tops, its bottom row the letters' height
    @FxTest
    public void sizesGboardsNumberPadsRows() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        double q = key(android, "q").getLayoutY();
        double a = key(android, "a").getLayoutY();
        double letter = key(android, "q").getHeight();
        Touch.tap(key(android, "?123"));
        Touch.tap(key(android, "12\n34"));
        assertEquals(q, key(android, "1").getLayoutY(), 0.5);
        assertEquals(a, key(android, "4").getLayoutY(), 0.5);
        assertEquals(44.5, key(android, "1").getHeight(), 0.5);
        assertEquals(44.5, key(android, "delete").getHeight(), 0.5);
        assertEquals(letter, key(android, "0").getHeight(), 0.5);
    }

    @FxTest
    public void restsOnceLaidOut() throws Exception {
        for (var platform : PLATFORMS) {
            for (var keys : Keys.values()) {
                var keyboard = new OnScreenKeyboard();
                keyboard.setKeys(keys);
                var scene = FxTester.showScene(() -> {
                    var shown = new Scene(new MobileRoot(new VBox(keyboard)));
                    shown.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    return shown;
                }, 393, 852);
                FxTester.settle(scene);
                assertTrue(FxTester.isAtRest(scene), platform + " " + keys);
            }
        }
    }

    @FxTest
    public void showsNothingWithoutKeys() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            assertEquals(List.of(), rows(keyboard), platform.name());
            assertEquals(0, keyboard.prefHeight(393), platform.name());
            keyboard.setKeys(Keys.TEXT);
            keyboard.setKeys(Keys.NONE);
            assertEquals(List.of(), rows(keyboard), platform.name());
            assertEquals(0, keyboard.prefHeight(393), platform.name());
        }
    }

    @FxTest
    public void typesALetterInTheShiftsCaseThenTakesTheShiftOff() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            keyboard.setShifted(true);
            Touch.tap(key(keyboard, "q"));
            Touch.tap(key(keyboard, "q"));
            assertFalse(keyboard.isShifted(), platform.name());
            Touch.tap(shift(keyboard));
            assertTrue(keyboard.isShifted(), platform.name());
            Touch.tap(keyboard.lookup(".space"));
            assertTrue(keyboard.isShifted(), "a space keeps the shift on " + platform.name());
            Touch.tap(key(keyboard, "w"));
            Touch.tap(shift(keyboard));
            Touch.tap(key(keyboard, "e"));
            assertFalse(keyboard.isShifted(), platform.name());
            assertEquals(List.of("Q", "q", " ", "W", "E"), typed, platform.name());
        }
    }

    // iOS 27's letters in lower case until shifted
    @FxTest
    public void showsTheIPhonesLettersInTheShiftsCase() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        assertEquals("q", key(ios, "q").label());
        ios.setShifted(true);
        assertEquals("Q", key(ios, "q").label());
    }

    @FxTest
    public void locksTheShiftOnADoubleTap() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            Touch.doubleTap(shift(keyboard));
            assertEquals("caps-lock", shift(keyboard).label(), platform.name());
            Touch.tap(key(keyboard, "a"));
            Touch.tap(key(keyboard, "b"));
            assertTrue(keyboard.isShifted(), platform.name());
            Touch.tap(shift(keyboard));
            assertFalse(keyboard.isShifted(), platform.name());
            Touch.tap(key(keyboard, "c"));
            assertEquals(List.of("A", "B", "c"), typed, platform.name());

            typed.clear();
            keyboard.setKeys(Keys.CHARACTERS);
            Touch.tap(key(keyboard, "a"));
            Touch.tap(key(keyboard, "b"));
            assertEquals(List.of("A", "B"), typed, "CHARACTERS starts caps locked " + platform.name());
        }
    }

    // the host's shift at each show, also after the user took it off
    @FxTest
    public void locksCharactersAtEachShow() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.CHARACTERS);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            Touch.tap(shift(keyboard));
            Touch.tap(key(keyboard, "a"));
            keyboard.setShifted(true);
            assertEquals("caps-lock", shift(keyboard).label(), platform.name());
            Touch.tap(key(keyboard, "b"));
            Touch.tap(key(keyboard, "c"));
            assertEquals(List.of("a", "B", "C"), typed, platform.name());
        }
    }

    @FxTest
    public void callsDeleteAndReturn() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var calls = new ArrayList<String>();
            keyboard.setOnDelete(() -> calls.add("delete"));
            keyboard.setOnReturn(() -> calls.add("return"));
            keyboard.setOnType(calls::add);
            Touch.tap(key(keyboard, "delete"));
            Touch.tap(key(keyboard, platform == MobileOs.IOS ? "return" : "done"));
            Touch.tap(keyboard.lookup(".space"));
            assertEquals(List.of("delete", "return", " "), calls, platform.name());
        }
    }

    @FxTest
    public void keepsTheTouchesBetweenTheKeysFromTheApp() {
        for (var platform : PLATFORMS) {
            var below = new Button();
            below.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            var fired = new ArrayList<String>();
            below.setOnAction(event -> fired.add("app"));
            var keyboard = keyboard(platform, 393, 852, below);
            keyboard.setKeys(Keys.TEXT);
            var scene = keyboard.getScene();
            FxTester.layoutPulse(scene);
            var q = key(keyboard, "q").localToScene(key(keyboard, "q").getLayoutBounds());
            // between the first row's first two keys, then above the keyboard
            Touch.tap(scene, q.getMaxX() + 1, q.getCenterY());
            assertEquals(List.of(), fired, platform.name());
            Touch.tap(scene, 100, 100);
            assertEquals(List.of("app"), fired, platform.name());
        }
    }

    @FxTest
    public void isTheMeasuredHeightInPortraitAndLandscape() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        assertEquals(328, ios.prefHeight(393), 0.5);
        ios.setKeys(Keys.PASSWORD);
        assertEquals(301, ios.prefHeight(393), 0.5);
        ios.setKeys(Keys.NUMBER);
        assertEquals(302, ios.prefHeight(393), 0.5);
        ios = keyboard(MobileOs.IOS, 852, 393);
        ios.setKeys(Keys.TEXT);
        assertEquals(224, ios.prefHeight(852), 0.5);
        ios.setKeys(Keys.NUMBER);
        assertEquals(171, ios.prefHeight(852), 0.5);

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        assertEquals(255, android.prefHeight(360), 0.5);
        android.setKeys(Keys.PASSWORD);
        assertEquals(284, android.prefHeight(360), 0.5);
        android.setKeys(Keys.NUMBER);
        assertEquals(255, android.prefHeight(360), 0.5);
        android = keyboard(MobileOs.ANDROID, 726, 360);
        android.setKeys(Keys.TEXT);
        assertEquals(200, android.prefHeight(726), 0.5);
        android.setKeys(Keys.PASSWORD);
        assertEquals(232, android.prefHeight(726), 0.5);
        android.setKeys(Keys.PHONE);
        assertEquals(200, android.prefHeight(726), 0.5);
    }

    @FxTest
    public void isTheIPadsDockedKeyboardInATabletsScene() {
        var landscape = keyboard(MobileOs.IOS, 1210, 834);
        landscape.setKeys(Keys.TEXT);
        assertEquals(428, landscape.prefHeight(1210), 0.5);
        assertEquals(81.5, key(landscape, "q").getWidth(), 1);
        var portrait = keyboard(MobileOs.IOS, 834, 1210);
        portrait.setKeys(Keys.TEXT);
        assertEquals(340, portrait.prefHeight(834), 0.5);
        assertEquals(56, key(portrait, "q").getWidth(), 1);
        var phone = keyboard(MobileOs.IOS, 393, 852);
        phone.setKeys(Keys.TEXT);
        assertEquals(328, phone.prefHeight(393), 0.5);
    }

    // the iPad 11"'s number pad: a 267.5 x 243 pt card 13.5 below the arrow's tip at the field's text start, 75 x 50 pt
    // keys
    @FxTest
    public void showsTheIPadsPadsInAPopoverAtTheOwnerNode() {
        for (double[] size : new double[][]{{1210, 834}, {834, 1210}}) {
            var field = new Region();
            field.setManaged(false);
            field.setPadding(new Insets(0, 0, 0, 14));
            field.resizeRelocate(400, 100, 300, 40);
            var keyboard = keyboard(MobileOs.IOS, size[0], size[1], new Pane(field));
            keyboard.setKeys(Keys.NUMBER);
            keyboard.setAccessory(true);
            assertFalse(keyboard.isPopupShowing(), "without an owner node");
            keyboard.setOwnerNode(field);
            assertTrue(keyboard.isPopupShowing());
            assertEquals(0, keyboard.prefHeight(size[0]), "takes no room at the bottom");
            assertEquals(List.of(List.of("1", "2", "3"), List.of("4", "5", "6"), List.of("7", "8", "9"),
                    List.of("0", "delete")), rows(keyboard));
            var card = bounds(keyboard.lookup(".panel"));
            assertEquals(267.5, card.getWidth(), 0.5);
            assertEquals(243, card.getHeight(), 0.5);
            assertEquals(140 - 6.5 + 13.5, card.getMinY(), 1, "below the field");
            assertEquals(400 + 14 + 1.25 - 267.5 / 2, card.getMinX(), 1, "at the text start's middle");
            var arrow = bounds(keyboard.lookup(".arrow"));
            assertEquals(400 + 14 + 1.25, arrow.getCenterX(), 0.5);
            assertEquals(13.5, arrow.getHeight(), 0.5);
            var one = bounds(key(keyboard, "1"));
            assertEquals(75, one.getWidth(), 0.5);
            assertEquals(50, one.getHeight(), 0.5);
            assertEquals(card.getMinX() + 15.25, one.getMinX(), 1);
            assertEquals(card.getMinY() + 12.5, one.getMinY(), 0.5);
            assertFalse(keyboard.lookup(".accessory-done").isVisible(), "no Done strip");

            // at the bottom it goes above the field, at the edge it keeps the margin
            field.relocate(0, size[1] - 60);
            FxTester.layoutPulse(keyboard.getScene());
            card = bounds(keyboard.lookup(".panel"));
            assertEquals(size[1] - 60 + 6.5 - 13.5, card.getMaxY(), 1, "above the field");
            assertEquals(10, card.getMinX(), 0.5);
            assertEquals(10 + 16.5, bounds(keyboard.lookup(".arrow")).getCenterX(), 0.5, "on the card, nearest the caret");
        }
    }

    @FxTest
    public void growsThePopoverInAndCallsDoneForATapOutside() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.DECIMAL);
        keyboard.setOwnerNode(field);
        var skin = (OnScreenKeyboardSkin) keyboard.getSkin();
        assertNotNull(skin.presenting, "grows in");
        assertEquals(CacheHint.SCALE, keyboard.lookup(".frame").getCacheHint(), "its cache scaled");
        FxTester.advance(Duration.millis(210));
        assertNull(skin.presenting, "in 0.2 s");
        assertEquals(1, keyboard.lookup(".frame").getOpacity());
        assertEquals(CacheHint.DEFAULT, keyboard.lookup(".frame").getCacheHint());

        var done = new ArrayList<String>();
        keyboard.setOnDone(() -> done.add("done"));
        keyboard.setOnType(done::add);
        Touch.tap(key(keyboard, "5"));
        assertEquals(List.of("5"), done, "a key types");
        Touch.tap(keyboard.getScene(), 1100, 700);
        assertEquals(List.of("5", "done"), done, "a tap outside");

        var phone = keyboard(MobileOs.IOS, 393, 852);
        phone.setKeys(Keys.NUMBER);
        phone.setOwnerNode(new Region());
        assertFalse(phone.isPopupShowing(), "docked on a phone");
        var text = keyboard(MobileOs.IOS, 1210, 834);
        text.setKeys(Keys.TEXT);
        text.setOwnerNode(new Region());
        assertFalse(text.isPopupShowing(), "the text keyboard docks");
    }

    // round 5: without its owner node it shrinks into the arrow's tip while it fades, in 0.2 s, its keys typing nothing
    // and a tap beside it calling no onDone meanwhile; then it is no popover and opens on the first page
    @FxTest
    public void shrinksThePopoverIntoItsTipWhenItsOwnerNodeGoes() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.PHONE);
        keyboard.setOwnerNode(field);
        var skin = (OnScreenKeyboardSkin) keyboard.getSkin();
        FxTester.advance(Duration.millis(210));
        Touch.tap(key(keyboard, "+*#"));
        var typed = new ArrayList<String>();
        keyboard.setOnType(typed::add);
        keyboard.setOnDone(() -> typed.add("done"));
        var plus = bounds(key(keyboard, "+"));
        var frame = keyboard.lookup(".frame");

        keyboard.setOwnerNode(null);
        assertNotNull(skin.dismissing, "shrinks");
        assertTrue(keyboard.isPopupShowing(), "while it shrinks");
        FxTester.advance(Duration.millis(100));
        var shrunk = bounds(key(keyboard, "+"));
        assertTrue(shrunk.getWidth() < plus.getWidth() && shrunk.getMaxX() < plus.getMaxX(), "toward the tip: " + shrunk);
        assertTrue(frame.getOpacity() > 0 && frame.getOpacity() < 1, "fading: " + frame.getOpacity());
        Touch.tap(keyboard.getScene(), shrunk.getCenterX(), shrunk.getCenterY());
        Touch.tap(keyboard.getScene(), 1100, 700);
        assertEquals(List.of(), typed);

        FxTester.advance(Duration.millis(110));
        assertNull(skin.dismissing, "in 0.2 s");
        assertFalse(keyboard.isPopupShowing());
        assertEquals(1, frame.getOpacity());
        assertEquals(List.of("1", "2", "3"), rows(keyboard).get(0), "on the first page");
    }

    // round 5: the iPad's one-time code docks its letters, the iPhone's is the number pad
    @FxTest
    public void docksTheIPadsOneTimeCodeAsItsLetters() {
        var field = new Region();
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.ONE_TIME_CODE);
        keyboard.setOwnerNode(field);
        assertFalse(keyboard.isPopupShowing());
        assertEquals(List.of("tab", "q"), rows(keyboard).get(0).subList(0, 2));
        assertEquals(428, keyboard.prefHeight(1210), 0.5);
        Touch.tap(key(keyboard, ".?123"));
        assertEquals("1", rows(keyboard).get(0).get(0));

        var phone = keyboard(MobileOs.IOS, 393, 852);
        phone.setKeys(Keys.ONE_TIME_CODE);
        assertEquals(List.of("1", "2", "3"), rows(phone).get(0));
    }

    // the press layer grows in with the card, and a press after it types its key
    @FxTest
    public void showsAPressInThePopoverOverItsKey() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.NUMBER);
        keyboard.setOwnerNode(field);
        var typed = new ArrayList<String>();
        keyboard.setOnType(typed::add);
        var scene = keyboard.getScene();
        var press = keyboard.lookup(".press");
        FxTester.advance(Duration.millis(100));
        var five = bounds(key(keyboard, "5"));
        assertTrue(five.getWidth() < 70, "halfway grown: " + five);
        Touch.press(scene, five.getCenterX(), five.getCenterY());
        FxTester.layoutPulse(scene);
        assertTrue(press.isVisible());
        var pressed = press.localToScene(press.getLayoutBounds());
        assertEquals(five.getMinX(), pressed.getMinX(), 0.5, "scaled with the card");
        assertEquals(five.getMinY(), pressed.getMinY(), 0.5);
        assertEquals(five.getWidth(), pressed.getWidth(), 0.5);
        assertEquals(five.getHeight(), pressed.getHeight(), 0.5);
        Touch.release(scene, five.getCenterX(), five.getCenterY());
        assertEquals(List.of("5"), typed);

        FxTester.advance(Duration.millis(300));
        assertPressShows(keyboard, key(keyboard, "8"), null);
        assertEquals(List.of("5", "8"), typed, "the release types it");
    }

    // the side and the corner under the arrow chosen before the pulse's CSS pass, so the card's radii change in the
    // frame the arrow moves
    @FxTest
    public void squaresThePopoversCornerInTheFrameItMoves() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.NUMBER);
        keyboard.setOwnerNode(field);
        var panel = (Region) keyboard.lookup(".panel");
        bounds(panel);
        bounds(panel);
        assertEquals(34, panel.getBackground().getFills().get(0).getRadii().getBottomLeftHorizontalRadius(), 0.5);

        field.relocate(0, 834 - 60);
        FxTester.layoutPulse(keyboard.getScene());
        assertEquals(180, keyboard.lookup(".arrow").getRotate(), "above");
        assertEquals(0, panel.getBackground().getFills().get(0).getRadii().getBottomLeftHorizontalRadius(),
                "square under the arrow");
    }

    // its side and squared corner in the first pulse it shows in, not a pulse late
    @FxTest
    public void aimsThePopoverInItsFirstPulse() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(0, 834 - 60, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.NUMBER);
        keyboard.setOwnerNode(field);
        FxTester.layoutPulse(keyboard.getScene());
        assertEquals(180, keyboard.lookup(".arrow").getRotate(), "above");
        var panel = (Region) keyboard.lookup(".panel");
        assertEquals(834 - 60 + 6.5 - 13.5, panel.localToScene(panel.getLayoutBounds()).getMaxY(), 1);
        assertEquals(0, panel.getBackground().getFills().get(0).getRadii().getBottomLeftHorizontalRadius(),
                "square under the arrow");
    }

    private static Bounds bounds(Node node) {
        FxTester.layoutPulse(node.getScene());
        return node.localToScene(node.getLayoutBounds());
    }

    // the survey's Tab S8: tab, caps lock and enter beside the letters, a shift each side, 39% of the screen; unmeasured:
    // the globe of several languages where its emoji key is
    @FxTest
    public void showsGboardsTabletRowsOnATablet() {
        var android = keyboard(MobileOs.ANDROID, 1536, 960);
        android.getLocales().setAll(Locale.US, Locale.GERMANY);
        android.setKeys(Keys.TEXT);
        var rows = rows(android);
        assertEquals(List.of("tab", "q"), rows.get(0).subList(0, 2));
        assertEquals(List.of("l", "done"), rows.get(1).subList(9, 11));
        assertEquals("shift", rows.get(2).get(0));
        assertEquals("shift", rows.get(2).get(rows.get(2).size() - 1));
        assertEquals(List.of("?123", "globe"), rows.get(3).subList(0, 2));
        assertEquals(0.39, android.prefHeight(1536) / 960, 0.05);
        android.getLocales().setAll(Locale.US);
        assertEquals(List.of("?123", "emoji"), rows(android).get(3).subList(0, 2), "one language");

        android = keyboard(MobileOs.ANDROID, 412, 915);
        android.getLocales().setAll(Locale.US, Locale.GERMANY);
        android.setKeys(Keys.TEXT);
        assertTrue(rows(android).get(3).contains("globe"));
    }

    // the click of a page key's tap on the keyboard, not on the scene, whose filter on the desktop took it for a tap
    // beside the keys (Pi 5 r6): the tablet's two ?123 keys in German and English, the phone's
    @FxTest
    public void clicksThePageKeysOnTheKeyboard() {
        for (var tag : List.of("de-DE", "en-US")) {
            for (int which = 0; which < 2; which++) {
                var android = keyboard(MobileOs.ANDROID, 1536, 960);
                android.setLocale(Locale.forLanguageTag(tag));
                android.setKeys(Keys.TEXT);
                var numbers = keys(android).stream().filter(node -> node.label().equals("?123")).toList().get(which);
                assertTapClicksTheKeyboard(android, numbers);
                assertEquals("1", rows(android).get(0).get(0), tag);
            }
        }
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        assertTapClicksTheKeyboard(android, key(android, "?123"));
    }

    // unmeasured pages: the tablet's ?123 and =\< pages across the letters' width with no wider gap than between keys,
    // ABC under the left ?123 and a key under the right one
    @FxTest
    public void laysTheTabletsSymbolPagesAcross() {
        var android = keyboard(MobileOs.ANDROID, 1536, 960);
        android.setKeys(Keys.TEXT);
        var letters = edges(android).get(0);
        var tapped = keys(android).stream().filter(node -> node.label().equals("?123"))
                .map(node -> node.localToScene(node.getLayoutBounds())).toList();
        Touch.tap(key(android, "?123"));
        assertEquals("1", rows(android).get(0).get(0));
        assertSpansTheRows(android, letters);
        assertEquals("ABC", keyAt(android, tapped.get(0)).label());
        assertEquals("done", keyAt(android, tapped.get(1)).label());
        Touch.tap(key(android, "=\\<"));
        assertEquals("~", rows(android).get(0).get(0));
        assertSpansTheRows(android, letters);
    }

    // [scene px] each row's left and right edge and its widest gap between keys
    private static List<double[]> edges(OnScreenKeyboard keyboard) {
        FxTester.layoutPulse(keyboard.getScene());
        var rows = new TreeMap<Double, List<Bounds>>();
        for (var node : keys(keyboard)) {
            rows.computeIfAbsent(node.getLayoutY(), y -> new ArrayList<>()).add(node.localToScene(node.getLayoutBounds()));
        }
        return rows.values().stream().map(row -> {
            var sorted = row.stream().sorted((a, b) -> Double.compare(a.getMinX(), b.getMinX())).toList();
            double gap = 0;
            for (int i = 1; i < sorted.size(); i++) {
                gap = Math.max(gap, sorted.get(i).getMinX() - sorted.get(i - 1).getMaxX());
            }
            return new double[]{sorted.get(0).getMinX(), sorted.get(sorted.size() - 1).getMaxX(), gap};
        }).toList();
    }

    private static void assertSpansTheRows(OnScreenKeyboard keyboard, double[] letters) {
        for (var row : edges(keyboard)) {
            assertEquals(letters[0], row[0], 1);
            assertEquals(letters[1], row[1], 1);
            assertTrue(row[2] <= letters[2] + 1, row[2] + " wider than " + letters[2]);
        }
    }

    // the key whose bounds hold the center of the scene's bounds
    private static KeyNode keyAt(OnScreenKeyboard keyboard, Bounds at) {
        FxTester.layoutPulse(keyboard.getScene());
        return keys(keyboard).stream()
                .filter(node -> node.localToScene(node.getLayoutBounds()).contains(at.getCenterX(), at.getCenterY()))
                .findFirst().orElseThrow(() -> new AssertionError("no key at " + at));
    }

    private static void assertTapClicksTheKeyboard(OnScreenKeyboard keyboard, KeyNode key) {
        var clicked = new ArrayList<Object>();
        keyboard.getScene().addEventFilter(MouseEvent.MOUSE_CLICKED, event -> clicked.add(event.getTarget()));
        Touch.tap(key);
        assertEquals(1, clicked.size());
        Node node = clicked.get(0) instanceof Node target ? target : null;
        while (node != null && node != keyboard) {
            node = node.getParent();
        }
        assertSame(keyboard, node, "clicked " + clicked.get(0));
    }

    // round 5: Gboard's emoji key with one language where several have the globe and an 11 dp emoji 12.5 dp down the
    // comma, space 138 dp in both and without a label with one; email's @ without the mark
    @FxTest
    public void givesGboardsOneLanguageTheEmojiKey() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        assertEquals(List.of("?123", ",", "emoji", "", ".", "done"), rows(android).get(3));
        assertEquals(138, ((Region) android.lookup(".space")).getWidth(), 0.5);
        assertNull(key(android, ",").lookup(".mark"));
        android.getLocales().setAll(Locale.US, Locale.GERMANY);
        assertEquals(List.of("?123", ",", "globe"), rows(android).get(3).subList(0, 3));
        assertEquals(138, ((Region) android.lookup(".space")).getWidth(), 0.5);
        var comma = key(android, ",");
        var mark = (Region) comma.lookup(".mark.emoji");
        assertEquals(11, mark.getWidth(), 0.5);
        assertEquals(comma.getWidth() / 2, mark.getBoundsInParent().getCenterX(), 0.5);
        assertEquals(12.5 / 41.7 * comma.getHeight(), mark.getBoundsInParent().getCenterY(), 0.5);
        android.setKeys(Keys.EMAIL);
        assertNull(key(android, "@").lookup(".mark"));
    }

    // round 4: Gboard's globe in the bottom row and "DE • EN" on space, the iPhone's globe under the rows and a gray
    // "DE" on space, none with one, with three the others from the last added; a tap shows the next language's letters
    // and wraps around
    @FxTest
    public void cyclesTheLocalesWithTheGlobe() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        android.getLocales().setAll(Locale.GERMANY);
        assertTrue(rows(android).stream().noneMatch(row -> row.contains("globe")), "one language");
        android.getLocales().setAll(Locale.GERMANY, Locale.US);
        assertEquals(List.of("?123", ",", "globe", "EN • DE", ".", "done"), rows(android).get(3));
        Touch.tap(key(android, "globe"));
        assertEquals(Locale.GERMANY, android.getLocale());
        assertEquals("z", rows(android).get(0).get(5));
        assertEquals("DE • EN", rows(android).get(3).get(3));
        Touch.tap(key(android, "globe"));
        assertEquals(Locale.US, android.getLocale());
        assertEquals("y", rows(android).get(0).get(5));
        android.getLocales().setAll(Locale.US, Locale.GERMANY, Locale.FRANCE);
        assertEquals("EN • FR • DE", rows(android).get(3).get(3), "the others from the last added");
        Touch.tap(key(android, "globe"));
        Touch.tap(key(android, "globe"));
        assertEquals("FR • DE • EN", rows(android).get(3).get(3));

        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        assertEquals(4, rows(ios).size());
        assertNull(key(ios, "").key().sub());
        ios.getLocales().setAll(Locale.US, Locale.GERMANY);
        var rows = rows(ios);
        assertEquals(List.of(List.of("123", "emoji", "", "return"), List.of("globe")), rows.subList(3, 5),
                "under the rows");
        assertEquals("EN", key(ios, "").key().sub());
        Touch.tap(key(ios, "globe"));
        assertEquals(Locale.GERMANY, ios.getLocale());
        assertEquals(List.of("q", "w", "e", "r", "t", "z", "u", "i", "o", "p", "ü"), rows(ios).get(0));
        assertEquals("DE", key(ios, "").key().sub());
        Touch.tap(key(ios, "globe"));
        assertEquals(Locale.US, ios.getLocale());
        assertEquals("y", rows(ios).get(0).get(5));
        ios.setKeys(Keys.NUMBER);
        assertTrue(rows(ios).stream().noneMatch(row -> row.contains("globe")), "a pad");
    }

    // [pt] round 5's French, Spanish and German and round 4's German url and email: with several languages the iPhone's
    // bottom row 123, an inert emoji key, space and return 42, 42.3, 187 and 90.7 wide, with one 123 90.3
    @FxTest
    public void givesTheIPhonesSeveralLanguagesTheEmojiKey() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        assertEquals(90.3, key(ios, "123").getWidth(), 1);
        ios.getLocales().setAll(Locale.US, Locale.GERMANY);
        assertEquals(List.of("123", "emoji", "", "return"), rows(ios).get(3));
        assertEquals(42, key(ios, "123").getWidth(), 1);
        assertEquals(42.3, key(ios, "emoji").getWidth(), 1);
        assertEquals(187, key(ios, "").getWidth(), 1);
        assertEquals(90.7, key(ios, "return").getWidth(), 1);
        var deletes = new ArrayList<String>();
        ios.setOnDelete(() -> deletes.add("delete"));
        var typed = new ArrayList<String>();
        ios.setOnType(typed::add);
        Touch.tap(key(ios, "emoji"));
        assertEquals(List.of(), typed);
        assertEquals(List.of(), deletes);
        ios.setLocale(Locale.GERMANY);
        ios.setKeys(Keys.URL);
        assertEquals(List.of("123", "emoji", ".", "/", ".de", "return"), rows(ios).get(3));
        ios.setKeys(Keys.EMAIL);
        assertEquals(List.of("123", "emoji", "", "@", ".", "return"), rows(ios).get(3));
    }

    // the cached panel looks the same before, during and after the press; a special key has no bubble
    @FxTest
    public void pressesGboardsKeyInALayerAboveItsCachedKeys() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.TEXT);
        FxTester.layoutPulse(android.getScene());
        var panel = android.lookup(".panel");
        assertTrue(panel.isCache());
        String atRest = drawn(panel);
        assertPressShows(android, key(android, "g"), "g");
        assertEquals(atRest, drawn(panel));
        assertPressShows(android, key(android, "delete"), null);
        assertEquals(atRest, drawn(panel));
    }

    // its keys uncached, the same layer with the callout
    @FxTest
    public void pressesTheIPhonesKeyWithItsCallout() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        assertFalse(ios.lookup(".panel").isCache());
        assertPressShows(ios, key(ios, "g"), "g");
        assertPressShows(ios, key(ios, "delete"), null);
    }

    // a pad's delete has no key shape, its digits do
    @FxTest
    public void holdsTheIPhonePadsDeleteWithoutAFill() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.NUMBER);
        var press = (Region) ios.lookup(".press");
        assertPressShows(ios, key(ios, "5"), null);
        assertTrue(hasFill(press));
        assertPressShows(ios, key(ios, "delete"), null);
        assertFalse(hasFill(press));
    }

    // at the touch down, before the release, the new page's key under the finger held and the release typing nothing
    @FxTest
    public void switchesPagesAtTheTouch() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            var scene = keyboard.getScene();
            var press = keyboard.lookup(".press");
            var numbers = key(keyboard, platform == MobileOs.IOS ? "123" : "?123");
            var bounds = numbers.localToScene(numbers.getLayoutBounds());
            Touch.press(scene, bounds.getCenterX(), bounds.getCenterY());
            assertEquals("1", rows(keyboard).get(0).get(0), platform.name());
            var letters = key(keyboard, "ABC");
            assertTrue(press.isVisible(), platform.name());
            assertEquals(letters.localToScene(letters.getLayoutBounds()), press.localToScene(press.getLayoutBounds()));
            assertEquals("ABC", shown((Parent) press), platform.name());
            Touch.release(scene, bounds.getCenterX(), bounds.getCenterY());
            FxTester.layoutPulse(scene);
            assertFalse(press.isVisible(), platform.name());
            assertEquals(List.of(), typed, platform.name());
            assertEquals("1", rows(keyboard).get(0).get(0), "the release switches no further " + platform.name());
        }
    }

    // the same keys for the next field, or for none after a hide, open on the letters again
    @FxTest
    public void opensANewOwnerNodeOnTheFirstPage() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            keyboard.setOwnerNode(new Region());
            for (var next : new Region[]{new Region(), null}) {
                var numbers = key(keyboard, platform == MobileOs.IOS ? "123" : "?123");
                var bounds = numbers.localToScene(numbers.getLayoutBounds());
                Touch.press(keyboard.getScene(), bounds.getCenterX(), bounds.getCenterY());
                Touch.release(keyboard.getScene(), bounds.getCenterX(), bounds.getCenterY());
                assertEquals("1", rows(keyboard).get(0).get(0), platform.name());
                keyboard.setOwnerNode(next);
                keyboard.setKeys(Keys.TEXT);
                assertEquals("q", rows(keyboard).get(0).get(0).toLowerCase(), platform.name());
            }
        }
    }

    // held on the fake clock: the platform's list over the key row in the keyboard in place of the callout, the letter
    // or the first entry highlighted, a drag and release that types an entry, a release off the list that types nothing,
    // a letter without a list that just types
    @FxTest
    public void opensTheLongPressListOfAHeldLetter() {
        ControlClock.step(true);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeys(Keys.TEXT);
                var scene = keyboard.getScene();
                var typed = new ArrayList<String>();
                keyboard.setOnType(typed::add);
                var e = key(keyboard, "e");
                var list = keyboard.lookup(".accents");
                hold(keyboard, e);
                assertTrue(list.isVisible(), platform.name());
                assertFalse(keyboard.lookup(".callout").isVisible(), platform.name());
                assertEquals(platform == MobileOs.IOS
                        ? List.of("ë", "é", "e", "è", "ê", "ě", "ẽ", "ē", "ė", "ę")
                        : List.of("3", "é", "è", "ê", "ë", "ē", "ė"), accents(keyboard), platform.name());
                assertEquals(platform == MobileOs.IOS ? "e" : "3", highlighted(keyboard), platform.name());
                var bounds = list.localToScene(list.getLayoutBounds());
                var keyBounds = e.localToScene(e.getLayoutBounds());
                assertTrue(bounds.getMaxY() < keyBounds.getMinY(), bounds + " over " + keyBounds);
                assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= scene.getWidth(), bounds.toString());

                var entry = accent(keyboard, "é");
                Touch.drag(scene, entry.getCenterX(), entry.getCenterY());
                assertEquals("é", highlighted(keyboard), platform.name());
                Touch.release(scene, entry.getCenterX(), entry.getCenterY());
                FxTester.layoutPulse(scene);
                assertFalse(list.isVisible(), platform.name());
                assertFalse(keyboard.lookup(".press").isVisible(), platform.name());
                assertEquals(List.of("é"), typed, platform.name());

                hold(keyboard, e);
                Touch.drag(scene, bounds.getMinX() + 1, bounds.getMinY() - 20);
                assertNull(highlighted(keyboard), platform.name());
                Touch.release(scene, bounds.getMinX() + 1, bounds.getMinY() - 20);
                assertFalse(list.isVisible(), platform.name());
                assertEquals(List.of("é"), typed, "nothing off the list " + platform.name());

                var k = key(keyboard, "k");
                var kBounds = k.localToScene(k.getLayoutBounds());
                hold(keyboard, k);
                assertFalse(list.isVisible(), platform.name());
                Touch.release(scene, kBounds.getCenterX(), kBounds.getCenterY());
                assertEquals(List.of("é", "k"), typed, platform.name());
            }
        } finally {
            ControlClock.step(false);
        }
    }

    // round 5: the iPhone's list opens between 0.35 and 0.40 s
    @FxTest
    public void opensTheIPhonesLongPressListAfterItsDelay() {
        ControlClock.step(true);
        try {
            var keyboard = keyboard(MobileOs.IOS, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var scene = keyboard.getScene();
            var e = key(keyboard, "e");
            var list = keyboard.lookup(".accents");
            var bounds = e.localToScene(e.getLayoutBounds());
            Touch.press(scene, bounds.getCenterX(), bounds.getCenterY());
            ControlClock.advance(360_000_000L);
            FxTester.layoutPulse(scene);
            assertFalse(list.isVisible(), "at 0.36 s");
            ControlClock.advance(20_000_000L);
            FxTester.layoutPulse(scene);
            assertTrue(list.isVisible(), "at 0.38 s");
            Touch.release(scene, bounds.getCenterX(), bounds.getCenterY());
        } finally {
            ControlClock.step(false);
        }
    }

    // round 4's list, the letter first
    @FxTest
    public void showsTheIPhonesGermanListOfA() {
        ControlClock.step(true);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setLocale(Locale.GERMANY);
            ios.setKeys(Keys.TEXT);
            hold(ios, key(ios, "a"));
            assertEquals(List.of("a", "á", "à", "â", "ă", "ą", "æ", "ã", "å", "ā"), accents(ios));
            assertEquals("a", highlighted(ios));
        } finally {
            ControlClock.step(false);
        }
    }

    // round 5's English lists with the letter highlighted over its key, a's in two rows with the letter bottom left,
    // u's and o's eleven across the keyboard
    @FxTest
    public void showsTheIPhonesEnglishLists() {
        ControlClock.step(true);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeys(Keys.TEXT);
            var lists = new LinkedHashMap<String, String>();
            for (var letter : List.of("c", "i", "n", "s", "u", "y", "z", "l")) {
                var key = key(ios, letter);
                hold(ios, key);
                lists.put(letter, String.join(" ", accents(ios)));
                assertEquals(letter, highlighted(ios));
                if (!letter.equals("u")) {
                    assertEquals(bounds(key).getCenterX(), accent(ios, letter).getCenterX(), 1, letter);
                }
                release(ios, key);
            }
            assertEquals(Map.of("c", "c ç ć č ċ", "i", "į ı ī ĩ ï í ì i î ǐ", "n", "ň ņ ń ñ n", "s", "s ß ş ș ś š",
                    "u", "ų ů ű ũ ü ú ù u û ǔ ū", "y", "ÿ ŷ ý y", "z", "z ź ž ż", "l", "ľ ļ ł l"), lists);

            var a = key(ios, "a");
            hold(ios, a);
            assertEquals(List.of("æ ã å ā ă ą", "a à á â ä ǎ"), cardRows(ios));
            assertEquals("a", highlighted(ios));
            assertEquals(bounds(a).getCenterX(), accent(ios, "a").getCenterX(), 1);
            release(ios, a);

            var o = key(ios, "o");
            hold(ios, o);
            assertEquals(List.of("ő ō õ ø œ ǒ ö ó ò o ô"), cardRows(ios));
            var list = ios.lookup(".accents");
            var bounds = list.localToScene(list.getLayoutBounds());
            assertEquals(0, bounds.getMinX(), 0.5);
            assertEquals(393, bounds.getMaxX(), 0.5);
            release(ios, o);
        } finally {
            ControlClock.step(false);
        }
    }

    // round 5: Gboard's card 0.32 s after the touch, grown to its size in 40 ms about its bottom
    @FxTest
    public void opensGboardsListAfterItsHoldAndGrowsItIn() {
        ControlClock.step(true);
        try {
            var android = keyboard(MobileOs.ANDROID, 360, 800);
            android.setKeys(Keys.TEXT);
            var scene = android.getScene();
            var e = key(android, "e");
            var bounds = e.localToScene(e.getLayoutBounds());
            var list = android.lookup(".accents");
            Touch.press(scene, bounds.getCenterX(), bounds.getCenterY());
            ControlClock.advance(310_000_000L);
            FxTester.layoutPulse(scene);
            assertFalse(list.isVisible(), "not at 0.31 s");
            ControlClock.advance(20_000_000L);
            FxTester.layoutPulse(scene);
            assertTrue(list.isVisible(), "at 0.33 s");
            var growing = list.localToScene(list.getLayoutBounds());
            assertTrue(growing.getWidth() < 100, "small at first: " + growing);
            FxTester.advance(Duration.millis(50));
            var grown = list.localToScene(list.getLayoutBounds());
            assertEquals(180, grown.getWidth(), 0.5);
            assertEquals(grown.getMaxY(), growing.getMaxY(), 0.5);
            Touch.release(scene, bounds.getCenterX(), bounds.getCenterY());
        } finally {
            ControlClock.step(false);
        }
    }

    // round 5: a delete at the touch, again after Gboard's 0.43 s and the iPhone's 0.85 and then every 53 and 85 ms
    // while held, none after the release, new rows or a skin change
    @FxTest
    public void repeatsTheHeldDelete() {
        ControlClock.step(true);
        try {
            for (var platform : PLATFORMS) {
                long delay = platform == MobileOs.IOS ? 850_000_000L : 430_000_000L;
                long interval = platform == MobileOs.IOS ? 85_000_000L : 53_000_000L;
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeys(Keys.TEXT);
                var scene = keyboard.getScene();
                var deletes = new ArrayList<String>();
                keyboard.setOnDelete(() -> deletes.add("delete"));
                var delete = bounds(key(keyboard, "delete"));
                Touch.press(scene, delete.getCenterX(), delete.getCenterY());
                assertEquals(1, deletes.size(), "at the touch " + platform);
                ControlClock.advance(delay - 10_000_000L);
                assertEquals(1, deletes.size(), platform.name());
                ControlClock.advance(20_000_000L);
                assertEquals(2, deletes.size(), "after the delay " + platform);
                ControlClock.advance(10 * interval);
                assertEquals(12, deletes.size(), "every interval " + platform);
                Touch.release(scene, delete.getCenterX(), delete.getCenterY());
                ControlClock.advance(1_000_000_000L);
                assertEquals(12, deletes.size(), "none after the release " + platform);

                keyboard.setOnDelete(() -> {
                    deletes.add("delete");
                    keyboard.setKeys(Keys.EMAIL);
                });
                Touch.press(scene, delete.getCenterX(), delete.getCenterY());
                ControlClock.advance(1_000_000_000L);
                assertEquals(13, deletes.size(), "none after new rows " + platform);
                Touch.release(scene, delete.getCenterX(), delete.getCenterY());
                keyboard.setKeys(Keys.TEXT);
                FxTester.layoutPulse(scene);
                keyboard.setOnDelete(() -> deletes.add("delete"));

                Touch.press(scene, delete.getCenterX(), delete.getCenterY());
                keyboard.setSkin(platform == MobileOs.IOS
                        ? new MaterialOnScreenKeyboardSkin(keyboard) : new CupertinoOnScreenKeyboardSkin(keyboard));
                ControlClock.advance(1_000_000_000L);
                assertEquals(14, deletes.size(), "none with the old skin " + platform);
            }
        } finally {
            ControlClock.step(false);
        }
    }

    // the iPad's number pad held into the repeat: none after it shrinks away with its owner node
    @FxTest
    public void stopsTheDeleteRepeatWhenThePopoverGoes() {
        ControlClock.step(true);
        try {
            var field = new Region();
            field.setManaged(false);
            field.resizeRelocate(400, 100, 300, 40);
            var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
            keyboard.setKeys(Keys.NUMBER);
            keyboard.setOwnerNode(field);
            FxTester.advance(Duration.millis(210));
            var deletes = new ArrayList<String>();
            keyboard.setOnDelete(() -> deletes.add("delete"));
            var delete = bounds(key(keyboard, "delete"));
            Touch.press(keyboard.getScene(), delete.getCenterX(), delete.getCenterY());
            ControlClock.advance(900_000_000L);
            assertEquals(2, deletes.size(), "repeating");
            keyboard.setOwnerNode(null);
            ControlClock.advance(1_000_000_000L);
            assertEquals(2, deletes.size(), "none after the dismiss");
        } finally {
            ControlClock.step(false);
        }
    }

    // the held delete: none after the keyboard leaves its scene
    @FxTest
    public void stopsTheDeleteRepeatOutOfTheScene() {
        ControlClock.step(true);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeys(Keys.TEXT);
                var scene = keyboard.getScene();
                var deletes = new ArrayList<String>();
                keyboard.setOnDelete(() -> deletes.add("delete"));
                var delete = bounds(key(keyboard, "delete"));
                Touch.press(scene, delete.getCenterX(), delete.getCenterY());
                scene.setRoot(new StackPane());
                ControlClock.advance(1_000_000_000L);
                assertEquals(1, deletes.size(), platform.name());
                assertFalse(keyboard.lookup(".press").isVisible(), platform.name());
            }
        } finally {
            ControlClock.step(false);
        }
    }

    // round 5's Swiss German a and u with more letters than LatinIME's German, the umlaut highlighted, and no list on
    // Turkish's i
    @FxTest
    public void showsGboardsOwnLongPressLists() {
        ControlClock.step(true);
        try {
            var android = keyboard(MobileOs.ANDROID, 360, 800);
            android.setLocale(Locale.forLanguageTag("de-CH"));
            android.setKeys(Keys.TEXT);
            var list = android.lookup(".accents");
            var scene = android.getScene();
            hold(android, key(android, "a"));
            assertEquals(List.of("ä", "â", "à", "á", "æ", "ã", "å", "ā", "ǟ", "ä̃"), accents(android));
            assertEquals("ä", highlighted(android));
            Touch.release(scene, 0, 0);
            FxTester.layoutPulse(scene);
            hold(android, key(android, "u"));
            assertEquals(List.of("ü", "7", "û", "ù", "ú", "ū", "ǜ", "ụ", "ụ̈", "ụ̄", "ǖ", "ü̃"),
                    accents(android));
            assertEquals("ü", highlighted(android));
            Touch.release(scene, 0, 0);
            FxTester.layoutPulse(scene);

            android.setLocale(Locale.forLanguageTag("tr-TR"));
            hold(android, keys(android).stream().filter(node -> node.label().equals("i")).findFirst().orElseThrow());
            assertFalse(list.isVisible());
        } finally {
            ControlClock.step(false);
        }
    }

    // round 5's Gboard cards near the right edge and Turkish s: the card's padding and half a cell count as used beside
    // the key, the short top row unshifted, the held entry over the key
    @FxTest
    public void placesGboardsCardsAsMeasured() {
        ControlClock.step(true);
        try {
            var android = keyboard(MobileOs.ANDROID, 360, 800);
            android.setKeys(Keys.TEXT);
            var scene = android.getScene();
            for (var card : List.of(
                    List.of("sv-SE", "o", "9", "ō õ ò ô", "ó œ ø 9 ö"),
                    List.of("de-AT", "o", "ö", "ō ø œ õ", "ó ò ô 9 ö"),
                    List.of("tr-TR", "s", "ş", "ş ß ś š"))) {
                android.setLocale(Locale.forLanguageTag(card.get(0)));
                FxTester.layoutPulse(scene);
                var letter = key(android, card.get(1));
                var key = bounds(letter);
                hold(android, letter);
                FxTester.advance(Duration.millis(50));
                assertEquals(card.subList(3, card.size()), cardRows(android), card.get(0));
                assertEquals(card.get(2), highlighted(android));
                assertEquals(key.getCenterX(), accent(android, card.get(2)).getCenterX(), 1, card.get(0));
                if (card.size() == 5) {
                    var below = card.get(4).split(" ")[1];
                    assertEquals(accent(android, below).getCenterX(),
                            accent(android, card.get(3).split(" ")[0]).getCenterX(), 0.5, "top row unshifted");
                }
                Touch.release(scene, 0, 0);
                FxTester.layoutPulse(scene);
            }
        } finally {
            ControlClock.step(false);
        }
    }

    // a letter held while the skin changes opens no list on the old one
    @FxTest
    public void dropsTheHeldLetterWithItsSkin() {
        ControlClock.step(true);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeys(Keys.TEXT);
            var e = key(ios, "e");
            var bounds = e.localToScene(e.getLayoutBounds());
            Touch.press(ios.getScene(), bounds.getCenterX(), bounds.getCenterY());
            ios.setSkin(new MaterialOnScreenKeyboardSkin(ios));
            ControlClock.advance(400_000_000L);
            FxTester.layoutPulse(ios.getScene());
            assertFalse(ios.lookup(".accents").isVisible());
        } finally {
            ControlClock.step(false);
        }
    }

    // the theme's new skin keeps its keys and its form in a landscape phone's and a tablet's scene, the old one's
    // dispose puts back none of its own; an iPad pad that was up is no popover under Gboard
    @FxTest
    public void keepsTheNewSkinsKeysAndFormOnASkinChange() {
        for (double[] size : new double[][]{{852, 393}, {1210, 834}}) {
            var keyboard = keyboard(MobileOs.IOS, size[0], size[1]);
            keyboard.setKeys(Keys.TEXT);
            keyboard.setSkin(new MaterialOnScreenKeyboardSkin(keyboard));
            assertTrue(keys(keyboard).stream().allMatch(key -> key.getScene() == keyboard.getScene()), "the new skin's keys");
            assertTrue(keyboard.getPseudoClassStates().contains(PseudoClass.getPseudoClass("landscape")));
            assertEquals(size[0] == 1210, keyboard.getPseudoClassStates().contains(PseudoClass.getPseudoClass("tablet")));
        }

        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.NUMBER);
        keyboard.setOwnerNode(field);
        assertTrue(keyboard.isPopupShowing());
        keyboard.setSkin(new CupertinoOnScreenKeyboardSkin(keyboard));
        assertTrue(keyboard.isPopupShowing(), "the new iOS skin's");
        keyboard.setSkin(new MaterialOnScreenKeyboardSkin(keyboard));
        assertFalse(keyboard.isPopupShowing(), "Gboard has none");
        assertFalse(keyboard.getPseudoClassStates().contains(PseudoClass.getPseudoClass("popover")));
    }

    // new rows while a letter is held, before and after its list opens, leave none of the held key's layers drawn
    @FxTest
    public void dropsTheHeldLetterOnNewRows() {
        ControlClock.step(true);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeys(Keys.TEXT);
            var e = key(ios, "e");
            var bounds = e.localToScene(e.getLayoutBounds());
            Touch.press(ios.getScene(), bounds.getCenterX(), bounds.getCenterY());
            FxTester.layoutPulse(ios.getScene());
            assertTrue(ios.lookup(".callout").isVisible());
            ios.setLocale(Locale.GERMANY);
            FxTester.layoutPulse(ios.getScene());
            assertFalse(ios.lookup(".press").isVisible());
            assertFalse(ios.lookup(".callout").isVisible());
            Touch.release(ios.getScene(), bounds.getCenterX(), bounds.getCenterY());

            hold(ios, key(ios, "a"));
            assertTrue(ios.lookup(".accents").isVisible());
            ios.setLocale(Locale.US);
            FxTester.layoutPulse(ios.getScene());
            assertFalse(ios.lookup(".press").isVisible());
            assertFalse(ios.lookup(".accents").isVisible());
        } finally {
            ControlClock.step(false);
        }
    }

    // shifted, a list's entry and a letter typed as shown in the keyboard's locale: German's ß stays ß, Turkish i is İ
    @FxTest
    public void typesShiftedLettersAsShownInTheKeyboardsLocale() {
        ControlClock.step(true);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setLocale(Locale.GERMANY);
            ios.setKeys(Keys.TEXT);
            var typed = new ArrayList<String>();
            ios.setOnType(typed::add);
            ios.setShifted(true);
            hold(ios, key(ios, "s"));
            assertTrue(accents(ios).contains("ß"), accents(ios).toString());
            var entry = accent(ios, "ß");
            Touch.drag(ios.getScene(), entry.getCenterX(), entry.getCenterY());
            Touch.release(ios.getScene(), entry.getCenterX(), entry.getCenterY());
            assertEquals(List.of("ß"), typed);

            ios.setLocale(Locale.forLanguageTag("tr"));
            ios.setShifted(true);
            var i = key(ios, "i");
            assertEquals("İ", i.label());
            Touch.tap(i);
            assertEquals(List.of("ß", "İ"), typed);
        } finally {
            ControlClock.step(false);
        }
    }

    // two fingers typing fast: the first's key types at the second's touch, the second's key held and typed at its
    // release, the first's mouse events, as GtkTouch and glass send them, typing nothing more
    @FxTest
    public void rollsOverToTheNextFingersKey() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var scene = keyboard.getScene();
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            var a = key(keyboard, "a");
            var s = key(keyboard, "s");
            var at = bounds(a);
            Touch.fingers(scene, finger(1, State.PRESSED, a));
            Touch.press(scene, at.getCenterX(), at.getCenterY());
            Touch.fingers(scene, finger(1, State.STATIONARY, a), finger(2, State.PRESSED, s));
            assertEquals(List.of("a"), typed, platform.name());
            FxTester.layoutPulse(scene);
            assertEquals(bounds(s), bounds(keyboard.lookup(".press")), platform.name());
            Touch.fingers(scene, finger(1, State.RELEASED, a), finger(2, State.STATIONARY, s));
            Touch.release(scene, at.getCenterX(), at.getCenterY());
            assertEquals(List.of("a"), typed, platform.name());
            assertTrue(keyboard.lookup(".press").isVisible(), platform.name());
            Touch.fingers(scene, finger(2, State.RELEASED, s));
            assertEquals(List.of("a", "s"), typed, platform.name());
            assertFalse(keyboard.lookup(".press").isVisible(), platform.name());
        }
    }

    // one finger's touches type its key once, also with its mouse events after them
    @FxTest
    public void typesAFingersKeyOnceWithItsMouseEvents() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var scene = keyboard.getScene();
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            var q = key(keyboard, "q");
            var at = bounds(q);
            for (int i = 0; i < 2; i++) {
                Touch.fingers(scene, finger(1, State.PRESSED, q));
                Touch.press(scene, at.getCenterX(), at.getCenterY());
                Touch.fingers(scene, finger(1, State.RELEASED, q));
                Touch.release(scene, at.getCenterX(), at.getCenterY());
            }
            assertEquals(List.of("q", "q"), typed, platform.name());
        }
    }

    // a second finger before the held letter's list opens types the letter and keeps the list shut, and one on a held
    // delete stops its repeat
    @FxTest
    public void letsGoOfAHeldKeyForASecondFinger() {
        ControlClock.step(true);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeys(Keys.TEXT);
                var scene = keyboard.getScene();
                var typed = new ArrayList<String>();
                keyboard.setOnType(typed::add);
                keyboard.setOnDelete(() -> typed.add("delete"));
                var e = key(keyboard, "e");
                var k = key(keyboard, "k");
                Touch.fingers(scene, finger(1, State.PRESSED, e));
                ControlClock.advance(200_000_000L);
                Touch.fingers(scene, finger(1, State.STATIONARY, e), finger(2, State.PRESSED, k));
                ControlClock.advance(1_000_000_000L);
                FxTester.layoutPulse(scene);
                assertFalse(keyboard.lookup(".accents").isVisible(), platform.name());
                Touch.fingers(scene, finger(1, State.RELEASED, e), finger(2, State.STATIONARY, k));
                Touch.fingers(scene, finger(2, State.RELEASED, k));
                assertEquals(List.of("e", "k"), typed, platform.name());

                typed.clear();
                var delete = key(keyboard, "delete");
                Touch.fingers(scene, finger(1, State.PRESSED, delete));
                Touch.fingers(scene, finger(1, State.STATIONARY, delete), finger(2, State.PRESSED, k));
                ControlClock.advance(2_000_000_000L);
                Touch.fingers(scene, finger(1, State.RELEASED, delete), finger(2, State.STATIONARY, k));
                Touch.fingers(scene, finger(2, State.RELEASED, k));
                assertEquals(List.of("delete", "k"), typed, platform.name());
            }
        } finally {
            ControlClock.step(false);
        }
    }

    // the shift held by one finger: letters typed with another in capitals, the shift off at its release, and let go
    // first the held letter still a capital; a shift tapped alone toggles, two quick taps lock it
    @FxTest
    public void typesCapitalsWhileAFingerHoldsTheShift() {
        ControlClock.step(true);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeys(Keys.TEXT);
                var scene = keyboard.getScene();
                var typed = new ArrayList<String>();
                keyboard.setOnType(typed::add);
                var shift = shift(keyboard);
                var a = key(keyboard, "a");
                var b = key(keyboard, "b");
                Touch.fingers(scene, finger(1, State.PRESSED, shift));
                Touch.fingers(scene, finger(1, State.STATIONARY, shift), finger(2, State.PRESSED, a));
                Touch.fingers(scene, finger(1, State.STATIONARY, shift), finger(2, State.RELEASED, a));
                Touch.fingers(scene, finger(1, State.STATIONARY, shift), finger(3, State.PRESSED, b));
                Touch.fingers(scene, finger(1, State.STATIONARY, shift), finger(3, State.RELEASED, b));
                assertTrue(keyboard.isShifted(), platform.name());
                Touch.fingers(scene, finger(1, State.RELEASED, shift));
                assertFalse(keyboard.isShifted(), platform.name());

                Touch.fingers(scene, finger(4, State.PRESSED, shift));
                Touch.fingers(scene, finger(4, State.STATIONARY, shift), finger(5, State.PRESSED, a));
                Touch.fingers(scene, finger(4, State.RELEASED, shift), finger(5, State.STATIONARY, a));
                Touch.fingers(scene, finger(5, State.RELEASED, a));
                assertFalse(keyboard.isShifted(), platform.name());
                assertEquals(List.of("A", "B", "A"), typed, platform.name());

                ControlClock.advance(1_000_000_000L);
                Touch.fingers(scene, finger(6, State.PRESSED, shift));
                Touch.fingers(scene, finger(6, State.RELEASED, shift));
                assertTrue(keyboard.isShifted(), platform.name());
                ControlClock.advance(1_000_000_000L);
                Touch.fingers(scene, finger(7, State.PRESSED, shift));
                Touch.fingers(scene, finger(7, State.RELEASED, shift));
                assertFalse(keyboard.isShifted(), platform.name());
                ControlClock.advance(100_000_000L);
                Touch.fingers(scene, finger(8, State.PRESSED, shift));
                Touch.fingers(scene, finger(8, State.RELEASED, shift));
                assertEquals("caps-lock", shift(keyboard).label(), platform.name());
            }
        } finally {
            ControlClock.step(false);
        }
    }

    // a finger on the key's center
    private static Touch.Finger finger(int id, State state, KeyNode key) {
        var at = bounds(key);
        return new Touch.Finger(id, state, new Point2D(at.getCenterX(), at.getCenterY()));
    }

    // pressed on its center and held past the list's delay
    private static void hold(OnScreenKeyboard keyboard, KeyNode key) {
        var scene = keyboard.getScene();
        var bounds = key.localToScene(key.getLayoutBounds());
        Touch.press(scene, bounds.getCenterX(), bounds.getCenterY());
        ControlClock.advance(400_000_000L);
        FxTester.layoutPulse(scene);
    }

    // off the held key's list, which types nothing
    private static void release(OnScreenKeyboard keyboard, KeyNode key) {
        var bounds = bounds(key);
        Touch.drag(keyboard.getScene(), bounds.getCenterX(), bounds.getMinY() - 200);
        Touch.release(keyboard.getScene(), bounds.getCenterX(), bounds.getMinY() - 200);
    }

    // the long-press list's entries as shown
    private static List<String> accents(OnScreenKeyboard keyboard) {
        return keyboard.lookup(".accents").lookupAll(".accent > .glyph").stream()
                .map(glyph -> ((Text) glyph).getText()).toList();
    }

    // the highlighted entry, null for none
    private static String highlighted(OnScreenKeyboard keyboard) {
        return keyboard.lookup(".accents").lookupAll(".accent").stream()
                .filter(cell -> cell.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("selected")))
                .map(cell -> ((Text) cell.lookup(".glyph")).getText())
                .findFirst().orElse(null);
    }

    // the long-press list's rows top down, each left to right
    private static List<String> cardRows(OnScreenKeyboard keyboard) {
        var rows = new TreeMap<Long, TreeMap<Double, String>>();
        for (var cell : keyboard.lookup(".accents").lookupAll(".accent")) {
            var bounds = cell.localToScene(cell.getLayoutBounds());
            rows.computeIfAbsent(Math.round(bounds.getMinY()), y -> new TreeMap<>())
                    .put(bounds.getMinX(), ((Text) cell.lookup(".glyph")).getText());
        }
        return rows.values().stream().map(row -> String.join(" ", row.values())).toList();
    }

    // [scene px] the entry's cell
    private static Bounds accent(OnScreenKeyboard keyboard, String entry) {
        var cell = keyboard.lookup(".accents").lookupAll(".accent").stream()
                .filter(node -> ((Text) node.lookup(".glyph")).getText().equals(entry))
                .findFirst().orElseThrow();
        return cell.localToScene(cell.getLayoutBounds());
    }

    // the layer over the held key showing its glyph or icon and the callout with the glyph above it, null for none,
    // both gone on the release
    private static void assertPressShows(OnScreenKeyboard keyboard, KeyNode key, String callout) {
        var scene = keyboard.getScene();
        var press = keyboard.lookup(".press");
        var bubble = keyboard.lookup(".callout");
        assertFalse(press.isVisible());
        assertFalse(bubble.isVisible());

        var bounds = key.localToScene(key.getLayoutBounds());
        Touch.press(scene, bounds.getCenterX(), bounds.getCenterY());
        FxTester.layoutPulse(scene);
        assertTrue(press.isVisible());
        assertEquals(bounds, press.localToScene(press.getLayoutBounds()));
        assertEquals(key.label(), shown((Parent) press));
        assertEquals(callout != null, bubble.isVisible());
        if (callout != null) {
            var above = bubble.localToScene(bubble.getLayoutBounds());
            assertEquals(callout, ((Text) bubble.lookup(".glyph")).getText());
            assertEquals(bounds.getCenterX(), above.getCenterX(), 1);
            assertTrue(above.getMaxY() < bounds.getMinY(), above + " over " + bounds);
        }

        Touch.release(scene, bounds.getCenterX(), bounds.getCenterY());
        FxTester.layoutPulse(scene);
        assertFalse(press.isVisible());
        assertFalse(bubble.isVisible());
    }

    // icons, done, go, search and send on the blue key
    @FxTest
    public void showsTheIPhonesReturnKeyIcons() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeys(Keys.TEXT);
        var icons = new LinkedHashMap<ReturnKey, String>();
        icons.put(ReturnKey.DEFAULT, "return");
        icons.put(ReturnKey.DONE, "done");
        icons.put(ReturnKey.GO, "go");
        icons.put(ReturnKey.SEARCH, "search");
        icons.put(ReturnKey.SEND, "send");
        icons.put(ReturnKey.NEXT, "next");
        icons.forEach((returnKey, icon) -> {
            ios.setReturnKey(returnKey);
            var enter = keys(ios).stream().filter(node -> node.key().kind() == OnScreenKeyboardSkin.Kind.ENTER).findFirst().orElseThrow();
            assertEquals(icon, enter.label());
            assertTrue(enter.getStyleClass().contains("return-" + returnKey.name().toLowerCase()), returnKey.name());
        });
    }

    // the strip over the keys on iOS, picked only on its Done circle; Gboard has none
    @FxTest
    public void addsTheAccessoryOverTheIPhonesKeys() {
        var below = new Button();
        below.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        var fired = new ArrayList<String>();
        below.setOnAction(event -> fired.add("app"));
        var ios = keyboard(MobileOs.IOS, 393, 852, below);
        ios.setKeys(Keys.DECIMAL);
        ios.setOnDone(() -> fired.add("done"));
        ios.setAccessory(true);
        assertEquals(302 + 48, ios.prefHeight(393), 0.5);
        var scene = ios.getScene();
        FxTester.layoutPulse(scene);
        var done = ios.lookup(".accessory-done");
        var circle = done.localToScene(done.getLayoutBounds());
        Touch.tap(scene, circle.getMinX() + 1, circle.getMinY() + 1);
        assertEquals(List.of("app"), fired, "the strip beside the circle");
        Touch.tap(scene, circle.getCenterX(), circle.getCenterY());
        assertEquals(List.of("app", "done"), fired);
        ios.setAccessory(false);
        assertEquals(302, ios.prefHeight(393), 0.5);

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeys(Keys.NUMBER);
        android.setAccessory(true);
        assertEquals(255, android.prefHeight(360), 0.5);
    }

    // the press layer's icon's style class or its glyph's text, whichever shows
    private static String shown(Parent press) {
        var icon = press.lookup(".symbol");
        return icon != null && icon.isVisible() ? icon.getStyleClass().get(1) : ((Text) press.lookup(".glyph")).getText();
    }

    private static boolean hasFill(Region region) {
        return region.getBackground() != null && region.getBackground().getFills().stream()
                .anyMatch(fill -> !Color.TRANSPARENT.equals(fill.getFill()));
    }

    // what each node under the node draws: its class, style classes and pseudo-classes but the pressed and hover every
    // node gets, place, size, fill and text
    private static String drawn(Node node) {
        var drawn = new StringBuilder();
        drawn.append(node.getClass().getSimpleName()).append(node.getStyleClass())
                .append(node.getPseudoClassStates().stream().map(Object::toString)
                        .filter(state -> !state.equals("pressed") && !state.equals("hover")).sorted().toList())
                .append(node.isVisible()).append(node.getBoundsInParent());
        if (node instanceof Region region) {
            drawn.append(region.getBackground());
        }
        if (node instanceof Text text) {
            drawn.append(text.getText()).append(text.getFill()).append(text.getFont());
        }
        drawn.append('\n');
        if (node instanceof Parent parent) {
            for (var child : parent.getChildrenUnmodifiable()) {
                drawn.append(drawn(child));
            }
        }
        return drawn.toString();
    }

    // on a root's system overlay over the app's node in a scene the size, styled as the platform's
    private static OnScreenKeyboard keyboard(MobileOs platform, double width, double height) {
        return keyboard(platform, width, height, new StackPane());
    }

    private static OnScreenKeyboard keyboard(MobileOs platform, double width, double height,
            Node app) {
        var keyboard = new OnScreenKeyboard();
        keyboard.setLocale(Locale.US);
        var root = new MobileRoot(app);
        root.showSystemOverlay(keyboard);
        var scene = new Scene(root, width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        return keyboard;
    }

    // the labels of the keys row by row, top to bottom
    private static List<List<String>> rows(OnScreenKeyboard keyboard) {
        FxTester.layoutPulse(keyboard.getScene());
        var rows = new TreeMap<Double, List<String>>();
        for (var node : keys(keyboard)) {
            rows.computeIfAbsent(node.getLayoutY(), y -> new ArrayList<>()).add(node.label());
        }
        return List.copyOf(rows.values());
    }

    private static List<KeyNode> keys(OnScreenKeyboard keyboard) {
        return ((OnScreenKeyboardSkin) keyboard.getSkin()).keyNodes();
    }

    // the key with the label, as shown or in either case
    private static KeyNode key(OnScreenKeyboard keyboard, String label) {
        FxTester.layoutPulse(keyboard.getScene());
        return keys(keyboard).stream()
                .filter(node -> node.label().equalsIgnoreCase(label))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no key " + label));
    }

    private static KeyNode shift(OnScreenKeyboard keyboard) {
        FxTester.layoutPulse(keyboard.getScene());
        return keys(keyboard).stream().filter(node -> node.key().kind() == OnScreenKeyboardSkin.Kind.SHIFT).findFirst().orElseThrow();
    }

    private static final List<MobileOs> PLATFORMS = List.of(MobileOs.IOS, MobileOs.ANDROID);

}
