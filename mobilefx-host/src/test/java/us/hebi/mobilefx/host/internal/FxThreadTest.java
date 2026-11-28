package us.hebi.mobilefx.host.internal;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A delivery runs inline on the FX thread and reports a throw to the thread's uncaught handler, from another thread
 * it is posted. The check throws off the FX thread.
 *
 * @author Florian Enner
 * @since 28 Nov 2026
 */
public class FxThreadTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void runsInlineOnTheFxThread() {
        FxTester.runAndWait(() -> {
            var ran = new boolean[1];
            FxThread.onFx(() -> ran[0] = true);
            assertTrue(ran[0]);
        });
    }

    @Test
    public void postsFromAnotherThread() throws Exception {
        var ranOnFx = new CompletableFuture<Boolean>();
        FxThread.onFx(() -> ranOnFx.complete(Platform.isFxApplicationThread()));
        assertTrue(ranOnFx.get(10, TimeUnit.SECONDS));
    }

    @Test
    public void throwIsReported() {
        FxTester.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("delivery");
                FxThread.onFx(() -> {
                    throw failure;
                });
                assertEquals(List.of(failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    @Test
    public void reportGoesToTheCurrentThreadsHandler() {
        var thread = Thread.currentThread();
        var previous = thread.getUncaughtExceptionHandler();
        var reported = new ArrayList<Throwable>();
        thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
        try {
            var failure = new IllegalStateException("handler");
            FxThread.reportUncaught(failure);
            assertEquals(List.of(failure), reported);
        } finally {
            thread.setUncaughtExceptionHandler(previous);
        }
    }

    @Test
    public void checkThrowsOffTheFxThread() {
        var e = assertThrows(IllegalStateException.class, FxThread::checkThread);
        assertEquals("Not on FX application thread; currentThread = " + Thread.currentThread().getName(), e.getMessage());
        FxTester.runAndWait(FxThread::checkThread);
    }

}
