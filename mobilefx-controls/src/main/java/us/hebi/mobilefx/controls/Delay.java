package us.hebi.mobilefx.controls;

import javafx.util.Duration;

/**
 * A pause while nothing moves, such as before a scroll bar fades or a caret blinks. It runs from the
 * {@link ControlClock}'s timer thread, since a running PauseTransition or Timeline pulses in every frame, 120 times a
 * second on the iPhone. FX thread only.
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
        long nanos = Math.round(duration.toMillis() * 1000) * 1000;
        cancel = ControlClock.schedule(() -> {
            if (started == generation) {
                cancel = null;
                action.run();
            }
        }, nanos);
    }

    void stop() {
        generation++;
        if (cancel != null) {
            cancel.run();
            cancel = null;
        }
    }

    boolean isPending() {
        return cancel != null;
    }

    private final Runnable action;
    // guards against a run that was already queued when it stopped
    private int generation;
    private Runnable cancel;

}
