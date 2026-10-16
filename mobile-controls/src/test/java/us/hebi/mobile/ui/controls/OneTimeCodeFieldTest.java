package us.hebi.mobile.ui.controls;

import javafx.css.PseudoClass;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Digits into the boxes after the last one, a whole code in place of them, backspace from the end, the callback once
 * the boxes are full, the invalid state until the next edit, the code keyboard, and the theme's boxes with the caret in
 * the next one
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class OneTimeCodeFieldTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void digitsGoAfterTheLastOne() {
        FxPlatform.runAndWait(() -> {
            var code = new OneTimeCodeField();
            var field = code.getField();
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

    @Test
    public void wholeCodeReplacesTheDigits() {
        FxPlatform.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.getField().replaceSelection("47");
            code.getField().replaceSelection("Your code is 123-456");
            assertEquals("123456", code.getCode());
            code.getField().replaceSelection("654 3210");
            assertEquals("654321", code.getCode(), "a new code over a full field, cut to the boxes");
        });
    }

    @Test
    public void backspaceTakesTheLastDigit() {
        FxPlatform.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("1234");
            code.getField().positionCaret(1);
            code.getField().deletePreviousChar();
            assertEquals("123", code.getCode());
            assertEquals(3, code.getField().getCaretPosition());
            assertEquals(List.of("1", "2", "3", "", "", ""), texts(code));
            assertTrue(boxes(code).get(2).getPseudoClassStates().contains(FILLED));
            assertFalse(boxes(code).get(3).getPseudoClassStates().contains(FILLED));
        });
    }

    @Test
    public void completesOncePerCode() {
        FxPlatform.runAndWait(() -> {
            var code = new OneTimeCodeField(4);
            var completed = new ArrayList<String>();
            code.setOnComplete(event -> completed.add(code.getCode()));
            for (String digit : List.of("1", "2", "3")) {
                code.getField().replaceSelection(digit);
            }
            assertEquals(List.of(), completed);
            code.getField().replaceSelection("4");
            code.getField().replaceSelection("5");
            assertEquals(List.of("1234"), completed, "not again for a digit too many");
            code.getField().replaceSelection("9876");
            assertEquals(List.of("1234", "9876"), completed, "a new whole code");
        });
    }

    @Test
    public void invalidUntilTheNextEdit() {
        FxPlatform.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("123456");
            code.setInvalid(true);
            assertTrue(code.getPseudoClassStates().contains(INVALID));
            code.getField().deletePreviousChar();
            assertFalse(code.isInvalid());
            assertFalse(code.getPseudoClassStates().contains(INVALID));
        });
    }

    @Test
    public void fewerBoxesCutTheCode() {
        FxPlatform.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setCode("123456");
            code.setLength(4);
            assertEquals(4, boxes(code).size());
            assertEquals("1234", code.getCode());
        });
    }

    @Test
    public void asksForTheCodeKeyboard() {
        var asked = new HashMap<Node, MobileTheme.Keys>();
        try {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemKeyboard(asked::put));
            var code = FxPlatform.runAndWait(() -> new OneTimeCodeField());
            assertEquals(MobileTheme.Keys.ONE_TIME_CODE, asked.get(code.getField()));
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemKeyboard(null));
        }
    }

    @Test
    public void screenReaderGetsTheField() {
        FxPlatform.runAndWait(() -> {
            var code = new OneTimeCodeField();
            code.setAccessibleText("Verification code");
            assertEquals(List.of(code.getField()), code.queryAccessibleAttribute(AccessibleAttribute.CHILDREN));
            assertEquals("Verification code", code.getField().getAccessibleText());
        });
    }

    @Test
    public void themedBoxesWithTheCaretInTheNext() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var code = FxPlatform.runAndWait(() -> new OneTimeCodeField());
            FxPlatform.showScene(() -> {
                var themed = new Scene(new MobileRoot(new StackPane(code)));
                themed.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return themed;
            }, 393, 600);
            FxPlatform.runAndWait(() -> {
                code.getField().requestFocus();
                code.setCode("12");
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var boxes = boxes(code);
                double width = platform == MobileOs.IOS ? 44 : 48;
                assertEquals(width, boxes.get(0).getWidth(), platform.toString());
                assertTrue(boxes.get(1).getBoundsInParent().getMinX() >= boxes.get(0).getBoundsInParent().getMaxX(), "apart");
                assertTrue(boxes.get(2).getPseudoClassStates().contains(CURRENT), platform.toString());
                assertFalse(boxes.get(1).getPseudoClassStates().contains(CURRENT));

                var caret = code.lookup(".caret");
                assertTrue(caret.isVisible());
                var box = boxes.get(2).localToScene(boxes.get(2).getLayoutBounds());
                var drawn = caret.localToScene(caret.getLayoutBounds());
                assertTrue(box.contains(drawn), platform + " " + box + " " + drawn);
                assertEquals(box.getCenterX(), drawn.getCenterX(), 1);

                var field = code.getField().localToScene(code.getField().getLayoutBounds());
                var all = code.lookup(".boxes").localToScene(code.lookup(".boxes").getLayoutBounds());
                assertEquals(all, field, "the field takes the taps on every box");
                assertTrue(code.getField().getSkin() instanceof CaretTextFieldSkin, "the theme's touch editing and paste");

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
