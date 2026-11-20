package us.hebi.mobilefx.web;

import javafx.concurrent.Worker;
import javafx.concurrent.Worker.State;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The load worker follows the native's events as JavaFX's does, and the engine keeps to the FX thread
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebEngineTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createEngine() {
        FxTester.runAndWait(() -> {
            // a made up view id: the natives do nothing on the JVM, so loads and scripts wait for the events handed in
            engine = new WebEngine(1000);
            desktop = new WebEngine();
        });
        worker = engine.getLoadWorker();
    }

    @Test
    public void loadGoesThroughTheStates() {
        FxTester.runAndWait(() -> {
            var states = new ArrayList<State>();
            worker.stateProperty().addListener((obs, old, state) -> states.add(state));
            assertEquals(State.READY, worker.getState());
            engine.load("https://example.com");
            assertTrue(worker.isRunning(), "scheduled");
            engine.loadStarted("https://example.com/");
            assertEquals("https://example.com/", engine.getLocation());
            engine.progressed(0.25);
            assertEquals(25, worker.getWorkDone());
            assertEquals(100, worker.getTotalWork());
            assertEquals(0.25, worker.getProgress());
            engine.loadFinished();
            assertEquals(1, worker.getProgress());
            assertFalse(worker.isRunning());
            assertEquals(List.of(State.SCHEDULED, State.RUNNING, State.SUCCEEDED), states);
        });
    }

    @Test
    public void eachLoadIsScheduledAgain() {
        FxTester.runAndWait(() -> {
            engine.loadContent("<p>one</p>");
            engine.loadStarted("about:blank");
            engine.loadFinished();
            var states = new ArrayList<State>();
            worker.stateProperty().addListener((obs, old, state) -> states.add(state));
            engine.reload();
            assertEquals(-1, worker.getProgress(), "reset");
            engine.loadStarted("about:blank");
            engine.loadFinished();
            engine.loadStarted("https://example.com/link");
            assertEquals(List.of(State.SCHEDULED, State.RUNNING, State.SUCCEEDED, State.SCHEDULED, State.RUNNING), states,
                    "a link the page follows too");
        });
    }

    @Test
    public void failedHasTheMessage() {
        FxTester.runAndWait(() -> {
            engine.load("https://example.invalid");
            engine.loadStarted("https://example.invalid/");
            engine.loadFailed(false, "host not found");
            assertEquals(State.FAILED, worker.getState());
            assertEquals("host not found", worker.getException().getMessage());
            engine.load("https://example.com");
            assertNull(worker.getException(), "reset");
        });
    }

    @Test
    public void failedAsCancelledIsCancelled() {
        FxTester.runAndWait(() -> {
            engine.load("https://example.com");
            engine.loadStarted("https://example.com/");
            engine.loadFailed(true, "cancelled");
            assertEquals(State.CANCELLED, worker.getState());
            assertNull(worker.getException());
        });
    }

    @Test
    public void cancelIgnoresTheRestOfThatLoad() {
        FxTester.runAndWait(() -> {
            assertFalse(worker.cancel(), "nothing to cancel");
            engine.load("https://example.com");
            engine.loadStarted("https://example.com/");
            engine.progressed(0.5);
            assertTrue(worker.cancel());
            assertEquals(State.CANCELLED, worker.getState());
            assertFalse(worker.cancel());
            engine.progressed(0.9);
            engine.loadFinished();
            assertEquals(State.CANCELLED, worker.getState());
            assertEquals(0.5, worker.getProgress());
            engine.loadStarted("https://example.com/");
            assertEquals(State.RUNNING, worker.getState(), "the next load");
        });
    }

    @Test
    public void titleAndLocation() {
        FxTester.runAndWait(() -> {
            assertNull(engine.getTitle());
            engine.titleChanged("Example");
            assertEquals("Example", engine.getTitle());
            engine.locationChanged("https://example.com/#top");
            assertEquals("https://example.com/#top", engine.getLocation());
            assertTrue(engine.isJavaScriptEnabled());
            assertNull(engine.getUserAgent(), "the platform's");
        });
    }

    @Test
    public void loadStartedClearsTheTitle() {
        FxTester.runAndWait(() -> {
            engine.titleChanged("Example");
            engine.load("https://example.com/other");
            assertEquals("Example", engine.getTitle(), "until the load starts");
            engine.loadStarted("https://example.com/other");
            assertNull(engine.getTitle());
        });
    }

    @Test
    public void reloadWithoutAPageDoesNothing() {
        FxTester.runAndWait(() -> {
            engine.reload();
            assertEquals(State.READY, worker.getState());
        });
    }

    @Test
    public void eventsAfterCloseAreIgnored() {
        FxTester.runAndWait(() -> {
            engine.load("https://example.com");
            engine.close();
            engine.loadStarted("https://example.com/");
            engine.titleChanged("Example");
            engine.locationChanged("https://example.com/");
            assertEquals(State.CANCELLED, worker.getState());
            assertNull(engine.getTitle());
            assertNull(engine.getLocation());
            engine.reload();
            engine.close();
        });
    }

    @Test
    public void closeCancelsTheLoadAndUnregisters() {
        FxTester.runAndWait(() -> {
            assertSame(engine, WebEngine.lookup(1000));
            engine.load("https://example.com");
            engine.loadStarted("https://example.com/");
            engine.close();
            assertEquals(State.CANCELLED, worker.getState());
            assertFalse(worker.isRunning());
            assertNull(WebEngine.lookup(1000));
        });
    }

    @Test
    public void otherThreadsThrow() {
        assertThrows(IllegalStateException.class, () -> engine.load("https://example.com"));
        assertThrows(IllegalStateException.class, () -> engine.loadContent("<p>one</p>"));
        assertThrows(IllegalStateException.class, () -> engine.reload());
        assertThrows(IllegalStateException.class, () -> engine.setJavaScriptEnabled(false));
        assertThrows(IllegalStateException.class, () -> worker.cancel());
        assertThrows(IllegalStateException.class, WebEngine::new);
        assertThrows(IllegalStateException.class, () -> engine.executeScript("1"));
        assertThrows(IllegalStateException.class, () -> engine.addFunction("f", arg -> null));
        assertThrows(IllegalStateException.class, () -> engine.removeFunction("f"));
    }

    @Test
    public void functionNamesAreIdentifiers() {
        FxTester.runAndWait(() -> {
            engine.addFunction("ok", arg -> arg);
            desktop.addFunction("ok", arg -> arg);
            assertThrows(IllegalArgumentException.class, () -> engine.addFunction("not ok", arg -> arg));
            engine.removeFunction("ok");
            engine.removeFunction("unknown");
        });
    }

    @Test
    public void scriptResultsArePlainValues() throws Exception {
        var result = FxTester.runAndWait(() -> {
            var future = engine.executeScript("[1, 2.5, 'a']");
            assertFalse(future.isDone());
            engine.scriptFinished(1, WebJson.quote("{\"v\":[1,2.5,\"a\"]}"), null);
            return future;
        });
        assertEquals(List.of(1, 2.5, "a"), result.get());
        assertNull(FxTester.runAndWait(() -> {
            var future = engine.executeScript("undefined");
            engine.scriptFinished(2, WebJson.quote("{\"v\":null}"), null);
            return future;
        }).get());
    }

    @Test
    public void scriptErrorsCompleteExceptionally() {
        FxTester.runAndWait(() -> {
            var thrown = engine.executeScript("missing()");
            var noView = engine.executeScript("1");
            engine.scriptFinished(1, WebJson.quote("{\"e\":\"missing is not defined\"}"), null);
            engine.scriptFinished(2, null, "no web view");
            assertEquals("missing is not defined", thrown.exceptionNow().getMessage());
            assertEquals("no web view", noView.exceptionNow().getMessage());
        });
    }

    @Test
    public void badScriptResultsCompleteExceptionally() {
        FxTester.runAndWait(() -> {
            var future = engine.executeScript("1");
            engine.scriptFinished(1, WebJson.quote("null"), null);
            assertTrue(future.exceptionNow().getMessage().startsWith("bad script result"), future.exceptionNow().getMessage());
        });
    }

    @Test
    public void loadAndCloseCancelOpenScripts() {
        FxTester.runAndWait(() -> {
            var beforeLoad = engine.executeScript("1");
            engine.loadStarted("https://example.com/");
            assertTrue(beforeLoad.isCancelled());
            engine.scriptFinished(1, WebJson.quote("{\"v\":1}"), null);
            assertTrue(beforeLoad.isCancelled(), "a late result is ignored");
            var beforeClose = engine.executeScript("2");
            engine.close();
            assertTrue(beforeClose.isCancelled());
            assertTrue(engine.executeScript("3").isCancelled(), "after close");
        });
    }

    @Test
    public void waitingOnTheFxThreadThrows() {
        FxTester.runAndWait(() -> {
            var future = engine.executeScript("1");
            assertThrows(IllegalStateException.class, future::get);
            assertThrows(IllegalStateException.class, () -> future.get(1, TimeUnit.SECONDS));
            assertThrows(IllegalStateException.class, future::join);
            engine.scriptFinished(1, WebJson.quote("{\"v\":1}"), null);
            assertEquals(1, future.join(), "once done");
        });
    }

    @Test
    public void desktopFails() {
        FxTester.runAndWait(() -> {
            assertInstanceOf(UnsupportedOperationException.class, desktop.executeScript("1").exceptionNow());
            var states = new ArrayList<State>();
            desktop.getLoadWorker().stateProperty().addListener((obs, old, state) -> states.add(state));
            desktop.load("https://example.com");
            assertEquals(List.of(State.SCHEDULED, State.FAILED), states);
            assertInstanceOf(UnsupportedOperationException.class, desktop.getLoadWorker().getException());
            assertFalse(desktop.getLoadWorker().isRunning());
        });
    }

    @AfterEach
    public void closeEngines() {
        FxTester.runAndWait(() -> {
            engine.close();
            desktop.close();
        });
    }

    private WebEngine engine;
    private WebEngine desktop;
    private Worker<Void> worker;

}
