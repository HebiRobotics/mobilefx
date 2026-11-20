package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.web.WebEngine.*;

/**
 * Alert, confirm and prompt follow JavaFX's handler semantics and tell the native which handlers are set
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebDialogTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createEngine() {
        FxTester.runAndWait(() -> engine = new WebEngine(1000));
    }

    @Test
    public void alertTellsTheHandler() {
        FxTester.runAndWait(() -> {
            var events = new ArrayList<WebEvent<String>>();
            engine.setOnAlert(events::add);
            assertAnswer(1, null, engine.answerDialog(DIALOG_ALERT, "hi", null));
            assertEquals(1, events.size());
            assertSame(WebEvent.ALERT, events.get(0).getEventType());
            assertSame(engine, events.get(0).getSource());
            assertEquals("hi", events.get(0).getData());
            assertNotNull(events.get(0).toString());
        });
    }

    @Test
    public void confirmAnswersTheBoolean() {
        FxTester.runAndWait(() -> {
            var messages = new ArrayList<String>();
            List<Boolean> results = new ArrayList<>(List.of(true, false));
            results.add(null);
            engine.setConfirmHandler(message -> {
                messages.add(message);
                return results.remove(0);
            });
            assertAnswer(1, null, engine.answerDialog(DIALOG_CONFIRM, "sure?", null));
            assertAnswer(0, null, engine.answerDialog(DIALOG_CONFIRM, "sure?", null));
            assertAnswer(0, null, engine.answerDialog(DIALOG_CONFIRM, "sure?", null));
            assertEquals(List.of("sure?", "sure?", "sure?"), messages);
        });
    }

    @Test
    public void promptAnswersTheText() {
        FxTester.runAndWait(() -> {
            var data = new ArrayList<PromptData>();
            engine.setPromptHandler(prompt -> {
                data.add(prompt);
                return data.size() == 1 ? "text" : null;
            });
            assertAnswer(1, "text", engine.answerDialog(DIALOG_PROMPT, "name?", "def"));
            assertAnswer(0, null, engine.answerDialog(DIALOG_PROMPT, "name?", null));
            assertEquals("name?", data.get(0).getMessage());
            assertEquals("def", data.get(0).getDefaultValue());
            assertNull(data.get(1).getDefaultValue());
            assertNotNull(data.get(0).toString());
        });
    }

    @Test
    public void missingHandlerAnswersCancelled() {
        FxTester.runAndWait(() -> {
            assertAnswer(0, null, engine.answerDialog(DIALOG_ALERT, "hi", null));
            assertAnswer(0, null, engine.answerDialog(DIALOG_CONFIRM, "sure?", null));
            assertAnswer(0, null, engine.answerDialog(DIALOG_PROMPT, "name?", ""));
            engine.dialogRequested(1, DIALOG_PROMPT, "name?", "");
        });
    }

    @Test
    public void throwingHandlerAnswersCancelledAndReports() {
        FxTester.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("handler");
                engine.setConfirmHandler(message -> {
                    throw failure;
                });
                assertAnswer(0, null, engine.answerDialog(DIALOG_CONFIRM, "sure?", null));
                engine.dialogRequested(1, DIALOG_CONFIRM, "sure?", null);
                assertEquals(List.of(failure, failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    @Test
    public void maskHasTheSetHandlers() {
        FxTester.runAndWait(() -> {
            for (int mask = 0; mask < 8; mask++) {
                engine.setOnAlert((mask & 1) != 0 ? event -> { } : null);
                engine.setConfirmHandler((mask & 2) != 0 ? message -> true : null);
                engine.setPromptHandler((mask & 4) != 0 ? prompt -> "" : null);
                assertEquals(mask, engine.dialogMask());
            }
        });
    }

    private static void assertAnswer(int ok, String text, WebEngine.DialogAnswer answer) {
        assertEquals(ok, answer.ok, "ok");
        assertEquals(text, answer.text, "text");
    }

    private WebEngine engine;

}
