package us.hebi.mobilefx.host;

import javafx.animation.Interpolator;
import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.OnScreenKeyboard;
import us.hebi.mobilefx.host.MobileFx.Keyboard;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * With -Dmobilefx.enableKeyboard the desktop's keyboard comes up for a tap on a field as the phone's does, not for a
 * focus alone, and reports its overlap. Its keys edit the field and fire its action, Next moves on with the keyboard
 * up, Done and hideKeyboard put it down. Over a MobileRoot its keys are an OnScreenKeyboard that types without taking
 * the focus and moves with the root's overlap, on iOS with the accessory's strip over a pad, whose Done puts it down.
 * -Dmobilefx.keyboardLocale gives its keys a language. On an iOS tablet the pads are a popover at the field that
 * overlaps nothing and goes with a tap outside it, which blurs the field. Without the flag the desktop has no keyboard.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class DesktopKeyboardTest {

    @Test
    public void tapAsksAndKeysEdit() throws Exception {
        var field = ControlTextTest.fx(() -> new TextField("Ad"));
        var other = ControlTextTest.fx(TextField::new);
        var actions = new ArrayList<String>();
        InputTraits.setReturnKey(field, ReturnKey.DONE);
        field.setOnAction(event -> actions.add(field.getText()));
        start(field, other);
        try {
            ControlTextTest.run(field::requestFocus);
            settle();
            assertEquals(List.of(), view.shown, "the focus alone");
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));

            tap(field);
            assertEquals(List.of(Keys.TEXT), view.shown, "a tap on it");
            assertTrue(overlap() > 0);
            assertSame(field, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));

            ControlTextTest.run(() -> field.positionCaret(2));
            settle();
            ControlTextTest.run(() -> {
                DesktopKeyboard.type("x");
                DesktopKeyboard.delete();
                DesktopKeyboard.type("a");
            });
            settle();
            assertEquals("Ada", ControlTextTest.fx(field::getText));
            assertEquals(3, ControlTextTest.fx(field::getCaretPosition));

            ControlTextTest.run(DesktopKeyboard::enter);
            settle();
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
        InputTraits.setKeyboard(email, Keys.EMAIL);
        var posted = new ArrayList<Keyboard>();
        ChangeListener<Keyboard> post = (property, old, now) -> posted.add(now);
        start(name, email);
        try {
            tap(name);
            ControlTextTest.run(() -> MobileFx.keyboard.addListener(post));
            ControlTextTest.run(DesktopKeyboard::enter);
            settle();
            assertSame(email, ControlTextTest.fx(() -> email.getScene().getFocusOwner()));
            assertSame(email, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            assertEquals(List.of(Keys.TEXT, Keys.EMAIL), view.shown);
            assertEquals(0, view.hides);
            assertTrue(posted.stream().allMatch(keyboard -> keyboard.overlap() > 0), "stays up");
            assertTrue(overlap() > 0);
        } finally {
            ControlTextTest.run(() -> MobileFx.keyboard.removeListener(post));
            stop(name);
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
            settle();
            ControlTextTest.run(DesktopKeyboard::delete);
            settle();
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
            settle();
            assertEquals(1, view.hides);
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            tap(field);
            assertEquals(List.of(Keys.TEXT, Keys.TEXT), view.shown, "a tap brings it back");
        } finally {
            stop(field);
        }
    }

    // only the test's jvmKeyboard is told, no keys and no overlap
    @Test
    public void withoutTheFlagTheDesktopHasNone() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var field = ControlTextTest.fx(TextField::new);
        ControlTextTest.run(() -> {
            MobileFx.keyboard.set(Keyboard.HIDDEN);
            DesktopKeyboard.view = view;
            var scene = new Scene(new VBox(field), 300, 400);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
        });
        try {
            tap(field);
            assertEquals(TextInput.code(Keys.TEXT), keyboards.getLast());
            assertEquals(List.of(), view.shown);
            assertEquals(0, overlap());
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                DesktopKeyboard.view = NO_VIEW;
                field.getScene().getWindow().hide();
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
            FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            assertEquals(Keys.TEXT, ControlTextTest.fx(keyboard::getKeys));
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

    // a kiosk's language over the app's
    @Test
    public void theKeysTakeTheLocaleOfTheFlag() throws Exception {
        System.setProperty(DesktopKeyboard.LOCALE_PROPERTY, "de-CH");
        var field = ControlTextTest.fx(() -> new TextField());
        try {
            var root = startInRoot(field);
            try {
                tap(field);
                FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() > 0);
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

    // the theme's phone, not the desktop's: sentences on iOS, none on Android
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
                    FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() > 0);
                    var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                    assertEquals(platform == MobileOs.IOS, ControlTextTest.fx(keyboard::isShifted), platform.toString());
                } finally {
                    stop(field);
                }
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    @Test
    public void theKeysGoOnceTheOverlapIsBackAtZero() throws Exception {
        var field = ControlTextTest.fx(TextField::new);
        InputTraits.setReturnKey(field, ReturnKey.DONE);
        var root = startInRoot(field);
        try {
            tap(field);
            FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            tap(key(keyboard, "done"));
            assertEquals(0, overlap());
            assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")));
        } finally {
            stop(field);
        }
    }

    // the node's default accessory over the number pad, 48 higher, its Done as mobilefx_host.m's puts the keys down
    @Test
    public void iosAccessoryDoneHidesTheKeys() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            ControlTextTest.run(() -> MobileTheme.setPlatform(MobileOs.IOS));
            var field = ControlTextTest.fx(TextField::new);
            InputTraits.setKeyboard(field, Keys.NUMBER);
            var root = startInRoot(field);
            try {
                tap(field);
                FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() > 0);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                assertTrue(ControlTextTest.fx(keyboard::isAccessory));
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
            FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() > 0);
            var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
            for (double overlap : new double[]{120, 40}) {
                ControlTextTest.run(() -> root.applyKeyboard(overlap, Duration.ZERO, Interpolator.LINEAR));
                FxTester.waitFor(5, TimeUnit.SECONDS, () -> ControlTextTest.fx(() -> keyboard.localToScene(0, 0).getY()) == 400 - overlap);
            }
            assertEquals(ControlTextTest.fx(() -> keyboard.prefHeight(300)), ControlTextTest.fx(keyboard::getHeight));
        } finally {
            stop(field);
        }
    }

    // from a docked keyboard to the pad and away with a tap outside it, the root never lifted for the pad
    @Test
    public void iosTabletPadsAreAPopoverAtTheField() throws Exception {
        var previous = MobileTheme.getPlatform();
        try {
            ControlTextTest.run(() -> MobileTheme.setPlatform(MobileOs.IOS));
            var name = ControlTextTest.fx(TextField::new);
            var number = ControlTextTest.fx(TextField::new);
            InputTraits.setKeyboard(number, Keys.NUMBER);
            var root = startInRoot(1210, 834, name, number);
            var posted = new ArrayList<Keyboard>();
            ChangeListener<Keyboard> post = (property, old, now) -> posted.add(now);
            try {
                tap(name);
                FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() > 0);
                var keyboard = ControlTextTest.fx(() -> (OnScreenKeyboard) root.lookup(".on-screen-keyboard"));
                assertFalse(ControlTextTest.fx(keyboard::isPopover), "the text keyboard docks");

                tap(number);
                FxTester.waitFor(5, TimeUnit.SECONDS, () -> overlap() == 0);
                assertTrue(ControlTextTest.fx(keyboard::isPopover));
                assertSame(number, ControlTextTest.fx(() -> number.getScene().getFocusOwner()), "keeps the focus");
                assertEquals(0, ControlTextTest.fx(root::getKeyboardOverlap));
                FxTester.waitFor(5, TimeUnit.SECONDS, () -> ControlTextTest.fx(keyboard::getHeight) == 834);
                var field = ControlTextTest.fx(() -> number.localToScene(number.getLayoutBounds()));
                var card = ControlTextTest.fx(() -> keyboard.lookup(".panel").localToScene(keyboard.lookup(".panel").getLayoutBounds()));
                double arrow = ControlTextTest.fx(() -> keyboard.lookup(".arrow").getLayoutBounds().getHeight());
                assertEquals(field.getMaxY() - 8.5 + arrow, card.getMinY(), 1, "below the field, the arrow at its caret");
                assertEquals(10, card.getMinX(), 1, "at the margin");
                assertEquals(267, card.getWidth(), 1);

                ControlTextTest.run(() -> MobileFx.keyboard.addListener(post));
                tap(key(keyboard, "7"));
                assertEquals("7", ControlTextTest.fx(number::getText));
                tap(ControlTextTest.fx(() -> keyboard.lookup(".scrim")));
                assertNull(ControlTextTest.fx(() -> root.lookup(".on-screen-keyboard")), "gone");
                assertNotSame(number, ControlTextTest.fx(() -> number.getScene().getFocusOwner()), "blurred as on a hide");
                assertEquals(List.of(), posted, "no overlap");
            } finally {
                ControlTextTest.run(() -> MobileFx.keyboard.removeListener(post));
                stop(name);
            }
        } finally {
            ControlTextTest.run(() -> MobileTheme.setPlatform(previous));
        }
    }

    private void start(Node... fields) throws Exception {
        ControlTextTest.startToolkit();
        System.setProperty(DesktopKeyboard.ENABLE_PROPERTY, "true");
        ControlTextTest.run(() -> {
            MobileFx.keyboard.set(Keyboard.HIDDEN);
            DesktopKeyboard.view = view;
            var scene = new Scene(new VBox(fields), 300, 400);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
    }

    // a MobileRoot that applies the posted keyboard as HostApplication's, without motion
    private MobileRoot startInRoot(Node... fields) throws Exception {
        return startInRoot(300, 400, fields);
    }

    private MobileRoot startInRoot(double width, double height, Node... fields) throws Exception {
        ControlTextTest.startToolkit();
        System.setProperty(DesktopKeyboard.ENABLE_PROPERTY, "true");
        return ControlTextTest.fx(() -> {
            MobileFx.keyboard.set(Keyboard.HIDDEN);
            var root = new MobileRoot(new VBox(fields));
            forward = (property, old, keyboard) -> root.applyKeyboard(keyboard.overlap(), keyboard.duration(), keyboard.curve());
            MobileFx.keyboard.addListener(forward);
            var scene = new Scene(root, width, height);
            scene.getPreferences().setReducedMotion(true);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return root;
        });
    }

    // the keyboard goes with the focus, before the flag
    private void stop(Node field) {
        try {
            ControlTextTest.run(() -> field.getScene().getRoot().requestFocus());
            settle();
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
        ControlTextTest.run(() -> {
            var at = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
                Event.fireEvent(node, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                        false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, false, false, true, null));
            }
        });
        settle();
    }

    // the key with the glyph in either case or the icon
    private static Node key(OnScreenKeyboard keyboard, String label) {
        return ControlTextTest.fx(() -> keyboard.lookupAll(".key").stream()
                .filter(key -> key.lookup(".glyph") instanceof Text glyph && glyph.getText().equalsIgnoreCase(label)
                        || key.lookup(".symbol." + label) != null)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no key " + label)));
    }

    // the focus listener's and the traversal's runLater
    private static void settle() {
        for (int i = 0; i < 3; i++) {
            ControlTextTest.run(() -> {
            });
        }
    }

    private static class View implements KeyboardView {

        @Override
        public void show(Keys keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory) {
            shown.add(keys);
        }

        @Override
        public void hide() {
            hides++;
        }

        @Override
        public double height() {
            return 300;
        }

        @Override
        public boolean popover() {
            return false;
        }

        final List<Keys> shown = new ArrayList<>();
        int hides;

    }

    private static final KeyboardView NO_VIEW = DesktopKeyboard.view;
    private final View view = new View();
    private ChangeListener<Keyboard> forward = (property, old, now) -> {
    };

}
