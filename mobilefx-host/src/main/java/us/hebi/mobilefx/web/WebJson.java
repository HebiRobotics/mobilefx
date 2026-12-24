package us.hebi.mobilefx.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes the JSON of script results and function calls. The reader is strict and returns plain values.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class WebJson {

    /**
     * @return null, Boolean, Integer if whole and in the int range, otherwise Double, String, List, or Map in the order
     * of the text
     * @throws IllegalArgumentException with the offset of bad input
     */
    static Object parse(String json) {
        var reader = new WebJson(json);
        Object value = reader.readValue();
        reader.skipSpace();
        if (reader.pos != json.length()) {
            throw reader.createError("end of input expected");
        }
        return value;
    }

    /** Returns the string as a JSON string literal, which is also valid JavaScript */
    static String quote(String string) {
        var builder = new StringBuilder(string.length() + 2).append('"');
        for (int i = 0; i < string.length(); i++) {
            char c = string.charAt(i);
            switch (c) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                case '\b' -> builder.append("\\b");
                case '\f' -> builder.append("\\f");
                default -> {
                    if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                        builder.append(String.format("\\u%04x", (int) c));
                    } else {
                        builder.append(c);
                    }
                }
            }
        }
        return builder.append('"').toString();
    }

    /**
     * Returns the JSON of a value like the ones that parse returns. NaN and infinities are null, the same as in
     * JSON.stringify.
     *
     * @throws IllegalArgumentException for anything but null, Boolean, Number, String, List, or Map
     */
    static String write(Object value) {
        var builder = new StringBuilder();
        write(builder, value);
        return builder.toString();
    }

    private static void write(StringBuilder builder, Object value) {
        if (value == null) {
            builder.append("null");
        } else if (value instanceof Boolean || value instanceof Integer || value instanceof Long
                || value instanceof Short || value instanceof Byte) {
            builder.append(value);
        } else if (value instanceof Number number) {
            double d = number.doubleValue();
            if (!Double.isFinite(d)) {
                builder.append("null");
            } else if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                builder.append((long) d);
            } else {
                builder.append(d);
            }
        } else if (value instanceof String string) {
            builder.append(quote(string));
        } else if (value instanceof List<?> list) {
            builder.append('[');
            for (int i = 0; i < list.size(); i++) {
                builder.append(i == 0 ? "" : ",");
                write(builder, list.get(i));
            }
            builder.append(']');
        } else if (value instanceof Map<?, ?> map) {
            builder.append('{');
            String separator = "";
            for (var entry : map.entrySet()) {
                builder.append(separator).append(quote(String.valueOf(entry.getKey()))).append(':');
                write(builder, entry.getValue());
                separator = ",";
            }
            builder.append('}');
        } else {
            throw new IllegalArgumentException("unsupported value " + value.getClass().getName());
        }
    }

    private WebJson(String json) {
        this.json = json;
    }

    private Object readValue() {
        skipSpace();
        return switch (peek()) {
            case '{', '[' -> readNested();
            case '"' -> readString();
            case 't' -> readWord("true", Boolean.TRUE);
            case 'f' -> readWord("false", Boolean.FALSE);
            case 'n' -> readWord("null", null);
            default -> readNumber();
        };
    }

    private Object readNested() {
        if (++depth > MAX_DEPTH) {
            throw createError("nesting deeper than " + MAX_DEPTH);
        }
        Object value = peek() == '{' ? readObject() : readArray();
        depth--;
        return value;
    }

    private Map<String, Object> readObject() {
        expect('{');
        var map = new LinkedHashMap<String, Object>();
        skipSpace();
        if (accept('}')) {
            return map;
        }
        do {
            skipSpace();
            String key = readString();
            skipSpace();
            expect(':');
            map.put(key, readValue());
            skipSpace();
        } while (readNext(',', '}'));
        return map;
    }

    private List<Object> readArray() {
        expect('[');
        var list = new ArrayList<Object>();
        skipSpace();
        if (accept(']')) {
            return list;
        }
        do {
            list.add(readValue());
            skipSpace();
        } while (readNext(',', ']'));
        return list;
    }

    private String readString() {
        expect('"');
        var builder = new StringBuilder();
        while (true) {
            char c = peek();
            pos++;
            if (c == '"') {
                return builder.toString();
            } else if (c < 0x20) {
                throw createError("control character in string");
            } else if (c != '\\') {
                builder.append(c);
                continue;
            }
            char escape = peek();
            pos++;
            switch (escape) {
                case '"', '\\', '/' -> builder.append(escape);
                case 'n' -> builder.append('\n');
                case 'r' -> builder.append('\r');
                case 't' -> builder.append('\t');
                case 'b' -> builder.append('\b');
                case 'f' -> builder.append('\f');
                case 'u' -> {
                    if (pos + 4 > json.length()) {
                        throw createError("bad unicode escape");
                    }
                    try {
                        builder.append((char) Integer.parseInt(json, pos, pos + 4, 16));
                    } catch (NumberFormatException e) {
                        throw createError("bad unicode escape");
                    }
                    pos += 4;
                }
                default -> throw createError("bad escape");
            }
        }
    }

    private Object readWord(String word, Object value) {
        if (!json.startsWith(word, pos)) {
            throw createError("value expected");
        }
        pos += word.length();
        return value;
    }

    // Integer if whole and in the int range, otherwise Double
    private Object readNumber() {
        int start = pos;
        accept('-');
        if (!accept('0')) {
            requireDigits();
        }
        if (accept('.')) {
            requireDigits();
        }
        if (accept('e') || accept('E')) {
            if (!accept('+')) {
                accept('-');
            }
            requireDigits();
        }
        double value = Double.parseDouble(json.substring(start, pos));
        if (value == Math.rint(value) && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
            return (int) value;
        }
        return value;
    }

    private void requireDigits() {
        int start = pos;
        while (pos < json.length() && json.charAt(pos) >= '0' && json.charAt(pos) <= '9') {
            pos++;
        }
        if (pos == start) {
            throw createError("digit expected");
        }
    }

    // true after the separator, false after the end
    private boolean readNext(char separator, char end) {
        if (accept(separator)) {
            return true;
        }
        expect(end);
        return false;
    }

    private void expect(char c) {
        if (!accept(c)) {
            throw createError("'" + c + "' expected");
        }
    }

    private boolean accept(char c) {
        if (pos < json.length() && json.charAt(pos) == c) {
            pos++;
            return true;
        }
        return false;
    }

    private char peek() {
        if (pos >= json.length()) {
            throw createError("unexpected end of input");
        }
        return json.charAt(pos);
    }

    private void skipSpace() {
        while (pos < json.length() && " \t\r\n".indexOf(json.charAt(pos)) >= 0) {
            pos++;
        }
    }

    private IllegalArgumentException createError(String message) {
        return new IllegalArgumentException(message + " at offset " + pos);
    }

    private final String json;
    private int pos;
    private int depth;

    private static final int MAX_DEPTH = 512;

}
