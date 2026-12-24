package us.hebi.mobilefx.controls;

import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.util.StringConverter;

import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Text formatters that add separators to a text field while users type, like the card number and IBAN fields in banking
 * apps. {@link #install} sets the formatter on a field together with a matching keyboard.
 * <p>
 * In a pattern these characters are slots for the input. Letters are converted to upper case.
 * <ul>
 * <li>"#" takes a digit</li>
 * <li>"A" takes a letter</li>
 * <li>"*" takes a letter or a digit</li>
 * </ul>
 * Any other character is a separator, which shows up once a slot after it is filled. Typed and pasted text only keeps
 * the characters that fit into the slots, and text after the last slot is cut off. A backspace over a separator deletes
 * the character before it. The caret stays after the same character.
 * <p>
 * {@link #phone()} has no pattern and accepts the numbers of any country as typed.
 * <p>
 * The value of the formatter is the text without the separators. Like with any TextFormatter, it changes when the field
 * commits the text.
 * <p>
 * Neither UIKit nor Compose has input masks. Apps create them with UITextFieldDelegate in UIKit, and with
 * VisualTransformation in Compose.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public final class InputMasks {

    /**
     * A card number with up to 19 digits (ISO/IEC 7812) in groups of four, such as "4111 1111 1111 1111". The 15 digits
     * of American Express are in groups of four, six, and five, such as "3782 822463 10005".
     */
    public static TextFormatter<String> card() {
        return createFormatter(new Mask(digits -> digits.startsWith("34") || digits.startsWith("37")
                ? "#### ###### #####" : "#### #### #### #### ###"));
    }

    /**
     * An IBAN with up to 34 characters in groups of four, such as "DE89 3704 0044 0532 0130 00". It consists of the two
     * letters of the country, two check digits, and the letters and digits of the account.
     */
    public static TextFormatter<String> iban() {
        return pattern("AA## **** **** **** **** **** **** **");
    }

    /**
     * A phone number without a fixed format, similar to iOS Contacts. It accepts up to 15 digits (E.164), a "+" at the
     * start, and spaces, dashes, dots, and parentheses anywhere. A number from the contact card therefore stays
     * unchanged when the system fills it in (UITextContentType.telephoneNumber on iOS, the autofill hint for phone
     * numbers on Android).
     * <p>
     * The value consists of the digits, with a "+" in front if there is one in the text. The number is not validated.
     */
    public static TextFormatter<String> phone() {
        var phone = new Phone();
        return new TextFormatter<>(phone.converter, null, phone);
    }

    /**
     * A mask with a custom pattern, such as "(###) ###-####" for a phone number in the US. {@link #phone()} works for
     * all countries.
     *
     * @param pattern "#" for a digit, "A" for a letter, "*" for either, and any other character as a separator
     */
    public static TextFormatter<String> pattern(String pattern) {
        return createFormatter(new Mask(characters -> pattern));
    }

    private static TextFormatter<String> createFormatter(Mask mask) {
        return new TextFormatter<>(mask.converter, null, mask);
    }

    /**
     * Sets the mask on the field, formats the current text, and selects the keyboard:
     * <ul>
     * <li>KeyboardType.NUMBER for patterns that only take digits</li>
     * <li>KeyboardType.CHARACTERS for patterns that also take letters, which are upper case and without
     * corrections</li>
     * <li>KeyboardType.PHONE for {@link #phone()}</li>
     * </ul>
     *
     * @param mask created by one of the methods in this class
     */
    public static void install(TextInputControl field, TextFormatter<String> mask) {
        String text = field.getText() == null ? "" : field.getText();
        if (mask.getFilter() instanceof Phone phone) {
            mask.setValue(phone.converter.fromString(phone.filterTyped("", text, "")));
            field.setTextFormatter(mask);
            InputTraits.setKeyboardType(field, InputTraits.KeyboardType.PHONE);
            return;
        }
        if (!(mask.getFilter() instanceof Mask pattern)) {
            throw new IllegalArgumentException("not a mask of InputMasks: " + mask);
        }
        mask.setValue(pattern.removeMask(text));
        field.setTextFormatter(mask);
        InputTraits.setKeyboardType(field, pattern.hasOnlyDigitSlots() ? InputTraits.KeyboardType.NUMBER : InputTraits.KeyboardType.CHARACTERS);
    }

    private static final class Phone implements UnaryOperator<TextFormatter.Change> {

        @Override
        public TextFormatter.Change apply(TextFormatter.Change change) {
            if (!change.isContentChange()) {
                return change;
            }
            String old = change.getControlText();
            int start = change.getRangeStart();
            String typed = filterTyped(old.substring(0, start), change.getText(), old.substring(change.getRangeEnd()));
            change.setText(typed);
            change.selectRange(start + typed.length(), start + typed.length());
            return change;
        }

        // Keeps the characters of the phone pad. A "+" only counts at the start, without any separators before it. If
        // there are too many digits, the text ends after the 15th one.
        String filterTyped(String before, String typed, String after) {
            if (before.isEmpty() && after.startsWith("+")) {
                return "";
            }
            int digits = extractDigits(before).length() + extractDigits(after).length();
            var kept = new StringBuilder();
            int afterDigit = 0;
            for (char c : typed.toCharArray()) {
                int digit = Character.digit(c, 10);
                if (digit >= 0 && digits == MAX_DIGITS) {
                    kept.setLength(afterDigit);
                    break;
                } else if (digit >= 0) {
                    kept.append((char) ('0' + digit));
                    afterDigit = kept.length();
                    digits++;
                } else if (c == '+' && before.isEmpty() && afterDigit == 0) {
                    kept.setLength(0);
                    kept.append(c);
                } else if (SEPARATORS.indexOf(c) >= 0) {
                    kept.append(c);
                }
            }
            return kept.toString();
        }

        String extractValue(String text) {
            return text.startsWith("+") ? "+" + extractDigits(text) : extractDigits(text);
        }

        private static String extractDigits(String text) {
            var digits = new StringBuilder();
            for (char c : text.toCharArray()) {
                if (Character.digit(c, 10) >= 0) {
                    digits.append((char) ('0' + Character.digit(c, 10)));
                }
            }
            return digits.toString();
        }

        // the text as it was typed, which shows as long as the value still matches it
        private String shown = "";
        final StringConverter<String> converter = new StringConverter<>() {
            @Override
            public String toString(String value) {
                return value == null ? "" : value.equals(extractValue(shown)) ? shown : value;
            }

            @Override
            public String fromString(String text) {
                shown = text;
                return extractValue(text);
            }
        };

        private static final int MAX_DIGITS = 15;
        private static final String SEPARATORS = " -.()";

    }

    private static final class Mask implements UnaryOperator<TextFormatter.Change> {

        // patterns returns the pattern for the current characters, because the first characters can change it
        Mask(Function<String, String> patterns) {
            String first = patterns.apply("");
            if (first.chars().noneMatch(Mask::isSlot)) {
                throw new IllegalArgumentException("a pattern without slots: " + first);
            }
            this.patterns = patterns;
        }

        @Override
        public TextFormatter.Change apply(TextFormatter.Change change) {
            if (!change.isContentChange()) {
                return change;
            }
            String old = change.getControlText();
            String pattern = patterns.apply(getLettersAndDigits(old));
            int start = change.getRangeStart();
            int end = change.getRangeEnd();
            // a backspace over separators only deletes the character before them
            if (change.getText().isEmpty() && end > start && getSlotCharacters(pattern, old, start, end).isEmpty()) {
                while (start > 0 && getSlotCharacters(pattern, old, start - 1, start).isEmpty()) {
                    start--;
                }
                start = Math.max(0, start - 1);
            }
            String before = getSlotCharacters(pattern, old, 0, start);
            String typed = getLettersAndDigits(change.getText());
            String after = getSlotCharacters(pattern, old, end, old.length());
            int[] caret = {before.length() + typed.length()};
            String masked = mask(before + typed + after, caret);
            change.setRange(0, old.length());
            change.setText(masked);
            change.selectRange(caret[0], caret[0]);
            return change;
        }

        // reads a text in the form of the mask by the slots, and any other text by its letters and digits
        String removeMask(String text) {
            String kept = getSlotCharacters(patterns.apply(getLettersAndDigits(text)), text, 0, text.length());
            return mask(kept, new int[]{0}).equals(text) ? kept : getLettersAndDigits(text);
        }

        boolean hasOnlyDigitSlots() {
            return patterns.apply("").chars().filter(Mask::isSlot).allMatch(slot -> slot == DIGIT);
        }

        // the characters in the slots of the text, without the ones at the position of a separator
        private static String getSlotCharacters(String pattern, String text, int from, int to) {
            var kept = new StringBuilder();
            for (int i = from; i < to; i++) {
                char c = text.charAt(i);
                if (Character.isLetterOrDigit(c) && (i >= pattern.length() || isSlot(pattern.charAt(i)))) {
                    kept.append(c);
                }
            }
            return kept.toString();
        }

        private static String getLettersAndDigits(String text) {
            var typed = new StringBuilder();
            for (char c : text.toCharArray()) {
                if (Character.isLetterOrDigit(c)) {
                    typed.append(c);
                }
            }
            return typed.toString();
        }

        // Puts the characters into the slots in order and adds the separators up to the last filled slot. Characters
        // that do not fit are left out. The caret comes in as a number of characters and gets replaced by the position
        // in the masked text.
        private String mask(String characters, int[] caret) {
            String pattern = patterns.apply(characters);
            var masked = new StringBuilder();
            int filled = 0;
            int next = 0;
            int caretAt = caret[0] == 0 ? 0 : -1;
            for (int p = 0; p < pattern.length() && next < characters.length(); p++) {
                char slot = pattern.charAt(p);
                if (!isSlot(slot)) {
                    masked.append(slot);
                    continue;
                }
                while (next < characters.length() && !fits(slot, characters.charAt(next))) {
                    next++;
                    if (next == caret[0]) {
                        caretAt = filled;
                    }
                }
                if (next == characters.length()) {
                    break;
                }
                char c = characters.charAt(next++);
                masked.append(slot == DIGIT ? (char) ('0' + Character.digit(c, 10)) : Character.toUpperCase(c));
                filled = masked.length();
                if (next == caret[0]) {
                    caretAt = filled;
                }
            }
            masked.setLength(filled);
            caret[0] = caretAt < 0 ? filled : Math.min(caretAt, filled);
            return masked.toString();
        }

        private static boolean fits(char slot, char c) {
            return switch (slot) {
                case DIGIT -> Character.digit(c, 10) >= 0;
                case LETTER -> Character.isLetter(c);
                default -> Character.isLetterOrDigit(c);
            };
        }

        private static boolean isSlot(int c) {
            return c == DIGIT || c == LETTER || c == EITHER;
        }

        private final Function<String, String> patterns;
        private final StringConverter<String> converter = new StringConverter<>() {
            @Override
            public String toString(String value) {
                return value == null ? "" : mask(value, new int[]{0});
            }

            @Override
            public String fromString(String text) {
                return removeMask(text);
            }
        };

        private static final char DIGIT = '#';
        private static final char LETTER = 'A';
        private static final char EITHER = '*';

    }

    private InputMasks() {
    }

}
