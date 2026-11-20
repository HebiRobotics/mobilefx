package us.hebi.mobilefx.web;

import javafx.concurrent.Worker.State;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An HTTP error is only reported, a gone process also fails the running load and cancels the open scripts
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebErrorTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createEngine() {
        FxTester.runAndWait(() -> {
            engine = new WebEngine(1000);
            engine.setOnError(events::add);
        });
    }

    @Test
    public void httpErrorKeepsTheLoad() {
        FxTester.runAndWait(() -> {
            var worker = engine.getLoadWorker();
            engine.load("https://example.com/missing");
            engine.loadStarted("https://example.com/missing");
            engine.httpError("https://example.com/missing", 404);
            assertEquals(State.RUNNING, worker.getState(), "the server's page still loads");
            engine.loadFinished();
            assertEquals(State.SUCCEEDED, worker.getState());

            var event = events.get(0);
            assertEquals(WebErrorEvent.HTTP_ERROR, event.getEventType());
            assertEquals("https://example.com/missing", event.getUrl());
            assertEquals(404, event.getStatusCode());
            assertEquals("HTTP status 404", event.getMessage());
            assertNotNull(event.toString());
        });
    }

    @Test
    public void processGoneFailsTheLoadAndScripts() {
        FxTester.runAndWait(() -> {
            var worker = engine.getLoadWorker();
            engine.load("https://example.com");
            engine.loadStarted("https://example.com/");
            var script = engine.executeScript("1");
            engine.processGone();
            assertEquals(State.FAILED, worker.getState());
            assertEquals("web content process terminated", worker.getException().getMessage());
            assertTrue(script.isCancelled());

            var event = events.get(0);
            assertEquals(WebErrorEvent.PROCESS_TERMINATED, event.getEventType());
            assertEquals("https://example.com/", event.getUrl());
            assertEquals(0, event.getStatusCode());
            assertEquals("web content process terminated", event.getMessage());
        });
    }

    @Test
    public void processGoneWithoutLoadKeepsTheWorker() {
        FxTester.runAndWait(() -> {
            engine.processGone();
            assertEquals(State.READY, engine.getLoadWorker().getState());
            assertEquals(1, events.size());
        });
    }

    @Test
    public void noHandlerDropsTheEvents() {
        FxTester.runAndWait(() -> {
            engine.setOnError(null);
            engine.httpError("https://example.com/", 500);
            engine.processGone();
            assertTrue(events.isEmpty());
        });
    }

    @Test
    public void closedEngineFiresNothing() {
        FxTester.runAndWait(() -> {
            engine.close();
            engine.httpError("https://example.com/", 500);
            engine.processGone();
            assertTrue(events.isEmpty());
        });
    }

    @Test
    public void throwingHandlerIsReported() {
        FxTester.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("handler");
                engine.setOnError(event -> {
                    throw failure;
                });
                WebEngine.onProcessGone(null, 1000);
                assertEquals(List.of(failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    private WebEngine engine;
    private final List<WebErrorEvent> events = new ArrayList<>();

}
