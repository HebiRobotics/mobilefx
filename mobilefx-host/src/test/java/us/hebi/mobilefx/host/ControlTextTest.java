package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.IndexRange;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodHighlight;
import javafx.scene.input.InputMethodTextRun;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What the system keyboard sees and changes in a real TextField on the headless platform of JavaFX: the text, the
 * selection, the composed text, the inline prediction of iOS, and the callback for changes.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class ControlTextTest {

    @BeforeAll
    public static void startToolkit() throws Exception {
        if (System.getProperty("glass.platform") == null) {
            System.setProperty("glass.platform", "Headless");
        }
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException toolkitAlreadyRunning) {
            Platform.runLater(started::countDown);
        }
        started.await();
        Platform.setImplicitExit(false);
    }

    @AfterAll
    public static void hideStage() {
        if (stage != null) {
            run(() -> {
                stage.hide();
                stage.setScene(null);
            });
        }
    }

    @Test
    public void readsTextCaretAndSelection() {
        var field = field("Ada Lovelace");
        var text = EditableText.of(field);
        run(() -> field.positionCaret(3));
        assertEquals("Ada Lovelace", fx(text::getText));
        assertEquals(3, fx(text::getSelectionStart));
        assertEquals(3, fx(text::getSelectionEnd));
        run(() -> field.selectRange(4, 9));
        assertEquals(4, fx(text::getSelectionStart));
        assertEquals(9, fx(text::getSelectionEnd));
        run(() -> field.selectRange(9, 4));
        assertEquals(4, fx(text::getSelectionStart), "a backward selection starts at its lower end");
        assertEquals(9, fx(text::getSelectionEnd));
    }

    // The platform cuts the window around the caret from this text, so it has to be the whole text with the caret in it
    @Test
    public void longTextComesWithItsCaretAtStartMiddleAndEnd() {
        var longText = "0123456789".repeat(500);
        var field = field(longText);
        var text = EditableText.of(field);
        for (int caret : new int[]{0, 2500, longText.length()}) {
            run(() -> field.positionCaret(caret));
            assertEquals(longText.length(), fx(text::getText).length(), "caret " + caret);
            assertEquals(caret, fx(text::getSelectionStart), "caret " + caret);
            assertEquals(caret, fx(text::getSelectionEnd), "caret " + caret);
        }
        run(() -> field.selectRange(2400, 2600));
        assertEquals(2400, fx(text::getSelectionStart));
        assertEquals(2600, fx(text::getSelectionEnd));
    }

    @Test
    public void selectionTheKeyboardSetsIsTheControls() {
        var field = field("Ada Lovelace");
        var text = EditableText.of(field);
        run(() -> text.select(4, 12));
        assertEquals("Lovelace", fx(field::getSelectedText));
        run(() -> text.select(2, 2));
        assertEquals(2, fx(field::getCaretPosition));
        assertEquals("", fx(field::getSelectedText));
    }

    @Test
    public void selectionTheAppSetsIsReportedBack() {
        var field = field("Ada Lovelace");
        var text = EditableText.of(field);
        var calls = new int[1];
        run(() -> text.setOnChanged(() -> calls[0]++));
        run(() -> field.selectRange(4, 9));
        assertTrue(calls[0] > 0, "the app's selection reaches the keyboard");
        assertEquals(4, fx(text::getSelectionStart));
        assertEquals(9, fx(text::getSelectionEnd));
        int afterSelect = calls[0];
        run(() -> field.setText("Grace Hopper"));
        assertTrue(calls[0] > afterSelect, "the text");
        int afterText = calls[0];
        run(() -> field.positionCaret(1));
        assertTrue(calls[0] > afterText, "the caret");
        run(() -> text.setOnChanged(null));
        int released = calls[0];
        run(() -> field.positionCaret(5));
        run(() -> field.setText("something else"));
        assertEquals(released, calls[0], "nothing after the keyboard left");
    }

    @Test
    public void listenerIsReplacedNotAdded() {
        var field = field("Ada");
        var text = EditableText.of(field);
        var first = new int[1];
        var second = new int[1];
        run(() -> text.setOnChanged(() -> first[0]++));
        run(() -> field.positionCaret(1));
        assertTrue(first[0] > 0);
        int perMove = first[0];
        run(() -> text.setOnChanged(() -> second[0]++));
        run(() -> field.positionCaret(0));
        assertEquals(perMove, first[0], "the first listener is replaced");
        assertEquals(perMove, second[0], "once, not once per listener set");
        run(() -> text.setOnChanged(null));
    }

    // Types digit by digit like TextInput.onEdited, and gives the keyboard the new text and caret after each digit, like
    // InputMasks.card() on the S20. The caret from the keyboard does not count a separator that the formatter just
    // added
    @Test
    public void formatterKeepsItsCaretOverTheKeyboards() {
        var field = field("");
        var text = EditableText.of(field);
        run(() -> field.setTextFormatter(new TextFormatter<String>(ControlTextTest::groupsOfFour)));
        String keyboard = "";
        int caret = 0;
        for (char digit : "3782822463100052".toCharArray()) {
            String target = keyboard.substring(0, caret) + digit + keyboard.substring(caret);
            int at = caret;
            run(() -> {
                text.replace(at, at, String.valueOf(digit), "");
                if (TextInput.needsSelection(text, target, at + 1, at + 1)) {
                    text.select(at + 1, at + 1);
                }
            });
            keyboard = fx(text::getText);
            caret = fx(text::getSelectionEnd);
        }
        assertEquals("3782 8224 6310 0052", keyboard);
        assertEquals(keyboard.length(), caret, "after the last digit");
        String all = keyboard;
        assertTrue(fx(() -> TextInput.needsSelection(text, all, 0, 4)), "a selection of text the node took as it is");
    }

    // Puts the digits in groups of four like InputMasks. It replaces the whole text and keeps the caret after the same
    // digit
    private static TextFormatter.Change groupsOfFour(TextFormatter.Change change) {
        if (!change.isContentChange()) {
            return change;
        }
        String now = change.getControlNewText();
        int digitsBeforeCaret = now.substring(0, change.getCaretPosition()).replaceAll("\\D", "").length();
        String digits = now.replaceAll("\\D", "");
        var grouped = new StringBuilder();
        int caret = 0;
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && i % 4 == 0) {
                grouped.append(' ');
            }
            grouped.append(digits.charAt(i));
            if (i + 1 == digitsBeforeCaret) {
                caret = grouped.length();
            }
        }
        change.setRange(0, change.getControlText().length());
        change.setText(grouped.toString());
        change.selectRange(caret, caret);
        return change;
    }

    @Test
    public void composedTextIsTypedAndCommitted() {
        var field = field("");
        var text = EditableText.of(field);
        run(() -> text.replace(0, 0, "", "hel"));
        assertEquals("hel", fx(field::getText));
        assertEquals(3, fx(text::getSelectionEnd), "the caret behind it");
        run(() -> text.replace(0, 3, "", "help"));
        assertEquals("help", fx(field::getText), "a later call replaces the composed text");
        run(() -> text.replace(0, 4, "help ", ""));
        assertEquals("help ", fx(field::getText));
        assertEquals(5, fx(text::getSelectionStart));
        assertEquals(5, fx(text::getSelectionEnd));
    }

    @Test
    public void committedTextComesBeforeTheComposed() {
        var field = field("Say ");
        var text = EditableText.of(field);
        run(() -> text.replace(4, 4, "hi ", "th"));
        assertEquals("Say hi th", fx(field::getText));
        assertEquals(9, fx(text::getSelectionEnd));
        run(() -> text.replace(7, 9, "the ", "re"));
        assertEquals("Say hi the re", fx(field::getText));
    }

    @Test
    public void composedTextReplacesTheSelection() {
        var field = field("Ada Lovelace");
        var text = EditableText.of(field);
        run(() -> text.replace(4, 12, "Byron", ""));
        assertEquals("Ada Byron", fx(field::getText));
        assertEquals(9, fx(text::getSelectionEnd));
    }

    @Test
    public void inputMethodEventIsNotPassedToTheParent() {
        var field = field("");
        var text = EditableText.of(field);
        var seen = new ArrayList<InputMethodEvent>();
        run(() -> field.getParent().addEventHandler(InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, seen::add));
        run(() -> text.replace(0, 0, "", "hel"));
        assertEquals(List.of(), seen, "a ComboBox would hand it to its editor a second time");
    }

    @Test
    public void composedTextWithoutAPredictionIsOneUnderlinedRun() {
        var field = field("");
        var text = EditableText.of(field);
        var runs = runsOf(field);
        run(() -> text.replace(0, 0, "", "help"));
        assertEquals(1, runs.size());
        assertEquals("help", runs.get(0).getText());
        assertEquals(InputMethodHighlight.UNSELECTED_RAW, runs.get(0).getHighlight());
    }

    // "hel|p": the typed part is underlined, the prediction has no highlight
    @Test
    public void predictionRestIsAHighlightlessRun() {
        var field = field("Thank you ");
        var text = EditableText.of(field);
        var runs = runsOf(field);
        run(() -> text.setPrediction(13, 14));
        run(() -> text.replace(10, 10, "", "help"));
        assertEquals(2, runs.size());
        assertEquals("hel", runs.get(0).getText());
        assertEquals(InputMethodHighlight.UNSELECTED_RAW, runs.get(0).getHighlight());
        assertEquals("p", runs.get(1).getText());
        assertNull(runs.get(1).getHighlight());
        assertEquals("Thank you help", fx(field::getText), "the prediction is in the text, the keyboard commits or drops it");
    }

    @Test
    public void predictionOfAnotherWordIsNotARun() {
        var field = field("Thank you ");
        var text = EditableText.of(field);
        var runs = runsOf(field);
        run(() -> text.setPrediction(13, 14));
        run(() -> text.replace(10, 10, "", "hello"));
        assertEquals(1, runs.size(), "it ends where the composed text does not");
        assertEquals("hello", runs.get(0).getText());
    }

    @Test
    public void predictionInsideCommittedTextStartsAfterIt() {
        var field = field("Thank you ");
        var text = EditableText.of(field);
        var runs = runsOf(field);
        run(() -> text.setPrediction(16, 17));
        run(() -> text.replace(10, 10, "so ", "help"));
        assertEquals(2, runs.size());
        assertEquals("hel", runs.get(0).getText());
        assertEquals("p", runs.get(1).getText());
    }

    @Test
    public void predictionIsInTheControlsProperties() {
        var field = field("Thank you ");
        var text = EditableText.of(field);
        run(() -> text.setPrediction(13, 14));
        assertEquals(new IndexRange(13, 14), fx(() -> field.getProperties().get(ControlText.PREDICTION_PROPERTY)));
        run(() -> text.setPrediction(5, 5));
        assertNull(fx(() -> field.getProperties().get(ControlText.PREDICTION_PROPERTY)), "an empty range is none");
        run(() -> text.setPrediction(13, 14));
        run(() -> text.setPrediction(0, 0));
        assertFalse(fx(() -> field.getProperties().containsKey(ControlText.PREDICTION_PROPERTY)));
    }

    @Test
    public void predictionOfAnEarlierWordIsNotKept() {
        var field = field("Thank you ");
        var text = EditableText.of(field);
        var runs = runsOf(field);
        run(() -> text.setPrediction(13, 14));
        run(() -> text.setPrediction(0, 0));
        run(() -> text.replace(10, 10, "", "help"));
        assertEquals(1, runs.size(), "no prediction left to split off");
    }

    @Test
    public void writingToolsAreStoredInTheProperty() {
        var field = field("Ada");
        var text = (ControlText) EditableText.of(field);
        Runnable show = () -> {
        };
        run(() -> text.setWritingTools(show));
        assertSame(show, fx(() -> field.getProperties().get(ControlText.WRITING_TOOLS_PROPERTY)));
        run(() -> text.setWritingTools(null));
        assertFalse(fx(() -> field.getProperties().containsKey(ControlText.WRITING_TOOLS_PROPERTY)));
    }

    @Test
    public void ofTakesEditableTextControlsAndTheEditorsOfBoxes() {
        var field = field("Ada");
        assertNotNull(fx(() -> ControlText.of(field)));
        run(() -> field.setEditable(false));
        assertNull(fx(() -> ControlText.of(field)), "read only");
        var box = fx(() -> new ComboBox<String>());
        assertNull(fx(() -> ControlText.of(box)), "a box that is not editable");
        run(() -> box.setEditable(true));
        run(() -> box.getEditor().setText("Lovelace"));
        assertEquals("Lovelace", fx(() -> ControlText.of(box).getText()), "its editor");
    }

    // The runs of the composed text that reach the skin, seen before the control consumes the event
    private static List<InputMethodTextRun> runsOf(TextField field) {
        var runs = new ArrayList<InputMethodTextRun>();
        run(() -> field.addEventFilter(InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, event -> {
            runs.clear();
            runs.addAll(event.getComposed());
        }));
        return runs;
    }

    // In a scene, so that the skin is there to handle the input method events
    private static TextField field(String text) {
        return fx(() -> {
            var field = new TextField(text);
            var scene = new Scene(new Pane(field), 300, 100);
            if (stage == null) {
                stage = new Stage();
            }
            stage.setScene(scene);
            stage.show();
            // focused now, because the first pulse of the scene would do it later and select all text over the
            // selection of the test
            field.requestFocus();
            field.applyCss();
            return field;
        });
    }

    static <T> T fx(Callable<T> callable) {
        if (Platform.isFxApplicationThread()) {
            try {
                return callable.call();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
        var future = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                future.complete(callable.call());
            } catch (Throwable e) {
                future.completeExceptionally(e);
            }
        });
        try {
            return future.get();
        } catch (ExecutionException e) {
            throw e.getCause() instanceof RuntimeException runtime ? runtime : new RuntimeException(e.getCause());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static void run(Runnable runnable) {
        fx(() -> {
            runnable.run();
            return null;
        });
    }

    private static Stage stage;

}
