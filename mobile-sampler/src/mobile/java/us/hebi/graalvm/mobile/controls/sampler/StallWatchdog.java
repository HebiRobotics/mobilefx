package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Platform;

import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Prints every thread's stack when the FX thread stops answering, so a hang on a phone shows up
 * in the device log. Dumps once after two seconds and once more later, which tells a blocked
 * thread from a spinning one. Copy of Scope Mobile's debug/StallWatchdog.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class StallWatchdog {

    static void start() {
        var thread = new Thread(StallWatchdog::watch, "fx-stall-watchdog");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Every live thread with its state and stack, the FX thread first
     */
    static String threads() {
        var stacks = Thread.getAllStackTraces();
        var text = new StringBuilder();
        stacks.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<Thread, StackTraceElement[]> entry) -> !isFxThread(entry.getKey()))
                        .thenComparing(entry -> entry.getKey().getName()))
                .forEach(entry -> {
                    var thread = entry.getKey();
                    text.append('"').append(thread.getName()).append('"')
                            .append(thread.isDaemon() ? " daemon " : " ")
                            .append(thread.getState()).append('\n');
                    for (StackTraceElement frame : entry.getValue()) {
                        text.append("\tat ").append(frame).append('\n');
                    }
                });
        return text.toString();
    }

    private static void watch() {
        try {
            while (true) {
                var answered = new CountDownLatch(1);
                long start = System.nanoTime();
                Platform.runLater(answered::countDown);
                if (!answered.await(FIRST_DUMP_SECONDS, TimeUnit.SECONDS)) {
                    // woken this late, the whole app was suspended in the background, this thread with it
                    if (System.nanoTime() - start > SUSPENDED_NANOS) {
                        continue;
                    }
                    System.out.println("stall: FX thread silent for " + FIRST_DUMP_SECONDS + " s\n" + threads());
                    if (!answered.await(SECOND_DUMP_SECONDS - FIRST_DUMP_SECONDS, TimeUnit.SECONDS)) {
                        System.out.println("stall: FX thread silent for " + SECOND_DUMP_SECONDS + " s\n" + threads());
                        answered.await();
                    }
                    System.out.println(String.format("stall: FX thread answered after %.0f ms", (System.nanoTime() - start) * 1E-6));
                }
                Thread.sleep(INTERVAL_MILLIS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean isFxThread(Thread thread) {
        return thread.getName().equals("JavaFX Application Thread");
    }

    private static final long FIRST_DUMP_SECONDS = 2;
    private static final long SECOND_DUMP_SECONDS = 10;
    private static final long INTERVAL_MILLIS = 500;
    private static final long SUSPENDED_NANOS = TimeUnit.SECONDS.toNanos(FIRST_DUMP_SECONDS + 1);

}
