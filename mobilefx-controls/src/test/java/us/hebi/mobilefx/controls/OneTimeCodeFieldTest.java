package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Typed digits go after the last one, a whole code replaces them, and backspace removes the last digit. The callback
 * runs once the boxes are full. The invalid state lasts until the next edit. The field asks for the code keyboard, and
 * the caret is in the next box.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class OneTimeCodeFieldTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void digitsGoAfterTheLastOne() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            var field = code.getEditor();
            field.replaceSelection("4");
            field.replaceSelection("a");
            assertEquals("4", code.getCode(), "no letters");
            field.positionCaret(0);
            field.replaceSelection("2");
            assertEquals("42", code.getCode(), "after the last digit wherever the caret was");
            assertEquals(2, field.getCaretPosition());
            field.replaceSelection("١٢");
            assertEquals("4212", code.getCode(), "other scripts' digits as ASCII");
            field.replaceSelection("999");
            assertEquals("421299", code.getCode(), "as many as there are boxes");
            assertEquals(List.of("4", "2", "1", "2", "9", "9"), texts(code));
        });
    }

    @FxTest
    public void wholeCodeReplacesTheDigits() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.getEditor().replaceSelection("47");
            code.getEditor().replaceSelection("Your code is 123-456");
            assertEquals("123456", code.getCode());
            code.getEditor().replaceSelection("654 3210");
            assertEquals("654321", code.getCode(), "a new code over a full field, cut to the boxes");
        });
    }

    @FxTest
    public void backspaceTakesTheLastDigit() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("1234");
            code.getEditor().positionCaret(1);
            code.getEditor().deletePreviousChar();
            assertEquals("123", code.getCode());
            assertEquals(3, code.getEditor().getCaretPosition());
            assertEquals(List.of("1", "2", "3", "", "", ""), texts(code));
            assertTrue(boxes(code).get(2).getPseudoClassStates().contains(FILLED));
            assertFalse(boxes(code).get(3).getPseudoClassStates().contains(FILLED));
        });
    }

    @FxTest
    public void completesOncePerCode() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField(4);
            var completed = new ArrayList<String>();
            code.setOnComplete(event -> completed.add(code.getCode()));
            for (String digit : List.of("1", "2", "3")) {
                code.getEditor().replaceSelection(digit);
            }
            assertEquals(List.of(), completed);
            code.getEditor().replaceSelection("4");
            code.getEditor().replaceSelection("5");
            assertEquals(List.of("1234"), completed, "not again for a digit too many");
            code.getEditor().replaceSelection("9876");
            assertEquals(List.of("1234", "9876"), completed, "a new whole code");
        });
    }

    @FxTest
    public void problemMarksInvalidUntilTheNextEdit() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("12345");
            var scene = new Scene(code, 400, 300);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            code.applyCss();
            double before = code.prefHeight(400);
            var label = (Label) code.lookup(".problem");
            assertFalse(label.isVisible());
            code.setProblem("That code is wrong");
            code.applyCss();
            assertTrue(label.isVisible());
            assertTrue(code.isInvalid());
            assertTrue(code.getPseudoClassStates().contains(INVALID));
            assertTrue(code.prefHeight(400) > before, "room for the problem");
            code.getEditor().replaceSelection("6");
            assertNull(code.getProblem());
            assertFalse(code.isInvalid());
            assertFalse(label.isVisible());
            code.setProblem("Expired");
            code.setInvalid(false);
            assertNull(code.getProblem());
            assertEquals(before, code.prefHeight(400));
        });
    }

    @FxTest
    public void appHelpComesBackAfterTheProblem() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.getEditor().setAccessibleHelp("Sent by text message");
            code.setProblem("That code is wrong");
            assertEquals("That code is wrong", code.getEditor().getAccessibleHelp());
            code.getEditor().setAccessibleHelp("Sent by email");
            code.getEditor().replaceSelection("1");
            assertEquals("Sent by email", code.getEditor().getAccessibleHelp());
        });
    }

    // the text wraps at the width of the boxes and is centered under them, even if the field is wider
    @FxTest
    public void problemUnderTheBoxes() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            var root = new StackPane(code);
            var scene = new Scene(root, 800, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            code.setProblem("That code has expired. Ask for a new one and type it in within ten minutes.");
            root.applyCss();
            root.layout();
            var label = (Label) code.lookup(".problem");
            var boxes = (Region) code.lookup(".boxes");
            assertTrue(code.getWidth() > boxes.getWidth() + 100, "wider than the boxes");
            assertTrue(label.prefHeight(boxes.getWidth()) > label.prefHeight(code.getWidth()), "two lines under the boxes");
            assertEquals(boxes.getLayoutX(), label.getLayoutX(), 0.5);
            assertEquals(boxes.getWidth(), label.getWidth(), 0.5);
            assertEquals(code.prefHeight(-1) - code.snappedBottomInset(), label.getLayoutY() + label.getHeight(), 0.5, "as tall as reserved");
        });
    }

    // The docked keyboard can shrink the page. The row under the field must not cover the boxes then.
    @FxTest
    public void keepsItsHeightInAShortColumn() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            var below = new Label("Send again");
            var root = new VBox(code, below);
            var scene = new Scene(root, 400, 40);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            root.applyCss();
            root.layout();
            var boxes = (Region) code.lookup(".boxes");
            assertTrue(code.prefHeight(-1) + below.prefHeight(-1) > 40, "less room than both need");
            assertEquals(code.prefHeight(-1), code.getHeight(), 0.5);
            double bottom = code.localToParent(boxes.getBoundsInParent()).getMaxY();
            assertTrue(below.getLayoutY() >= bottom - 0.5, below.getLayoutY() + " under " + bottom);
        });
    }

    @FxTest
    public void invalidUntilTheNextEdit() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("123456");
            code.setInvalid(true);
            assertTrue(code.getPseudoClassStates().contains(INVALID));
            code.getEditor().deletePreviousChar();
            assertFalse(code.isInvalid());
            assertFalse(code.getPseudoClassStates().contains(INVALID));
        });
    }

    @FxTest
    public void fewerBoxesCutTheCode() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("123456");
            code.setLength(4);
            assertEquals(4, boxes(code).size());
            assertEquals("1234", code.getCode());
        });
    }

    @FxTest
    public void asksForTheCodeKeyboard() {
        var code = FxTestToolkit.runAndWait(() -> new OneTimeCodeField());
        assertEquals(InputTraits.KeyboardType.ONE_TIME_CODE, InputTraits.getKeyboardType(code.getEditor()));
        assertEquals(InputTraits.ContentType.ONE_TIME_CODE, InputTraits.getContentType(code.getEditor()));
    }

    @FxTest
    public void screenReaderGetsTheField() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setAccessibleText("Verification code");
            assertEquals(List.of(code.getEditor()), code.queryAccessibleAttribute(AccessibleAttribute.CHILDREN));
            assertEquals("Verification code", code.getEditor().getAccessibleText());
        });
    }

    @FxTest
    public void problemIsTheAccessibleHelp() {
        FxTestToolkit.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("123456");
            code.setProblem("That code is wrong");
            assertEquals("That code is wrong", code.getEditor().queryAccessibleAttribute(AccessibleAttribute.HELP));
            code.getEditor().deletePreviousChar();
            assertEquals("", code.getEditor().queryAccessibleAttribute(AccessibleAttribute.HELP), "gone with the problem");
        });
    }

    @FxTest
    public void themedBoxesWithTheCaretInTheNext() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var code = FxTestToolkit.runAndWait(() -> new OneTimeCodeField());
            FxTestToolkit.showScene(() -> {
                var themed = new Scene(new MobileRoot(new StackPane(code)));
                themed.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return themed;
            }, 393, 600);
            FxTestToolkit.runAndWait(() -> {
                code.getEditor().requestFocus();
                code.setCode("12");
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var boxes = boxes(code);
                assertEquals(44, boxes.get(0).getWidth(), platform.toString());
                assertTrue(boxes.get(1).getBoundsInParent().getMinX() >= boxes.get(0).getBoundsInParent().getMaxX(), "apart");
                assertTrue(boxes.get(2).getPseudoClassStates().contains(CURRENT), platform.toString());
                assertFalse(boxes.get(1).getPseudoClassStates().contains(CURRENT));

                var caret = code.lookup(".caret");
                assertTrue(caret.isVisible());
                var box = boxes.get(2).localToScene(boxes.get(2).getLayoutBounds());
                var drawn = Nodes.getSceneBounds(caret);
                assertTrue(box.contains(drawn), platform + " " + box + " " + drawn);
                assertEquals(box.getCenterX(), drawn.getCenterX(), 1);

                var field = Nodes.getSceneBounds(code.getEditor());
                var all = code.lookup(".boxes").localToScene(code.lookup(".boxes").getLayoutBounds());
                assertEquals(all, field, "the field takes the taps on every box");
                assertTrue(code.getEditor().getSkin() instanceof CaretTextFieldSkin, "the theme's touch editing and paste");
                assertEquals(0, code.getEditor().getOpacity(), "the boxes show the digits, not the field");

                code.setCode("123456");
                assertFalse(caret.isVisible(), "full");
            });
        }
    }

    private static List<Label> boxes(OneTimeCodeField code) {
        return code.lookupAll(".box").stream().map(Label.class::cast).toList();
    }

    private static List<String> texts(OneTimeCodeField code) {
        return boxes(code).stream().map(Label::getText).toList();
    }

    private static final PseudoClass FILLED = PseudoClass.getPseudoClass("filled");
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

}
