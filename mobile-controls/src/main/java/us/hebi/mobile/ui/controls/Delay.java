package us.hebi.mobile.ui.controls;

import javafx.application.Platform;
import javafx.util.Duration;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * A pause while nothing moves, e.g. before a scroll bar fades or a caret blinks. From one timer thread of its own,
 * as a running PauseTransition or Timeline pulses in every frame, 120 times a second on the iPhone. FX thread only.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class Delay {

    Delay(Runnable action) {
        this.action = action;
    }

    /**
     * Runs the action on the FX thread after the duration, unless it is stopped or started again before
     */
    void start(Duration duration) {
        stop();
        int started = generation;
        long micros = Math.max(0, Math.round(duration.toMillis() * 1000));
        pending = TIMER.schedule(() -> Platform.runLater(() -> {
            if (started == generation) {
                pending = null;
                action.run();
            }
        }), micros, TimeUnit.MICROSECONDS);
    }

    void stop() {
        generation++;
        if (pending != null) {
            pending.cancel(false);
            pending = null;
        }
    }

    boolean isPending() {
        return pending != null;
    }

    private final Runnable action;
    // against a run that was already queued when it stopped
    private int generation;
    private ScheduledFuture<?> pending;

    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(runnable -> {
        var thread = new Thread(runnable, "mobile-delay");
        thread.setDaemon(true);
        return thread;
    });

}
