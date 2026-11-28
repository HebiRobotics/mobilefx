package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.host.internal.FxThread;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An HTTP error is only reported, a gone process also ends the running load and cancels the open scripts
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
            view = new WebView(1000);
            engine = view.engine();
            view.setOnError(events::add);
        });
    }

    @Test
    public void httpErrorKeepsTheLoad() {
        FxTester.runAndWait(() -> {
            var finished = new ArrayList<String>();
            view.setOnPageFinished(event -> finished.add(event.getUrl()));
            view.load("https://example.com/missing");
            engine.loadStarted("https://example.com/missing");
            engine.httpError("https://example.com/missing", 404);
            assertTrue(view.isLoading(), "the server's page still loads");
            engine.loadFinished("https://example.com/missing");
            assertEquals(List.of("https://example.com/missing"), finished);
            assertEquals(1, events.size());

            var event = events.get(0);
            assertEquals(WebErrorEvent.HTTP_ERROR, event.getEventType());
            assertEquals("https://example.com/missing", event.getUrl());
            assertEquals(404, event.getStatusCode());
            assertEquals("HTTP status 404", event.getMessage());
            assertEquals(WebErrorEvent.Reason.OTHER, event.getReason());
            assertNotNull(event.toString());
        });
    }

    @Test
    public void loadFailedCarriesCodeAndReason() {
        FxTester.runAndWait(() -> {
            view.load("https://expired.example.com");
            engine.loadStarted("https://expired.example.com/");
            engine.loadFailed(false, "https://expired.example.com/", "certificate error", WebErrorEvent.IOS_URL, -1201);
            assertFalse(view.isLoading());
            assertEquals(1, events.size());

            var event = events.get(0);
            assertEquals(WebErrorEvent.LOAD_FAILED, event.getEventType());
            assertEquals(-1201, event.getErrorCode());
            assertEquals(WebErrorEvent.Reason.CERTIFICATE, event.getReason());
            assertEquals(0, event.getStatusCode());
        });
    }

    @Test
    public void reasonOfMapsTheNativeCodes() {
        assertEquals(WebErrorEvent.Reason.HOST_LOOKUP, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID, -2));
        assertEquals(WebErrorEvent.Reason.CONNECT, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID, -7));
        assertEquals(WebErrorEvent.Reason.TIMEOUT, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID, -8));
        assertEquals(WebErrorEvent.Reason.CERTIFICATE, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID, -11));
        assertEquals(WebErrorEvent.Reason.BAD_URL, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID, -10));
        assertEquals(WebErrorEvent.Reason.OTHER, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID, -1));

        assertEquals(WebErrorEvent.Reason.CERTIFICATE, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID_SSL, 3));
        assertEquals(WebErrorEvent.Reason.CERTIFICATE, WebErrorEvent.reasonOf(WebErrorEvent.ANDROID_SSL, 0));

        assertEquals(WebErrorEvent.Reason.HOST_LOOKUP, WebErrorEvent.reasonOf(WebErrorEvent.IOS_URL, -1003));
        assertEquals(WebErrorEvent.Reason.CONNECT, WebErrorEvent.reasonOf(WebErrorEvent.IOS_URL, -1009));
        assertEquals(WebErrorEvent.Reason.TIMEOUT, WebErrorEvent.reasonOf(WebErrorEvent.IOS_URL, -1001));
        assertEquals(WebErrorEvent.Reason.CERTIFICATE, WebErrorEvent.reasonOf(WebErrorEvent.IOS_URL, -1202));
        assertEquals(WebErrorEvent.Reason.CERTIFICATE, WebErrorEvent.reasonOf(WebErrorEvent.IOS_URL, -1206));
        assertEquals(WebErrorEvent.Reason.BAD_URL, WebErrorEvent.reasonOf(WebErrorEvent.IOS_URL, -1000));
        assertEquals(WebErrorEvent.Reason.OTHER, WebErrorEvent.reasonOf(WebErrorEvent.IOS_URL, -999));

        assertEquals(WebErrorEvent.Reason.OTHER, WebErrorEvent.reasonOf(WebErrorEvent.IOS_OTHER, -1202));
    }

    @Test
    public void processGoneEndsTheLoadAndScripts() {
        FxTester.runAndWait(() -> {
            view.load("https://example.com");
            engine.loadStarted("https://example.com/");
            var script = view.executeScript("1");
            engine.processGone();
            assertFalse(view.isLoading());
            assertTrue(script.isCancelled());
            assertEquals(1, events.size(), "no LOAD_FAILED besides");

            var event = events.get(0);
            assertEquals(WebErrorEvent.PROCESS_TERMINATED, event.getEventType());
            assertEquals("https://example.com/", event.getUrl());
            assertEquals(0, event.getStatusCode());
            assertEquals("web content process terminated", event.getMessage());
        });
    }

    @Test
    public void processGoneWithoutLoadIsOnlyReported() {
        FxTester.runAndWait(() -> {
            engine.processGone();
            assertFalse(view.isLoading());
            assertEquals(1, events.size());
        });
    }

    @Test
    public void noHandlerDropsTheEvents() {
        FxTester.runAndWait(() -> {
            view.setOnError(null);
            engine.httpError("https://example.com/", 500);
            engine.processGone();
            assertTrue(events.isEmpty());
        });
    }

    @Test
    public void closedEngineFiresNothing() {
        FxTester.runAndWait(() -> {
            view.close();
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
                view.setOnError(event -> {
                    throw failure;
                });
                FxThread.onFx(engine::processGone);
                assertEquals(List.of(failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    private WebView view;
    private WebEngine engine;
    private final List<WebErrorEvent> events = new ArrayList<>();

}
