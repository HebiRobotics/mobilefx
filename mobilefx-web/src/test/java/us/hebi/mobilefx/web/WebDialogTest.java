package us.hebi.mobilefx.web;

import javafx.event.EventType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.web.WebDialogEvent.*;

/**
 * Alert, confirm and prompt reach the handler as one event, which is answered once, now or later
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
        FxTester.runAndWait(() -> {
            view = new WebView(1000);
            engine = view.engine();
        });
    }

    @Test
    public void handlerSeesTypeMessageAndDefault() {
        FxTester.runAndWait(() -> {
            var events = new ArrayList<WebDialogEvent>();
            view.setOnDialog(events::add);
            request(ALERT, "hi", "ignored");
            request(CONFIRM, "sure?", null);
            request(PROMPT, "name?", "def");
            assertEquals(List.of(ALERT, CONFIRM, PROMPT), events.stream().map(WebDialogEvent::getEventType).toList());
            assertSame(view, events.get(0).getSource());
            assertEquals("hi", events.get(0).getMessage());
            assertNull(events.get(0).getDefaultValue());
            assertEquals("def", events.get(2).getDefaultValue());
            assertNotNull(events.get(2).toString());
            events.forEach(WebDialogEvent::cancel);
        });
    }

    @Test
    public void answersCarryOkAndThePromptsText() {
        FxTester.runAndWait(() -> {
            view.setOnDialog(event -> event.confirm("text"));
            assertEquals(List.of("ok null"), request(ALERT, "hi", null));
            assertEquals(List.of("ok null"), request(CONFIRM, "sure?", null));
            assertEquals(List.of("ok text"), request(PROMPT, "name?", "def"));
            view.setOnDialog(WebDialogEvent::confirm);
            assertEquals(List.of("ok def"), request(PROMPT, "name?", "def"));
            assertEquals(List.of("ok "), request(PROMPT, "name?", null));
            view.setOnDialog(event -> event.confirm(null));
            assertEquals(List.of("ok "), request(PROMPT, "name?", "def"));
            view.setOnDialog(WebDialogEvent::cancel);
            assertEquals(List.of("cancel null"), request(CONFIRM, "sure?", null));
            assertEquals(List.of("cancel null"), request(PROMPT, "name?", "def"));
        });
    }

    @Test
    public void answerGivenLater() {
        var events = new ArrayList<WebDialogEvent>();
        var answers = FxTester.runAndWait(() -> {
            view.setOnDialog(events::add);
            return request(PROMPT, "name?", "def");
        });
        FxTester.runAndWait(() -> {
            assertEquals(List.of(), answers);
            events.get(0).confirm("later");
            assertEquals(List.of("ok later"), answers);
        });
    }

    @Test
    public void secondAnswerDoesNothing() {
        FxTester.runAndWait(() -> {
            view.setOnDialog(event -> {
                event.cancel();
                event.confirm("text");
                ((WebDialogEvent) event.copyFor(view, null)).confirm();
            });
            assertEquals(List.of("cancel null"), request(PROMPT, "name?", "def"));
        });
    }

    @Test
    public void answersOffTheFxThreadFail() {
        var event = new WebDialogEvent(view, ALERT, "hi", null, (ok, text) -> fail());
        assertThrows(IllegalStateException.class, event::confirm);
    }

    @Test
    public void missingHandlerOrClosedEngineCancels() {
        FxTester.runAndWait(() -> {
            assertEquals(List.of("cancel null"), request(PROMPT, "name?", ""));
            engine.dialogRequested(1, 2, "name?", "");
            var events = new ArrayList<WebDialogEvent>();
            view.setOnDialog(events::add);
            engine.dialogRequested(2, 1, "sure?", null);
            view.close();
            events.get(0).confirm();
            engine.dialogRequested(3, 1, "sure?", null);
            assertEquals(1, events.size());
        });
    }

    @Test
    public void throwingHandlerCancelsAndReports() {
        FxTester.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("handler");
                view.setOnDialog(event -> {
                    throw failure;
                });
                assertEquals(List.of("cancel null"), request(CONFIRM, "sure?", null));
                engine.dialogRequested(1, 1, "sure?", null);
                assertEquals(List.of(failure, failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    // the answers as "ok text" or "cancel text"
    private List<String> request(EventType<WebDialogEvent> type, String message, String defaultValue) {
        var answers = new ArrayList<String>();
        engine.requestDialog(type, message, defaultValue, (ok, text) -> answers.add((ok ? "ok " : "cancel ") + text));
        return answers;
    }

    private WebView view;
    private WebEngine engine;

}
