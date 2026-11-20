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
 * The navigation handler allows on TRUE, null or none, denies on FALSE or a throw, and leaves the load to the natives
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebNavigationTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createEngine() {
        FxTester.runAndWait(() -> engine = new WebEngine(1000));
    }

    @Test
    public void handlerDecides() {
        var request = new NavigationRequest("https://example.com/", true);
        assertTrue(WebEngine.allows(null, request));
        assertTrue(WebEngine.allows(r -> true, request));
        assertTrue(WebEngine.allows(r -> null, request));
        assertFalse(WebEngine.allows(r -> false, request));
    }

    @Test
    public void handlerSeesTheRequest() {
        FxTester.runAndWait(() -> {
            var requests = new ArrayList<NavigationRequest>();
            engine.setNavigationHandler(request -> requests.add(request));
            assertNotNull(engine.getNavigationHandler());
            engine.navigationRequested(1, "mailto:someone@example.com", true);
            engine.navigationRequested(2, "https://example.com/", false);
            assertEquals("mailto:someone@example.com", requests.get(0).getUrl());
            assertTrue(requests.get(0).isUserGesture());
            assertFalse(requests.get(1).isUserGesture());
            assertEquals("NavigationRequest [url = https://example.com/, userGesture = false]", requests.get(1).toString());
        });
    }

    @Test
    public void throwingHandlerDeniesAndReports() {
        FxTester.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("handler");
                engine.setNavigationHandler(request -> {
                    throw failure;
                });
                assertFalse(WebEngine.allows(engine.getNavigationHandler(), new NavigationRequest("https://example.com/", false)));
                engine.navigationRequested(1, "https://example.com/", false);
                assertEquals(List.of(failure, failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    @Test
    public void denialKeepsTheRunningLoad() {
        FxTester.runAndWait(() -> {
            var worker = engine.getLoadWorker();
            engine.setNavigationHandler(request -> !request.getUrl().contains("foreign"));
            engine.load("https://example.com");
            engine.loadStarted("https://example.com/");
            engine.navigationRequested(1, "https://foreign.example/", true);
            assertEquals(State.RUNNING, worker.getState(), "a denied tap leaves the page loading");
        });
    }

    @Test
    public void denialWithoutLoadKeepsTheWorker() {
        FxTester.runAndWait(() -> {
            engine.setNavigationHandler(request -> false);
            engine.navigationRequested(1, "tel:123", true);
            assertEquals(State.READY, engine.getLoadWorker().getState());
        });
    }

    private WebEngine engine;

}
