package us.hebi.mobilefx.host.android;

import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * Shows the label of FrameCounter over the app, with presented frames and pulses per second.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class DalvikFrameCounter {

    DalvikFrameCounter(FxActivity activity) {
        this.activity = activity;
    }

    void setVisible(final boolean on) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (on) {
                    addLabel();
                } else {
                    removeLabel();
                }
            }
        });
    }

    // From onDestroy, the label's window goes with the activity's or leaks. One still waiting for the decor view is not added
    void close() {
        if (frameCounter != null && frameCounter.getParent() == null) {
            frameCounter = null;
        }
        removeLabel();
    }

    // In a window of its own over the activity's, so a new count redraws the label and never JavaFX's surface.
    // Added once the decor view is attached, whose window is the label's parent
    private void addLabel() {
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
                updateLabelPosition(attributes);
                activity.getWindowManager().addView(frameCounter, attributes);
                FxActivity.nativeFrames();
                framesMillis = SystemClock.uptimeMillis();
                frameCounter.setText("- fps (- pulses/s)");
                frameCounter.postDelayed(countFrames, COUNT_MILLIS);
            }
        });
    }

    private void removeLabel() {
        if (frameCounter != null) {
            frameCounter.removeCallbacks(countFrames);
            activity.getWindowManager().removeView(frameCounter);
            frameCounter = null;
        }
    }

    // After the safe area went to the image
    void moveToSafeArea() {
        if (frameCounter != null && frameCounter.getParent() != null) {
            WindowManager.LayoutParams attributes = (WindowManager.LayoutParams) frameCounter.getLayoutParams();
            if (updateLabelPosition(attributes)) {
                activity.getWindowManager().updateViewLayout(frameCounter, attributes);
            }
        }
    }

    // Returns whether the position changed. It depends on the safe area and on the content, e.g., after a rotation
    private boolean updateLabelPosition(WindowManager.LayoutParams attributes) {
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

    // [dp] from the safe area's top right to the frame counter's: below the row of a top bar (44 with the iOS skin, 64
    // with Android's), the same as mobilefx_host.m
    private static final double COUNTER_TOP = 72;
    private static final double COUNTER_RIGHT = 12;
    private static final long COUNT_MILLIS = 250;

}
