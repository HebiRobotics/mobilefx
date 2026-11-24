package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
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
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The on-screen keyboard on a root's system overlay: the rows of each text layout and pad on both platforms, the pages
 * its keys switch to and a new layout's first page, nothing and no height for no keys, a letter typed in the shift's
 * case that takes an unlocked shift off, a double tap on shift that locks it, CHARACTERS caps locked, delete and return to their callbacks, the touches between the keys kept from the
 * app and the ones above it let through, no layout asked for by its own, the measured heights in portrait and
 * landscape, the held key drawn again in a layer above the keys with the callout above it, the iPhone pad's delete
 * held without a fill, the page keys switched at the touch, Gboard's keys cached, the iPhone's return key icons, its
 * accessory over the keys, the letters and currency of the locale, iOS German's key widths, a held letter's long-press
 * list; on an iPad the pads in a popover at the anchor, below or above it, that takes no room, grows in, and calls
 * onDone for a tap outside it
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
                List.of("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
                List.of("A", "S", "D", "F", "G", "H", "J", "K", "L"),
                List.of("shift", "Z", "X", "C", "V", "B", "N", "M", "delete"),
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
                List.of("?123", ",", "globe", "English", ".", "done")), rows(android));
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
                List.of("?123", ",", "globe", "Deutsch", ".", "done")), rows(android));
        android.setLocale(Locale.FRANCE);
        assertEquals(List.of(
                List.of("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"),
                List.of("q", "s", "d", "f", "g", "h", "j", "k", "l", "m"),
                List.of("shift", "w", "x", "c", "v", "b", "n", "'", "delete")), rows(android).subList(0, 3));
        assertEquals("Français", rows(android).get(3).get(3));
        android.setLocale(Locale.forLanguageTag("sv-SE"));
        assertEquals(List.of(
                List.of("q", "w", "e", "r", "t", "y", "u", "i", "o", "p", "å"),
                List.of("a", "s", "d", "f", "g", "h", "j", "k", "l", "ö", "ä"),
                List.of("shift", "z", "x", "c", "v", "b", "n", "m", "delete")), rows(android).subList(0, 3));
        assertNull(key(android, "å").key().sub(), "no digit on the eleventh key");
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
                List.of("Q", "W", "E", "R", "T", "Z", "U", "I", "O", "P", "Ü"),
                List.of("A", "S", "D", "F", "G", "H", "J", "K", "L", "Ö", "Ä"),
                List.of("shift", "Y", "X", "C", "V", "B", "N", "M", "delete"),
                List.of("123", "", "return")), rows(ios));
        ios.setKeys(Keys.URL);
        assertEquals(List.of("123", ".", "/", ".de", "return"), rows(ios).get(3));
        ios.setLocale(Locale.FRANCE);
        assertEquals(List.of("A", "Z", "E", "R", "T", "Y", "U", "I", "O", "P"), rows(ios).get(0));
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
        assertEquals("Q", rows(ios).get(0).get(0));
        ios.setKeys(Keys.TEXT);
        Touch.tap(key(ios, "123"));
        assertEquals("1", rows(ios).get(0).get(0));
        ios.setKeys(Keys.EMAIL);
        assertEquals("Q", rows(ios).get(0).get(0), "a new layout opens on its first page");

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

    // the iPad 11"'s number pad: a 267 x 248 pt card 13 below the arrow's tip at the field's caret, 75 x 50 pt keys
    @FxTest
    public void showsTheIPadsPadsInAPopoverAtTheAnchor() {
        for (double[] size : new double[][]{{1210, 834}, {834, 1210}}) {
            var field = new Region();
            field.setManaged(false);
            field.resizeRelocate(400, 100, 300, 40);
            var keyboard = keyboard(MobileOs.IOS, size[0], size[1], new Pane(field));
            keyboard.setKeys(Keys.NUMBER);
            keyboard.setAccessory(true);
            assertFalse(keyboard.isPopover(), "without an anchor");
            keyboard.setAnchor(field);
            assertTrue(keyboard.isPopover());
            assertEquals(0, keyboard.prefHeight(size[0]), "takes no room at the bottom");
            assertEquals(List.of(List.of("1", "2", "3"), List.of("4", "5", "6"), List.of("7", "8", "9"),
                    List.of("0", "delete")), rows(keyboard));
            var card = bounds(keyboard.lookup(".panel"));
            assertEquals(267, card.getWidth(), 0.5);
            assertEquals(248, card.getHeight(), 0.5);
            assertEquals(140 - 8.5 + 13, card.getMinY(), 0.5, "below the field");
            assertEquals(400 + 8.75 - 267 / 2.0, card.getMinX(), 0.5, "at the caret's middle");
            assertEquals(400 + 8.75, bounds(keyboard.lookup(".arrow")).getCenterX(), 0.5);
            var one = bounds(key(keyboard, "1"));
            assertEquals(75, one.getWidth(), 0.5);
            assertEquals(50, one.getHeight(), 0.5);
            assertEquals(card.getMinX() + 15, one.getMinX(), 0.5);
            assertFalse(keyboard.lookup(".accessory-done").isVisible(), "no Done strip");

            // at the bottom it goes above the field, at the edge it keeps the margin
            field.relocate(0, size[1] - 60);
            FxTester.layoutPulse(keyboard.getScene());
            card = bounds(keyboard.lookup(".panel"));
            assertEquals(size[1] - 60 + 8.5 - 13, card.getMaxY(), 0.5, "above the field");
            assertEquals(10, card.getMinX(), 0.5);
            assertEquals(10 + 13, bounds(keyboard.lookup(".arrow")).getCenterX(), 0.5, "on the card, nearest the caret");
        }
    }

    @FxTest
    public void growsThePopoverInAndCallsDoneForATapOutside() {
        var field = new Region();
        field.setManaged(false);
        field.resizeRelocate(400, 100, 300, 40);
        var keyboard = keyboard(MobileOs.IOS, 1210, 834, new Pane(field));
        keyboard.setKeys(Keys.DECIMAL);
        keyboard.setAnchor(field);
        var skin = (OnScreenKeyboardSkin) keyboard.getSkin();
        assertNotNull(skin.presenting, "grows in");
        FxTester.advance(Duration.millis(300));
        assertNull(skin.presenting, "in 0.25 s");
        assertEquals(1, keyboard.lookup(".frame").getOpacity());

        var done = new ArrayList<String>();
        keyboard.setOnDone(() -> done.add("done"));
        keyboard.setOnType(done::add);
        Touch.tap(key(keyboard, "5"));
        assertEquals(List.of("5"), done, "a key types");
        Touch.tap(keyboard.getScene(), 1100, 700);
        assertEquals(List.of("5", "done"), done, "a tap outside");

        var phone = keyboard(MobileOs.IOS, 393, 852);
        phone.setKeys(Keys.NUMBER);
        phone.setAnchor(new Region());
        assertFalse(phone.isPopover(), "docked on a phone");
        var text = keyboard(MobileOs.IOS, 1210, 834);
        text.setKeys(Keys.TEXT);
        text.setAnchor(new Region());
        assertFalse(text.isPopover(), "the text keyboard docks");
    }

    private static Bounds bounds(Node node) {
        FxTester.layoutPulse(node.getScene());
        return node.localToScene(node.getLayoutBounds());
    }

    // the survey's Tab S8: tab, caps lock and enter beside the letters, a shift each side, no globe, 39% of the screen
    @FxTest
    public void showsGboardsTabletRowsOnATablet() {
        var android = keyboard(MobileOs.ANDROID, 1536, 960);
        android.setKeys(Keys.TEXT);
        var rows = rows(android);
        assertEquals(List.of("tab", "q"), rows.get(0).subList(0, 2));
        assertEquals(List.of("l", "done"), rows.get(1).subList(9, 11));
        assertEquals("shift", rows.get(2).get(0));
        assertEquals("shift", rows.get(2).get(rows.get(2).size() - 1));
        assertTrue(rows.stream().noneMatch(row -> row.contains("globe")));
        assertEquals(0.39, android.prefHeight(1536) / 960, 0.05);

        android = keyboard(MobileOs.ANDROID, 412, 915);
        android.setKeys(Keys.TEXT);
        assertTrue(rows(android).get(3).contains("globe"));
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
        assertPressShows(ios, key(ios, "g"), "G");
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

    // at the touch down, before the release, and the layer stays hidden
    @FxTest
    public void switchesPagesAtTheTouch() {
        for (var platform : PLATFORMS) {
            var keyboard = keyboard(platform, 393, 852);
            keyboard.setKeys(Keys.TEXT);
            var scene = keyboard.getScene();
            var numbers = key(keyboard, platform == MobileOs.IOS ? "123" : "?123");
            var bounds = numbers.localToScene(numbers.getLayoutBounds());
            Touch.press(scene, bounds.getCenterX(), bounds.getCenterY());
            assertEquals("1", rows(keyboard).get(0).get(0), platform.name());
            assertFalse(keyboard.lookup(".press").isVisible(), platform.name());
            Touch.release(scene, bounds.getCenterX(), bounds.getCenterY());
            assertEquals("1", rows(keyboard).get(0).get(0), "the release switches no further " + platform.name());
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

    // pressed on its center and held past the list's delay
    private static void hold(OnScreenKeyboard keyboard, KeyNode key) {
        var scene = keyboard.getScene();
        var bounds = key.localToScene(key.getLayoutBounds());
        Touch.press(scene, bounds.getCenterX(), bounds.getCenterY());
        ControlClock.advance(400_000_000L);
        FxTester.layoutPulse(scene);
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
