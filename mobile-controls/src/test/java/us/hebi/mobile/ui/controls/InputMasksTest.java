package us.hebi.mobile.ui.controls;

import javafx.scene.Node;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Separators that come with typing and pasting, the caret after the same character, a backspace over a separator,
 * characters that do not fit their slot, American Express' groups, the value without separators, and the keyboard for
 * the slots, and the free phone number
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class InputMasksTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void separatorsComeWithTheNextCharacter() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.card());
            for (char digit : "4111".toCharArray()) {
                field.replaceSelection(String.valueOf(digit));
            }
            assertEquals("4111", field.getText(), "not before a digit follows");
            field.replaceSelection("1");
            assertEquals("4111 1", field.getText());
            assertEquals(6, field.getCaretPosition());
            field.replaceSelection("x-");
            assertEquals("4111 1", field.getText(), "no letters in a card number");
        });
    }

    @Test
    public void pasteFillsTheSlots() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.card());
            field.replaceSelection("4111-1111 1111.1111");
            assertEquals("4111 1111 1111 1111", field.getText());
            assertEquals(field.getLength(), field.getCaretPosition());
            field.replaceSelection("12345678");
            assertEquals("4111 1111 1111 1111 123", field.getText(), "cut after the last slot");
        });
    }

    @Test
    public void amexInItsOwnGroups() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.card());
            field.replaceSelection("378282246310005999");
            assertEquals("3782 822463 10005", field.getText(), "4-6-5, cut after 15 digits");
            assertEquals(field.getLength(), field.getCaretPosition());
            var form = new FormField("Card", "371449635398431");
            var mask = InputMasks.card();
            InputMasks.install(form.getField(), mask);
            assertEquals("3714 496353 98431", form.getText());
            assertEquals("371449635398431", mask.getValue());
        });
    }

    @Test
    public void groupsChangeWithThePrefix() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.card());
            field.replaceSelection("3412345");
            assertEquals("3412 345", field.getText());
            field.home();
            field.deleteNextChar();
            assertEquals("4123 45", field.getText(), "groups of four without the 34");
            field.home();
            field.replaceSelection("3");
            assertEquals("3412 345", field.getText());
            field.end();
            field.replaceSelection("67");
            assertEquals("3412 34567", field.getText(), "six digits in American Express' second group");
            assertEquals(field.getLength(), field.getCaretPosition());
        });
    }

    @Test
    public void caretStaysAfterTheSameCharacter() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.card());
            field.replaceSelection("41111111");
            field.positionCaret(2);
            field.replaceSelection("9");
            assertEquals("4191 1111 1", field.getText());
            assertEquals(3, field.getCaretPosition(), "after the 9");
            field.positionCaret(4);
            field.replaceSelection("2");
            assertEquals("4191 2111 11", field.getText());
            assertEquals(6, field.getCaretPosition(), "after the 2, past the separator");
        });
    }

    @Test
    public void backspaceOverASeparatorTakesTheCharacterBefore() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.card());
            field.replaceSelection("41112");
            assertEquals("4111 2", field.getText());
            field.positionCaret(5);
            field.deletePreviousChar();
            assertEquals("4112", field.getText());
            assertEquals(3, field.getCaretPosition());
            field.end();
            field.deletePreviousChar();
            assertEquals("411", field.getText());
            field.selectAll();
            field.deletePreviousChar();
            assertEquals("", field.getText());
        });
    }

    @Test
    public void ibanTakesLettersAndDigitsWhereTheyFit() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.iban());
            field.replaceSelection("de89 3704 0044 0532 0130 00");
            assertEquals("DE89 3704 0044 0532 0130 00", field.getText());
            field.clear();
            field.replaceSelection("DEX8");
            assertEquals("DE8", field.getText(), "no letter in the check digits");
            var gb = masked(InputMasks.iban());
            gb.replaceSelection("GB29NWBK60161331926819");
            assertEquals("GB29 NWBK 6016 1331 9268 19", gb.getText(), "letters in the account");
        });
    }

    @Test
    public void patternWithDigitsInItsSeparators() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.pattern("+1 (###) ###-####"));
            field.replaceSelection("5551234567");
            assertEquals("+1 (555) 123-4567", field.getText());
            field.deletePreviousChar();
            assertEquals("+1 (555) 123-456", field.getText(), "the 1 of the prefix is not a typed digit");
            field.replaceSelection("٧");
            assertEquals("+1 (555) 123-4567", field.getText(), "other scripts' digits as ASCII");
        });
    }

    @Test
    public void valueWithoutSeparators() {
        FxPlatform.runAndWait(() -> {
            var form = new FormField("Card", "4111111111111111");
            var mask = InputMasks.card();
            InputMasks.install(form.getField(), mask);
            assertEquals("4111 1111 1111 1111", form.getText(), "the text there in the mask's form");
            assertEquals("4111111111111111", mask.getValue());
            form.getField().deletePreviousChar();
            form.getField().commitValue();
            assertEquals("411111111111111", mask.getValue());
        });
    }

    @Test
    public void phoneTakesWhatThePhonePadTypes() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.phone());
            for (char c : "+41 (79) 123-45.67".toCharArray()) {
                field.replaceSelection(String.valueOf(c));
            }
            assertEquals("+41 (79) 123-45.67", field.getText(), "separators as typed");
            field.replaceSelection("x#*,");
            assertEquals("+41 (79) 123-45.67", field.getText(), "nothing else");
            field.replaceSelection("+");
            assertEquals("+41 (79) 123-45.67", field.getText(), "a + only in front");
            field.home();
            field.replaceSelection("0");
            assertEquals("+41 (79) 123-45.67", field.getText(), "nothing before the +");
            assertEquals(0, field.getCaretPosition());
            field.clear();
            field.replaceSelection("0");
            field.home();
            field.replaceSelection("+");
            assertEquals("+0", field.getText());
        });
    }

    @Test
    public void phonePasteLandsUnchanged() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.phone());
            field.replaceSelection("+41 79 123 45 67");
            assertEquals("+41 79 123 45 67", field.getText(), "as from the contact card");
            assertEquals(field.getLength(), field.getCaretPosition());
            field.selectAll();
            field.replaceSelection("Tel: +1 (555) 123-4567");
            assertEquals("+1 (555) 123-4567", field.getText(), "the label and the space before the + dropped");
            field.selectAll();
            field.replaceSelection("41 79 +123");
            assertEquals("41 79 123", field.getText(), "no + inside");
        });
    }

    @Test
    public void phoneCutAfterFifteenDigits() {
        FxPlatform.runAndWait(() -> {
            var field = masked(InputMasks.phone());
            field.replaceSelection("+41 79 123 45 67 890 1 234");
            assertEquals("+41 79 123 45 67 890 1", field.getText(), "E.164's 15 digits, not the space after them");
            field.replaceSelection("5");
            assertEquals("+41 79 123 45 67 890 1", field.getText());
        });
    }

    @Test
    public void phoneValueIsThePlusAndTheDigits() {
        FxPlatform.runAndWait(() -> {
            var form = new FormField("Phone", "+41 79 123 45 67");
            var phone = InputMasks.phone();
            InputMasks.install(form.getField(), phone);
            assertEquals("+41 79 123 45 67", form.getText(), "the text as it was");
            assertEquals("+41791234567", phone.getValue());
            form.getField().selectAll();
            form.getField().replaceSelection("(555) 123-4567");
            form.getField().commitValue();
            assertEquals("5551234567", phone.getValue());
            assertEquals("(555) 123-4567", form.getText());
            form.getField().cancelEdit();
            assertEquals("(555) 123-4567", form.getText(), "a cancel keeps the form as typed");
        });
    }

    @Test
    public void keyboardForTheSlots() {
        var asked = new HashMap<Node, MobileTheme.Keys>();
        try {
            FxPlatform.runAndWait(() -> {
                MobileTheme.setSystemKeyboard(asked::put);
                var card = new TextField();
                InputMasks.install(card, InputMasks.card());
                var iban = new TextField();
                InputMasks.install(iban, InputMasks.iban());
                assertEquals(MobileTheme.Keys.NUMBER, asked.get(card));
                assertEquals(MobileTheme.Keys.CHARACTERS, asked.get(iban), "letters and digits without corrections");
                var phone = new TextField();
                InputMasks.install(phone, InputMasks.phone());
                assertEquals(MobileTheme.Keys.PHONE, asked.get(phone));
            });
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemKeyboard(null));
        }
    }

    private static TextField masked(TextFormatter<String> mask) {
        var field = new TextField();
        InputMasks.install(field, mask);
        return field;
    }

}
