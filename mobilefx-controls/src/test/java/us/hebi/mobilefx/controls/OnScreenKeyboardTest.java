package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.effect.DropShadow;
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
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.OnScreenKeyboardSkin.KeyNode;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The keyboard drawn by JavaFX on the system overlay of a root. The tests cover the iPhone, the iPad, and Gboard:
 * <ul>
 * <li>the rows, pages, and sizes of the text layouts and number pads</li>
 * <li>the letters, key widths, and currencies of the languages, and the globe key that switches between them</li>
 * <li>typing with shift, delete, and return, also with several fingers</li>
 * <li>the pressed key with the callout, and the long-press lists of letters</li>
 * <li>the popover that contains the number pads on an iPad</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class OnScreenKeyboardTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void showsTheRowsOfEachTextLayout() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        assertInstanceOf(CupertinoOnScreenKeyboardSkin.class, ios.getSkin());
        ios.setKeyboardType(KeyboardType.TEXT);
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete"),
                List.of("123", "", "return")), rows(ios));
        ios.setKeyboardType(KeyboardType.EMAIL);
        assertEquals(List.of("123", "", "@", ".", "return"), rows(ios).get(3));
        ios.setKeyboardType(KeyboardType.URL);
        assertEquals(List.of("123", ".", "/", ".com", "return"), rows(ios).get(3));
        ios.setKeyboardType(KeyboardType.PASSWORD);
        assertEquals(4, rows(ios).size());

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        assertInstanceOf(MaterialOnScreenKeyboardSkin.class, android.getSkin());
        android.setKeyboardType(KeyboardType.TEXT);
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete"),
                List.of("?123", ",", "emoji", "", ".", "done")), rows(android));
        android.setKeyboardType(KeyboardType.EMAIL);
        assertEquals("@", rows(android).get(3).get(1));
        android.setKeyboardType(KeyboardType.URL);
        assertEquals("/", rows(android).get(3).get(1));
        android.setKeyboardType(KeyboardType.PASSWORD);
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), rows(android).get(0));
        assertEquals(5, rows(android).size());
    }

    // Gboard uses the layouts of LatinIME for each language, and the German layout on iOS has separate keys for the
    // umlauts. The letters change together with the locale.
    @FxTest
    public void showsTheLettersOfTheLocale() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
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
        FakeTouch.tap(key(android, "'"));
        android.setShifted(true);
        FxTestToolkit.runLayoutPulse(android.getScene());
        FakeTouch.tap(key(android, "?"));
        assertEquals(List.of("'", "?"), apostrophe);
        android.setOnType(null);
        android.setLocale(Locale.forLanguageTag("sv-SE"));
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p", "å"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete")), rows(android).subList(0, 3));
        assertNull(key(android, "å").getKey().sub(), "no digit on the eleventh key");
        android.setLocale(Locale.forLanguageTag("no"));
        assertEquals(List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ø", "æ"), rows(android).get(1), "as nb");
        assertEquals(List.of("å", "æ", "ä", "à", "á", "â", "ã", "ā"),
                OnScreenKeyboardSkin.loadLatinAccents(android.getLocale()).get("a"));
        android.setLocale(Locale.forLanguageTag("de-CH"));
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "z", "u", "i", "o", "p", "ü"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"),
                List.of("shift", "y", "x", "c", "v", "b", "n", "m", "delete")), rows(android).subList(0, 3));
        android.setLocale(Locale.forLanguageTag("es-ES"));
        assertEquals(List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"), rows(android).get(1));

        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setLocale(Locale.GERMANY);
        ios.setKeyboardType(KeyboardType.TEXT);
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "z", "u", "i", "o", "p", "ü"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"),
                List.of("shift", "y", "x", "c", "v", "b", "n", "m", "delete"),
                List.of("123", "", "return")), rows(ios));
        ios.setKeyboardType(KeyboardType.URL);
        assertEquals(List.of("123", ".", "/", ".de", "return"), rows(ios).get(3));
        ios.setLocale(Locale.FRANCE);
        assertEquals(List.of("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"), rows(ios).get(0));
        assertEquals(".com", rows(ios).get(3).get(3));
        var typed = new ArrayList<String>();
        ios.setOnType(typed::add);
        ios.setLocale(Locale.forLanguageTag("sv"));
        FakeTouch.tap(key(ios, "ö"));
        assertEquals(List.of("ö"), typed);
    }

    // [pt] The German letters are 29.0 wide, and the English ones are 32.7 wide. The first two German rows have the
    // same width. The shift key is 44 wide and has a gap of 26 to the Y key.
    @FxTest
    public void givesTheIPhonesGermanLettersTheMeasuredWidths() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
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

    // [pt] French (AZERTY) and Spanish (with ñ) on the iPhone. The letters are 32.7 wide, and shift and delete are 44
    // wide. The third French row has no apostrophe and is centered between shift and delete. The space key shows "FR"
    // or "ES", and the number page has the euro.
    @FxTest
    public void showsTheIPhonesFrenchAndSpanish() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeyboardType(KeyboardType.TEXT);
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
            assertEquals("FR", key(ios, "").getKey().sub());
            hold(ios, key(ios, "e"));
            assertEquals(List.of("e", "é", "è", "ê", "ë", "ę", "ė", "ē"), accents(ios));
            release(ios, key(ios, "e"));
            hold(ios, key(ios, "c"));
            assertEquals(List.of("c", "ç", "ć", "č"), accents(ios));
            release(ios, key(ios, "c"));
            FakeTouch.tap(key(ios, "123"));
            assertEquals(List.of("-", "/", ":", ";", "(", ")", "€", "&", "@", "\""), rows(ios).get(1));

            FakeTouch.tap(key(ios, "ABC"));
            ios.setLocale(Locale.forLanguageTag("es-ES"));
            ios.getLocales().setAll(Locale.forLanguageTag("es-ES"), Locale.US);
            assertEquals(List.of(
                    List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                    List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"),
                    List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete")), rows(ios).subList(0, 3));
            assertEquals(32.7, key(ios, "ñ").getWidth(), 1);
            assertEquals("ES", key(ios, "").getKey().sub());
            hold(ios, key(ios, "n"));
            assertEquals(List.of("ń", "n"), accents(ios));
            assertEquals("n", highlighted(ios));
            release(ios, key(ios, "n"));
            hold(ios, key(ios, "a"));
            assertEquals(List.of("a", "á", "à", "ä", "â", "ã", "å", "ą", "æ", "ā", "ª"), accents(ios));
            release(ios, key(ios, "a"));
            FakeTouch.tap(key(ios, "123"));
            assertEquals(List.of("-", "/", ":", ";", "(", ")", "€", "&", "@", "\""), rows(ios).get(1));
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // [dp] Türkçe-Q on Gboard. The letters are 25.0 wide, or 26.0 in row 3 between a shift and a delete key of 35.0.
    // With shift, i turns into the dotted İ, and the dotless ı turns into I.
    @FxTest
    public void showsGboardsTurkishQ() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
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
            FxTestToolkit.runLayoutPulse(android.getScene());
            FakeTouch.tap(keys(android).stream().filter(node -> node.getLabel().equals(letter)).findFirst().orElseThrow());
        }
        assertEquals(List.of("İ", "I"), typed);
        assertEquals(List.of("ı", "i"), keys(android).stream().map(KeyNode::getLabel)
                .filter(label -> label.equals("ı") || label.equals("i")).toList());
    }

    // the number pages for German have € in the place of $
    @FxTest
    public void showsTheEuroOnGermansNumbers() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
        FakeTouch.tap(key(ios, "123"));
        assertTrue(rows(ios).get(1).contains("$"));
        ios.setLocale(Locale.GERMANY);
        assertEquals(List.of("-", "/", ":", ";", "(", ")", "€", "&", "@", "\""), rows(ios).get(1));
        FakeTouch.tap(key(ios, "#+="));
        assertTrue(rows(ios).get(1).contains("$"));
        assertFalse(rows(ios).get(1).contains("€"));

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        FakeTouch.tap(key(android, "?123"));
        assertTrue(rows(android).get(1).contains("$"));
        android.setLocale(Locale.GERMANY);
        assertEquals(List.of("@", "#", "€", "_", "&", "-", "+", "(", ")", "/"), rows(android).get(1));
    }

    // The ?123 page in Gboard has the euro for France, Spain, and Austria, the lira for Turkey, and the dollar for
    // Sweden and Switzerland.
    @FxTest
    public void showsTheLocalesCurrencyOnTheNumbers() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        FakeTouch.tap(key(android, "?123"));
        var currencies = new LinkedHashMap<String, String>();
        for (var tag : List.of("fr-FR", "es-ES", "de-AT", "sv-SE", "de-CH", "tr-TR", "en-US")) {
            android.setLocale(Locale.forLanguageTag(tag));
            currencies.put(tag, rows(android).get(1).get(2));
        }
        assertEquals(Map.of("fr-FR", "€", "es-ES", "€", "de-AT", "€", "sv-SE", "$", "de-CH", "$", "tr-TR", "₺",
                "en-US", "$"), currencies);

        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setLocale(Locale.FRANCE);
        ios.setKeyboardType(KeyboardType.TEXT);
        FakeTouch.tap(key(ios, "123"));
        assertEquals("€", rows(ios).get(1).get(6));
    }

    @FxTest
    public void showsThePadsAndSwitchesPages() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.NUMBER);
        assertEquals(List.of(List.of("1", "2", "3"), List.of("4", "5", "6"), List.of("7", "8", "9"), List.of("0", "delete")),
                rows(ios));
        ios.setKeyboardType(KeyboardType.DECIMAL);
        assertEquals(List.of(String.valueOf(DecimalFormatSymbols.getInstance().getDecimalSeparator()), "0", "delete"),
                rows(ios).get(3));
        ios.setKeyboardType(KeyboardType.PHONE);
        FakeTouch.tap(key(ios, "+*#"));
        assertEquals(List.of("*", "#", "+"), rows(ios).get(0));
        FakeTouch.tap(key(ios, "123"));
        assertEquals(List.of("1", "2", "3"), rows(ios).get(0));
        ios.setKeyboardType(KeyboardType.SIGNED_DECIMAL);
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), rows(ios).get(0));
        FakeTouch.tap(key(ios, "#+="));
        assertEquals("[", rows(ios).get(0).get(0));
        FakeTouch.tap(key(ios, "ABC"));
        assertEquals("q", rows(ios).get(0).get(0));
        ios.setKeyboardType(KeyboardType.TEXT);
        FakeTouch.tap(key(ios, "123"));
        assertEquals("1", rows(ios).get(0).get(0));
        ios.setKeyboardType(KeyboardType.EMAIL);
        assertEquals("q", rows(ios).get(0).get(0), "a new layout opens on its first page");

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        for (var keys : List.of(KeyboardType.NUMBER, KeyboardType.DECIMAL, KeyboardType.SIGNED_DECIMAL, KeyboardType.ONE_TIME_CODE)) {
            android.setKeyboardType(keys);
            assertEquals(List.of(List.of("1", "2", "3", "-"), List.of("4", "5", "6", "space"),
                    List.of("7", "8", "9", "delete"), List.of(",", "0", ".", "done")), rows(android), keys.name());
        }
        android.setKeyboardType(KeyboardType.PHONE);
        assertEquals(List.of("* #", "0", ".", "done"), rows(android).get(3));
        FakeTouch.tap(key(android, "* #"));
        assertEquals(List.of("*", "#", "+", "-"), rows(android).get(0));
        android.setKeyboardType(KeyboardType.DATE);
        assertEquals("q", rows(android).get(0).get(0));
        FakeTouch.tap(key(android, "?123"));
        assertEquals("1", rows(android).get(0).get(0));
        FakeTouch.tap(key(android, "=\\<"));
        assertEquals("~", rows(android).get(0).get(0));
        FakeTouch.tap(key(android, "ABC"));
        assertEquals("q", rows(android).get(0).get(0));
    }

    // The ?123 page in Gboard has a 1234 key. It opens a page with digits and operators that is just as wide, and the
    // ABC key goes back to the letters.
    @FxTest
    public void showsGboardsNumberPadFromTheNumbers() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        FakeTouch.tap(key(android, "?123"));
        assertEquals(List.of("ABC", ",", "12\n34", "", ".", "done"), rows(android).get(3));
        FakeTouch.tap(key(android, "12\n34"));
        assertEquals(List.of(List.of("+", "1", "2", "3", "%"), List.of("-", "4", "5", "6", "space"),
                List.of("*", "7", "8", "9", "delete"), List.of("ABC", ",", "!?#", "0", "=", ".", "done")), rows(android));
        assertSpansTheRows(android, edges(android).get(0));
        FakeTouch.tap(key(android, "ABC"));
        assertEquals("q", rows(android).get(0).get(0));
    }

    // On the 1234 page, rows 1 to 3 are 44.5 dp high and start at the same height as the rows of letters. The bottom
    // row is as high as a row of letters.
    @FxTest
    public void sizesTheRowsOfGboardsNumberPads() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        double q = key(android, "q").getLayoutY();
        double a = key(android, "a").getLayoutY();
        double letter = key(android, "q").getHeight();
        FakeTouch.tap(key(android, "?123"));
        FakeTouch.tap(key(android, "12\n34"));
        assertEquals(q, key(android, "1").getLayoutY(), 0.5);
        assertEquals(a, key(android, "4").getLayoutY(), 0.5);
        assertEquals(44.5, key(android, "1").getHeight(), 0.5);
        assertEquals(44.5, key(android, "delete").getHeight(), 0.5);
        assertEquals(letter, key(android, "0").getHeight(), 0.5);
    }

    @FxTest
    public void isIdleOnceLaidOut() throws Exception {
        for (var platform : PLATFORMS) {
            for (var keys : KeyboardType.values()) {
                var keyboard = new OnScreenKeyboard();
                keyboard.setKeyboardType(keys);
                var scene = FxTestToolkit.showScene(() -> {
                    var shown = new Scene(new MobileRoot(new VBox(keyboard)));
                    shown.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    return shown;
                }, 393, 852);
                FxTestToolkit.waitForIdle(scene);
                assertTrue(FxTestToolkit.isIdle(scene), platform + " " + keys);
            }
        }
    }

    @FxTest
    public void showsNothingWithoutKeys() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            assertEquals(List.of(), rows(keyboard), platform.name());
            assertEquals(0, keyboard.prefHeight(393), platform.name());
            keyboard.setKeyboardType(KeyboardType.TEXT);
            keyboard.setKeyboardType(KeyboardType.NONE);
            assertEquals(List.of(), rows(keyboard), platform.name());
            assertEquals(0, keyboard.prefHeight(393), platform.name());
        }
    }

    @FxTest
    public void typesALetterInTheShiftsCaseThenTakesTheShiftOff() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            keyboard.setShifted(true);
            FakeTouch.tap(key(keyboard, "q"));
            FakeTouch.tap(key(keyboard, "q"));
            assertFalse(keyboard.isShifted(), platform.name());
            FakeTouch.tap(shift(keyboard));
            assertTrue(keyboard.isShifted(), platform.name());
            FakeTouch.tap(keyboard.lookup(".space"));
            assertTrue(keyboard.isShifted(), "a space keeps the shift on " + platform.name());
            FakeTouch.tap(key(keyboard, "w"));
            FakeTouch.tap(shift(keyboard));
            FakeTouch.tap(key(keyboard, "e"));
            assertFalse(keyboard.isShifted(), platform.name());
            assertEquals(List.of("Q", "q", " ", "W", "E"), typed, platform.name());
        }
    }

    // the letters on iOS 27 are lower case until shift is on
    @FxTest
    public void showsTheIPhonesLettersInTheShiftsCase() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
        assertEquals("q", key(ios, "q").getLabel());
        ios.setShifted(true);
        assertEquals("Q", key(ios, "q").getLabel());
    }

    @FxTest
    public void locksTheShiftOnADoubleTap() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            FakeTouch.doubleTap(shift(keyboard));
            assertEquals("caps-lock", shift(keyboard).getLabel(), platform.name());
            FakeTouch.tap(key(keyboard, "a"));
            FakeTouch.tap(key(keyboard, "b"));
            assertTrue(keyboard.isShifted(), platform.name());
            FakeTouch.tap(shift(keyboard));
            assertFalse(keyboard.isShifted(), platform.name());
            FakeTouch.tap(key(keyboard, "c"));
            assertEquals(List.of("A", "B", "c"), typed, platform.name());

            typed.clear();
            keyboard.setKeyboardType(KeyboardType.CHARACTERS);
            FakeTouch.tap(key(keyboard, "a"));
            FakeTouch.tap(key(keyboard, "b"));
            assertEquals(List.of("A", "B"), typed, "CHARACTERS starts caps locked " + platform.name());
        }
    }

    // The host sets shift again whenever the keyboard shows. For CHARACTERS this turns it on and locks it, even if the
    // user turned it off before.
    @FxTest
    public void locksCharactersAtEachShow() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.CHARACTERS);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            FakeTouch.tap(shift(keyboard));
            FakeTouch.tap(key(keyboard, "a"));
            keyboard.setShifted(true);
            assertEquals("caps-lock", shift(keyboard).getLabel(), platform.name());
            FakeTouch.tap(key(keyboard, "b"));
            FakeTouch.tap(key(keyboard, "c"));
            assertEquals(List.of("a", "B", "C"), typed, platform.name());
        }
    }

    @FxTest
    public void callsDeleteAndReturn() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var calls = new ArrayList<String>();
            keyboard.setOnDelete(() -> calls.add("delete"));
            keyboard.setOnReturn(() -> calls.add("return"));
            keyboard.setOnType(calls::add);
            FakeTouch.tap(key(keyboard, "delete"));
            FakeTouch.tap(key(keyboard, platform.isIos() ? "return" : "done"));
            FakeTouch.tap(keyboard.lookup(".space"));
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
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var scene = keyboard.getScene();
            FxTestToolkit.runLayoutPulse(scene);
            var q = key(keyboard, "q").localToScene(key(keyboard, "q").getLayoutBounds());
            // taps between the first two keys, and then above the keyboard
            FakeTouch.tap(scene, q.getMaxX() + 1, q.getCenterY());
            assertEquals(List.of(), fired, platform.name());
            FakeTouch.tap(scene, 100, 100);
            assertEquals(List.of("app"), fired, platform.name());
        }
    }

    @FxTest
    public void heightMatchesTheMeasuredValuesInPortraitAndLandscape() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
        assertEquals(328, ios.prefHeight(393), 0.5);
        ios.setKeyboardType(KeyboardType.PASSWORD);
        assertEquals(301, ios.prefHeight(393), 0.5);
        ios.setKeyboardType(KeyboardType.NUMBER);
        assertEquals(302, ios.prefHeight(393), 0.5);
        ios = keyboard(MobileOs.IOS, 852, 393);
        ios.setKeyboardType(KeyboardType.TEXT);
        assertEquals(224, ios.prefHeight(852), 0.5);
        ios.setKeyboardType(KeyboardType.NUMBER);
        assertEquals(171, ios.prefHeight(852), 0.5);

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        assertEquals(255, android.prefHeight(360), 0.5);
        android.setKeyboardType(KeyboardType.PASSWORD);
        assertEquals(284, android.prefHeight(360), 0.5);
        android.setKeyboardType(KeyboardType.NUMBER);
        assertEquals(255, android.prefHeight(360), 0.5);
        android = keyboard(MobileOs.ANDROID, 726, 360);
        android.setKeyboardType(KeyboardType.TEXT);
        assertEquals(200, android.prefHeight(726), 0.5);
        android.setKeyboardType(KeyboardType.PASSWORD);
        assertEquals(232, android.prefHeight(726), 0.5);
        android.setKeyboardType(KeyboardType.PHONE);
        assertEquals(200, android.prefHeight(726), 0.5);
    }

    @FxTest
    public void usesTheDockedKeyboardOfTheIPadInATabletScene() {
        var landscape = keyboard(MobileOs.IOS, 1210, 834);
        landscape.setKeyboardType(KeyboardType.TEXT);
        assertEquals(428, landscape.prefHeight(1210), 0.5);
        assertEquals(81.5, key(landscape, "q").getWidth(), 1);
        var portrait = keyboard(MobileOs.IOS, 834, 1210);
        portrait.setKeyboardType(KeyboardType.TEXT);
        assertEquals(340, portrait.prefHeight(834), 0.5);
        assertEquals(56, key(portrait, "q").getWidth(), 1);
        var phone = keyboard(MobileOs.IOS, 393, 852);
        phone.setKeyboardType(KeyboardType.TEXT);
        assertEquals(328, phone.prefHeight(393), 0.5);
    }

    // The number pad on an iPad 11" is a card of 267.5 x 243 pt with keys of 75 x 50 pt. The card is 13.5 pt below the
    // tip of the arrow, which points at the start of the text in the field.
    @FxTest
    public void showsTheIPadsPadsInAPopoverAtTheOwnerNode() {
        for (double[] size : new double[][]{{1210, 834}, {834, 1210}}) {
            var field = new Region();
            field.setManaged(false);
            field.setPadding(new Insets(0, 0, 0, 14));
            field.resizeRelocate(400, 100, 300, 40);
            var keyboard = keyboard(MobileOs.IOS, size[0], size[1], new Pane(field));
            keyboard.setKeyboardType(KeyboardType.NUMBER);
            keyboard.setDoneBarShowing(true);
            assertFalse(keyboard.isPopoverShowing(), "without an owner node");
            keyboard.setOwnerNode(field);
            assertTrue(keyboard.isPopoverShowing());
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

            // The card is above a field at the bottom of the screen, and it keeps a margin to the side.
            field.relocate(0, size[1] - 60);
            FxTestToolkit.runLayoutPulse(keyboard.getScene());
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
        keyboard.setKeyboardType(KeyboardType.DECIMAL);
        keyboard.setOwnerNode(field);
        var skin = (OnScreenKeyboardSkin) keyboard.getSkin();
        assertNotNull(skin.presenting, "grows in");
        assertEquals(CacheHint.SCALE, keyboard.lookup(".frame").getCacheHint(), "its cache scaled");
        FxTestToolkit.advance(Duration.millis(210));
        assertNull(skin.presenting, "in 0.2 s");
        assertEquals(1, keyboard.lookup(".frame").getOpacity());
        assertEquals(CacheHint.DEFAULT, keyboard.lookup(".frame").getCacheHint());

        var done = new ArrayList<String>();
        keyboard.setOnDone(() -> done.add("done"));
        keyboard.setOnType(done::add);
        FakeTouch.tap(key(keyboard, "5"));
        assertEquals(List.of("5"), done, "a key types");
        FakeTouch.tap(keyboard.getScene(), 1100, 700);
        assertEquals(List.of("5", "done"), done, "a tap outside");

        var phone = keyboard(MobileOs.IOS, 393, 852);
        phone.setKeyboardType(KeyboardType.NUMBER);
        phone.setOwnerNode(new Region());
        assertFalse(phone.isPopoverShowing(), "docked on a phone");
        var text = keyboard(MobileOs.IOS, 1210, 834);
        text.setKeyboardType(KeyboardType.TEXT);
        text.setOwnerNode(new Region());
        assertFalse(text.isPopoverShowing(), "the text keyboard docks");
    }

    // Without an owner node, the popover shrinks into the tip of the arrow and fades out in 0.2 s. During this time the
    // keys type nothing, and a tap beside the popover does not call onDone. Afterwards the keyboard is no longer a
    // popover and is back on the first page.
    @FxTest
    public void shrinksThePopoverIntoItsTipWhenItsOwnerNodeGoes() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeyboardType(KeyboardType.PHONE);
        keyboard.setOwnerNode(field);
        var skin = (OnScreenKeyboardSkin) keyboard.getSkin();
        FxTestToolkit.advance(Duration.millis(210));
        FakeTouch.tap(key(keyboard, "+*#"));
        var typed = new ArrayList<String>();
        keyboard.setOnType(typed::add);
        keyboard.setOnDone(() -> typed.add("done"));
        var plus = bounds(key(keyboard, "+"));
        var frame = keyboard.lookup(".frame");

        keyboard.setOwnerNode(null);
        assertNotNull(skin.dismissing, "shrinks");
        assertTrue(keyboard.isPopoverShowing(), "while it shrinks");
        FxTestToolkit.advance(Duration.millis(100));
        var shrunk = bounds(key(keyboard, "+"));
        assertTrue(shrunk.getWidth() < plus.getWidth() && shrunk.getMaxX() < plus.getMaxX(), "toward the tip: " + shrunk);
        assertTrue(frame.getOpacity() > 0 && frame.getOpacity() < 1, "fading: " + frame.getOpacity());
        FakeTouch.tap(keyboard.getScene(), shrunk.getCenterX(), shrunk.getCenterY());
        FakeTouch.tap(keyboard.getScene(), 1100, 700);
        assertEquals(List.of(), typed);

        FxTestToolkit.advance(Duration.millis(110));
        assertNull(skin.dismissing, "in 0.2 s");
        assertFalse(keyboard.isPopoverShowing());
        assertEquals(1, frame.getOpacity());
        assertEquals(List.of("1", "2", "3"), rows(keyboard).get(0), "on the first page");
    }

    // for a one-time code, the iPad shows a docked keyboard with letters, and the iPhone shows the number pad
    @FxTest
    public void docksTheIPadsOneTimeCodeAsItsLetters() {
        var field = new Region();
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeyboardType(KeyboardType.ONE_TIME_CODE);
        keyboard.setOwnerNode(field);
        assertFalse(keyboard.isPopoverShowing());
        assertEquals(List.of("tab", "q"), rows(keyboard).get(0).subList(0, 2));
        assertEquals(428, keyboard.prefHeight(1210), 0.5);
        FakeTouch.tap(key(keyboard, ".?123"));
        assertEquals("1", rows(keyboard).get(0).get(0));

        var phone = keyboard(MobileOs.IOS, 393, 852);
        phone.setKeyboardType(KeyboardType.ONE_TIME_CODE);
        assertEquals(List.of("1", "2", "3"), rows(phone).get(0));
    }

    // While the card grows, the layer with the pressed key has the same scale as the card. Keys can be typed during and
    // after the animation.
    @FxTest
    public void showsAPressInThePopoverOverItsKey() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeyboardType(KeyboardType.NUMBER);
        keyboard.setOwnerNode(field);
        var typed = new ArrayList<String>();
        keyboard.setOnType(typed::add);
        var scene = keyboard.getScene();
        var press = keyboard.lookup(".press");
        FxTestToolkit.advance(Duration.millis(100));
        var five = bounds(key(keyboard, "5"));
        assertTrue(five.getWidth() < 70, "halfway grown: " + five);
        FakeTouch.press(scene, five.getCenterX(), five.getCenterY());
        FxTestToolkit.runLayoutPulse(scene);
        assertTrue(press.isVisible());
        var pressed = Nodes.getSceneBounds(press);
        assertEquals(five.getMinX(), pressed.getMinX(), 0.5, "scaled with the card");
        assertEquals(five.getMinY(), pressed.getMinY(), 0.5);
        assertEquals(five.getWidth(), pressed.getWidth(), 0.5);
        assertEquals(five.getHeight(), pressed.getHeight(), 0.5);
        FakeTouch.release(scene, five.getCenterX(), five.getCenterY());
        assertEquals(List.of("5"), typed);

        FxTestToolkit.advance(Duration.millis(300));
        assertPressShows(keyboard, key(keyboard, "8"), null);
        assertEquals(List.of("5", "8"), typed, "the release types it");
    }

    // The side of the arrow and the square corner below it are chosen before the CSS pass of the pulse, so the corners
    // of the card change in the same frame as the arrow.
    @FxTest
    public void squaresThePopoversCornerInTheFrameItMoves() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeyboardType(KeyboardType.NUMBER);
        keyboard.setOwnerNode(field);
        var panel = (Region) keyboard.lookup(".panel");
        bounds(panel);
        bounds(panel);
        assertEquals(34, panel.getBackground().getFills().get(0).getRadii().getBottomLeftHorizontalRadius(), 0.5);

        field.relocate(0, 834 - 60);
        FxTestToolkit.runLayoutPulse(keyboard.getScene());
        assertEquals(180, keyboard.lookup(".arrow").getRotate(), "above");
        assertEquals(0, panel.getBackground().getFills().get(0).getRadii().getBottomLeftHorizontalRadius(),
                "square under the arrow");
    }

    // the popover is already on the correct side and has the square corner in the first pulse in which it shows
    @FxTest
    public void choosesThePopoverSideInItsFirstPulse() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(0, 834 - 60, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeyboardType(KeyboardType.NUMBER);
        keyboard.setOwnerNode(field);
        FxTestToolkit.runLayoutPulse(keyboard.getScene());
        assertEquals(180, keyboard.lookup(".arrow").getRotate(), "above");
        var panel = (Region) keyboard.lookup(".panel");
        assertEquals(834 - 60 + 6.5 - 13.5, Nodes.getSceneBounds(panel).getMaxY(), 1);
        assertEquals(0, panel.getBackground().getFills().get(0).getRadii().getBottomLeftHorizontalRadius(),
                "square under the arrow");
    }

    private static Bounds bounds(Node node) {
        FxTestToolkit.runLayoutPulse(node.getScene());
        return Nodes.getSceneBounds(node);
    }

    // On the Tab S8, Gboard has tab, caps lock, and enter beside the letters, a shift key on each side, and a height of
    // 39% of the screen. With several languages the globe replaces the emoji key, but this was not measured.
    @FxTest
    public void showsGboardsTabletRowsOnATablet() {
        var android = keyboard(MobileOs.ANDROID, 1536, 960);
        android.getLocales().setAll(Locale.US, Locale.GERMANY);
        android.setKeyboardType(KeyboardType.TEXT);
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
        android.setKeyboardType(KeyboardType.TEXT);
        assertTrue(rows(android).get(3).contains("globe"));
    }

    // A tap on a page key has to click the keyboard. If it clicks the scene, the filter on the desktop treats it as a
    // tap beside the keys (seen on the Pi 5). This tests both ?123 keys on the tablet in German and English, and the
    // one on the phone.
    @FxTest
    public void clicksThePageKeysOnTheKeyboard() {
        for (var tag : List.of("de-DE", "en-US")) {
            for (int which = 0; which < 2; which++) {
                var android = keyboard(MobileOs.ANDROID, 1536, 960);
                android.setLocale(Locale.forLanguageTag(tag));
                android.setKeyboardType(KeyboardType.TEXT);
                var numbers = keys(android).stream().filter(node -> node.getLabel().equals("?123")).toList().get(which);
                assertTapClicksTheKeyboard(android, numbers);
                assertEquals("1", rows(android).get(0).get(0), tag);
            }
        }
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        assertTapClicksTheKeyboard(android, key(android, "?123"));
    }

    // The ?123 and =\< pages on the tablet were not measured. They are as wide as the letters, and the gaps between
    // the keys are not wider either. The ABC key replaces the left ?123 key, and there is also a key in place of the
    // right one.
    @FxTest
    public void laysTheTabletsSymbolPagesAcross() {
        var android = keyboard(MobileOs.ANDROID, 1536, 960);
        android.setKeyboardType(KeyboardType.TEXT);
        var letters = edges(android).get(0);
        var tapped = keys(android).stream().filter(node -> node.getLabel().equals("?123"))
                .map(node -> Nodes.getSceneBounds(node)).toList();
        FakeTouch.tap(key(android, "?123"));
        assertEquals("1", rows(android).get(0).get(0));
        assertSpansTheRows(android, letters);
        assertEquals("ABC", keyAt(android, tapped.get(0)).getLabel());
        assertEquals("done", keyAt(android, tapped.get(1)).getLabel());
        FakeTouch.tap(key(android, "=\\<"));
        assertEquals("~", rows(android).get(0).get(0));
        assertSpansTheRows(android, letters);
    }

    // [scene px] {left edge, right edge, widest gap between two keys} of each row
    private static List<double[]> edges(OnScreenKeyboard keyboard) {
        FxTestToolkit.runLayoutPulse(keyboard.getScene());
        var rows = new TreeMap<Double, List<Bounds>>();
        for (var node : keys(keyboard)) {
            rows.computeIfAbsent(node.getLayoutY(), y -> new ArrayList<>()).add(Nodes.getSceneBounds(node));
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

    // the key at the center of the bounds [scene px]
    private static KeyNode keyAt(OnScreenKeyboard keyboard, Bounds at) {
        FxTestToolkit.runLayoutPulse(keyboard.getScene());
        return keys(keyboard).stream()
                .filter(node -> Nodes.getSceneBounds(node).contains(at.getCenterX(), at.getCenterY()))
                .findFirst().orElseThrow(() -> new AssertionError("no key at " + at));
    }

    private static void assertTapClicksTheKeyboard(OnScreenKeyboard keyboard, KeyNode key) {
        var clicked = new ArrayList<Object>();
        keyboard.getScene().addEventFilter(MouseEvent.MOUSE_CLICKED, event -> clicked.add(event.getTarget()));
        FakeTouch.tap(key);
        assertEquals(1, clicked.size());
        Node node = clicked.get(0) instanceof Node target ? target : null;
        while (node != null && node != keyboard) {
            node = node.getParent();
        }
        assertSame(keyboard, node, "clicked " + clicked.get(0));
    }

    // Gboard has an emoji key if there is only one language. With several languages it has the globe instead, and the
    // comma key has an 11 dp emoji with the center 12.5 dp below the top. The space key is 138 dp wide in both cases,
    // and only has a label with several languages. The @ key of the email layout has no emoji.
    @FxTest
    public void givesGboardsOneLanguageTheEmojiKey() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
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
        android.setKeyboardType(KeyboardType.EMAIL);
        assertNull(key(android, "@").lookup(".mark"));
    }

    // With several languages, Gboard has the globe in the bottom row and "DE • EN" on the space key. The iPhone has the
    // globe below the rows and a gray "DE" on the space key. A single language has no globe. Gboard lists the current
    // language first, and then the others starting with the last one added. A tap on the globe shows the letters of the
    // next language and wraps around at the end.
    @FxTest
    public void cyclesTheLocalesWithTheGlobe() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        android.getLocales().setAll(Locale.GERMANY);
        assertTrue(rows(android).stream().noneMatch(row -> row.contains("globe")), "one language");
        android.getLocales().setAll(Locale.GERMANY, Locale.US);
        assertEquals(List.of("?123", ",", "globe", "EN • DE", ".", "done"), rows(android).get(3));
        FakeTouch.tap(key(android, "globe"));
        assertEquals(Locale.GERMANY, android.getLocale());
        assertEquals("z", rows(android).get(0).get(5));
        assertEquals("DE • EN", rows(android).get(3).get(3));
        FakeTouch.tap(key(android, "globe"));
        assertEquals(Locale.US, android.getLocale());
        assertEquals("y", rows(android).get(0).get(5));
        android.getLocales().setAll(Locale.US, Locale.GERMANY, Locale.FRANCE);
        assertEquals("EN • FR • DE", rows(android).get(3).get(3), "the others from the last added");
        FakeTouch.tap(key(android, "globe"));
        FakeTouch.tap(key(android, "globe"));
        assertEquals("FR • DE • EN", rows(android).get(3).get(3));

        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
        assertEquals(4, rows(ios).size());
        assertNull(key(ios, "").getKey().sub());
        ios.getLocales().setAll(Locale.US, Locale.GERMANY);
        var rows = rows(ios);
        assertEquals(List.of(List.of("123", "emoji", "", "return"), List.of("globe")), rows.subList(3, 5),
                "under the rows");
        assertEquals("EN", key(ios, "").getKey().sub());
        FakeTouch.tap(key(ios, "globe"));
        assertEquals(Locale.GERMANY, ios.getLocale());
        assertEquals(List.of("q", "w", "e", "r", "t", "z", "u", "i", "o", "p", "ü"), rows(ios).get(0));
        assertEquals("DE", key(ios, "").getKey().sub());
        FakeTouch.tap(key(ios, "globe"));
        assertEquals(Locale.US, ios.getLocale());
        assertEquals("y", rows(ios).get(0).get(5));
        ios.setKeyboardType(KeyboardType.NUMBER);
        assertTrue(rows(ios).stream().noneMatch(row -> row.contains("globe")), "a pad");
    }

    // [pt] With several languages, the bottom row on the iPhone has the keys 123, emoji, space, and return with widths
    // of 42, 42.3, 187, and 90.7. The emoji key does nothing. With one language there is no emoji key, and the 123 key
    // is 90.3 wide. The German URL and email layouts are tested as well.
    @FxTest
    public void givesTheIPhonesSeveralLanguagesTheEmojiKey() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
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
        FakeTouch.tap(key(ios, "emoji"));
        assertEquals(List.of(), typed);
        assertEquals(List.of(), deletes);
        ios.setLocale(Locale.GERMANY);
        ios.setKeyboardType(KeyboardType.URL);
        assertEquals(List.of("123", "emoji", ".", "/", ".de", "return"), rows(ios).get(3));
        ios.setKeyboardType(KeyboardType.EMAIL);
        assertEquals(List.of("123", "emoji", "", "@", ".", "return"), rows(ios).get(3));
    }

    // The panel with the keys is cached, so it has to look the same before, during, and after a press. Special keys
    // have no callout.
    @FxTest
    public void pressesGboardsKeyInALayerAboveItsCachedKeys() {
        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.TEXT);
        FxTestToolkit.runLayoutPulse(android.getScene());
        var panel = android.lookup(".panel");
        assertTrue(panel.isCache());
        String atRest = drawn(panel);
        assertPressShows(android, key(android, "g"), "g");
        assertEquals(atRest, drawn(panel));
        assertPressShows(android, key(android, "delete"), null);
        assertEquals(atRest, drawn(panel));
    }

    // the keys on the iPhone are not cached, but a press shows the same layer and callout
    @FxTest
    public void pressesTheIPhonesKeyWithItsCallout() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
        assertFalse(ios.lookup(".panel").isCache());
        assertPressShows(ios, key(ios, "g"), "g");
        assertPressShows(ios, key(ios, "delete"), null);
    }

    // the delete key of a number pad has no background, but the digits do
    @FxTest
    public void showsTheIPhonePadsDeleteWithoutAFill() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.NUMBER);
        var press = (Region) ios.lookup(".press");
        assertPressShows(ios, key(ios, "5"), null);
        assertTrue(hasFill(press));
        assertPressShows(ios, key(ios, "delete"), null);
        assertFalse(hasFill(press));
    }

    // The page already switches when the finger goes down. The key of the new page under the finger then shows as
    // pressed, and the release types nothing.
    @FxTest
    public void switchesPagesAtTheTouch() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            var scene = keyboard.getScene();
            var press = keyboard.lookup(".press");
            var numbers = key(keyboard, platform.isIos() ? "123" : "?123");
            var bounds = Nodes.getSceneBounds(numbers);
            FakeTouch.press(scene, bounds.getCenterX(), bounds.getCenterY());
            assertEquals("1", rows(keyboard).get(0).get(0), platform.name());
            var letters = key(keyboard, "ABC");
            assertTrue(press.isVisible(), platform.name());
            assertEquals(Nodes.getSceneBounds(letters), Nodes.getSceneBounds(press));
            assertEquals("ABC", shown((Parent) press), platform.name());
            FakeTouch.release(scene, bounds.getCenterX(), bounds.getCenterY());
            FxTestToolkit.runLayoutPulse(scene);
            assertFalse(press.isVisible(), platform.name());
            assertEquals(List.of(), typed, platform.name());
            assertEquals("1", rows(keyboard).get(0).get(0), "the release switches no further " + platform.name());
        }
    }

    // the keyboard starts with the letters again if the next field uses the same keys, and also after it was hidden
    @FxTest
    public void opensANewOwnerNodeOnTheFirstPage() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            keyboard.setOwnerNode(new Region());
            for (var next : new Region[]{new Region(), null}) {
                var numbers = key(keyboard, platform.isIos() ? "123" : "?123");
                var bounds = Nodes.getSceneBounds(numbers);
                FakeTouch.press(keyboard.getScene(), bounds.getCenterX(), bounds.getCenterY());
                FakeTouch.release(keyboard.getScene(), bounds.getCenterX(), bounds.getCenterY());
                assertEquals("1", rows(keyboard).get(0).get(0), platform.name());
                keyboard.setOwnerNode(next);
                keyboard.setKeyboardType(KeyboardType.TEXT);
                assertEquals("q", rows(keyboard).get(0).get(0).toLowerCase(), platform.name());
            }
        }
    }

    // Holding a letter replaces the callout with a list above the key. At first the list highlights the letter (iOS)
    // or the first entry (Android). A drag to another entry types that entry on release, and a release outside the
    // list types nothing. A letter without a list is typed as usual. The test uses the fake clock.
    @FxTest
    public void opensTheLongPressListOfAHeldLetter() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeyboardType(KeyboardType.TEXT);
                var scene = keyboard.getScene();
                var typed = new ArrayList<String>();
                keyboard.setOnType(typed::add);
                var e = key(keyboard, "e");
                var list = keyboard.lookup(".accents");
                hold(keyboard, e);
                assertTrue(list.isVisible(), platform.name());
                assertFalse(keyboard.lookup(".callout").isVisible(), platform.name());
                assertEquals(platform.isIos()
                        ? List.of("ë", "é", "e", "è", "ê", "ě", "ẽ", "ē", "ė", "ę")
                        : List.of("3", "é", "è", "ê", "ë", "ē", "ė"), accents(keyboard), platform.name());
                assertEquals(platform.isIos() ? "e" : "3", highlighted(keyboard), platform.name());
                var bounds = Nodes.getSceneBounds(list);
                var keyBounds = Nodes.getSceneBounds(e);
                assertTrue(bounds.getMaxY() < keyBounds.getMinY(), bounds + " over " + keyBounds);
                assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= scene.getWidth(), bounds.toString());

                var entry = accent(keyboard, "é");
                FakeTouch.moveTo(scene, entry.getCenterX(), entry.getCenterY());
                assertEquals("é", highlighted(keyboard), platform.name());
                FakeTouch.release(scene, entry.getCenterX(), entry.getCenterY());
                FxTestToolkit.runLayoutPulse(scene);
                assertFalse(list.isVisible(), platform.name());
                assertFalse(keyboard.lookup(".press").isVisible(), platform.name());
                assertEquals(List.of("é"), typed, platform.name());

                hold(keyboard, e);
                FakeTouch.moveTo(scene, bounds.getMinX() + 1, bounds.getMinY() - 20);
                assertNull(highlighted(keyboard), platform.name());
                FakeTouch.release(scene, bounds.getMinX() + 1, bounds.getMinY() - 20);
                assertFalse(list.isVisible(), platform.name());
                assertEquals(List.of("é"), typed, "nothing off the list " + platform.name());

                var k = key(keyboard, "k");
                var kBounds = Nodes.getSceneBounds(k);
                hold(keyboard, k);
                assertFalse(list.isVisible(), platform.name());
                FakeTouch.release(scene, kBounds.getCenterX(), kBounds.getCenterY());
                assertEquals(List.of("é", "k"), typed, platform.name());
            }
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // the list on the iPhone opens between 0.35 and 0.40 s after the touch
    @FxTest
    public void opensTheIPhonesLongPressListAfterItsDelay() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var keyboard = keyboard(MobileOs.IOS, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var scene = keyboard.getScene();
            var e = key(keyboard, "e");
            var list = keyboard.lookup(".accents");
            var bounds = Nodes.getSceneBounds(e);
            FakeTouch.press(scene, bounds.getCenterX(), bounds.getCenterY());
            ControlClock.advance(360_000_000L);
            FxTestToolkit.runLayoutPulse(scene);
            assertFalse(list.isVisible(), "at 0.36 s");
            ControlClock.advance(20_000_000L);
            FxTestToolkit.runLayoutPulse(scene);
            assertTrue(list.isVisible(), "at 0.38 s");
            FakeTouch.release(scene, bounds.getCenterX(), bounds.getCenterY());
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // the list starts with the letter of the key
    @FxTest
    public void showsTheIPhonesGermanListOfA() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setLocale(Locale.GERMANY);
            ios.setKeyboardType(KeyboardType.TEXT);
            hold(ios, key(ios, "a"));
            assertEquals(List.of("a", "á", "à", "â", "ă", "ą", "æ", "ã", "å", "ā"), accents(ios));
            assertEquals("a", highlighted(ios));
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // The highlighted letter in the English lists is above the key. The list for a has two rows, with the letter at the
    // bottom left. The lists for u and o have eleven entries across the keyboard.
    @FxTest
    public void showsTheIPhonesEnglishLists() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeyboardType(KeyboardType.TEXT);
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
            var bounds = Nodes.getSceneBounds(list);
            assertEquals(0, bounds.getMinX(), 0.5);
            assertEquals(393, bounds.getMaxX(), 0.5);
            release(ios, o);
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // the list in Gboard shows 0.32 s after the touch and grows from the bottom to the full size in 40 ms
    @FxTest
    public void opensGboardsListAfterItsHoldAndGrowsItIn() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var android = keyboard(MobileOs.ANDROID, 360, 800);
            android.setKeyboardType(KeyboardType.TEXT);
            var scene = android.getScene();
            var e = key(android, "e");
            var bounds = Nodes.getSceneBounds(e);
            var list = android.lookup(".accents");
            FakeTouch.press(scene, bounds.getCenterX(), bounds.getCenterY());
            ControlClock.advance(310_000_000L);
            FxTestToolkit.runLayoutPulse(scene);
            assertFalse(list.isVisible(), "not at 0.31 s");
            ControlClock.advance(20_000_000L);
            FxTestToolkit.runLayoutPulse(scene);
            assertTrue(list.isVisible(), "at 0.33 s");
            var growing = Nodes.getSceneBounds(list);
            assertTrue(growing.getWidth() < 100, "small at first: " + growing);
            FxTestToolkit.advance(Duration.millis(50));
            var grown = Nodes.getSceneBounds(list);
            assertEquals(180, grown.getWidth(), 0.5);
            assertEquals(grown.getMaxY(), growing.getMaxY(), 0.5);
            FakeTouch.release(scene, bounds.getCenterX(), bounds.getCenterY());
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // The delete key deletes when the finger goes down. While it is held, Gboard repeats after 0.43 s and then every
    // 53 ms, and the iPhone repeats after 0.85 s and then every 85 ms. A release, new rows, or a new skin stop the
    // repeat.
    @FxTest
    public void repeatsTheHeldDelete() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            for (var platform : PLATFORMS) {
                long delay = platform.isIos() ? 850_000_000L : 430_000_000L;
                long interval = platform.isIos() ? 85_000_000L : 53_000_000L;
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeyboardType(KeyboardType.TEXT);
                var scene = keyboard.getScene();
                var deletes = new ArrayList<String>();
                keyboard.setOnDelete(() -> deletes.add("delete"));
                var delete = bounds(key(keyboard, "delete"));
                FakeTouch.press(scene, delete.getCenterX(), delete.getCenterY());
                assertEquals(1, deletes.size(), "at the touch " + platform);
                ControlClock.advance(delay - 10_000_000L);
                assertEquals(1, deletes.size(), platform.name());
                ControlClock.advance(20_000_000L);
                assertEquals(2, deletes.size(), "after the delay " + platform);
                ControlClock.advance(10 * interval);
                assertEquals(12, deletes.size(), "every interval " + platform);
                FakeTouch.release(scene, delete.getCenterX(), delete.getCenterY());
                ControlClock.advance(1_000_000_000L);
                assertEquals(12, deletes.size(), "none after the release " + platform);

                keyboard.setOnDelete(() -> {
                    deletes.add("delete");
                    keyboard.setKeyboardType(KeyboardType.EMAIL);
                });
                FakeTouch.press(scene, delete.getCenterX(), delete.getCenterY());
                ControlClock.advance(1_000_000_000L);
                assertEquals(13, deletes.size(), "none after new rows " + platform);
                FakeTouch.release(scene, delete.getCenterX(), delete.getCenterY());
                keyboard.setKeyboardType(KeyboardType.TEXT);
                FxTestToolkit.runLayoutPulse(scene);
                keyboard.setOnDelete(() -> deletes.add("delete"));

                FakeTouch.press(scene, delete.getCenterX(), delete.getCenterY());
                keyboard.setSkin(platform.isIos()
                        ? new MaterialOnScreenKeyboardSkin(keyboard) : new CupertinoOnScreenKeyboardSkin(keyboard));
                ControlClock.advance(1_000_000_000L);
                assertEquals(14, deletes.size(), "none with the old skin " + platform);
            }
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // the popover on the iPad closes without an owner node, and this also stops the repeat of a held delete key
    @FxTest
    public void stopsTheDeleteRepeatWhenThePopoverGoes() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var field = new Region();
            field.setManaged(false);
            field.resizeRelocate(400, 100, 300, 40);
            var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
            keyboard.setKeyboardType(KeyboardType.NUMBER);
            keyboard.setOwnerNode(field);
            FxTestToolkit.advance(Duration.millis(210));
            var deletes = new ArrayList<String>();
            keyboard.setOnDelete(() -> deletes.add("delete"));
            var delete = bounds(key(keyboard, "delete"));
            FakeTouch.press(keyboard.getScene(), delete.getCenterX(), delete.getCenterY());
            ControlClock.advance(900_000_000L);
            assertEquals(2, deletes.size(), "repeating");
            keyboard.setOwnerNode(null);
            ControlClock.advance(1_000_000_000L);
            assertEquals(2, deletes.size(), "none after the dismiss");
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // a held delete key stops repeating when the keyboard is removed from the scene
    @FxTest
    public void stopsTheDeleteRepeatOutOfTheScene() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeyboardType(KeyboardType.TEXT);
                var scene = keyboard.getScene();
                var deletes = new ArrayList<String>();
                keyboard.setOnDelete(() -> deletes.add("delete"));
                var delete = bounds(key(keyboard, "delete"));
                FakeTouch.press(scene, delete.getCenterX(), delete.getCenterY());
                scene.setRoot(new StackPane());
                ControlClock.advance(1_000_000_000L);
                assertEquals(1, deletes.size(), platform.name());
                assertFalse(keyboard.lookup(".press").isVisible(), platform.name());
            }
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // For Swiss German, the lists in Gboard for a and u have more letters than the German ones in LatinIME, and the
    // umlaut is highlighted. For Turkish there is no list for i.
    @FxTest
    public void showsGboardsOwnLongPressLists() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var android = keyboard(MobileOs.ANDROID, 360, 800);
            android.setLocale(Locale.forLanguageTag("de-CH"));
            android.setKeyboardType(KeyboardType.TEXT);
            var list = android.lookup(".accents");
            var scene = android.getScene();
            hold(android, key(android, "a"));
            assertEquals(List.of("ä", "â", "à", "á", "æ", "ã", "å", "ā", "ǟ", "ä̃"), accents(android));
            assertEquals("ä", highlighted(android));
            FakeTouch.release(scene, 0, 0);
            FxTestToolkit.runLayoutPulse(scene);
            hold(android, key(android, "u"));
            assertEquals(List.of("ü", "7", "û", "ù", "ú", "ū", "ǜ", "ụ", "ụ̈", "ụ̄", "ǖ", "ü̃"),
                    accents(android));
            assertEquals("ü", highlighted(android));
            FakeTouch.release(scene, 0, 0);
            FxTestToolkit.runLayoutPulse(scene);

            android.setLocale(Locale.forLanguageTag("tr-TR"));
            hold(android, keys(android).stream().filter(node -> node.getLabel().equals("i")).findFirst().orElseThrow());
            assertFalse(list.isVisible());
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // The lists in Gboard for keys near the right edge and for the Turkish s. The padding of the list and half a cell
    // count as used space beside the key. A short top row is not shifted, and the highlighted entry is above the key.
    @FxTest
    public void placesGboardsCardsAsMeasured() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var android = keyboard(MobileOs.ANDROID, 360, 800);
            android.setKeyboardType(KeyboardType.TEXT);
            var scene = android.getScene();
            for (var card : List.of(
                    List.of("sv-SE", "o", "9", "ō õ ò ô", "ó œ ø 9 ö"),
                    List.of("de-AT", "o", "ö", "ō ø œ õ", "ó ò ô 9 ö"),
                    List.of("tr-TR", "s", "ş", "ş ß ś š"))) {
                android.setLocale(Locale.forLanguageTag(card.get(0)));
                FxTestToolkit.runLayoutPulse(scene);
                var letter = key(android, card.get(1));
                var key = bounds(letter);
                hold(android, letter);
                FxTestToolkit.advance(Duration.millis(50));
                assertEquals(card.subList(3, card.size()), cardRows(android), card.get(0));
                assertEquals(card.get(2), highlighted(android));
                assertEquals(key.getCenterX(), accent(android, card.get(2)).getCenterX(), 1, card.get(0));
                if (card.size() == 5) {
                    var below = card.get(4).split(" ")[1];
                    assertEquals(accent(android, below).getCenterX(),
                            accent(android, card.get(3).split(" ")[0]).getCenterX(), 0.5, "top row unshifted");
                }
                FakeTouch.release(scene, 0, 0);
                FxTestToolkit.runLayoutPulse(scene);
            }
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // if the skin changes while a letter is held, the list does not open anymore
    @FxTest
    public void dropsTheHeldLetterWithItsSkin() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeyboardType(KeyboardType.TEXT);
            var e = key(ios, "e");
            var bounds = Nodes.getSceneBounds(e);
            FakeTouch.press(ios.getScene(), bounds.getCenterX(), bounds.getCenterY());
            ios.setSkin(new MaterialOnScreenKeyboardSkin(ios));
            ControlClock.advance(400_000_000L);
            FxTestToolkit.runLayoutPulse(ios.getScene());
            assertFalse(ios.lookup(".accents").isVisible());
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // A new skin from the theme keeps the keys and the landscape and tablet states, because disposing the old skin
    // does not undo them. A number pad that was a popover on the iPad is no longer a popover with the Gboard skin.
    @FxTest
    public void keepsTheNewSkinsKeysAndFormOnASkinChange() {
        for (double[] size : new double[][]{{852, 393}, {1210, 834}}) {
            var keyboard = keyboard(MobileOs.IOS, size[0], size[1]);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            keyboard.setSkin(new MaterialOnScreenKeyboardSkin(keyboard));
            assertTrue(keys(keyboard).stream().allMatch(key -> key.getScene() == keyboard.getScene()), "the new skin's keys");
            assertTrue(keyboard.getPseudoClassStates().contains(PseudoClass.getPseudoClass("landscape")));
            assertEquals(size[0] == 1210, keyboard.getPseudoClassStates().contains(PseudoClass.getPseudoClass("tablet")));
        }

        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeyboardType(KeyboardType.NUMBER);
        keyboard.setOwnerNode(field);
        assertTrue(keyboard.isPopoverShowing());
        keyboard.setSkin(new CupertinoOnScreenKeyboardSkin(keyboard));
        assertTrue(keyboard.isPopoverShowing(), "the new iOS skin's");
        keyboard.setSkin(new MaterialOnScreenKeyboardSkin(keyboard));
        assertFalse(keyboard.isPopoverShowing(), "Gboard has none");
        assertFalse(keyboard.getPseudoClassStates().contains(PseudoClass.getPseudoClass("popover")));
    }

    // the callout in Gboard only has a shadow in light mode
    @FxTest
    public void calloutShadowPerScheme() {
        for (var scheme : ColorScheme.values()) {
            var keyboard = keyboard(MobileOs.ANDROID, 393, 852);
            keyboard.getScene().getPreferences().setColorScheme(scheme);
            FxTestToolkit.runLayoutPulse(keyboard.getScene());
            var shadow = (DropShadow) keyboard.lookup(".callout").getEffect();
            assertEquals(scheme == ColorScheme.LIGHT, shadow != null && shadow.getColor().getOpacity() > 0, scheme.name());
        }
    }

    // If the rows change while a letter is held, the pressed key, the callout, and the list disappear. This is tested
    // before and after the list opens.
    @FxTest
    public void dropsTheHeldLetterOnNewRows() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setKeyboardType(KeyboardType.TEXT);
            var e = key(ios, "e");
            var bounds = Nodes.getSceneBounds(e);
            FakeTouch.press(ios.getScene(), bounds.getCenterX(), bounds.getCenterY());
            FxTestToolkit.runLayoutPulse(ios.getScene());
            assertTrue(ios.lookup(".callout").isVisible());
            ios.setLocale(Locale.GERMANY);
            FxTestToolkit.runLayoutPulse(ios.getScene());
            assertFalse(ios.lookup(".press").isVisible());
            assertFalse(ios.lookup(".callout").isVisible());
            FakeTouch.release(ios.getScene(), bounds.getCenterX(), bounds.getCenterY());

            hold(ios, key(ios, "a"));
            assertTrue(ios.lookup(".accents").isVisible());
            ios.setLocale(Locale.US);
            FxTestToolkit.runLayoutPulse(ios.getScene());
            assertFalse(ios.lookup(".press").isVisible());
            assertFalse(ios.lookup(".accents").isVisible());
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // With shift on, letters and list entries are typed as they are shown for the locale of the keyboard. The German ß
    // stays ß, and the Turkish i is İ.
    @FxTest
    public void typesShiftedLettersAsShownInTheKeyboardsLocale() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            var ios = keyboard(MobileOs.IOS, 393, 852);
            ios.setLocale(Locale.GERMANY);
            ios.setKeyboardType(KeyboardType.TEXT);
            var typed = new ArrayList<String>();
            ios.setOnType(typed::add);
            ios.setShifted(true);
            hold(ios, key(ios, "s"));
            assertTrue(accents(ios).contains("ß"), accents(ios).toString());
            var entry = accent(ios, "ß");
            FakeTouch.moveTo(ios.getScene(), entry.getCenterX(), entry.getCenterY());
            FakeTouch.release(ios.getScene(), entry.getCenterX(), entry.getCenterY());
            assertEquals(List.of("ß"), typed);

            ios.setLocale(Locale.forLanguageTag("tr"));
            ios.setShifted(true);
            var i = key(ios, "i");
            assertEquals("İ", i.getLabel());
            FakeTouch.tap(i);
            assertEquals(List.of("ß", "İ"), typed);
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // Fast typing with two fingers. The key of the first finger is typed when the second finger goes down, and the key
    // of the second finger is typed on release. The mouse events for the first finger, as sent by GtkTouch and glass,
    // type nothing more.
    @FxTest
    public void rollsOverToTheNextFingersKey() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var scene = keyboard.getScene();
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            var a = key(keyboard, "a");
            var s = key(keyboard, "s");
            var at = bounds(a);
            FakeTouch.sendTouch(scene, finger(1, State.PRESSED, a));
            FakeTouch.press(scene, at.getCenterX(), at.getCenterY());
            FakeTouch.sendTouch(scene, finger(1, State.STATIONARY, a), finger(2, State.PRESSED, s));
            assertEquals(List.of("a"), typed, platform.name());
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(bounds(s), bounds(keyboard.lookup(".press")), platform.name());
            FakeTouch.sendTouch(scene, finger(1, State.RELEASED, a), finger(2, State.STATIONARY, s));
            FakeTouch.release(scene, at.getCenterX(), at.getCenterY());
            assertEquals(List.of("a"), typed, platform.name());
            assertTrue(keyboard.lookup(".press").isVisible(), platform.name());
            FakeTouch.sendTouch(scene, finger(2, State.RELEASED, s));
            assertEquals(List.of("a", "s"), typed, platform.name());
            assertFalse(keyboard.lookup(".press").isVisible(), platform.name());
        }
    }

    // a finger types a key only once, even though there are mouse events after the touch events
    @FxTest
    public void typesAFingersKeyOnceWithItsMouseEvents() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeyboardType(KeyboardType.TEXT);
            var scene = keyboard.getScene();
            var typed = new ArrayList<String>();
            keyboard.setOnType(typed::add);
            var q = key(keyboard, "q");
            var at = bounds(q);
            for (int i = 0; i < 2; i++) {
                FakeTouch.sendTouch(scene, finger(1, State.PRESSED, q));
                FakeTouch.press(scene, at.getCenterX(), at.getCenterY());
                FakeTouch.sendTouch(scene, finger(1, State.RELEASED, q));
                FakeTouch.release(scene, at.getCenterX(), at.getCenterY());
            }
            assertEquals(List.of("q", "q"), typed, platform.name());
        }
    }

    // If a second finger goes down before the list of a held letter opens, the letter is typed and the list stays
    // closed. A second finger also stops the repeat of a held delete key.
    @FxTest
    public void typesAHeldLetterWhenASecondFingerGoesDown() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeyboardType(KeyboardType.TEXT);
                var scene = keyboard.getScene();
                var typed = new ArrayList<String>();
                keyboard.setOnType(typed::add);
                keyboard.setOnDelete(() -> typed.add("delete"));
                var e = key(keyboard, "e");
                var k = key(keyboard, "k");
                FakeTouch.sendTouch(scene, finger(1, State.PRESSED, e));
                ControlClock.advance(200_000_000L);
                FakeTouch.sendTouch(scene, finger(1, State.STATIONARY, e), finger(2, State.PRESSED, k));
                ControlClock.advance(1_000_000_000L);
                FxTestToolkit.runLayoutPulse(scene);
                assertFalse(keyboard.lookup(".accents").isVisible(), platform.name());
                FakeTouch.sendTouch(scene, finger(1, State.RELEASED, e), finger(2, State.STATIONARY, k));
                FakeTouch.sendTouch(scene, finger(2, State.RELEASED, k));
                assertEquals(List.of("e", "k"), typed, platform.name());

                typed.clear();
                var delete = key(keyboard, "delete");
                FakeTouch.sendTouch(scene, finger(1, State.PRESSED, delete));
                FakeTouch.sendTouch(scene, finger(1, State.STATIONARY, delete), finger(2, State.PRESSED, k));
                ControlClock.advance(2_000_000_000L);
                FakeTouch.sendTouch(scene, finger(1, State.RELEASED, delete), finger(2, State.STATIONARY, k));
                FakeTouch.sendTouch(scene, finger(2, State.RELEASED, k));
                assertEquals(List.of("delete", "k"), typed, platform.name());
            }
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // While one finger holds shift, another finger types capitals. Shift turns off when it is released, but a letter
    // that is still held becomes a capital. A single tap on shift toggles it, and two quick taps lock it.
    @FxTest
    public void typesCapitalsWhileAFingerHoldsTheShift() {
        ControlClock.setMode(ControlClock.Mode.MANUAL);
        try {
            for (var platform : PLATFORMS) {
                var keyboard = keyboard(platform, 393, 852);
                keyboard.setKeyboardType(KeyboardType.TEXT);
                var scene = keyboard.getScene();
                var typed = new ArrayList<String>();
                keyboard.setOnType(typed::add);
                var shift = shift(keyboard);
                var a = key(keyboard, "a");
                var b = key(keyboard, "b");
                FakeTouch.sendTouch(scene, finger(1, State.PRESSED, shift));
                FakeTouch.sendTouch(scene, finger(1, State.STATIONARY, shift), finger(2, State.PRESSED, a));
                FakeTouch.sendTouch(scene, finger(1, State.STATIONARY, shift), finger(2, State.RELEASED, a));
                FakeTouch.sendTouch(scene, finger(1, State.STATIONARY, shift), finger(3, State.PRESSED, b));
                FakeTouch.sendTouch(scene, finger(1, State.STATIONARY, shift), finger(3, State.RELEASED, b));
                assertTrue(keyboard.isShifted(), platform.name());
                FakeTouch.sendTouch(scene, finger(1, State.RELEASED, shift));
                assertFalse(keyboard.isShifted(), platform.name());

                FakeTouch.sendTouch(scene, finger(4, State.PRESSED, shift));
                FakeTouch.sendTouch(scene, finger(4, State.STATIONARY, shift), finger(5, State.PRESSED, a));
                FakeTouch.sendTouch(scene, finger(4, State.RELEASED, shift), finger(5, State.STATIONARY, a));
                FakeTouch.sendTouch(scene, finger(5, State.RELEASED, a));
                assertFalse(keyboard.isShifted(), platform.name());
                assertEquals(List.of("A", "B", "A"), typed, platform.name());

                ControlClock.advance(1_000_000_000L);
                FakeTouch.sendTouch(scene, finger(6, State.PRESSED, shift));
                FakeTouch.sendTouch(scene, finger(6, State.RELEASED, shift));
                assertTrue(keyboard.isShifted(), platform.name());
                ControlClock.advance(1_000_000_000L);
                FakeTouch.sendTouch(scene, finger(7, State.PRESSED, shift));
                FakeTouch.sendTouch(scene, finger(7, State.RELEASED, shift));
                assertFalse(keyboard.isShifted(), platform.name());
                ControlClock.advance(100_000_000L);
                FakeTouch.sendTouch(scene, finger(8, State.PRESSED, shift));
                FakeTouch.sendTouch(scene, finger(8, State.RELEASED, shift));
                assertEquals("caps-lock", shift(keyboard).getLabel(), platform.name());
            }
        } finally {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        }
    }

    // a finger at the center of the key
    private static FakeTouch.Finger finger(int id, State state, KeyNode key) {
        var at = bounds(key);
        return new FakeTouch.Finger(id, state, new Point2D(at.getCenterX(), at.getCenterY()));
    }

    // presses the center of the key and holds it until the list can open
    private static void hold(OnScreenKeyboard keyboard, KeyNode key) {
        var scene = keyboard.getScene();
        var bounds = Nodes.getSceneBounds(key);
        FakeTouch.press(scene, bounds.getCenterX(), bounds.getCenterY());
        ControlClock.advance(400_000_000L);
        FxTestToolkit.runLayoutPulse(scene);
    }

    // releases the held key outside of the list, so nothing is typed
    private static void release(OnScreenKeyboard keyboard, KeyNode key) {
        var bounds = bounds(key);
        FakeTouch.moveTo(keyboard.getScene(), bounds.getCenterX(), bounds.getMinY() - 200);
        FakeTouch.release(keyboard.getScene(), bounds.getCenterX(), bounds.getMinY() - 200);
    }

    // the entries of the long-press list as shown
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

    // the rows of the long-press list from top to bottom, each from left to right
    private static List<String> cardRows(OnScreenKeyboard keyboard) {
        var rows = new TreeMap<Long, TreeMap<Double, String>>();
        for (var cell : keyboard.lookup(".accents").lookupAll(".accent")) {
            var bounds = Nodes.getSceneBounds(cell);
            rows.computeIfAbsent(Math.round(bounds.getMinY()), y -> new TreeMap<>())
                    .put(bounds.getMinX(), ((Text) cell.lookup(".glyph")).getText());
        }
        return rows.values().stream().map(row -> String.join(" ", row.values())).toList();
    }

    // [scene px] the cell of the entry
    private static Bounds accent(OnScreenKeyboard keyboard, String entry) {
        var cell = keyboard.lookup(".accents").lookupAll(".accent").stream()
                .filter(node -> ((Text) node.lookup(".glyph")).getText().equals(entry))
                .findFirst().orElseThrow();
        return Nodes.getSceneBounds(cell);
    }

    // Presses the key and checks the layer that shows the glyph or icon of the pressed key, and the callout above it.
    // The expected callout is null for a key without one. Both have to be gone after the release.
    private static void assertPressShows(OnScreenKeyboard keyboard, KeyNode key, String callout) {
        var scene = keyboard.getScene();
        var press = keyboard.lookup(".press");
        var bubble = keyboard.lookup(".callout");
        assertFalse(press.isVisible());
        assertFalse(bubble.isVisible());

        var bounds = Nodes.getSceneBounds(key);
        FakeTouch.press(scene, bounds.getCenterX(), bounds.getCenterY());
        FxTestToolkit.runLayoutPulse(scene);
        assertTrue(press.isVisible());
        assertEquals(bounds, Nodes.getSceneBounds(press));
        assertEquals(key.getLabel(), shown((Parent) press));
        assertEquals(callout != null, bubble.isVisible());
        if (callout != null) {
            var above = Nodes.getSceneBounds(bubble);
            assertEquals(callout, ((Text) bubble.lookup(".glyph")).getText());
            assertEquals(bounds.getCenterX(), above.getCenterX(), 1);
            assertTrue(above.getMaxY() < bounds.getMinY(), above + " over " + bounds);
        }

        FakeTouch.release(scene, bounds.getCenterX(), bounds.getCenterY());
        FxTestToolkit.runLayoutPulse(scene);
        assertFalse(press.isVisible());
        assertFalse(bubble.isVisible());
    }

    // the return key shows an icon, and it is blue for done, go, search, and send
    @FxTest
    public void showsTheIPhonesReturnKeyIcons() {
        var ios = keyboard(MobileOs.IOS, 393, 852);
        ios.setKeyboardType(KeyboardType.TEXT);
        var icons = new LinkedHashMap<ReturnKey, String>();
        icons.put(ReturnKey.DEFAULT, "return");
        icons.put(ReturnKey.DONE, "done");
        icons.put(ReturnKey.GO, "go");
        icons.put(ReturnKey.SEARCH, "search");
        icons.put(ReturnKey.SEND, "send");
        icons.put(ReturnKey.NEXT, "next");
        icons.forEach((returnKey, icon) -> {
            ios.setReturnKey(returnKey);
            var enter = keys(ios).stream().filter(node -> node.getKey().kind() == OnScreenKeyboardSkin.Kind.ENTER).findFirst().orElseThrow();
            assertEquals(icon, enter.getLabel());
            assertTrue(enter.getStyleClass().contains("return-" + returnKey.name().toLowerCase()), returnKey.name());
        });
    }

    // The accessory is a strip above the keys on iOS. Only the Done circle takes touches, and touches beside it go to
    // the app. Gboard has no accessory.
    @FxTest
    public void addsTheAccessoryOverTheIPhonesKeys() {
        var below = new Button();
        below.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        var fired = new ArrayList<String>();
        below.setOnAction(event -> fired.add("app"));
        var ios = keyboard(MobileOs.IOS, 393, 852, below);
        ios.setKeyboardType(KeyboardType.DECIMAL);
        ios.setOnDone(() -> fired.add("done"));
        ios.setDoneBarShowing(true);
        assertEquals(302 + 48, ios.prefHeight(393), 0.5);
        var scene = ios.getScene();
        FxTestToolkit.runLayoutPulse(scene);
        var done = ios.lookup(".accessory-done");
        var circle = Nodes.getSceneBounds(done);
        FakeTouch.tap(scene, circle.getMinX() + 1, circle.getMinY() + 1);
        assertEquals(List.of("app"), fired, "the strip beside the circle");
        FakeTouch.tap(scene, circle.getCenterX(), circle.getCenterY());
        assertEquals(List.of("app", "done"), fired);
        ios.setDoneBarShowing(false);
        assertEquals(302, ios.prefHeight(393), 0.5);

        var android = keyboard(MobileOs.ANDROID, 360, 800);
        android.setKeyboardType(KeyboardType.NUMBER);
        android.setDoneBarShowing(true);
        assertEquals(255, android.prefHeight(360), 0.5);
    }

    // the style class of the icon or the text of the glyph on the press layer, depending on which one is visible
    private static String shown(Parent press) {
        var icon = press.lookup(".symbol");
        return icon != null && icon.isVisible() ? icon.getStyleClass().get(1) : ((Text) press.lookup(".glyph")).getText();
    }

    private static boolean hasFill(Region region) {
        return region.getBackground() != null && region.getBackground().getFills().stream()
                .anyMatch(fill -> !Color.TRANSPARENT.equals(fill.getFill()));
    }

    // Describes what a node and all nodes below it draw: class, style classes, pseudo-classes, bounds, fill, and text.
    // The pseudo-classes pressed and hover are left out, because every node gets them.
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

    // a keyboard on the system overlay of a root, in a scene with the given size and the style of the platform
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
        FxTestToolkit.runLayoutPulse(keyboard.getScene());
        var rows = new TreeMap<Double, List<String>>();
        for (var node : keys(keyboard)) {
            rows.computeIfAbsent(node.getLayoutY(), y -> new ArrayList<>()).add(node.getLabel());
        }
        return List.copyOf(rows.values());
    }

    private static List<KeyNode> keys(OnScreenKeyboard keyboard) {
        return ((OnScreenKeyboardSkin) keyboard.getSkin()).getKeyNodes();
    }

    // the key with the label in upper or lower case
    private static KeyNode key(OnScreenKeyboard keyboard, String label) {
        FxTestToolkit.runLayoutPulse(keyboard.getScene());
        return keys(keyboard).stream()
                .filter(node -> node.getLabel().equalsIgnoreCase(label))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no key " + label));
    }

    private static KeyNode shift(OnScreenKeyboard keyboard) {
        FxTestToolkit.runLayoutPulse(keyboard.getScene());
        return keys(keyboard).stream().filter(node -> node.getKey().kind() == OnScreenKeyboardSkin.Kind.SHIFT).findFirst().orElseThrow();
    }

    private static final List<MobileOs> PLATFORMS = List.of(MobileOs.IOS, MobileOs.ANDROID);

}
