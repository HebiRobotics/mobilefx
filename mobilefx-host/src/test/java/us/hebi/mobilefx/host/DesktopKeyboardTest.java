package us.hebi.mobilefx.host;

import javafx.animation.Interpolator;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.CaretTextFieldSkin;
import us.hebi.mobilefx.controls.ControlClock;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.OnScreenKeyboard;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.host.MobileFx.KeyboardOverlap;
import us.hebi.mobilefx.host.internal.HostApplication;
import us.hebi.mobilefx.host.internal.HostApplicationTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The on-screen keyboard of the desktop, which -Dmobilefx.keyboard or the kiosk mode turns on. Like the keyboard of a
 * phone, it comes up for a tap on a field, but not for the focus alone, and it reports its overlap. The keys edit the
 * field and fire its action. Next moves on with the keyboard up, and Done and hideKeyboard hide it.
 *
 * <p>Over a MobileRoot the keys are an OnScreenKeyboard that types without taking the focus and moves with the overlap
 * of the root. On iOS a pad has an accessory bar on top, and its Done hides the keys. The shift follows the
 * capitalization in both directions, but keeps a shift that the user set. A held delete goes on at the start of the
 * text. The keys of Gboard span the width of the safe area. -Dmobilefx.keyboard.locale sets the language of the keys,
 * also in the form of LANG (de_CH), or several languages that the globe cycles through.
 *
 * <p>On an iOS tablet the pads are a popover at the field, which overlaps nothing. A tap outside shrinks it away, and
 * the field keeps the focus. Another tap on the field then shows the docked keys on their numbers page until the focus
 * leaves. After Escape it shows the pad again.
 *
 * <p>Escape and a tap next to the field hide the keys, also for a text area. Escape does so before it goes back. A tap
 * on the edit menu, the handles, or a button keeps the keys.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class DesktopKeyboardTest {

    @Test
    public void aTapShowsTheKeyboardAndKeysEditTheField() throws Exception {
        var field = ControlTextTest.fx(() -> new TextField("Ad"));
        var other = ControlTextTest.fx(TextField::new);
        var actions = new ArrayList<String>();
        InputTraits.setReturnKey(field, ReturnKey.DONE);
        field.setOnAction(event -> actions.add(field.getText()));
        start(field, other);
        try {
            ControlTextTest.run(field::requestFocus);
            waitForRunLater();
            assertEquals(List.of(), view.shown, "the focus alone");
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));

            tap(field);
            assertEquals(List.of(KeyboardType.TEXT), view.shown, "a tap on it");
            assertTrue(overlap() > 0);
            assertSame(field, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));

            ControlTextTest.run(() -> field.positionCaret(2));
            waitForRunLater();
            ControlTextTest.run(() -> {
                DesktopKeyboard.type("x");
                DesktopKeyboard.delete();
                DesktopKeyboard.type("a");
            });
            waitForRunLater();
            assertEquals("Ada", ControlTextTest.fx(field::getText));
            assertEquals(3, ControlTextTest.fx(field::getCaretPosition));

            ControlTextTest.run(DesktopKeyboard::enter);
            waitForRunLater();
            assertEquals(List.of("Ada"), actions, "the field's action");
            assertEquals(1, view.hides, "Done");
            assertEquals(0, overlap());
            assertSame(field, ControlTextTest.fx(() -> field.getScene().getFocusOwner()), "keeps the focus");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
        } finally {
            stop(field);
        }
    }

    @Test
    public void nextMovesOnWithTheKeyboardUp() throws Exception {
        var name = ControlTextTest.fx(TextField::new);
        var email = ControlTextTest.fx(TextField::new);
        InputTraits.setReturnKey(name, ReturnKey.NEXT);
        InputTraits.setKeyboardType(email, KeyboardType.EMAIL);
        var posted = new ArrayList<KeyboardOverlap>();
        ChangeListener<KeyboardOverlap> post = (property, old, now) -> posted.add(now);
        start(name, email);
        try {
            tap(name);
            ControlTextTest.run(() -> MobileFx.keyboard.addListener(post));
            ControlTextTest.run(DesktopKeyboard::enter);
            waitForRunLater();
            assertSame(email, ControlTextTest.fx(() -> email.getScene().getFocusOwner()));
            assertSame(email, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            assertEquals(List.of(KeyboardType.TEXT, KeyboardType.EMAIL), view.shown);
            assertEquals(0, view.hides);
            assertTrue(posted.stream().allMatch(keyboard -> keyboard.overlap() > 0), "stays up");
            assertTrue(overlap() > 0);
        } finally {
            ControlTextTest.run(() -> MobileFx.keyboard.removeListener(post));
            stop(name);
        }
    }

    // a hardware Enter hides the keys and clears the keyboard owner, like the return key does
    @Test
    public void hardwareEnterHidesTheKeys() throws Exception {
        var field = ControlTextTest.fx(TextField::new);
        start(field);
        try {
            tap(field);
            assertTrue(overlap() > 0);
            ControlTextTest.run(() -> Event.fireEvent(field, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false)));
            waitForRunLater();
            assertEquals(1, view.hides);
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
        } finally {
            stop(field);
        }
    }

    // as Android's and iOS's editors send it
    @Test
    public void deleteAtTheStartPressesBackSpace() throws Exception {
        var field = ControlTextTest.fx(() -> new TextField("Ada"));
        var pressed = new ArrayList<KeyCode>();
        field.addEventFilter(KeyEvent.KEY_PRESSED, event -> pressed.add(event.getCode()));
        start(field);
        try {
            tap(field);
            ControlTextTest.run(() -> field.positionCaret(0));
            waitForRunLater();
            ControlTextTest.run(DesktopKeyboard::delete);
            waitForRunLater();
            assertEquals(List.of(KeyCode.BACK_SPACE), pressed);
            assertEquals("Ada", ControlTextTest.fx(field::getText));
        } finally {
            stop(field);
        }
    }

    @Test
    public void hideKeyboardPutsItDown() throws Exception {
        var field = ControlTextTest.fx(TextField::new);
        start(field);
        try {
            tap(field);
            assertTrue(overlap() > 0);
            ControlTextTest.run(() -> HostBridge.hideKeyboard(field));
            waitForRunLater();
            assertEquals(1, view.hides);
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            tap(field);
            assertEquals(List.of(KeyboardType.TEXT, KeyboardType.TEXT), view.shown, "a tap brings it back");
        } finally {
            stop(field);
        }
    }

    // only the jvmKeyboard of the test is told, so there are no keys and no overlap
    @Test
    public void withoutTheFlagTheDesktopHasNone() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var field = ControlTextTest.fx(TextField::new);
        ControlTextTest.run(() -> {
            MobileFx.keyboard.set(KeyboardOverlap.HIDDEN);
            DesktopKeyboard.view = view;
            var scene = new Scene(new VBox(field), 300, 400);
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
        });
        try {
            tap(field);
            assertEquals(TextInput.toCode(KeyboardType.TEXT), keyboards.getLast());
            assertEquals(List.of(), view.shown);
            assertEquals(0, overlap());
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                DesktopKeyboard.view = NO_VIEW;
                TextInputTest.hide(field);
            });
        }
    }

    @Test
    public void theRootsKeysTypeIntoTheField() throws Exception {
        var field = ControlTextTest.fx(() -> new TextField());
        InputTraits.setCapitalization(field, Capitalization.SENTENCES);
        var root = startInRoot(field);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            assertEquals(KeyboardType.TEXT, ControlTextTest.fx(keyboard::getKeyboardType));
            assertTrue(ControlTextTest.fx(keyboard::isShifted), "a sentence starts shifted");

            tap(key(keyboard, "h"));
            tap(key(keyboard, "i"));
            assertEquals("Hi", ControlTextTest.fx(field::getText));
            assertSame(field, ControlTextTest.fx(() -> field.getScene().getFocusOwner()), "keeps the focus");
            assertSame(field, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "keeps the keyboard");
        } finally {
            stop(field);
        }
    }

    @Test
    public void kioskTurnsItOnUnlessSetToFalse() {
        assertFalse(DesktopKeyboard.isEnabled(), "off by default");
        System.setProperty("mobilefx.kiosk", "true");
        try {
            assertTrue(DesktopKeyboard.isEnabled());
            System.setProperty(DesktopKeyboard.ENABLE_PROPERTY, "false");
            assertFalse(DesktopKeyboard.isEnabled());
        } finally {
            System.clearProperty("mobilefx.kiosk");
            System.clearProperty(DesktopKeyboard.ENABLE_PROPERTY);
        }
    }

    // the form of the tag in LANG
    @Test
    public void readsTheFlagsLocaleWithAnUnderscore() {
        System.setProperty(DesktopKeyboard.LOCALE_PROPERTY, "de_CH");
        try {
            assertEquals(List.of(Locale.forLanguageTag("de-CH")), DesktopKeyboard.getLocales());
        } finally {
            System.clearProperty(DesktopKeyboard.LOCALE_PROPERTY);
        }
    }

    // in their order, none without the flag
    @Test
    public void readsTheFlagsListOfLocales() {
        assertEquals(List.of(), DesktopKeyboard.getLocales());
        System.setProperty(DesktopKeyboard.LOCALE_PROPERTY, "de-CH, fr_CH,en");
        try {
            assertEquals(List.of(Locale.forLanguageTag("de-CH"), Locale.forLanguageTag("fr-CH"), Locale.ENGLISH),
                    DesktopKeyboard.getLocales());
        } finally {
            System.clearProperty(DesktopKeyboard.LOCALE_PROPERTY);
        }
    }

    // starts with the first locale, and the globe switches to the next one
    @Test
    public void theGlobeCyclesTheFlagsLocales() throws Exception {
        System.setProperty(DesktopKeyboard.LOCALE_PROPERTY, "de,en");
        var field = ControlTextTest.fx(() -> new TextField());
        try {
            var root = startInRoot(field);
            try {
                tap(field);
                FxTestToolkit.waitFor(() -> overlap() > 0);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                assertEquals(Locale.GERMAN, ControlTextTest.fx(keyboard::getLocale));
                assertEquals(List.of(Locale.GERMAN, Locale.ENGLISH),
                        ControlTextTest.fx(() -> List.copyOf(keyboard.getLocales())));
                tap(key(keyboard, "globe"));
                assertEquals(Locale.ENGLISH, ControlTextTest.fx(keyboard::getLocale));
            } finally {
                stop(field);
            }
        } finally {
            System.clearProperty(DesktopKeyboard.LOCALE_PROPERTY);
        }
    }

    // the language of the flag wins over the one of the app, e.g. in a kiosk
    @Test
    public void theKeysTakeTheLocaleOfTheFlag() throws Exception {
        System.setProperty(DesktopKeyboard.LOCALE_PROPERTY, "de-CH");
        var field = ControlTextTest.fx(() -> new TextField());
        try {
            var root = startInRoot(field);
            try {
                tap(field);
                FxTestToolkit.waitFor(() -> overlap() > 0);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                assertEquals(Locale.forLanguageTag("de-CH"), ControlTextTest.fx(keyboard::getLocale));
                tap(key(keyboard, "ü"));
                assertEquals("ü", ControlTextTest.fx(field::getText).toLowerCase());
            } finally {
                stop(field);
            }
        } finally {
            System.clearProperty(DesktopKeyboard.LOCALE_PROPERTY);
        }
    }

    // the platform of the theme decides, not the desktop: sentences on iOS, none on Android
    @Test
    public void textCapitalizesAsTheThemesPhone() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                ControlTextTest.run(() -> MobileTheme.setPlatform(platform));
                var field = ControlTextTest.fx(() -> new TextField());
                var root = startInRoot(field);
                try {
                    tap(field);
                    FxTestToolkit.waitFor(() -> overlap() > 0);
                    var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                    assertEquals(platform.isIos(), ControlTextTest.fx(keyboard::isShifted), platform.toString());
                } finally {
                    stop(field);
                }
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    // a shift from the capitalization goes off again after a delete, but a shift that the user set stays after a tap on
    // the field
    @Test
    public void theAutomaticShiftFollowsTheTextAndTheUsersStays() throws Exception {
        var field = ControlTextTest.fx(() -> new TextField("Hello."));
        InputTraits.setCapitalization(field, Capitalization.SENTENCES);
        var root = startInRoot(field);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            ControlTextTest.run(field::end);
            waitForRunLater();
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            ControlTextTest.run(() -> keyboard.getOnType().accept(" "));
            assertTrue(ControlTextTest.fx(keyboard::isShifted), "a sentence starts");
            ControlTextTest.run(() -> keyboard.getOnDelete().run());
            assertEquals("Hello.", ControlTextTest.fx(field::getText));
            assertFalse(ControlTextTest.fx(keyboard::isShifted), "and is gone again");

            tap(key(keyboard, "shift"));
            assertTrue(ControlTextTest.fx(keyboard::isShifted));
            tap(field);
            assertTrue(ControlTextTest.fx(keyboard::isShifted), "the user's");
        } finally {
            stop(field);
        }
    }

    // An edit by the app also updates the shift, e.g. if a chat clears the field after sending. Gboard and iOS start
    // the next message shifted as well
    @Test
    public void theAppsEditMovesTheAutomaticShift() throws Exception {
        var field = ControlTextTest.fx(() -> new TextArea("Hall"));
        InputTraits.setCapitalization(field, Capitalization.SENTENCES);
        var root = startInRoot(field);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            ControlTextTest.run(field::end);
            waitForRunLater();
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            assertFalse(ControlTextTest.fx(keyboard::isShifted), "in a word");
            ControlTextTest.run(field::clear);
            waitForRunLater();
            assertTrue(ControlTextTest.fx(keyboard::isShifted), "a new sentence");
        } finally {
            stop(field);
        }
    }

    // A single shift stays with its field on both platforms, but only iOS takes a caps lock along to the next field
    // (iPhone and S20). The next field starts a sentence, so its shift is on, but not locked on Android
    @Test
    public void onlyIosTakesTheCapsLockToANewField() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                ControlTextTest.run(() -> MobileTheme.setPlatform(platform));
                var name = ControlTextTest.fx(TextField::new);
                var note = ControlTextTest.fx(TextField::new);
                InputTraits.setCapitalization(name, Capitalization.NONE);
                InputTraits.setCapitalization(note, Capitalization.SENTENCES);
                var root = startInRoot(name, note);
                try {
                    tap(name);
                    FxTestToolkit.waitFor(() -> overlap() > 0);
                    var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                    tap(key(keyboard, "shift"));
                    tap(key(keyboard, "shift-on"), 2);
                    assertTrue(isCapsLocked(keyboard), platform + " locked");

                    tap(note);
                    assertTrue(ControlTextTest.fx(keyboard::isShifted), platform + " a sentence starts");
                    assertEquals(platform.isIos(), isCapsLocked(keyboard), platform + " locked in the next");
                } finally {
                    stop(name);
                }
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    private static boolean isCapsLocked(OnScreenKeyboard keyboard) throws Exception {
        return !ControlTextTest.fx(() -> keyboard.lookupAll(".key .symbol.caps-lock").isEmpty());
    }

    // the S20 in landscape: Gboard's 726 dp between the 26 dp cutout and the 48 dp navigation bar, g 68 dp wide
    @Test
    public void gboardSpansTheSafeAreaAcross() throws Exception {
        var previous = MobileTheme.getPlatform();
        ControlTextTest.run(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(0, 48, 0, 26)));
        });
        var field = ControlTextTest.fx(() -> new TextField());
        var root = startInRoot(800, 360, field);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            var keys = ControlTextTest.fx(() -> Nodes.getSceneBounds(keyboard));
            assertEquals(26, keys.getMinX());
            assertEquals(726, keys.getWidth());
            assertEquals(68, ControlTextTest.fx(() -> key(keyboard, "g").getLayoutBounds().getWidth()), 0.5);
        } finally {
            stop(field);
            ControlTextTest.run(() -> {
                SystemServices.setSystemSafeArea(null);
                MobileTheme.setPlatform(previous);
            });
        }
    }

    // A held delete on the root empties the field and goes on at the start. There each repeat is a back space that the
    // field ignores, like the delete of the native editors
    @Test
    public void theHeldDeleteGoesOnAtTheStart() throws Exception {
        var field = ControlTextTest.fx(() -> new TextField("Ada"));
        var pressed = new ArrayList<KeyCode>();
        field.addEventFilter(KeyEvent.KEY_PRESSED, event -> pressed.add(event.getCode()));
        var root = startInRoot(field);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            ControlTextTest.run(field::end);
            waitForRunLater();
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            var delete = key(keyboard, "delete");
            ControlTextTest.run(() -> {
                ControlClock.setMode(ControlClock.Mode.MANUAL);
                var at = delete.localToScene(delete.getLayoutBounds().getCenterX(), delete.getLayoutBounds().getCenterY());
                Event.fireEvent(delete, new MouseEvent(MouseEvent.MOUSE_PRESSED, at.getX(), at.getY(), at.getX(), at.getY(),
                        MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, true, null));
                ControlClock.advance(2_000_000_000L);
            });
            assertEquals("", ControlTextTest.fx(field::getText));
            assertTrue(pressed.size() > 1 && pressed.stream().allMatch(code -> code == KeyCode.BACK_SPACE), "" + pressed);
        } finally {
            ControlTextTest.run(() -> ControlClock.setMode(ControlClock.Mode.SYSTEM));
            stop(field);
        }
    }

    // a new line starts a sentence
    @Test
    public void aLineBreakStartsASentence() {
        assertTrue(OnScreenKeyboardView.startsUpperCase(Capitalization.SENTENCES, "Hi\n"));
        assertFalse(OnScreenKeyboardView.startsUpperCase(Capitalization.SENTENCES, "Hi "));
    }

    @Test
    public void theKeysGoOnceTheOverlapIsBackAtZero() throws Exception {
        var field = ControlTextTest.fx(TextField::new);
        InputTraits.setReturnKey(field, ReturnKey.DONE);
        var root = startInRoot(field);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            tap(key(keyboard, "done"));
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")));
        } finally {
            stop(field);
        }
    }

    // the default accessory above the number pad adds 48 to the height, and its Done hides the keys like in
    // mobilefx_host.m
    @Test
    public void iosAccessoryDoneHidesTheKeys() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            ControlTextTest.run(() -> MobileTheme.setPlatform(MobileOs.IOS));
            var field = ControlTextTest.fx(TextField::new);
            InputTraits.setKeyboardType(field, KeyboardType.NUMBER);
            var root = startInRoot(field);
            try {
                tap(field);
                FxTestToolkit.waitFor(() -> overlap() > 0);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                assertTrue(ControlTextTest.fx(keyboard::isDoneBarShowing));
                assertEquals(302 + 48, ControlTextTest.fx(() -> keyboard.prefHeight(300)), 0.5);
                assertEquals(302 + 48, overlap(), 0.5);

                tap(ControlTextTest.fx(() -> keyboard.lookup(".accessory-done")));
                assertEquals(0, overlap());
                assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")));
            } finally {
                stop(field);
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    @Test
    public void theKeysTopFollowsTheRootsOverlap() throws Exception {
        var field = ControlTextTest.fx(TextField::new);
        var root = startInRoot(field);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            for (double overlap : new double[]{120, 40}) {
                ControlTextTest.run(() -> root.setKeyboardOverlap(overlap, Duration.ZERO, Interpolator.LINEAR));
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(() -> keyboard.localToScene(0, 0).getY()) == 400 - overlap);
            }
            assertEquals(ControlTextTest.fx(() -> keyboard.prefHeight(300)), ControlTextTest.fx(keyboard::getHeight));
        } finally {
            stop(field);
        }
    }

    // a field in a nested root, like the sample sign-in on the Dialogs page, gets its keys on the root of the app
    @Test
    public void aNestedRootsFieldGetsTheKeysOfTheOutermostRoot() throws Exception {
        var field = ControlTextTest.fx(TextField::new);
        var inner = ControlTextTest.fx(() -> new MobileRoot(new VBox(field)));
        var root = startInRoot(inner);
        try {
            tap(field);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            assertSame(root, ControlTextTest.fx(() -> MobileRoot.of(keyboard.getParent())));
            FxTestToolkit.waitFor(() -> ControlTextTest.fx(() -> keyboard.localToScene(0, 0).getY()) == 400 - overlap());
        } finally {
            stop(field);
        }
    }

    // from a docked keyboard to the pad, and away with a tap outside it. The pad never lifts the root
    @Test
    public void iosTabletPadsAreAPopoverAtTheField() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            ControlTextTest.run(() -> MobileTheme.setPlatform(MobileOs.IOS));
            var name = ControlTextTest.fx(TextField::new);
            var number = ControlTextTest.fx(TextField::new);
            InputTraits.setKeyboardType(number, KeyboardType.NUMBER);
            var root = startInRoot(1210, 834, name, number);
            var posted = new ArrayList<KeyboardOverlap>();
            ChangeListener<KeyboardOverlap> post = (property, old, now) -> posted.add(now);
            try {
                tap(name);
                FxTestToolkit.waitFor(() -> overlap() > 0);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                assertFalse(ControlTextTest.fx(keyboard::isPopoverShowing), "the text keyboard docks");

                tap(number);
                FxTestToolkit.waitFor(() -> overlap() == 0);
                assertTrue(ControlTextTest.fx(keyboard::isPopoverShowing));
                assertSame(number, ControlTextTest.fx(() -> number.getScene().getFocusOwner()), "keeps the focus");
                assertEquals(0, ControlTextTest.fx(root::getKeyboardOverlap));
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(keyboard::getHeight) == 834);
                var field = ControlTextTest.fx(() -> Nodes.getSceneBounds(number));
                var card = ControlTextTest.fx(() -> keyboard.lookup(".panel").localToScene(keyboard.lookup(".panel").getLayoutBounds()));
                double arrow = ControlTextTest.fx(() -> keyboard.lookup(".arrow").getLayoutBounds().getHeight());
                assertEquals(field.getMaxY() - 6.5 + arrow, card.getMinY(), 1, "below the field, the arrow at its caret");
                assertEquals(10, card.getMinX(), 1, "at the margin");
                assertEquals(267.5, card.getWidth(), 1);

                ControlTextTest.run(() -> MobileFx.keyboard.addListener(post));
                tap(key(keyboard, "7"));
                assertEquals("7", ControlTextTest.fx(number::getText));
                tap(ControlTextTest.fx(() -> keyboard.lookup(".scrim")));
                assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")), "gone");
                assertSame(number, ControlTextTest.fx(() -> number.getScene().getFocusOwner()), "keeps the focus, as UIKit");
                assertEquals(List.of(), posted, "no overlap");

                tap(number);
                FxTestToolkit.waitFor(() -> overlap() > 0);
                assertFalse(ControlTextTest.fx(keyboard::isPopoverShowing), "docked for the same field");
                assertTrue(ControlTextTest.fx(() -> keyboard.lookup(".key") != null
                        && keyboard.lookupAll(".glyph").stream().anyMatch(glyph -> "1".equals(((javafx.scene.text.Text) glyph).getText()))),
                        "on the numbers page");
                tap(name);
                FxTestToolkit.waitFor(() -> overlap() > 0);
                tap(number);
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(keyboard::isPopoverShowing));
                assertNotNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")), "back after the focus left");
            } finally {
                ControlTextTest.run(() -> MobileFx.keyboard.removeListener(post));
                stop(name);
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    // only a tap outside the pad keeps it away for the same field, not Escape
    @Test
    public void iosTabletPadComesBackAfterEscape() throws Exception {
        ControlTextTest.startToolkit();
        var previous = MobileTheme.getPlatform();
        try {
            ControlTextTest.run(() -> MobileTheme.setPlatform(MobileOs.IOS));
            var number = ControlTextTest.fx(TextField::new);
            InputTraits.setKeyboardType(number, KeyboardType.NUMBER);
            var root = startInRoot(1210, 834, number);
            try {
                tap(number);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(keyboard::isPopoverShowing));

                assertTrue(ControlTextTest.fx(DesktopKeyboard::back));
                waitForRunLater();
                assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")), "gone");
                assertSame(number, ControlTextTest.fx(() -> number.getScene().getFocusOwner()), "keeps the focus");

                tap(number);
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(keyboard::isPopoverShowing));
                assertNotNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")), "back for the same field");
            } finally {
                stop(number);
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    // with animations the pad shrinks into the tip of its arrow before it leaves the root
    @Test
    public void iosTabletPadShrinksAwayBeforeItGoes() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            ControlTextTest.run(() -> MobileTheme.setPlatform(MobileOs.IOS));
            var number = ControlTextTest.fx(TextField::new);
            InputTraits.setKeyboardType(number, KeyboardType.NUMBER);
            var root = startInRoot(1210, 834, number);
            try {
                ControlTextTest.run(() -> root.getScene().getPreferences().setReducedMotion(false));
                tap(number);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(keyboard::isPopoverShowing));

                tap(ControlTextTest.fx(() -> keyboard.lookup(".scrim")));
                assertNotNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")), "while it shrinks");
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")) == null);
                assertFalse(ControlTextTest.fx(keyboard::isPopoverShowing));
            } finally {
                stop(number);
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    // Like with back on Android, the app only sees Escape once the keys are hidden. The text area keeps the focus
    @Test
    public void escapeHidesTheKeysBeforeTheSheet() throws Exception {
        var page = ControlTextTest.fx(StackPane::new);
        var area = ControlTextTest.fx(TextArea::new);
        var sheet = ControlTextTest.fx(() -> new BottomSheet().add(area));
        var root = startInRoot(page);
        try {
            ControlTextTest.run(() -> {
                HostApplicationTest.escapeGoesBack(started -> {
                }, (Stage) root.getScene().getWindow(), root);
                sheet.show(page);
            });
            tap(area);
            FxTestToolkit.waitFor(() -> overlap() > 0);

            ControlTextTest.run(() -> HostApplicationTest.press(area, KeyCode.ESCAPE));
            waitForRunLater();
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")));
            assertTrue(ControlTextTest.fx(sheet::isShowing), "not the sheet in the same press");
            assertSame(area, ControlTextTest.fx(() -> root.getScene().getFocusOwner()), "keeps the focus");

            ControlTextTest.run(() -> HostApplicationTest.press(area, KeyCode.ESCAPE));
            waitForRunLater();
            assertFalse(ControlTextTest.fx(sheet::isShowing), "with the keys down");
        } finally {
            HostApplication.app = null;
            stop(page);
        }
    }

    // A tap without movement next to a text area hides the keys, since Return types a new line there. A tap on a key
    // does not
    @Test
    public void aTapOutsideATextAreaHidesTheKeys() throws Exception {
        var label = ControlTextTest.fx(() -> new Label("Notes"));
        var area = ControlTextTest.fx(TextArea::new);
        var root = startInRoot(label, area);
        try {
            tap(area);
            FxTestToolkit.waitFor(() -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            tap(key(keyboard, "a"));
            assertEquals("a", ControlTextTest.fx(area::getText).toLowerCase(Locale.ROOT));
            assertTrue(overlap() > 0, "a key");

            tap(label);
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")));
            assertSame(area, ControlTextTest.fx(() -> root.getScene().getFocusOwner()), "keeps the focus");
        } finally {
            stop(area);
        }
    }

    // A button or an icon button next to the field keeps the keys and the focus on both phones, e.g. the send button of
    // a chat, which changes its icon before the click. A tap on the background hides the keys
    @Test
    public void aTapOnAButtonKeepsTheKeys() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                ControlTextTest.run(() -> MobileTheme.setPlatform(platform));
                var label = ControlTextTest.fx(() -> new Label("Chat"));
                var field = ControlTextTest.fx(() -> new TextArea("Hall"));
                var button = ControlTextTest.fx(() -> new Button("Send"));
                var send = ControlTextTest.fx(() -> new IconButton(Icons.SEND, () -> {
                }));
                ControlTextTest.run(() -> send.setOnAction(event -> { field.clear(); send.setIcon(send.getIcon() == Icons.SEND ? Icons.ADD : Icons.SEND); }));
                var root = startInRoot(send, label, field, button);
                try {
                    // the stylesheet of the theme, where buttons take no focus
                    ControlTextTest.run(() -> {
                        root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                        root.applyCss();
                    });
                    tap(field);
                    FxTestToolkit.waitFor(() -> overlap() > 0);
                    tap(button);
                    assertTrue(overlap() > 0, platform + " button");
                    assertSame(field, ControlTextTest.fx(() -> root.getScene().getFocusOwner()), platform + " keeps the focus");
                    // through the scene, because the click goes to the scene once the old icon is gone
                    ControlTextTest.run(() -> FakeTouch.tap(send));
                    waitForRunLater();
                    assertTrue(overlap() > 0, platform + " icon button");
                    assertSame(field, ControlTextTest.fx(() -> root.getScene().getFocusOwner()), platform + " keeps the focus");

                    tap(label);
                    assertEquals(0, overlap(), platform + " background");
                } finally {
                    stop(field);
                }
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    // the edit menu and the handles of the field are on the layers of the root, and a tap on them does not count as
    // next to the field
    @Test
    public void aTapOnTheEditMenuOrAHandleKeepsTheKeys() throws Exception {
        ControlTextTest.startToolkit();
        var previous = MobileTheme.getPlatform();
        try {
            ControlTextTest.run(() -> MobileTheme.setPlatform(MobileOs.IOS));
            var field = ControlTextTest.fx(() -> {
                var text = new TextField("Ada Lovelace");
                text.setSkin(new CaretTextFieldSkin(text));
                return text;
            });
            var root = startInRoot(field);
            try {
                tap(field);
                FxTestToolkit.waitFor(() -> overlap() > 0);
                ControlTextTest.run(() -> Event.fireEvent(field, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                        0, 0, 0, 0, true, null)));
                waitForRunLater();
                String label = ResourceBundle.getBundle("us.hebi.mobilefx.controls.Messages").getString("edit.select-all.ios");
                var selectAll = ControlTextTest.fx(() -> root.lookupAll(".text-menu .item").stream()
                        .filter(item -> item instanceof Labeled labeled && label.equals(labeled.getText()))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("no Select All")));
                tap(selectAll);
                assertEquals("Ada Lovelace", ControlTextTest.fx(field::getSelectedText));
                assertTrue(overlap() > 0, "an item");

                // First a tap on the bar of the selection menu between the items, because the items that hide the menu
                // are gone on the release. Then a tap on a handle
                FxTestToolkit.waitFor(() -> ControlTextTest.fx(() -> root.lookup(".text-menu")) != null);
                tap(ControlTextTest.fx(() -> root.lookup(".text-menu")));
                assertTrue(overlap() > 0, "the menu");
                var handle = ControlTextTest.fx(() -> root.lookupAll(".text-handle.end").stream()
                        .filter(Node::isVisible)
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("no handle")));
                tap(ControlTextTest.fx(() -> handle.lookup(".knob")));
                assertTrue(overlap() > 0, "a handle");
                assertNotNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")));
            } finally {
                stop(field);
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    // A double tap on a word in a scroller keeps the keys. On iOS the handles may cover the word before the second
    // release, and the click then goes to the root
    @Test
    public void aDoubleTapOnAWordKeepsTheKeys() throws Exception {
        ControlTextTest.startToolkit();
        var previous = MobileTheme.getPlatform();
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                ControlTextTest.run(() -> MobileTheme.setPlatform(platform));
                var field = ControlTextTest.fx(() -> {
                    var text = new TextField("Ada Lovelace");
                    text.setSkin(new CaretTextFieldSkin(text));
                    return text;
                });
                var root = startInRoot(ControlTextTest.fx(() -> new ScrollPane(new VBox(field))));
                try {
                    ControlTextTest.run(() -> {
                        root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                        root.applyCss();
                    });
                    ControlTextTest.run(() -> TextInput.showKeyboard(field));
                    waitForRunLater();
                    FxTestToolkit.waitFor(() -> overlap() > 0);
                    // a frame between each press and its release, as under a finger
                    ControlTextTest.run(() -> {
                        var scene = root.getScene();
                        FxTestToolkit.runLayoutPulse(scene);
                        // on the v
                        var v = ((Bounds[]) field.queryAccessibleAttribute(AccessibleAttribute.BOUNDS_FOR_RANGE, 6, 6))[0];
                        var at = field.localToScene(field.screenToLocal(v.getCenterX(), v.getCenterY()));
                        for (int i = 0; i < 2; i++) {
                            FakeTouch.press(scene, at.getX(), at.getY());
                            FxTestToolkit.runLayoutPulse(scene);
                            FakeTouch.release(scene, at.getX(), at.getY());
                        }
                        FxTestToolkit.runLayoutPulse(scene);
                    });
                    waitForRunLater();
                    assertEquals("Lovelace", ControlTextTest.fx(field::getSelectedText), platform.toString());
                    assertTrue(overlap() > 0, platform + " keys");
                    assertSame(field, ControlTextTest.fx(() -> root.getScene().getFocusOwner()), platform + " keeps the focus");
                    assertEquals(2, ControlTextTest.fx(() -> root.lookupAll(".text-handle").stream().filter(Node::isVisible).count()),
                            platform + " handles");
                } finally {
                    stop(field);
                }
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    private void start(Node... fields) throws Exception {
        ControlTextTest.startToolkit();
        System.setProperty(DesktopKeyboard.ENABLE_PROPERTY, "true");
        ControlTextTest.run(() -> {
            MobileFx.keyboard.set(KeyboardOverlap.HIDDEN);
            DesktopKeyboard.view = view;
            var scene = new Scene(new VBox(fields), 300, 400);
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
    }

    // a MobileRoot that follows the posted keyboard overlap like in HostApplication, without animation
    private MobileRoot startInRoot(Node... fields) throws Exception {
        return startInRoot(300, 400, fields);
    }

    private MobileRoot startInRoot(double width, double height, Node... fields) throws Exception {
        ControlTextTest.startToolkit();
        System.setProperty(DesktopKeyboard.ENABLE_PROPERTY, "true");
        return ControlTextTest.fx(() -> {
            MobileFx.keyboard.set(KeyboardOverlap.HIDDEN);
            var root = new MobileRoot(new VBox(fields));
            forward = (property, old, keyboard) -> root.setKeyboardOverlap(keyboard.overlap(), keyboard.duration(), keyboard.curve());
            MobileFx.keyboard.addListener(forward);
            var scene = new Scene(root, width, height);
            scene.getPreferences().setReducedMotion(true);
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return root;
        });
    }

    // the keyboard has to hide with the focus before the flag is cleared
    private void stop(Node field) {
        try {
            // The stock skin restarts the blinking caret whenever it moves, even without the focus. Losing the focus
            // moves the caret to 0, so it goes there first
            ControlTextTest.run(() -> {
                if (field.getScene().getFocusOwner() instanceof TextInputControl owner) {
                    owner.positionCaret(0);
                }
                field.getScene().getRoot().requestFocus();
            });
            waitForRunLater();
            ControlTextTest.run(() -> {
                DesktopKeyboard.view = NO_VIEW;
                MobileFx.keyboard.removeListener(forward);
                field.getScene().getWindow().hide();
            });
        } finally {
            System.clearProperty(DesktopKeyboard.ENABLE_PROPERTY);
        }
    }

    private static double overlap() {
        return ControlTextTest.fx(() -> MobileFx.keyboard.get().overlap());
    }

    // a still tap, as glass sends it
    private static void tap(Node node) {
        tap(node, 1);
    }

    // one tap with the click count, e.g. 2 for the second tap of a double tap
    private static void tap(Node node, int clicks) {
        ControlTextTest.run(() -> {
            var at = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
                Event.fireEvent(node, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(),
                        MouseButton.PRIMARY, clicks,
                        false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, false, false, true, null));
            }
        });
        waitForRunLater();
    }

    // the key with the glyph in either case or the icon
    private static Node key(OnScreenKeyboard keyboard, String label) {
        return ControlTextTest.fx(() -> keyboard.lookupAll(".key").stream()
                .filter(key -> key.lookup(".glyph") instanceof Text glyph && glyph.getText().equalsIgnoreCase(label)
                        || key.lookup(".symbol." + label) != null)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no key " + label)));
    }

    // waits for the runLater of the focus listener and of the traversal
    private static void waitForRunLater() {
        for (int i = 0; i < 3; i++) {
            ControlTextTest.run(() -> {
            });
        }
    }

    private static class View implements KeyboardView {

        @Override
        public void show(KeyboardType keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
            shown.add(keys);
        }

        @Override
        public void hide() {
            hides++;
        }

        @Override
        public void onTextChanged() {
        }

        @Override
        public double getHeight() {
            return 300;
        }

        @Override
        public boolean isPopover() {
            return false;
        }

        @Override
        public boolean isPartOfKeys(Node node) {
            return false;
        }

        final List<KeyboardType> shown = new ArrayList<>();
        int hides;

    }

    private static final KeyboardView NO_VIEW = DesktopKeyboard.view;
    private final View view = new View();
    private ChangeListener<KeyboardOverlap> forward = (property, old, now) -> {
    };

}
