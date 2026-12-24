package us.hebi.mobilefx.web;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page request gets the value or the error of the function as the reply, and the shim contains the function names
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebFunctionsTest {

    @Test
    public void repliesWithTheValue() {
        functions.put("echo", arg -> Collections.singletonMap("got", arg));
        assertEquals(List.of("{\"c\":1,\"v\":{\"got\":[1,\"a\"]}}"), call("{\"c\":1,\"f\":\"echo\",\"a\":[1,\"a\"]}"));
        assertEquals(List.of("{\"c\":2,\"v\":{\"got\":null}}"), call("{\"c\":2,\"f\":\"echo\"}"), "a missing argument");
    }

    @Test
    public void unknownNamesReject() {
        assertEquals(List.of("{\"c\":3,\"e\":\"no function missing\"}"), call("{\"c\":3,\"f\":\"missing\",\"a\":null}"));
    }

    @Test
    public void stagesReplyOnCompletion() {
        var later = new CompletableFuture<Object>();
        var failed = new CompletableFuture<Object>();
        functions.put("later", arg -> later);
        functions.put("failed", arg -> failed);
        assertEquals(List.of(), call("{\"c\":1,\"f\":\"later\"}"));
        call("{\"c\":2,\"f\":\"failed\"}");
        assertEquals(List.of(), replies);
        later.complete(2.5);
        failed.completeExceptionally(new IllegalStateException("offline"));
        assertEquals(List.of("{\"c\":1,\"v\":2.5}", "{\"c\":2,\"e\":\"offline\"}"), replies);
    }

    @Test
    public void exceptionsReject() {
        functions.put("fail", arg -> {
            throw new IllegalArgumentException("bad " + arg);
        });
        assertEquals(List.of("{\"c\":1,\"e\":\"bad x\"}"), call("{\"c\":1,\"f\":\"fail\",\"a\":\"x\"}"));
    }

    @Test
    public void errorsReject() {
        functions.put("deep", arg -> {
            throw new StackOverflowError("too deep");
        });
        assertEquals(List.of("{\"c\":1,\"e\":\"too deep\"}"), call("{\"c\":1,\"f\":\"deep\"}"));
    }

    @Test
    public void badCallsGetNoReply() {
        for (String message : List.of("null", "1", "[]", "{\"c\":1,\"f\":2}", "{")) {
            assertEquals(List.of(), call(message), message);
        }
    }

    @Test
    public void unsupportedValuesReject() {
        functions.put("object", arg -> new Object());
        assertEquals(List.of("{\"c\":1,\"e\":\"unsupported value java.lang.Object\"}"), call("{\"c\":1,\"f\":\"object\"}"));
    }

    @Test
    public void scriptNamesTheFunctions() {
        assertNull(functions.createScript());
        functions.put("first", arg -> null);
        functions.put("second", arg -> null);
        functions.put("first", arg -> 1);
        assertTrue(functions.createScript().contains("[\"first\",\"second\"].forEach"), functions.createScript());
        functions.remove("first");
        functions.remove("unknown");
        assertTrue(functions.createScript().contains("[\"second\"].forEach"), functions.createScript());
        functions.remove("second");
        assertNull(functions.createScript());
    }

    @Test
    public void namesAreIdentifiers() {
        for (String name : List.of("a", "_", "$x1", "Ab_9")) {
            functions.put(name, arg -> null);
        }
        for (String name : new String[]{null, "", "1a", "a-b", "a.b", "a b", "é"}) {
            assertThrows(IllegalArgumentException.class, () -> functions.put(name, arg -> null), name);
        }
    }

    private List<String> call(String message) {
        replies.clear();
        functions.call(message, replies::add);
        return replies;
    }

    private final WebFunctions functions = new WebFunctions();
    private final List<String> replies = new ArrayList<>();

}
