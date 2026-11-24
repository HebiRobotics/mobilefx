package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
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
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The on-screen keyboard on a root's system overlay: the rows of each text layout and pad on both platforms, the pages
 * its keys switch to and a new layout's first page, nothing and no height for no keys, a letter typed in the shift's
 * case that takes an unlocked shift off, a double tap on shift that locks it, CHARACTERS caps locked, delete and return to their callbacks, the touches between the keys kept from the
 * app and the ones above it let through, no layout asked for by its own, the measured heights in portrait and
 * landscape, the held key in a layer above the keys with the callout above it, Gboard's keys cached, the iPhone's
 * return key icons, and its accessory over the keys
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

    // the layer over the held key and the callout with the glyph above it, null for none, both gone on the release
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
