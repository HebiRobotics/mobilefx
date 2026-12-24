package us.hebi.mobilefx.controls;

import javafx.application.Platform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The clock of the controls. It provides the current time and runs delayed actions, such as the blinking of the caret.
 * By default this is System.nanoTime with a single timer thread. Tests can switch to a manual time, which only runs the
 * timers when {@link #advance} moves past them.
 * <p>
 * The class is public so that the tests of an app can use it, e.g., a test harness with a fixed frame rate. It may only
 * be used on the FX thread. Similar to MainTestClock in Compose.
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
         * A manual time for tests, which stands still until {@link #advance}
         */
        MANUAL
    }

    /**
     * The current time in nanoseconds, from System.nanoTime or from the manual time of a test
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
     * Switches to a manual time that stands still until {@link #advance}, or back to the time of the system. Every call
     * drops the timers that wait for the manual time, even if the mode stays the same.
     */
    public static void setMode(Mode mode) {
        stepped = mode == Mode.MANUAL;
        steppedNanos = System.nanoTime();
        timers.clear();
    }

    /**
     * Moves the manual time forward and runs the timers that become due. They run in order, and each one sees the time
     * at which it was due.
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
