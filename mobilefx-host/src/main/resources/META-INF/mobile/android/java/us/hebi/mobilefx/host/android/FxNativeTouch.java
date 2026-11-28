/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.android;

import android.view.MotionEvent;
import android.view.View;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.ArrayList;
import java.util.List;

/**
 * The gestures of FxView that go to a native view of MobileNativeViews: one whose first finger lands where JavaFX
 * picks the hole of an interactive native view, as HostBridge in the image tells. A gesture that starts over a
 * shown interactive view's frame waits for the pick, which answers on the FX thread, and then goes in full to the
 * view or to JavaFX. Every other gesture goes to JavaFX at once.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class FxNativeTouch {

    FxNativeTouch(FxActivity activity) {
        this.activity = activity;
    }

    // UI thread
    void dispatch(MotionEvent event) {
        if (picking) {
            waiting.add(MotionEvent.obtain(event));
            return;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            claimed = null;
            View fx = activity.view;
            double x = (fx.getLeft() + event.getX()) / activity.density;
            double y = (fx.getTop() + event.getY()) / activity.density;
            if (MobileNativeViews.isShownAt(x, y)) {
                picking = true;
                waiting.add(MotionEvent.obtain(event));
                FxActivity.nativePickNativeView(x, y);
                return;
            }
        }
        deliver(event);
    }

    // UI thread: the pick of the gesture that waits, the id of its native view or 0 for JavaFX. The events that came
    // after the gesture's end start the next one
    void picked(int id) {
        if (!picking) {
            return;
        }
        picking = false;
        View view = id == 0 ? null : MobileNativeViews.get(id);
        claimed = view != null && view.isAttachedToWindow() ? view : null;
        List<MotionEvent> events = new ArrayList<>(waiting);
        waiting.clear();
        for (int i = 0; i < events.size(); i++) {
            MotionEvent event = events.get(i);
            if (i == 0) {
                deliver(event);
            } else {
                dispatch(event);
            }
            event.recycle();
        }
    }

    private void deliver(MotionEvent event) {
        View view = claimed;
        if (view == null) {
            activity.sendTouch(event);
        } else {
            // from the FxView's coordinates into the view's
            activity.view.getLocationInWindow(fxLocation);
            view.getLocationInWindow(viewLocation);
            MotionEvent moved = MotionEvent.obtain(event);
            moved.offsetLocation(fxLocation[0] - viewLocation[0], fxLocation[1] - viewLocation[1]);
            view.dispatchTouchEvent(moved);
            moved.recycle();
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            claimed = null;
        }
    }

    private final FxActivity activity;

    // UI thread only
    private boolean picking;
    private final List<MotionEvent> waiting = new ArrayList<>(); // copies, recycled once delivered
    private View claimed; // the native view of the gesture in progress, null for JavaFX
    private final int[] fxLocation = new int[2];
    private final int[] viewLocation = new int[2];

}
