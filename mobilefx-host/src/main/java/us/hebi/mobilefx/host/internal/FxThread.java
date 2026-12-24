package us.hebi.mobilefx.host.internal;

import javafx.application.Platform;

/**
 * Checks that native views are used on the FX thread, and runs their native callbacks on that thread.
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

    /** Passes the throwable to the uncaught handler of the current thread */
    public static void reportUncaught(Throwable e) {
        Thread thread = Thread.currentThread();
        thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
    }

    private FxThread() {
    }

}
