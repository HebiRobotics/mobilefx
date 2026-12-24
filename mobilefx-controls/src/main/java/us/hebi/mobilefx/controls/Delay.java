package us.hebi.mobilefx.controls;

import javafx.util.Duration;

/**
 * Runs an action after a pause in which nothing moves, such as before a scroll bar fades or a caret blinks. It uses the
 * timer thread of the {@link ControlClock}, because a running PauseTransition or Timeline would request a pulse for
 * every frame, which is 120 times per second on the iPhone. FX thread only.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class Delay {

    Delay(Runnable action) {
        this.action = action;
    }

    /**
     * Runs the action on the FX thread after the duration, unless the delay is stopped or restarted before that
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
    // ignores a run that was already queued when the delay was stopped
    private int generation;
    private Runnable cancel;

}
