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
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.SystemServices;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The system keyboard comes up for a tap without movement on the node or inside it, also if the tap moved the focus
 * there. It does not come up for the end of a scroll over the node, for a tap next to it, or for the focus alone. The
 * Next key, showKeyboard, and the double tap of a screen reader bring it up as well. Back on Android first ends a
 * selection.
 *
 * <p>The inline prediction of iOS is the composed text after the caret, without an underline. The iOS bar with Done is
 * above the pads without a return key, unless the node says otherwise. A text area keeps the Android return key for a
 * new line. Next moves the focus to the next field with the keyboard up. Return on a single line and Done hide the
 * keyboard and the caret. Text is corrected, and on iOS capitalized by sentence, unless the node says otherwise. The
 * keyboard types for a password, phone number, email, web address, and code also tell the system what to fill in.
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

    // The caret goes to the end of the selection, like when the selection mode of TextView ends. An empty selection
    // stays as it is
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

    // For a caret iOS gets a line at the caret instead of the bounds of the node, also at the end of the text where
    // typing puts it
    @Test
    public void caretBoundsAreALineAtTheCaret() {
        var text = new Text(0, 0);
        assertCaret(120, TextInput.computeCaretBounds(text, "Ada Lovelace", 12), "at the end");
        assertCaret(30, TextInput.computeCaretBounds(text, "Ada Lovelace", 3), "between two characters");
        assertCaret(0, TextInput.computeCaretBounds(text, "Ada Lovelace", 0), "at the start");
        assertCaret(40, TextInput.computeCaretBounds(text, "Ada\nLovelace", 4), "at the start of a line");
        assertCaret(30, TextInput.computeCaretBounds(text, "Ada\nLovelace", 3), "at the end of a line");
        assertNull(TextInput.computeCaretBounds(text, "Ada\n\nLovelace", 4), "an empty line");
        assertNull(TextInput.computeCaretBounds(text, "", 0), "no text");
    }

    // "hel|p": the keyboard composes "help" with the caret after "hel"
    @Test
    public void predictionIsTheComposedRestAfterTheCaret() {
        assertEquals(14, TextInput.computePredictedEnd(KeyboardType.TEXT, 13, 13, 10, 14), "hel|p");
        assertEquals(10, TextInput.computePredictedEnd(KeyboardType.TEXT, 10, 10, 10, 14), "a caret at the start of the word");
        assertEquals(14, TextInput.computePredictedEnd(KeyboardType.TEXT, 14, 14, 10, 14), "a caret at the end of the word");
        assertEquals(13, TextInput.computePredictedEnd(KeyboardType.TEXT, 11, 13, 10, 14), "a selection");
        assertEquals(13, TextInput.computePredictedEnd(KeyboardType.TEXT, 13, 13, -1, -1), "nothing composed");
        for (KeyboardType type : KeyboardType.values()) {
            if (type != KeyboardType.TEXT) {
                assertEquals(13, TextInput.computePredictedEnd(type, 13, 13, 10, 14), type.name());
            }
        }
    }

    @Test
    public void predictionWithoutAnUnderline() {
        assertEquals(List.of(), ControlText.createRuns("", 0));
        assertRuns(List.of(new InputMethodTextRun("help", InputMethodHighlight.UNSELECTED_RAW)), ControlText.createRuns("help", 4));
        assertRuns(List.of(new InputMethodTextRun("hel", InputMethodHighlight.UNSELECTED_RAW), new InputMethodTextRun("p", null)),
                ControlText.createRuns("help", 3));
    }

    @Test
    public void doneBarOverThePadsWithoutReturnKey() {
        var withBar = EnumSet.of(KeyboardType.NUMBER, KeyboardType.DECIMAL, KeyboardType.PHONE, KeyboardType.ONE_TIME_CODE);
        for (KeyboardType type : KeyboardType.values()) {
            assertEquals(withBar.contains(type), TextInput.hasAccessory(field, type), type.name());
        }
    }

    @Test
    public void nodeSetsTheDoneBar() {
        InputTraits.setKeyboardDoneBar(field, true);
        assertTrue(TextInput.hasAccessory(field, KeyboardType.TEXT), "opted in");
        assertFalse(TextInput.hasAccessory(field, KeyboardType.NONE), "no keyboard");
        InputTraits.setKeyboardDoneBar(field, false);
        assertFalse(TextInput.hasAccessory(field, KeyboardType.NUMBER), "opted out");
        InputTraits.setKeyboardDoneBar(field, null);
        assertTrue(TextInput.hasAccessory(field, KeyboardType.NUMBER), "the default again");
        assertNull(InputTraits.getKeyboardDoneBar(field));
    }

    // the TEXT_ defines of mobilefx_host.m and the constants of DalvikTextInput, in the order of the enum
    @Test
    public void keysByTheHostsNumbers() {
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), EnumSet.allOf(KeyboardType.class).stream().map(TextInput::toCode).toList());
        assertEquals(3, TextInput.toCode(KeyboardType.NUMBER));
        assertEquals(10, TextInput.toCode(KeyboardType.ONE_TIME_CODE));
    }

    // the RETURN_ defines of mobilefx_host.m and the constants of DalvikTextInput
    @Test
    public void returnKeysByTheHostsNumbers() {
        assertEquals(List.of(0, 1, 2, 3, 4, 5), EnumSet.allOf(ReturnKey.class).stream().map(TextInput::toCode).toList());
    }

    @Test
    public void nodeSetsTheReturnKey() {
        assertEquals(ReturnKey.DEFAULT, TextInput.getEffectiveReturnKey(field));
        assertEquals(ReturnKey.DEFAULT, TextInput.getEffectiveReturnKey(null), "no node");
        InputTraits.setReturnKey(field, ReturnKey.NEXT);
        assertEquals(ReturnKey.NEXT, TextInput.getEffectiveReturnKey(field));
        field.setAccessibleRole(AccessibleRole.TEXT_AREA);
        assertEquals(ReturnKey.NEXT, TextInput.getEffectiveReturnKey(field), "a text area's, as Compose's imeAction without singleLine");
        field.setAccessibleRole(AccessibleRole.TEXT_FIELD);
        InputTraits.setReturnKey(field, null);
        assertEquals(ReturnKey.DEFAULT, TextInput.getEffectiveReturnKey(field), "the default again");
    }

    @Test
    public void searchBarHasTheSearchKey() throws Exception {
        ControlTextTest.startToolkit();
        assertEquals(ReturnKey.SEARCH, ControlTextTest.fx(() -> TextInput.getEffectiveReturnKey(new SearchBar().getEditor())));
    }

    // Next runs the action of the field and then switches to the keyboard of the next field without hiding it in
    // between. Done keeps the focus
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
        InputTraits.setKeyboardType(email, KeyboardType.EMAIL);
        InputTraits.setReturnKey(email, ReturnKey.NEXT);
        InputTraits.setReturnKey(password, ReturnKey.DONE);
        name.setOnAction(event -> actions.add("name"));
        email.setOnAction(event -> actions.add("email"));
        password.setOnAction(event -> actions.add("password"));
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(name, email, password, notes), 300, 400);
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            TextInput.showKeyboard(name);
        });
        try {
            waitForRunLater();
            enter(name);
            assertSame(email, ControlTextTest.fx(() -> email.getScene().getFocusOwner()));
            enter(email);
            assertSame(password, ControlTextTest.fx(() -> password.getScene().getFocusOwner()));
            enter(password);
            assertSame(password, ControlTextTest.fx(() -> password.getScene().getFocusOwner()), "Done");
            assertEquals(List.of("name", "email", "password"), actions, "the fields' actions first");
            assertEquals(List.of(TextInput.toCode(KeyboardType.TEXT), TextInput.toCode(KeyboardType.EMAIL), TextInput.toCode(KeyboardType.PASSWORD)), keyboards);
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(name);
            });
        }
    }

    // The fields of a form only take the focus on a tap. Next still moves to the next field and does not skip to a
    // button
    @Test
    public void nextMovesToFieldsThatTabSkips() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var name = ControlTextTest.fx(() -> new FormField("Name", ""));
        var email = ControlTextTest.fx(() -> new FormField("Email", ""));
        var password = ControlTextTest.fx(FormField::secure);
        var below = ControlTextTest.fx(() -> new Button("Below"));
        InputTraits.setReturnKey(name.getEditor(), ReturnKey.NEXT);
        InputTraits.setKeyboardType(email.getEditor(), KeyboardType.EMAIL);
        InputTraits.setReturnKey(email.getEditor(), ReturnKey.NEXT);
        InputTraits.setReturnKey(password.getEditor(), ReturnKey.DONE);
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(name, email, password, below), 300, 400);
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            TextInput.showKeyboard(name.getEditor());
        });
        try {
            waitForRunLater();
            androidNext(name.getEditor());
            assertSame(email.getEditor(), ControlTextTest.fx(() -> below.getScene().getFocusOwner()));
            androidNext(email.getEditor());
            assertSame(password.getEditor(), ControlTextTest.fx(() -> below.getScene().getFocusOwner()));
            assertEquals(List.of(TextInput.toCode(KeyboardType.TEXT), TextInput.toCode(KeyboardType.EMAIL), TextInput.toCode(KeyboardType.PASSWORD)), keyboards);
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(below);
            });
        }
    }

    // The focus alone leaves the keyboard down, e.g. when JavaFX focuses the first control after the owner left the
    // scene. A tap without movement on the node and showKeyboard bring it up, but a scroll over the node does not. The
    // keyboard owner is the node that has the keyboard
    @Test
    public void keyboardForATapOrShowKeyboardOnly() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var field = ControlTextTest.fx(TextField::new);
        var other = ControlTextTest.fx(TextField::new);
        InputTraits.setKeyboardType(other, KeyboardType.EMAIL);
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(field, other), 300, 400);
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            field.requestFocus();
        });
        try {
            waitForRunLater();
            assertEquals(List.of(TextInput.toCode(KeyboardType.NONE)), keyboards, "the focus alone");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            tap(field, 20);
            assertEquals(List.of(TextInput.toCode(KeyboardType.NONE)), keyboards, "a scroll over it");
            tap(field, 0);
            assertEquals(List.of(TextInput.toCode(KeyboardType.NONE), TextInput.toCode(KeyboardType.TEXT)), keyboards, "a tap on it");
            assertSame(field, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));

            keyboards.clear();
            tap(other, 0);
            assertSame(other, ControlTextTest.fx(() -> other.getScene().getFocusOwner()));
            assertEquals(List.of(TextInput.toCode(KeyboardType.EMAIL)), keyboards, "a tap that moves the focus there");

            keyboards.clear();
            ControlTextTest.run(field::requestFocus);
            waitForRunLater();
            assertEquals(List.of(TextInput.toCode(KeyboardType.NONE)), keyboards, "the app's focus");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
            ControlTextTest.run(() -> TextInput.showKeyboard(other));
            waitForRunLater();
            assertEquals(List.of(TextInput.toCode(KeyboardType.NONE), TextInput.toCode(KeyboardType.EMAIL)), keyboards, "showKeyboard");
            assertSame(other, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()));
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(field);
            });
        }
    }

    // Return on a single line and Done hide the keyboard but keep the focus, like in UITextField and Compose. The caret
    // goes with the keyboard, and a tap brings both back
    @Test
    public void returnHidesTheKeyboard() throws Exception {
        ControlTextTest.startToolkit();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var keyboards = new ArrayList<Integer>();
            var field = ControlTextTest.fx(() -> new TextField("Ada"));
            var done = ControlTextTest.fx(() -> new TextField("Lovelace"));
            InputTraits.setReturnKey(done, ReturnKey.DONE);
            ControlTextTest.run(() -> {
                SystemServices.setSystemKeyboardOwner(TextInput.keyboardOwnerProperty());
                var scene = new Scene(new VBox(field, done), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                TextInput.addListeners(scene);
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
                assertEquals(List.of(TextInput.toCode(KeyboardType.TEXT)), keyboards, platform + " a tap on it");
                assertSame(done, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), platform + " a tap on it");
            } finally {
                ControlTextTest.run(() -> {
                    SystemServices.setSystemKeyboardOwner(null);
                    TextInput.jvmKeyboard = null;
                    hide(field);
                });
            }
        }
    }

    // Like the default keyboard actions in Compose: only Done hides the keyboard in a text area, and Shift+Return and
    // Ctrl+Return run no action and keep it. On a single line Send still hides it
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
            SystemServices.setSystemKeyboardOwner(TextInput.keyboardOwnerProperty());
            var scene = new Scene(new VBox(send, done, field, plain), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            TextInput.addListeners(scene);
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
            TextInput.onKey(null, TextInput.SHIFT_ENTER);
            waitForRunLater();
            assertEquals("\n", ControlTextTest.fx(done::getText), "iOS's Shift+Return is a new line");
            assertEquals(List.of(send), actions, "iOS's Shift+Return runs no action");
            press(done, KeyCode.ENTER, false, false, false, false);
            assertEquals(List.of(send, done), actions, "Done runs its action");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "Done puts the keyboard down");
            tap(field, 0);
            press(field, KeyCode.ENTER, false, false, false, false);
            assertEquals(List.of(send, done, field), actions, "one line runs its action");
            assertNull(ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "one line puts the keyboard down");
            // outside of text areas with an action key, a Shift+Return from the iOS host is a regular Return, since
            // JavaFX only handles Return without Shift
            tap(field, 0);
            TextInput.onKey(null, TextInput.SHIFT_ENTER);
            waitForRunLater();
            assertEquals(List.of(send, done, field, field), actions, "iOS's Shift+Return in one line runs its action");
            tap(plain, 0);
            TextInput.onKey(null, TextInput.SHIFT_ENTER);
            waitForRunLater();
            assertEquals("\n", ControlTextTest.fx(plain::getText), "iOS's Shift+Return in a default area is a new line");
            // Android's host sends the shifted key itself
            press(plain, KeyCode.ENTER, true, false, false, false);
            assertEquals("\n\n", ControlTextTest.fx(plain::getText), "Shift+Return in a default area is a new line");
            assertSame(plain, ControlTextTest.fx(() -> TextInput.keyboardOwnerProperty().get()), "Shift+Return in a default area keeps the keyboard");
        } finally {
            ControlTextTest.run(() -> {
                SystemServices.setSystemKeyboardOwner(null);
                TextInput.jvmKeyboard = null;
                hide(send);
            });
        }
    }

    // a double tap in VoiceOver or TalkBack asks for the keyboard, like a tap on a UITextField or EditText
    @Test
    public void screenReaderAsksForTheKeyboard() throws Exception {
        ControlTextTest.startToolkit();
        var keyboards = new ArrayList<Integer>();
        var field = ControlTextTest.fx(TextField::new);
        ControlTextTest.run(() -> {
            var scene = new Scene(new VBox(new Button("Elsewhere"), field), 300, 400);
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
            AccessibleTree.activate(field, AccessibleTree.Kind.TEXT_FIELD);
        });
        try {
            waitForRunLater();
            assertEquals(List.of(TextInput.toCode(KeyboardType.TEXT)), keyboards);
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
            TextInput.addListeners(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            TextInput.jvmKeyboard = keyboards::add;
        });
        try {
            tap(reply, 0);
            assertSame(field, ControlTextTest.fx(() -> field.getScene().getFocusOwner()));
            assertEquals(TextInput.toCode(KeyboardType.TEXT), keyboards.getLast(), "the field's keyboard");
        } finally {
            ControlTextTest.run(() -> {
                TextInput.jvmKeyboard = null;
                hide(field);
            });
        }
    }

    // a tap in the form that glass sends, released `moved` px below the press
    private static void tap(Node node, double moved) {
        ControlTextTest.run(() -> {
            var at = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
                double y = at.getY() + (type == MouseEvent.MOUSE_PRESSED ? 0 : moved);
                Event.fireEvent(node, new MouseEvent(type, at.getX(), y, at.getX(), y, MouseButton.PRIMARY, 1,
                        false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, false, false, moved == 0, null));
            }
        });
        waitForRunLater();
    }

    // as FxActivity sends the Enter of BaseInputConnection.performEditorAction: pressed, a new line typed, released
    private static void androidNext(TextInputControl field) {
        ControlTextTest.run(() -> {
            Event.fireEvent(field, new KeyEvent(field, field, KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            Event.fireEvent(field, new KeyEvent(field, field, KeyEvent.KEY_TYPED, "\n", "", KeyCode.UNDEFINED, false, false, false, false));
            Event.fireEvent(field, new KeyEvent(field, field, KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        waitForRunLater();
    }

    // as iOS's host sends Return
    private static void enter(TextField field) {
        ControlTextTest.run(() -> TextInput.press(field, KeyCode.ENTER));
        waitForRunLater();
    }

    // a hardware Return with its modifiers
    private static void press(TextInputControl at, KeyCode key, boolean shift, boolean control, boolean alt,
                              boolean meta) {
        ControlTextTest.run(() -> {
            Event.fireEvent(at, new KeyEvent(at, at, KeyEvent.KEY_PRESSED, "", "", key, shift, control, alt, meta));
            Event.fireEvent(at, new KeyEvent(at, at, KeyEvent.KEY_RELEASED, "", "", key, shift, control, alt, meta));
        });
        waitForRunLater();
    }

    // A headless window keeps its focus after it was hidden. The blinking caret of its field would request pulses in
    // later tests, so the scene leaves the window
    static void hide(Node node) {
        var stage = (Stage) node.getScene().getWindow();
        stage.hide();
        stage.setScene(null);
    }

    // waits for the runLater of the focus listener and of the traversal
    private static void waitForRunLater() {
        for (int i = 0; i < 3; i++) {
            ControlTextTest.run(() -> {
            });
        }
    }

    @Test
    public void correctionsForTextOnly() {
        for (KeyboardType type : KeyboardType.values()) {
            assertEquals(type == KeyboardType.TEXT, TextInput.shouldAutocorrect(field, type), type.name());
        }
        assertTrue(TextInput.shouldAutocorrect(null, KeyboardType.TEXT), "no node");
        InputTraits.setAutocorrect(field, false);
        assertFalse(TextInput.shouldAutocorrect(field, KeyboardType.TEXT), "opted out");
        InputTraits.setAutocorrect(field, true);
        assertTrue(TextInput.shouldAutocorrect(field, KeyboardType.EMAIL), "opted in");
        InputTraits.setAutocorrect(field, null);
        assertFalse(TextInput.shouldAutocorrect(field, KeyboardType.EMAIL), "the default again");
    }

    // the CAPS_ defines of mobilefx_host.m and the constants of DalvikTextInput
    @Test
    public void capitalizationsByTheHostsNumbers() {
        assertEquals(List.of(0, 1, 2, 3), EnumSet.allOf(Capitalization.class).stream().map(TextInput::toCode).toList());
    }

    // sentences like UITextField, none like Compose
    @Test
    public void capitalizationOfThePlatform() {
        for (KeyboardType type : KeyboardType.values()) {
            var expected = type == KeyboardType.CHARACTERS ? Capitalization.CHARACTERS : Capitalization.NONE;
            assertEquals(type == KeyboardType.TEXT ? Capitalization.SENTENCES : expected, TextInput.getEffectiveCapitalization(field, type, true), "iOS " + type);
            assertEquals(expected, TextInput.getEffectiveCapitalization(field, type, false), "Android " + type);
        }
        InputTraits.setCapitalization(field, Capitalization.WORDS);
        assertEquals(Capitalization.WORDS, TextInput.getEffectiveCapitalization(field, KeyboardType.TEXT, true));
        assertEquals(Capitalization.WORDS, TextInput.getEffectiveCapitalization(field, KeyboardType.EMAIL, false));
        InputTraits.setCapitalization(field, null);
        assertEquals(Capitalization.NONE, TextInput.getEffectiveCapitalization(field, KeyboardType.TEXT, false), "the default again");
    }

    // the CONTENT_ defines of mobilefx_host.m and the constants of DalvikTextInput
    @Test
    public void contentTypesByTheHostsNumbers() {
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13),
                EnumSet.allOf(ContentType.class).stream().map(TextInput::toCode).toList());
        assertEquals(0, TextInput.toCode((ContentType) null), "none");
    }

    @Test
    public void keysImplyTheirContentType() {
        var implied = new EnumMap<KeyboardType, ContentType>(Map.of(KeyboardType.PASSWORD, ContentType.PASSWORD, KeyboardType.PHONE, ContentType.PHONE,
                KeyboardType.EMAIL, ContentType.EMAIL, KeyboardType.URL, ContentType.URL, KeyboardType.ONE_TIME_CODE, ContentType.ONE_TIME_CODE));
        for (KeyboardType type : KeyboardType.values()) {
            assertEquals(implied.get(type), TextInput.getEffectiveContentType(field, type), type.name());
        }
        InputTraits.setContentType(field, ContentType.USERNAME);
        assertEquals(ContentType.USERNAME, TextInput.getEffectiveContentType(field, KeyboardType.EMAIL), "the node's");
        InputTraits.setContentType(field, null);
        assertNull(TextInput.getEffectiveContentType(field, KeyboardType.TEXT), "the default again");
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
