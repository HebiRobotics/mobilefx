package us.hebi.mobilefx.web;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The reader maps JSON to the plain values of executeScript. quote and write produce JSON that the reader can read back
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebJsonTest {

    @Test
    public void parsesEveryJsonValueType() {
        assertNull(WebJson.parse("null"));
        assertEquals(true, WebJson.parse("true"));
        assertEquals(false, WebJson.parse(" false "));
        assertEquals("a", WebJson.parse("\"a\""));
        assertEquals(List.of(), WebJson.parse("[]"));
        assertEquals(Map.of(), WebJson.parse("{ }"));
    }

    @Test
    public void numbersAreIntegersWhenWholeAndInRange() {
        assertEquals(1, WebJson.parse("1"));
        assertEquals(1, WebJson.parse("1.0"));
        assertEquals(-2147483648, WebJson.parse("-2147483648"));
        assertEquals(2147483647, WebJson.parse("2.147483647e9"));
        assertEquals(2147483648.0, WebJson.parse("2147483648"));
        assertEquals(2.5, WebJson.parse("2.5"));
        assertEquals(1e-7, WebJson.parse("1E-7"));
    }

    @Test
    public void nesting() {
        var value = (Map<?, ?>) WebJson.parse("{\"b\":[1,{\"c\":null}],\"a\":\"x\"}");
        assertEquals(List.of("b", "a"), List.copyOf(value.keySet()), "in the text's order");
        assertEquals(Arrays.asList(1, Collections.singletonMap("c", null)), value.get("b"));
        assertEquals("x", value.get("a"));
    }

    @Test
    public void nestingIsLimited() {
        assertInstanceOf(List.class, WebJson.parse("[".repeat(512) + "]".repeat(512)));
        for (int depth : new int[]{513, 100_000}) {
            var e = assertThrows(IllegalArgumentException.class, () -> WebJson.parse("[".repeat(depth) + "]".repeat(depth)));
            assertTrue(e.getMessage().startsWith("nesting deeper than 512"), e.getMessage());
        }
    }

    @Test
    public void escapes() {
        assertEquals("\"\\/\n\r\t\b\f\u00e9\u2028", WebJson.parse("\"\\\"\\\\\\/\\n\\r\\t\\b\\f\\u00E9\\u2028\""));
    }

    @Test
    public void badInputThrows() {
        for (String json : List.of("", "nul", "[1,]", "{\"a\" 1}", "{a:1}", "01", "1.", "-", "\"a", "\"\\x\"",
                "\"\\u12\"", "\"\n\"", "[1] 2", "'a'")) {
            var e = assertThrows(IllegalArgumentException.class, () -> WebJson.parse(json), json);
            assertTrue(e.getMessage().contains("at offset"), e.getMessage());
        }
    }

    @Test
    public void quoteRoundTrips() {
        String string = "a\"b\\c\n\u0001\u001f\u2028\u2029</script>\u00e9";
        String quoted = WebJson.quote(string);
        assertFalse(quoted.contains("\u2028") || quoted.contains("\u2029"), "JavaScript line terminators");
        assertEquals(string, WebJson.parse(quoted));
    }

    @Test
    public void writeRoundTrips() {
        var map = new LinkedHashMap<String, Object>();
        map.put("b", Arrays.asList(1, 2.5, null, "x\n", List.of()));
        map.put("a", Map.of("c", true));
        String json = WebJson.write(map);
        assertEquals("{\"b\":[1,2.5,null,\"x\\n\",[]],\"a\":{\"c\":true}}", json);
        assertEquals(map, WebJson.parse(json));
    }

    @Test
    public void writeNumbersAsJsonStringify() {
        assertEquals("2", WebJson.write(2.0));
        assertEquals("-3", WebJson.write(-3f));
        assertEquals("1234567890123", WebJson.write(1234567890123L));
        assertEquals("1.0E20", WebJson.write(1e20));
        assertEquals("null", WebJson.write(Double.NaN));
        assertEquals("null", WebJson.write(Double.NEGATIVE_INFINITY));
        assertEquals(1e20, WebJson.parse(WebJson.write(1e20)));
    }

    @Test
    public void writeRejectsOtherValues() {
        var e = assertThrows(IllegalArgumentException.class, () -> WebJson.write(List.of(new Object())));
        assertEquals("unsupported value java.lang.Object", e.getMessage());
    }

}
