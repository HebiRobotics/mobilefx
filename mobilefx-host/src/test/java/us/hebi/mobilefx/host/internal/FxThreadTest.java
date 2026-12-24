package us.hebi.mobilefx.host.internal;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A delivery runs inline on the FX thread, and an exception goes to the uncaught exception handler of the thread. From
 * another thread the delivery is posted. The check throws off the FX thread.
 *
 * @author Florian Enner
 * @since 28 Nov 2026
 */
public class FxThreadTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void runsInlineOnTheFxThread() {
        FxTestToolkit.runAndWait(() -> {
            var ran = new boolean[1];
            FxThread.runOnFx(() -> ran[0] = true);
            assertTrue(ran[0]);
        });
    }

    @Test
    public void postsFromAnotherThread() throws Exception {
        var ranOnFx = new CompletableFuture<Boolean>();
        FxThread.runOnFx(() -> ranOnFx.complete(Platform.isFxApplicationThread()));
        assertTrue(ranOnFx.get());
    }

    @Test
    public void throwIsReported() {
        FxTestToolkit.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("delivery");
                FxThread.runOnFx(() -> {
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
        FxTestToolkit.runAndWait(FxThread::checkThread);
    }

}
