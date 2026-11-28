/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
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

    /** Runs inline on the FX thread, reporting a throw to its uncaught handler, else posts with runLater */
    public static void onFx(Runnable deliver) {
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
