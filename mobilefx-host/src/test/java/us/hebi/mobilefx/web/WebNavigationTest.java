package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A navigation is allowed if the handler returns TRUE or null, or if there is no handler. FALSE or an exception denies
 * it. The natives do the load, and back and forward follow their flags until the close.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebNavigationTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void createEngine() {
        FxTestToolkit.runAndWait(() -> {
            view = new WebView(1000);
            engine = view.getEngine();
        });
    }

    @Test
    public void handlerDecides() {
        var request = new WebNavigationRequest("https://example.com/", true);
        assertTrue(WebEngine.allows(null, request));
        assertTrue(WebEngine.allows(r -> true, request));
        assertTrue(WebEngine.allows(r -> null, request));
        assertFalse(WebEngine.allows(r -> false, request));
    }

    @FxTest
    public void handlerSeesTheRequest() {
        var requests = new ArrayList<WebNavigationRequest>();
        view.setNavigationHandler(request -> requests.add(request));
        assertNotNull(view.getNavigationHandler());
        engine.handleNavigationRequested(1, "mailto:someone@example.com", true);
        engine.handleNavigationRequested(2, "https://example.com/", false);
        assertEquals("mailto:someone@example.com", requests.get(0).getUrl());
        assertTrue(requests.get(0).isUserGesture());
        assertFalse(requests.get(1).isUserGesture());
        assertEquals("WebNavigationRequest [url = https://example.com/, userGesture = false]", requests.get(1).toString());
    }

    @FxTest
    public void throwingHandlerDeniesAndReports() {
        var thread = Thread.currentThread();
        var previous = thread.getUncaughtExceptionHandler();
        var reported = new ArrayList<Throwable>();
        thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
        try {
            var failure = new IllegalStateException("handler");
            view.setNavigationHandler(request -> {
                throw failure;
            });
            assertFalse(WebEngine.allows(view.getNavigationHandler(), new WebNavigationRequest("https://example.com/", false)));
            engine.handleNavigationRequested(1, "https://example.com/", false);
            assertEquals(List.of(failure, failure), reported);
        } finally {
            thread.setUncaughtExceptionHandler(previous);
        }
    }

    @FxTest
    public void denialKeepsTheRunningLoad() {
        view.setNavigationHandler(request -> !request.getUrl().contains("foreign"));
        view.load("https://example.com");
        engine.loadStarted("https://example.com/");
        engine.handleNavigationRequested(1, "https://foreign.example/", true);
        assertTrue(view.isLoading(), "a denied tap leaves the page loading");
    }

    @FxTest
    public void denialWithoutLoadStartsNone() {
        view.setNavigationHandler(request -> false);
        engine.handleNavigationRequested(1, "tel:123", true);
        assertFalse(view.isLoading());
    }

    @FxTest
    public void backForwardFollowsTheNatives() {
        var changes = new ArrayList<String>();
        view.canGoBackProperty().addListener((obs, old, value) -> changes.add("back " + value));
        view.canGoForwardProperty().addListener((obs, old, value) -> changes.add("forward " + value));
        engine.handleBackForwardChanged(true, false);
        engine.handleBackForwardChanged(true, false);
        assertTrue(view.canGoBack());
        assertFalse(view.canGoForward());
        engine.handleBackForwardChanged(false, true);
        view.close();
        engine.handleBackForwardChanged(true, true);
        assertEquals(List.of("back true", "back false", "forward true", "forward false"), changes);
    }

    @FxTest
    public void goWithoutPageDoesNothing() {
        view.goBack();
        view.goForward();
        view.close();
        view.goBack();
        assertFalse(view.canGoBack());
        assertFalse(view.canGoForward());
    }

    private WebView view;
    private WebEngine engine;

}
