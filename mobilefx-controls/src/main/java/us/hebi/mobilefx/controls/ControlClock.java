package us.hebi.mobilefx.controls;

import javafx.application.Platform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The time of the controls' own timers, Delay and the caret's blink. It is System.nanoTime with one timer thread, or
 * the stepped time of a test, which runs the timers only when it steps past them, as Compose's MainTestClock. Public
 * for an app's tests, such as a harness on a fixed pulse. FX thread only, apart from the timer thread.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public final class ControlClock {

    /**
     * Whether the time of the controls runs by itself
     */
    public enum Mode {
        /**
         * The time of System.nanoTime
         */
        SYSTEM,
        /**
         * A test's time, which stands still until {@link #advance}
         */
        MANUAL
    }

    /**
     * The controls' time now, System.nanoTime's or the stepped one
     */
    public static long nanos() {
        return stepped ? steppedNanos : System.nanoTime();
    }

    /**
     * Runs the action on the FX thread once the delay has passed, and returns a handle that cancels it
     */
    static Runnable schedule(Runnable action, long delayNanos) {
        if (stepped) {
            var timer = new Timer(steppedNanos + Math.max(0, delayNanos), action, sequence++);
            timers.add(timer);
            return () -> timers.remove(timer);
        }
        var future = TIMER.schedule(() -> Platform.runLater(action), Math.max(0, delayNanos), TimeUnit.NANOSECONDS);
        return () -> future.cancel(false);
    }

    /**
     * Switches to a test's time from now on, which stands still until {@link #advance}, or back to the system's. Each
     * call drops the waiting timers, also one with the same mode.
     */
    public static void setMode(Mode mode) {
        stepped = mode == Mode.MANUAL;
        steppedNanos = System.nanoTime();
        timers.clear();
    }

    /**
     * Moves the stepped time forward and runs the timers it passes, in their order, each at its own time
     */
    public static void advance(long nanos) {
        long end = steppedNanos + nanos;
        while (true) {
            var next = timers.stream().filter(timer -> timer.due <= end).min(ORDER).orElse(null);
            if (next == null) {
                break;
            }
            timers.remove(next);
            steppedNanos = Math.max(steppedNanos, next.due);
            next.action.run();
        }
        steppedNanos = end;
    }

    private ControlClock() {
    }

    private record Timer(long due, Runnable action, long sequence) {
    }

    private static boolean stepped;
    private static long steppedNanos;
    private static long sequence;
    private static final List<Timer> timers = new ArrayList<>();
    private static final Comparator<Timer> ORDER = Comparator.comparingLong(Timer::due).thenComparingLong(Timer::sequence);

    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(runnable -> {
        var thread = new Thread(runnable, "mobilefx-delay");
        thread.setDaemon(true);
        return thread;
    });

}
