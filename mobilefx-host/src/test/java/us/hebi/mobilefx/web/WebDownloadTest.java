package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import us.hebi.mobilefx.host.internal.FxThread;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A download is only reported, dropped without a handler and once closed
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebDownloadTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void createEngine() {
        FxTestToolkit.runAndWait(() -> {
            view = new WebView(1000);
            engine = view.getEngine();
            view.setOnDownload(events::add);
        });
    }

    @FxTest
    public void handlerSeesTheFile() {
        engine.downloadStarted("https://example.com/report.pdf", "application/pdf", "report.pdf", 1234);
        engine.downloadStarted("blob:https://example.com/1", null, null, -1);

        var event = events.get(0);
        assertEquals(WebDownloadEvent.DOWNLOAD, event.getEventType());
        assertEquals("https://example.com/report.pdf", event.getUrl());
        assertEquals("application/pdf", event.getContentType());
        assertEquals("report.pdf", event.getSuggestedName());
        assertEquals(1234, event.getContentLength());
        assertNotNull(event.toString());

        var unknown = events.get(1);
        assertNull(unknown.getContentType());
        assertNull(unknown.getSuggestedName());
        assertEquals(-1, unknown.getContentLength());
    }

    @FxTest
    public void noHandlerDropsTheEvent() {
        view.setOnDownload(null);
        engine.downloadStarted("https://example.com/a.zip", "application/zip", "a.zip", 10);
        assertTrue(events.isEmpty());
    }

    @FxTest
    public void closedEngineFiresNothing() {
        view.close();
        engine.downloadStarted("https://example.com/a.zip", "application/zip", "a.zip", 10);
        assertTrue(events.isEmpty());
    }

    @FxTest
    public void throwingHandlerIsReported() {
        var thread = Thread.currentThread();
        var previous = thread.getUncaughtExceptionHandler();
        var reported = new ArrayList<Throwable>();
        thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
        try {
            var failure = new IllegalStateException("handler");
            view.setOnDownload(event -> {
                throw failure;
            });
            FxThread.runOnFx(() -> engine.downloadStarted("https://example.com/a.zip", "application/zip", "a.zip", 10));
            assertEquals(List.of(failure), reported);
        } finally {
            thread.setUncaughtExceptionHandler(previous);
        }
    }

    private WebView view;
    private WebEngine engine;
    private final List<WebDownloadEvent> events = new ArrayList<>();

}
