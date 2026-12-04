package us.hebi.mobilefx.host;

import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.InputMethodHighlight;
import javafx.scene.input.InputMethodTextRun;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.FormField;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.ContentType;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SearchBar;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The keyboard comes up for a still tap on the node or inside it, also a tap that moved the focus to the node, not for
 * the end of a scroll over it or a tap beside it, and not for a focus alone, only for the Next key, showKeyboard and a
 * screen reader's double tap. Android's back ahead of the keyboard ends a selection. iOS's inline prediction is the
 * composed text after the caret, without an underline. iOS's bar with Done is over the pads without a return key unless
 * the node says otherwise. A text area keeps Android's return key for a new line. Next moves the focus on to the next
 * field with the keyboard up, Return on one line and Done put it down and take the caret with it. Text is corrected
 * and, on iOS, capitalized by sentence unless the node says otherwise. The keys of a password, phone number, email, web
 * address and code tell the system what to fill in.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class TextInputTest {

    @Test
    public void stillTapOnTheNodeShows() {
        assertTrue(TextInput.isTapOn(field, field, 0, 0));
        assertTrue(TextInput.isTapOn(field, inside, 0, 0), "a part of its skin");
        assertTrue(TextInput.isTapOn(field, inside, 6, -8), "a finger's jitter");
    }

    @Test
    public void scrollOverTheNodeDoesNot() {
        assertFalse(TextInput.isTapOn(field, field, 0, 40));
        assertFalse(TextInput.isTapOn(field, inside, 0, -11));
        assertFalse(TextInput.isTapOn(field, inside, 8, 8), "the distance, not each axis");
    }

    @Test
    public void tapBesideTheNodeDoesNot() {
        assertFalse(TextInput.isTapOn(field, label, 0, 0));
        assertFalse(TextInput.isTapOn(field, root, 0, 0), "empty space around it");
        assertFalse(TextInput.isTapOn(field, tail -> tail, 0, 0), "not a node, as the scene itself");
    }

    // TextView's selection mode ends at the selection's end, an empty selection stays as it is
    @Test
    public void backEndsTheSelectionAtItsEnd() {
        var text = new Text(4, 9);
        TextInput.endSelection(text);
        assertEquals(9, text.start);
        assertEquals(9, text.end);
        assertEquals(1, text.selects);
        TextInput.endSelection(text);
        assertEquals(1, text.selects, "a caret");
    }

    // What iOS gets for a caret: a line at it, not the node, also at the end of the text where typing puts it
    @Test
    public void caretIsALineAtIt() {
        var text = new Text(0, 0);
        assertCaret(120, TextInput.caret(text, "Ada Lovelace", 12), "at the end");
        assertCaret(30, TextInput.caret(text, "Ada Lovelace", 3), "between two characters");
        assertCaret(0, TextInput.caret(text, "Ada Lovelace", 0), "at the start");
        assertCaret(40, TextInput.caret(text, "Ada\nLovelace", 4), "at the start of a line");
        assertCaret(30, TextInput.caret(text, "Ada\nLovelace", 3), "at the end of a line");
        assertNull(TextInput.caret(text, "Ada\n\nLovelace", 4), "an empty line");
        assertNull(TextInput.caret(text, "", 0), "no text");
    }

    // "hel|p": the keyboard composes "help" with the caret after "hel"
    @Test
    public void predictionIsTheComposedRestAfterTheCaret() {
        assertEquals(14, TextInput.predictedEnd(Keys.TEXT, 13, 13, 10, 14), "hel|p");
        assertEquals(10, TextInput.predictedEnd(Keys.TEXT, 10, 10, 10, 14), "a caret at the start of the word");
        assertEquals(14, TextInput.predictedEnd(Keys.TEXT, 14, 14, 10, 14), "a caret at the end of the word");
        assertEquals(13, TextInput.predictedEnd(Keys.TEXT, 11, 13, 10, 14), "a selection");
        assertEquals(13, TextInput.predictedEnd(Keys.TEXT, 13, 13, -1, -1), "nothing composed");
        for (Keys type : Keys.values()) {
            if (type != Keys.TEXT) {
                assertEquals(13, TextInput.predictedEnd(type, 13, 13, 10, 14), type.name());
            }
        }
    }

    @Test
    public void predictionWithoutAnUnderline() {
        assertEquals(List.of(), ControlText.runs("", 0));
        assertRuns(List.of(new InputMethodTextRun("help", InputMethodHighlight.UNSELECTED_RAW)), ControlText.runs("help", 4));
        assertRuns(List.of(new InputMethodTextRun("hel", InputMethodHighlight.UNSELECTED_RAW), new InputMethodTextRun("p", null)),
                ControlText.runs("help", 3));
    }

    @Test
    public void doneBarOverThePadsWithoutReturnKey() {
        var withBar = EnumSet.of(Keys.NUMBER, Keys.DECIMAL, Keys.PHONE, Keys.ONE_TIME_CODE);
        for (Keys type : Keys.values()) {
            assertEquals(withBar.contains(type), TextInput.hasAccessory(field, type), type.name());
        }
    }

    @Test
    public void nodeSetsTheDoneBar() {
        InputTraits.setKeyboardAccessory(field, true);
        assertTrue(TextInput.hasAccessory(field, Keys.TEXT), "opted in");
        assertFalse(TextInput.hasAccessory(field, Keys.NONE), "no keyboard");
        InputTraits.setKeyboardAccessory(field, false);
        assertFalse(TextInput.hasAccessory(field, Keys.NUMBER), "opted out");
        InputTraits.setKeyboardAccessory(field, null);
        assertTrue(TextInput.hasAccessory(field, Keys.NUMBER), "the default again");
        assertNull(InputTraits.getKeyboardAccessory(field));
    }

    // the TEXT_ defines of mobilefx_host.m and FxTextInput's constants, which were the keys' order
    @Test
    public void keysByTheHostsNumbers() {
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), EnumSet.allOf(Keys.class).stream().map(TextInput::code).toList());
        assertEquals(3, TextInput.code(Keys.NUMBER));
        assertEquals(10, TextInput.code(Keys.ONE_TIME_CODE));
    }

    // the RETURN_ defines of mobilefx_host.m and FxTextInput's constants
    @Test
    public void returnKeysByTheHostsNumbers() {
        assertEquals(List.of(0, 1, 2, 3, 4, 5), EnumSet.allOf(ReturnKey.class).stream().map(TextInput::code).toList());
    }

    @Test
    public void nodeSetsTheReturnKey() {
        assertEquals(ReturnKey.DEFAULT, TextInput.returnKeyOf(field));
        assertEquals(ReturnKey.DEFAULT, TextInput.returnKeyOf(null), "no node");
        InputTraits.setReturnKey(field, ReturnKey.NEXT);
        assertEquals(ReturnKey.NEXT, TextInput.returnKeyOf(field));
        field.setAccessibleRole(AccessibleRole.TEXT_AREA);
        assertEquals(ReturnKey.NEXT, TextInput.returnKeyOf(field), "a text area's, as Compose's imeAction without singleLine");
        field.setAccessibleRole(AccessibleRole.TEXT_FIELD);
        InputTraits.setReturnKey(field, null);
        assertEquals(ReturnKey.DEFAULT, TextInput.returnKeyOf(field), "the default again");
    }

    @Test
    public void searchBarHasTheSearchKey() throws Exception {
        ControlTextTest.startToolkit();
        assertEquals(ReturnKey.SEARCH, ControlTextTest.fx(() -> TextInput.returnKeyOf(new SearchBar().getEditor())));
    }

    // Next after the field's action, with the keyboard of each field and none in between, Done keeps the focus
    @Test
    public void nextMovesOnWithTheKeyboardUp() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var actions = new ArrayList<String>();
        var name = ControlTextTest.fx(TextField::new);
        var email = ControlTextTest.fx(TextField::new);
        var password = ControlTextTest.fx(PasswordField::new);
        var notes = ControlTextTest.fx(TextArea::new);
        InputTraits.setReturnKey(name, ReturnKey.NEXT);
        InputTraits.setKeyboard(email, Keys.EMAIL);
        InputTraits.setReturnKey(email, ReturnKey.NEXT);
        InputTraits.setReturnKey(password, ReturnKey.DONE);
        name.setOnAction(event -> actions.add("name"));
        email.setOnAction(event -> actions.add("email"));
        password.setOnAction(event -> actions.add("password"));
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(name, email, password, notes), 300, 400);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            TextInput.showKeyboard(name);
        });
        try {
            settle();
            enter(name);
            assertSame(email, ControlTextTest.fx(() -> email.getScene().getFocusOwner()));
            enter(email);
            assertSame(password, ControlTextTest.fx(() -> password.getScene().getFocusOwner()));
            enter(password);
            assertSame(password, ControlTextTest.fx(() -> password.getScene().getFocusOwner()), "Done");
            assertEquals(List.of("name", "email", "password"), actions, "the fields' actions first");
            assertEquals(List.of(TextInput.code(Keys.TEXT), TextInput.code(Keys.EMAIL), TextInput.code(Keys.PASSWORD)), keyboards);
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(name);
            });
        }
    }

    // A form's fields take the focus on a tap only, Next still moves to the next one and not past them to a button
    @Test
    public void nextMovesToFieldsThatTabSkips() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var name = ControlTextTest.fx(() -> new FormField("Name", ""));
        var email = ControlTextTest.fx(() -> new FormField("Email", ""));
        var password = ControlTextTest.fx(FormField::secure);
        var below = ControlTextTest.fx(() -> new Button("Below"));
        InputTraits.setReturnKey(name.getField(), ReturnKey.NEXT);
        InputTraits.setKeyboard(email.getField(), Keys.EMAIL);
        InputTraits.setReturnKey(email.getField(), ReturnKey.NEXT);
        InputTraits.setReturnKey(password.getField(), ReturnKey.DONE);
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(name, email, password, below), 300, 400);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            TextInput.showKeyboard(name.getField());
        });
        try {
            settle();
            androidNext(name.getField());
            assertSame(email.getField(), ControlTextTest.fx(() -> below.getScene().getFocusOwner()));
            androidNext(email.getField());
            assertSame(password.getField(), ControlTextTest.fx(() -> below.getScene().getFocusOwner()));
            assertEquals(List.of(TextInput.code(Keys.TEXT), TextInput.code(Keys.EMAIL), TextInput.code(Keys.PASSWORD)), keyboards);
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(below);
            });
        }
    }

    // A focus alone leaves the keyboard down, as JavaFX's move to the first control once the owner left the scene. A
    // still tap on the node asks for it, a scroll over it does not, and so does showKeyboard. The node it is up for is
    // the keyboard's owner.
    @Test
    public void keyboardForATapOrShowKeyboardOnly() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var field = ControlTextTest.fx(TextField::new);
        var other = ControlTextTest.fx(TextField::new);
        InputTraits.setKeyboard(other, Keys.EMAIL);
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(field, other), 300, 400);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            field.requestFocus();
        });
        try {
            settle();
            assertEquals(List.of(TextInput.code(Keys.NONE)), keyboards, "the focus alone");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            tap(field, 20);
            assertEquals(List.of(TextInput.code(Keys.NONE)), keyboards, "a scroll over it");
            tap(field, 0);
            assertEquals(List.of(TextInput.code(Keys.NONE), TextInput.code(Keys.TEXT)), keyboards, "a tap on it");
            assertSame(field, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));

            keyboards.clear();
            tap(other, 0);
            assertSame(other, ControlTextTest.fx(() -> other.getScene().getFocusOwner()));
            assertEquals(List.of(TextInput.code(Keys.EMAIL)), keyboards, "a tap that moves the focus there");

            keyboards.clear();
            ControlTextTest.run(field::requestFocus);
            settle();
            assertEquals(List.of(TextInput.code(Keys.NONE)), keyboards, "the app's focus");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            ControlTextTest.run(() -> TextInput.showKeyboard(other));
            settle();
            assertEquals(List.of(TextInput.code(Keys.NONE), TextInput.code(Keys.EMAIL)), keyboards, "showKeyboard");
            assertSame(other, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(field);
            });
        }
    }

    // Return on one line and Done put the keyboard down and leave the focus, as UITextField's and Compose's: the host
    // hides the keyboard itself, the caret goes with it and a tap brings both back
    @Test
    public void returnPutsTheKeyboardDown() throws Exception {
        ControlTextTest.startToolkit();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var keyboards = new ArrayList<Integer>();
            var field = ControlTextTest.fx(() -> new TextField("Ada"));
            var done = ControlTextTest.fx(() -> new TextField("Lovelace"));
            InputTraits.setReturnKey(done, ReturnKey.DONE);
            ControlTextTest.run(() -> {
                MobileTheme.Host.setSystemKeyboardOwner(TextInput.keyboardOwnerProperty());
                var scene = new Scene(new VBox(field, done), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                TextInput.watch(scene);
                var stage = new Stage();
                stage.setScene(scene);
                stage.show();
                TextInput.jvmKeyboard = keyboards::add;
            });
            try {
                for (TextField at : List.of(field, done)) {
                    var what = platform + " " + at.getText();
                    tap(at, 0);
                    assertSame(at, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), what);
                    assertEquals(1, ControlTextTest.fx(() -> at.lookup(".caret").getOpacity()), what + " with the keyboard");
                    enter(at);
                    assertSame(at, ControlTextTest.fx(() -> at.getScene().getFocusOwner()), what + " keeps the focus");
                    assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), what + " keyboard");
                    assertEquals(0, ControlTextTest.fx(() -> at.lookup(".caret").getOpacity()), what + " once the keyboard went");
                }
                keyboards.clear();
                tap(done, 0);
                assertEquals(List.of(TextInput.code(Keys.TEXT)), keyboards, platform + " a tap on it");
                assertSame(done, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), platform + " a tap on it");
            } finally {
                ControlTextTest.run(() -> {
                    MobileTheme.Host.setSystemKeyboardOwner(null);
                    TextInput.jvmKeyboard = null;
                    hide(field);
                });
            }
        }
    }

    // Compose's default keyboard actions: in a text area only Done puts the keyboard down, Shift+Return and Ctrl+Return
    // run no action and keep it too. One line still puts it down for Send
    @Test
    public void textAreaKeepsTheKeyboardForItsAction() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var actions = new ArrayList<Object>();
        var send = ControlTextTest.fx(TextArea::new);
        var done = ControlTextTest.fx(TextArea::new);
        var field = ControlTextTest.fx(TextField::new);
        var plain = ControlTextTest.fx(TextArea::new);
        InputTraits.setReturnKey(send, ReturnKey.SEND);
        InputTraits.setReturnKey(done, ReturnKey.DONE);
        InputTraits.setReturnKey(field, ReturnKey.SEND);
        for (TextInputControl at : List.of(send, done, field)) {
            at.addEventHandler(ActionEvent.ACTION, event -> actions.add(at));
        }
        ControlTextTest.run(() -> {
            MobileTheme.Host.setSystemKeyboardOwner(TextInput.keyboardOwnerProperty());
            var scene = new Scene(new VBox(send, done, field, plain), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
        });
        try {
            tap(send, 0);
            press(send, KeyCode.ENTER, false, false, false, false);
            assertEquals(List.of(send), actions, "Send runs its action");
            assertSame(send, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "Send keeps the keyboard");
            press(send, KeyCode.ENTER, true, false, false, false);
            assertEquals("\n", ControlTextTest.fx(send::getText), "Shift+Return is a new line");
            press(send, KeyCode.ENTER, false, true, false, false);
            press(send, KeyCode.ENTER, false, false, true, false);
            press(send, KeyCode.ENTER, false, false, false, true);
            assertEquals(List.of(send), actions, "no action for Shift, Ctrl, Alt or Meta");
            assertSame(send, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "Shift, Ctrl, Alt and Meta keep the keyboard");
            tap(done, 0);
            // as iOS's host sends a hardware Shift+Return
            TextInput.key(null, TextInput.SHIFT_ENTER);
            settle();
            assertEquals("\n", ControlTextTest.fx(done::getText), "iOS's Shift+Return is a new line");
            assertEquals(List.of(send), actions, "iOS's Shift+Return runs no action");
            press(done, KeyCode.ENTER, false, false, false, false);
            assertEquals(List.of(send, done), actions, "Done runs its action");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "Done puts the keyboard down");
            tap(field, 0);
            press(field, KeyCode.ENTER, false, false, false, false);
            assertEquals(List.of(send, done, field), actions, "one line runs its action");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "one line puts the keyboard down");
            // a Shift+Return that reaches the image elsewhere is a Return, which JavaFX binds unshifted only
            tap(field, 0);
            TextInput.key(null, TextInput.SHIFT_ENTER);
            settle();
            assertEquals(List.of(send, done, field, field), actions, "iOS's Shift+Return in one line runs its action");
            tap(plain, 0);
            TextInput.key(null, TextInput.SHIFT_ENTER);
            settle();
            assertEquals("\n", ControlTextTest.fx(plain::getText), "iOS's Shift+Return in a default area is a new line");
            // Android's host sends the shifted key itself
            press(plain, KeyCode.ENTER, true, false, false, false);
            assertEquals("\n\n", ControlTextTest.fx(plain::getText), "Shift+Return in a default area is a new line");
            assertSame(plain, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "Shift+Return in a default area keeps the keyboard");
        } finally {
            ControlTextTest.run(() -> {
                MobileTheme.Host.setSystemKeyboardOwner(null);
                TextInput.jvmKeyboard = null;
                hide(send);
            });
        }
    }

    // VoiceOver's and TalkBack's double tap on a field, as a tap on a UITextField or EditText
    @Test
    public void screenReaderAsksForTheKeyboard() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var field = ControlTextTest.fx(TextField::new);
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(new Button("Elsewhere"), field), 300, 400);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            AccessibleTree.activate(field, AccessibleTree.Kind.TEXT_FIELD);
        });
        try {
            settle();
            assertEquals(List.of(TextInput.code(Keys.TEXT)), keyboards);
            assertSame(field, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(field);
            });
        }
    }

    // A tap elsewhere whose action focuses the field, e.g. a reply button, asks for its keyboard as a tap on it does
    @Test
    public void tapThatMovesTheFocusAsksForTheKeyboard() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var field = ControlTextTest.fx(TextField::new);
        var reply = ControlTextTest.fx(() -> new Button("Reply"));
        reply.setOnAction(event -> field.requestFocus());
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(reply, field), 300, 400);
            TextInput.watch(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
        });
        try {
            tap(reply, 0);
            assertSame(field, ControlTextTest.fx(() -> field.getScene().getFocusOwner()));
            assertEquals(TextInput.code(Keys.TEXT), keyboards.getLast(), "the field's keyboard");
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(field);
            });
        }
    }

    // as glass sends a tap, released that far below the press
    private static void tap(Node node, double moved) {
        ControlTextTest.run(() -> {
            var at = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
                double y = at.getY() + (type == MouseEvent.MOUSE_PRESSED ? 0 : moved);
                Event.fireEvent(node, new MouseEvent(type, at.getX(), y, at.getX(), y, MouseButton.PRIMARY, 1,
                        false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, false, false, moved == 0, null));
            }
        });
        settle();
    }

    // as FxActivity sends the Enter of BaseInputConnection.performEditorAction: pressed, a new line typed, released
    private static void androidNext(TextInputControl field) {
        ControlTextTest.run(() -> {
            Event.fireEvent(field, new KeyEvent(field, field, KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            Event.fireEvent(field, new KeyEvent(field, field, KeyEvent.KEY_TYPED, "\n", "", KeyCode.UNDEFINED, false, false, false, false));
            Event.fireEvent(field, new KeyEvent(field, field, KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        settle();
    }

    // as iOS's host sends Return
    private static void enter(TextField field) {
        ControlTextTest.run(() -> TextInput.press(field, KeyCode.ENTER));
        settle();
    }

    // a hardware Return with its modifiers
    private static void press(TextInputControl at, KeyCode key, boolean shift, boolean control, boolean alt,
                              boolean meta) {
        ControlTextTest.run(() -> {
            Event.fireEvent(at, new KeyEvent(at, at, KeyEvent.KEY_PRESSED, "", "", key, shift, control, alt, meta));
            Event.fireEvent(at, new KeyEvent(at, at, KeyEvent.KEY_RELEASED, "", "", key, shift, control, alt, meta));
        });
        settle();
    }

    // A headless window keeps its focus once hidden, and its field the caret's blink that asks for pulses in later tests,
    // until the scene leaves it
    static void hide(Node node) {
        var stage = (Stage) node.getScene().getWindow();
        stage.hide();
        stage.setScene(null);
    }

    // the focus listener's and the traversal's runLater
    private static void settle() {
        for (int i = 0; i < 3; i++) {
            ControlTextTest.run(() -> {
            });
        }
    }

    @Test
    public void correctionsForTextOnly() {
        for (Keys type : Keys.values()) {
            assertEquals(type == Keys.TEXT, TextInput.autocorrects(field, type), type.name());
        }
        assertTrue(TextInput.autocorrects(null, Keys.TEXT), "no node");
        InputTraits.setAutocorrect(field, false);
        assertFalse(TextInput.autocorrects(field, Keys.TEXT), "opted out");
        InputTraits.setAutocorrect(field, true);
        assertTrue(TextInput.autocorrects(field, Keys.EMAIL), "opted in");
        InputTraits.setAutocorrect(field, null);
        assertFalse(TextInput.autocorrects(field, Keys.EMAIL), "the default again");
    }

    // the CAPS_ defines of mobilefx_host.m and FxTextInput's constants
    @Test
    public void capitalizationsByTheHostsNumbers() {
        assertEquals(List.of(0, 1, 2, 3), EnumSet.allOf(Capitalization.class).stream().map(TextInput::code).toList());
    }

    // UITextField's sentences, Compose's none
    @Test
    public void capitalizationOfThePlatform() {
        for (Keys type : Keys.values()) {
            var expected = type == Keys.CHARACTERS ? Capitalization.CHARACTERS : Capitalization.NONE;
            assertEquals(type == Keys.TEXT ? Capitalization.SENTENCES : expected, TextInput.capitalizationOf(field, type, true), "iOS " + type);
            assertEquals(expected, TextInput.capitalizationOf(field, type, false), "Android " + type);
        }
        InputTraits.setCapitalization(field, Capitalization.WORDS);
        assertEquals(Capitalization.WORDS, TextInput.capitalizationOf(field, Keys.TEXT, true));
        assertEquals(Capitalization.WORDS, TextInput.capitalizationOf(field, Keys.EMAIL, false));
        InputTraits.setCapitalization(field, null);
        assertEquals(Capitalization.NONE, TextInput.capitalizationOf(field, Keys.TEXT, false), "the default again");
    }

    // the CONTENT_ defines of mobilefx_host.m and FxTextInput's constants
    @Test
    public void contentTypesByTheHostsNumbers() {
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13),
                EnumSet.allOf(ContentType.class).stream().map(TextInput::code).toList());
        assertEquals(0, TextInput.code((ContentType) null), "none");
    }

    @Test
    public void keysImplyTheirContentType() {
        var implied = new EnumMap<Keys, ContentType>(Map.of(Keys.PASSWORD, ContentType.PASSWORD, Keys.PHONE, ContentType.PHONE,
                Keys.EMAIL, ContentType.EMAIL, Keys.URL, ContentType.URL, Keys.ONE_TIME_CODE, ContentType.ONE_TIME_CODE));
        for (Keys type : Keys.values()) {
            assertEquals(implied.get(type), TextInput.contentTypeOf(field, type), type.name());
        }
        InputTraits.setContentType(field, ContentType.USERNAME);
        assertEquals(ContentType.USERNAME, TextInput.contentTypeOf(field, Keys.EMAIL), "the node's");
        InputTraits.setContentType(field, null);
        assertNull(TextInput.contentTypeOf(field, Keys.TEXT), "the default again");
    }

    @Test
    public void textAreaIsMultiLine() {
        assertFalse(TextInput.isMultiLine(field));
        assertFalse(TextInput.isMultiLine(null), "no node");
        field.setAccessibleRole(AccessibleRole.TEXT_FIELD);
        assertFalse(TextInput.isMultiLine(field), "a text field");
        field.setAccessibleRole(AccessibleRole.TEXT_AREA);
        assertTrue(TextInput.isMultiLine(field), "a text area");
    }

    private static void assertRuns(List<InputMethodTextRun> expected, List<InputMethodTextRun> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i).getText(), actual.get(i).getText(), "run " + i);
            assertEquals(expected.get(i).getHighlight(), actual.get(i).getHighlight(), "run " + i);
        }
    }

    private static void assertCaret(double x, Bounds caret, String where) {
        assertNotNull(caret, where);
        assertEquals(x, caret.getMinX(), where);
        assertEquals(0, caret.getWidth(), where);
        assertEquals(20, caret.getHeight(), where);
    }

    private static class Text implements EditableText {

        Text(int start, int end) {
            this.start = start;
            this.end = end;
        }

        @Override
        public String getText() {
            return "Ada Lovelace";
        }

        @Override
        public int getSelectionStart() {
            return start;
        }

        @Override
        public int getSelectionEnd() {
            return end;
        }

        @Override
        public void select(int start, int end) {
            this.start = start;
            this.end = end;
            selects++;
        }

        @Override
        public void replace(int start, int end, String committed, String composed) {
            throw new UnsupportedOperationException();
        }

        // one line, 10 px a character
        @Override
        public Bounds getBounds(int start, int end) {
            return new BoundingBox(10 * start, 0, 10 * (end - start), 20);
        }

        @Override
        public void setOnChanged(Runnable listener) {
        }

        int start;
        int end;
        int selects;

    }

    private final Group inside = new Group();
    private final Group field = new Group(inside);
    private final Group label = new Group();
    private final Group root = new Group(field, label);

}
