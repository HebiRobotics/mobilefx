package us.hebi.mobilefx.host.android;

import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * Sends the display's frames to AndroidVsync in the image while the surface exists. Also shows the label of FrameCounter
 * over the app, with presented frames and pulses per second.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class FxFrameCounter {

    FxFrameCounter(FxActivity activity) {
        this.activity = activity;
    }

    // Without the activity, as AndroidVsync in the image counts on each change also while none exists. Like runOnUiThread
    static void frames(final boolean on) {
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

    void frameCounter(final boolean on) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                showFrameCounter(on);
            }
        });
    }

    // From onDestroy, the label's window goes with the activity's or leaks. One still waiting for the decor view is not added
    void close() {
        if (frameCounter != null && frameCounter.getParent() == null) {
            frameCounter = null;
        }
        showFrameCounter(false);
    }

    // In a window of its own over the activity's, so a new count redraws the label and never JavaFX's surface.
    // Added once the decor view is attached, whose window is the label's parent
    private void showFrameCounter(boolean on) {
        if (!on) {
            if (frameCounter != null) {
                frameCounter.removeCallbacks(countFrames);
                activity.getWindowManager().removeView(frameCounter);
                frameCounter = null;
            }
            return;
        }
        if (frameCounter != null) {
            return;
        }
        frameCounter = new TextView(activity);
        frameCounter.setTextColor(Color.WHITE);
        frameCounter.setBackgroundColor(0x99000000);
        frameCounter.setTextSize(12);
        int padding = Math.round(4 * activity.density);
        frameCounter.setPadding(2 * padding, padding, 2 * padding, padding);
        final View decor = activity.getWindow().getDecorView();
        decor.post(new Runnable() {
            @Override
            public void run() {
                if (frameCounter == null || frameCounter.getParent() != null) {
                    return;
                }
                WindowManager.LayoutParams attributes = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        PixelFormat.TRANSLUCENT);
                attributes.token = decor.getWindowToken();
                attributes.gravity = Gravity.TOP | Gravity.END;
                placeFrameCounter(attributes);
                activity.getWindowManager().addView(frameCounter, attributes);
                FxActivity.nativeFrames();
                framesMillis = SystemClock.uptimeMillis();
                frameCounter.setText("- fps (- pulses/s)");
                frameCounter.postDelayed(countFrames, COUNT_MILLIS);
            }
        });
    }

    // After the safe area went to the image
    void followSafeArea() {
        if (frameCounter != null && frameCounter.getParent() != null) {
            WindowManager.LayoutParams attributes = (WindowManager.LayoutParams) frameCounter.getLayoutParams();
            if (placeFrameCounter(attributes)) {
                activity.getWindowManager().updateViewLayout(frameCounter, attributes);
            }
        }
    }

    // Whether the frame counter's place changed, which follows the safe area and the content after a rotation
    private boolean placeFrameCounter(WindowManager.LayoutParams attributes) {
        double[] safe = activity.lastSafeArea != null ? activity.lastSafeArea : new double[4];
        int[] location = new int[2];
        activity.content.getLocationInWindow(location);
        int x = activity.getWindow().getDecorView().getWidth() - location[0] - activity.content.getWidth() + (int) Math.round((safe[1] + COUNTER_RIGHT) * activity.density);
        int y = location[1] + (int) Math.round((safe[0] + COUNTER_TOP) * activity.density);
        boolean moved = x != attributes.x || y != attributes.y;
        attributes.x = x;
        attributes.y = y;
        return moved;
    }

    private final FxActivity activity;
    private TextView frameCounter; // UI thread only, while shown
    private long framesMillis;
    // Presented frames and JavaFX's pulses per second, four times a second so a drop shows at once. setText invalidates the label also for the same text
    private final Runnable countFrames = new Runnable() {
        @Override
        public void run() {
            long counts = FxActivity.nativeFrames();
            long now = SystemClock.uptimeMillis();
            double seconds = Math.max(1, now - framesMillis) / 1000.0;
            framesMillis = now;
            String text = Math.round((counts >>> 32) / seconds) + " fps ("
                    + Math.round((counts & 0xFFFFFFFFL) / seconds) + " pulses/s)";
            if (!text.contentEquals(frameCounter.getText())) {
                frameCounter.setText(text);
            }
            frameCounter.postDelayed(this, COUNT_MILLIS);
        }
    };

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
    // [dp] from the safe area's top right to the frame counter's: below the row of a top bar (44 with the iOS skin, 64
    // with Android's), the same as mobilefx_host.m
    private static final double COUNTER_TOP = 72;
    private static final double COUNTER_RIGHT = 12;
    private static final long COUNT_MILLIS = 250;

}
