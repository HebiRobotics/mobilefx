package us.hebi.mobilefx.host.internal;

import javafx.application.Platform;

/**
 * The FX thread check of the native views and the delivery of their native callbacks onto that thread.
 *
 * @author Florian Enner
 * @since 28 Nov 2026
 */
public final class FxThread {

    public static void checkThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Not on FX application thread; currentThread = " + Thread.currentThread().getName());
        }
    }

    /**
     * Runs the callback immediately on the FX thread, otherwise with runLater. An exception goes to the uncaught
     * exception handler of the thread.
     */
    public static void runOnFx(Runnable deliver) {
        if (Platform.isFxApplicationThread()) {
            try {
                deliver.run();
            } catch (Throwable e) {
                reportUncaught(e);
            }
        } else {
            Platform.runLater(deliver);
        }
    }

    /** Hands the throwable to the current thread's uncaught handler */
    public static void reportUncaught(Throwable e) {
        Thread thread = Thread.currentThread();
        thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
    }

    private FxThread() {
    }

}
