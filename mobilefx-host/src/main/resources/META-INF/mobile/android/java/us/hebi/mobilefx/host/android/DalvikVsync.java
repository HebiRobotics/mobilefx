package us.hebi.mobilefx.host.android;

import android.os.Looper;
import android.view.Choreographer;

/**
 * Sends the frames of the display to AndroidVsync in the image while the surface exists
 *
 * @author Florian Enner
 * @since 24 Dec 2026
 */
final class DalvikVsync {

    static void startPulses() {
        setPulsing(true);
    }

    static void stopPulses() {
        setPulsing(false);
    }

    // Works without an activity, because AndroidVsync in the image relies on every change being applied, also while no
    // activity exists. Runs immediately on the main thread and posts otherwise, like runOnUiThread
    private static void setPulsing(final boolean on) {
        Runnable change = new Runnable() {
            @Override
            public void run() {
                pulsing = on;
                if (on) {
                    addCallbackIfNeeded();
                } else {
                    removeCallback();
                }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            change.run();
        } else {
            FxActivity.MAIN.post(change);
        }
    }

    // Called by the surface callbacks of FxActivity. A pulse without a surface renders a frame that EGL cannot present.
    // Quantum then marks the whole scene dirty again for the next pulse (PresentingPainter.java:107-110 in jfx 27). The
    // scene stays dirty during the pause, so the first pulse on a new surface draws its current state
    static void pausePulses() {
        paused = true;
        removeCallback();
    }

    static void resumePulses() {
        paused = false;
        addCallbackIfNeeded();
    }

    // Needed while AndroidVsync wants pulses and the surface exists
    private static void addCallbackIfNeeded() {
        if (pulsing && !paused && !hasCallback) {
            hasCallback = true;
            Choreographer.getInstance().postFrameCallback(FRAME);
        }
    }

    private static void removeCallback() {
        hasCallback = false;
        Choreographer.getInstance().removeFrameCallback(FRAME);
    }

    private static boolean pulsing; // this and the next two fields are only used on the main thread
    private static boolean paused = true; // until the first surface
    private static boolean hasCallback;
    private static final Choreographer.FrameCallback FRAME = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            Choreographer.getInstance().postFrameCallback(this);
            FxActivity.nativeVsync();
        }
    };

}
