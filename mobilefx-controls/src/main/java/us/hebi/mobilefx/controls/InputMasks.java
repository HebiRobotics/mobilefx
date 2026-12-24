package us.hebi.mobilefx.controls;

import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.util.StringConverter;

import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Input masks: formatters that put a pattern's separators into a text field while it is typed in, as the card number
 * and IBAN fields of banking apps do. Neither UIKit nor Compose ships one. Apps build them on UITextFieldDelegate and
 * Compose's VisualTransformation. In a pattern "#" takes a digit, "A" a letter, and "*" a letter or a digit, with
 * letters in upper case. Any other character is a separator that shows once a slot after it is filled. Typed and
 * pasted text keeps the characters that fit their slots. A backspace over a separator deletes the character before
 * it. The caret stays after the same character, and text past the last slot is cut. The formatter's value is the
 * text without the separators, set by a TextFormatter when the field commits. {@link #install} also asks for the
 * number keyboard where the pattern takes digits only, and for upper case letters without corrections where it
 * takes letters. {@link #phone()} has no pattern and takes a number of any country as typed.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public final class InputMasks {

    /**
     * A card number of up to 19 digits (ISO/IEC 7812) in groups of four, such as "4111 1111 1111 1111", and American
     * Express' 15 digits in groups of four, six, and five, such as "3782 822463 10005"
     */
    public static TextFormatter<String> card() {
        return createFormatter(new Mask(digits -> digits.startsWith("34") || digits.startsWith("37")
                ? "#### ###### #####" : "#### #### #### #### ###"));
    }

    /**
     * An IBAN of up to 34 characters in groups of four as printed, such as "DE89 3704 0044 0532 0130 00". It holds the
     * country's letters, two check digits, and the letters and digits of the account
     */
    public static TextFormatter<String> iban() {
        return pattern("AA## **** **** **** **** **** **** **");
    }

    /**
     * A phone number as typed on the phone pad, free-form as in iOS Contacts. UITextContentType.telephoneNumber and
     * Android's phone autofill hint fill it in. It takes digits, a "+" in front, and spaces, dashes, dots, and
     * parentheses where they are typed, at most 15 digits (E.164). So a number from the contact card stays unchanged.
     * The value is "+" and the digits for a number with a "+", otherwise the digits. It is not validated.
     */
    public static TextFormatter<String> phone() {
        var phone = new Phone();
        return new TextFormatter<>(phone.converter, null, phone);
    }

    /**
     * A form for one country, such as "(###) ###-####" for the US, where {@link #phone()} takes any
     *
     * @param pattern "#" a digit, "A" a letter, "*" either, anything else a separator
     */
    public static TextFormatter<String> pattern(String pattern) {
        return createFormatter(new Mask(characters -> pattern));
    }

    private static TextFormatter<String> createFormatter(Mask mask) {
        return new TextFormatter<>(mask.converter, null, mask);
    }

    /**
     * Sets the mask on the field, with its text in the mask's form, and its keyboard. That is the number pad where the
     * pattern takes digits only, KeyboardType.CHARACTERS where it takes letters, and KeyboardType.PHONE for {@link #phone()}
     *
     * @param mask from one of the factories here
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

        // the text as typed while the value is its own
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

        // patterns gives the pattern for the characters so far, which the first characters may change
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

        // Puts the characters into the slots in order, leaving out those that do not fit theirs, with the separators up
        // to the last filled slot. The caret moves from after that many characters to its place in the masked text.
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
