package us.hebi.mobilefx.web;

import javafx.application.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loading, progress, and the page events follow the native events, and the view can only be used on the FX thread
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebEngineTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void createEngine() {
        FxTestToolkit.runAndWait(() -> {
            // a made up view id: the natives do nothing on the JVM, so loads and scripts wait for the events handed in
            view = new WebView(1000);
            engine = view.getEngine();
            desktop = new WebView();
            view.setOnPageStarted(event -> started.add(event.getUrl()));
            view.setOnPageFinished(event -> finished.add(event.getUrl()));
            view.setOnError(errors::add);
            desktop.setOnError(errors::add);
        });
    }

    @FxTest
    public void loadFollowsTheNativeEvents() {
        view.load("https://example.com");
        assertTrue(view.isLoading(), "from the request");
        engine.loadStarted("https://example.com/");
        assertTrue(view.isLoading());
        assertEquals("https://example.com/", view.getUrl());
        assertEquals(List.of("https://example.com/"), started);
        engine.handleProgressChanged(0.25);
        assertEquals(0.25, view.getProgress());
        engine.handleProgressChanged(1.5);
        assertEquals(1, view.getProgress(), "clamped");
        engine.loadFinished("https://example.com/");
        assertFalse(view.isLoading());
        assertEquals(List.of("https://example.com/"), finished);
        assertTrue(errors.isEmpty());
    }

    @FxTest
    public void replacedLoadKeepsLoading() {
        view.load("https://example.com/a");
        view.load("https://example.com/b");
        assertTrue(view.isLoading(), "before the native starts it");
        assertTrue(started.isEmpty());
        engine.loadStarted("https://example.com/b");
        engine.loadFinished("https://example.com/b");
        assertFalse(view.isLoading());
        assertEquals(List.of("https://example.com/b"), finished);
    }

    @FxTest
    public void eachLoadStartsAgain() {
        view.loadContent("<p>one</p>");
        engine.loadStarted("about:blank");
        engine.loadFinished("about:blank");
        view.reload();
        engine.loadStarted("about:blank");
        assertEquals(0, view.getProgress(), "reset");
        engine.loadFinished("about:blank");
        engine.loadStarted("https://example.com/link");
        assertTrue(view.isLoading(), "a link the page follows too");
        assertEquals(List.of("about:blank", "about:blank", "https://example.com/link"), started);
        assertEquals(List.of("about:blank", "about:blank"), finished);
    }

    @FxTest
    public void failedFiresLoadFailed() {
        view.load("https://example.invalid");
        engine.loadStarted("https://example.invalid/");
        engine.loadFailed(false, "https://example.invalid/", "host not found", WebErrorEvent.ANDROID, 0);
        assertFalse(view.isLoading());
        assertTrue(finished.isEmpty());
        var event = errors.getFirst();
        assertEquals(WebErrorEvent.LOAD_FAILED, event.getEventType());
        assertEquals("https://example.invalid/", event.getUrl());
        assertEquals("host not found", event.getMessage());
        assertEquals(0, event.getStatusCode());
    }

    @FxTest
    public void cancelledFiresNothing() {
        view.load("https://example.com");
        engine.loadStarted("https://example.com/");
        engine.loadFailed(true, "https://example.com/", "cancelled", WebErrorEvent.ANDROID, 0);
        assertFalse(view.isLoading());
        assertTrue(errors.isEmpty());
        assertTrue(finished.isEmpty());
    }

    @FxTest
    public void stopLoadingIgnoresTheRestOfThatLoad() {
        view.stopLoading();
        view.load("https://example.com");
        engine.loadStarted("https://example.com/");
        engine.handleProgressChanged(0.5);
        view.stopLoading();
        assertFalse(view.isLoading());
        engine.handleProgressChanged(0.9);
        engine.loadFinished("https://example.com/");
        engine.loadFailed(false, "https://example.com/", "late", WebErrorEvent.ANDROID, 0);
        assertEquals(0.5, view.getProgress());
        assertTrue(finished.isEmpty());
        assertTrue(errors.isEmpty());
        engine.loadStarted("https://example.com/");
        assertTrue(view.isLoading(), "the next load");
    }

    @FxTest
    public void titleAndUrl() {
        assertNull(view.getTitle());
        engine.handleTitleChanged("Example");
        assertEquals("Example", view.getTitle());
        engine.handleUrlChanged("https://example.com/#top");
        assertEquals("https://example.com/#top", view.getUrl());
        assertTrue(view.isJavaScriptEnabled());
        assertFalse(view.isAutoplay(), "media waits for a tap");
        assertNull(view.getUserAgent(), "the platform's");
    }

    @FxTest
    public void loadStartedClearsTheTitle() {
        engine.handleTitleChanged("Example");
        view.load("https://example.com/other");
        assertEquals("Example", view.getTitle(), "until the load starts");
        engine.loadStarted("https://example.com/other");
        assertNull(view.getTitle());
    }

    @FxTest
    public void reloadWithoutAPageDoesNothing() {
        desktop.reload();
        assertTrue(errors.isEmpty(), "no failed load either");
    }

    @FxTest
    public void reloadRepeatsAFailedFirstLoad() {
        view.load("https://example.invalid", Map.of("X-Test", "1"));
        engine.loadFailed(false, "https://example.invalid/", "host not found", WebErrorEvent.ANDROID, 0);
        engine.handleUrlChanged(null);
        assertFalse(view.isLoading());
        view.reload();
        assertTrue(view.isLoading(), "loads it again");
    }

    @FxTest
    public void reloadRepeatsTheLastReportedUrl() {
        desktop.load("https://example.com/a", Map.of("X-Test", "1"));
        desktop.getEngine().loadStarted("https://example.com/b");
        desktop.getEngine().handleUrlChanged(null);
        errors.clear();
        desktop.reload();
        assertEquals("https://example.com/b", errors.getFirst().getUrl(), "the desktop fails the load at once");
    }

    @FxTest
    public void eventsAfterCloseAreIgnored() {
        view.load("https://example.com");
        view.close();
        engine.loadStarted("https://example.com/");
        engine.handleTitleChanged("Example");
        engine.handleUrlChanged("https://example.com/");
        assertFalse(view.isLoading());
        assertTrue(started.isEmpty());
        assertNull(view.getTitle());
        assertNull(view.getUrl());
        view.reload();
        view.close();
    }

    @FxTest
    public void closeCancelsTheLoad() {
        view.load("https://example.com");
        engine.loadStarted("https://example.com/");
        view.close();
        assertFalse(view.isLoading());
    }

    @FxTest
    public void closeFromAUrlListenerEndsTheLoad() {
        view.load("https://example.com");
        view.urlProperty().addListener((observable, oldUrl, url) -> view.close());
        engine.loadStarted("https://example.com/");
        assertFalse(view.isLoading());
        assertTrue(started.isEmpty());
    }

    @Test
    public void otherThreadsThrow() {
        assertThrows(IllegalStateException.class, () -> view.load("https://example.com"));
        assertThrows(IllegalStateException.class, () -> view.loadContent("<p>one</p>"));
        assertThrows(IllegalStateException.class, () -> view.reload());
        assertThrows(IllegalStateException.class, () -> view.setJavaScriptEnabled(false));
        assertThrows(IllegalStateException.class, () -> view.setAutoplay(true));
        assertThrows(IllegalStateException.class, () -> view.stopLoading());
        assertThrows(IllegalStateException.class, WebView::new);
        assertThrows(IllegalStateException.class, () -> view.executeScript("1"));
        assertThrows(IllegalStateException.class, () -> view.addFunction("f", arg -> null));
        assertThrows(IllegalStateException.class, () -> view.removeFunction("f"));
    }

    @FxTest
    public void functionNamesAreIdentifiers() {
        view.addFunction("ok", arg -> arg);
        desktop.addFunction("ok", arg -> arg);
        assertThrows(IllegalArgumentException.class, () -> view.addFunction("not ok", arg -> arg));
        view.removeFunction("ok");
        view.removeFunction("unknown");
    }

    @Test
    public void scriptResultsArePlainValues() throws Exception {
        var result = FxTestToolkit.runAndWait(() -> {
            var future = view.executeScript("[1, 2.5, 'a']");
            assertFalse(future.isDone());
            engine.handleScriptFinished(1, WebJson.quote("{\"v\":[1,2.5,\"a\"]}"), null);
            return future;
        });
        assertEquals(List.of(1, 2.5, "a"), result.get());
        assertNull(FxTestToolkit.runAndWait(() -> {
            var future = view.executeScript("undefined");
            engine.handleScriptFinished(2, WebJson.quote("{\"v\":null}"), null);
            return future;
        }).get());
    }

    @FxTest
    public void scriptErrorsCompleteExceptionally() {
        var thrown = view.executeScript("missing()");
        var noView = view.executeScript("1");
        engine.handleScriptFinished(1, WebJson.quote("{\"e\":\"missing is not defined\"}"), null);
        engine.handleScriptFinished(2, null, "no web view");
        assertEquals("missing is not defined", thrown.exceptionNow().getMessage());
        assertEquals("no web view", noView.exceptionNow().getMessage());
    }

    @FxTest
    public void badScriptResultsCompleteExceptionally() {
        var future = view.executeScript("1");
        engine.handleScriptFinished(1, WebJson.quote("null"), null);
        assertTrue(future.exceptionNow().getMessage().startsWith("bad script result"), future.exceptionNow().getMessage());
    }

    @FxTest
    public void loadAndCloseCancelOpenScripts() {
        var beforeLoad = view.executeScript("1");
        engine.loadStarted("https://example.com/");
        assertTrue(beforeLoad.isCancelled());
        engine.handleScriptFinished(1, WebJson.quote("{\"v\":1}"), null);
        assertTrue(beforeLoad.isCancelled(), "a late result is ignored");
        var beforeClose = view.executeScript("2");
        view.close();
        assertTrue(beforeClose.isCancelled());
        assertTrue(view.executeScript("3").isCancelled(), "after close");
    }

    @FxTest
    public void waitingOnTheFxThreadThrows() {
        var future = view.executeScript("1");
        assertThrows(IllegalStateException.class, future::get);
        assertThrows(IllegalStateException.class, () -> future.get(1, TimeUnit.SECONDS));
        assertThrows(IllegalStateException.class, future::join);
        engine.handleScriptFinished(1, WebJson.quote("{\"v\":1}"), null);
        assertEquals(1, future.join(), "once done");
    }

    @FxTest
    public void waitingOnADependentFutureThrows() {
        var future = view.executeScript("1").thenApply(value -> value);
        assertThrows(IllegalStateException.class, future::join);
        engine.handleScriptFinished(1, WebJson.quote("{\"v\":1}"), null);
        assertEquals(1, future.join(), "once done");
    }

    @FxTest
    public void desktopFails() {
        assertInstanceOf(UnsupportedOperationException.class, desktop.executeScript("1").exceptionNow());
        desktop.load("https://example.com");
        var event = errors.getFirst();
        assertEquals(WebErrorEvent.LOAD_FAILED, event.getEventType());
        assertEquals("https://example.com", event.getUrl());
        assertEquals("no web view on the desktop", event.getMessage());
        assertFalse(desktop.isLoading());
    }

    @FxTest
    public void loadWithHeaders() {
        view.load("https://example.com", null);
        view.load("https://example.com", Map.of());
        view.load("https://example.com", Map.of("Authorization", "Bearer token"));
        engine.loadStarted("https://example.com/");
        assertTrue(view.isLoading(), "the natives load it");
        desktop.load("https://example.com", Map.of("Authorization", "Bearer token"));
        assertEquals(WebErrorEvent.LOAD_FAILED, errors.getFirst().getEventType());
        assertEquals("https://example.com", errors.getFirst().getUrl());
        desktop.close();
        desktop.load("https://example.com", Map.of("Accept-Language", "de"));
        assertEquals(1, errors.size(), "nothing once closed");
    }

    @Test
    public void inspectableIsOffUntilSwitchedOn() {
        assertThrows(IllegalStateException.class, () -> WebView.setInspectable(true));
        FxTestToolkit.runAndWait(() -> {
            assertFalse(WebView.isInspectable());
            try {
                WebView.setInspectable(true);
                assertTrue(WebView.isInspectable());
            } finally {
                WebView.setInspectable(false);
            }
            assertFalse(WebView.isInspectable());
        });
    }

    @FxTest
    public void postAForm() {
        // the body is pinned for the natives, which only an image can
        assertThrows(NullPointerException.class, () -> view.post(null, null));
        desktop.post("https://example.com/form", "a=1&b=2".getBytes(StandardCharsets.UTF_8));
        desktop.post("https://example.com/form", null);
        assertEquals(2, errors.size());
        assertEquals(WebErrorEvent.LOAD_FAILED, errors.getFirst().getEventType());
        assertEquals("https://example.com/form", errors.getFirst().getUrl());
        desktop.close();
        desktop.post("https://example.com/form", new byte[]{1});
        assertEquals(2, errors.size(), "nothing once closed");
    }

    @FxTest
    public void consoleMessagesCarryTheirLevel() {
        engine.handleConsoleMessage(0, "before a handler");
        var events = new ArrayList<WebConsoleEvent>();
        view.setOnConsoleMessage(events::add);
        for (int level = 0; level <= 5; level++) {
            engine.handleConsoleMessage(level, "message " + level);
        }
        assertEquals(List.of(WebConsoleEvent.LOG, WebConsoleEvent.DEBUG, WebConsoleEvent.INFO, WebConsoleEvent.WARNING,
                WebConsoleEvent.ERROR, WebConsoleEvent.LOG),
                events.stream().map(WebConsoleEvent::getEventType).toList());
        assertEquals("message 3", events.get(3).getMessage());
        assertSame(view, events.get(0).getSource());
        view.setOnConsoleMessage(null);
        engine.handleConsoleMessage(4, "after the handler");
        view.setOnConsoleMessage(events::add);
        view.close();
        engine.handleConsoleMessage(4, "after close");
        assertEquals(6, events.size());
    }

    @FxTest
    public void scrollsReachTheHandlerOnceEach() {
        engine.scrollChanged(0, 10);
        var events = new ArrayList<WebScrollEvent>();
        view.setOnScrollChanged(events::add);
        engine.scrollChanged(0, 10);
        engine.scrollChanged(0, 10);
        engine.scrollChanged(2.5, 120.5);
        assertEquals(2, events.size(), "the repeat is skipped");
        assertEquals(WebScrollEvent.SCROLL_CHANGED, events.get(1).getEventType());
        assertEquals(2.5, events.get(1).getScrollX());
        assertEquals(120.5, events.get(1).getScrollY());
        assertSame(view, events.get(0).getSource());
        view.setOnScrollChanged(null);
        engine.scrollChanged(0, 0);
        view.setOnScrollChanged(events::add);
        engine.scrollChanged(2.5, 120.5);
        assertEquals(3, events.size(), "a new handler hears the current offset");
        view.close();
        engine.scrollChanged(0, 0);
        assertEquals(3, events.size());
    }

    @Test
    public void scrollsFromAnotherThreadArriveAsTheLatestOnce() throws Exception {
        var events = new ArrayList<WebScrollEvent>();
        FxTestToolkit.runAndWait(() -> view.setOnScrollChanged(events::add));
        var busy = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                busy.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        engine.postScroll(0, 10);
        engine.postScroll(0, 20);
        engine.postScroll(1, 30);
        busy.countDown();
        FxTestToolkit.waitForEvents();
        engine.postScroll(1, 40);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(2, events.size(), "the busy FX thread hears the latest offset, a later one comes again");
            assertEquals(1, events.get(0).getScrollX());
            assertEquals(30, events.get(0).getScrollY());
            assertEquals(40, events.get(1).getScrollY());
        });
    }

    @AfterEach
    public void closeEngines() {
        FxTestToolkit.runAndWait(() -> {
            view.close();
            desktop.close();
        });
    }

    private WebView view;
    private WebEngine engine;
    private WebView desktop;
    private final List<String> started = new ArrayList<>();
    private final List<String> finished = new ArrayList<>();
    private final List<WebErrorEvent> errors = new ArrayList<>();

}
