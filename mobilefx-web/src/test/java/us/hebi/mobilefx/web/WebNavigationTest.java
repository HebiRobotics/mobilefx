package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The navigation handler allows on TRUE, null or none, denies on FALSE or a throw, and leaves the load to the natives.
 * Back and forward follow the natives' flags until close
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
        FxTester.runAndWait(() -> {
            view = new WebView(1000);
            engine = view.engine();
        });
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
            view.setNavigationHandler(request -> requests.add(request));
            assertNotNull(view.getNavigationHandler());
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
                view.setNavigationHandler(request -> {
                    throw failure;
                });
                assertFalse(WebEngine.allows(view.getNavigationHandler(), new NavigationRequest("https://example.com/", false)));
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
            view.setNavigationHandler(request -> !request.getUrl().contains("foreign"));
            view.load("https://example.com");
            engine.loadStarted("https://example.com/");
            engine.navigationRequested(1, "https://foreign.example/", true);
            assertTrue(view.isLoading(), "a denied tap leaves the page loading");
        });
    }

    @Test
    public void denialWithoutLoadStartsNone() {
        FxTester.runAndWait(() -> {
            view.setNavigationHandler(request -> false);
            engine.navigationRequested(1, "tel:123", true);
            assertFalse(view.isLoading());
        });
    }

    @Test
    public void backForwardFollowsTheNatives() {
        FxTester.runAndWait(() -> {
            var changes = new ArrayList<String>();
            view.canGoBackProperty().addListener((obs, old, value) -> changes.add("back " + value));
            view.canGoForwardProperty().addListener((obs, old, value) -> changes.add("forward " + value));
            engine.backForwardChanged(true, false);
            engine.backForwardChanged(true, false);
            assertTrue(view.canGoBack());
            assertFalse(view.canGoForward());
            engine.backForwardChanged(false, true);
            view.close();
            engine.backForwardChanged(true, true);
            assertEquals(List.of("back true", "back false", "forward true", "forward false"), changes);
        });
    }

    @Test
    public void goWithoutPageDoesNothing() {
        FxTester.runAndWait(() -> {
            view.goBack();
            view.goForward();
            view.close();
            view.goBack();
            assertFalse(view.canGoBack());
            assertFalse(view.canGoForward());
        });
    }

    private WebView view;
    private WebEngine engine;

}
