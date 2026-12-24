package us.hebi.mobilefx.host.android;

import android.view.MotionEvent;
import android.view.View;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.ArrayList;
import java.util.List;

/**
 * Sends each gesture on the FxView either to JavaFX or to a native view of MobileNativeViews. A gesture goes to a
 * native view if the first touch is on the hole of an interactive native view that JavaFX picks. HostBridge in the
 * image does this pick on the FX thread, so a gesture that starts over the frame of a shown interactive view waits for
 * the answer. The whole gesture then goes to the view or to JavaFX. Every other gesture goes to JavaFX immediately.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class DalvikNativeTouch {

    DalvikNativeTouch(FxActivity activity) {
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
            if (MobileNativeViews.isInteractiveAt(x, y)) {
                picking = true;
                waiting.add(MotionEvent.obtain(event));
                FxActivity.nativePickNativeView(x, y);
                return;
            }
        }
        deliver(event);
    }

    // UI thread: the answer for the waiting gesture, which is the id of the native view or 0 for JavaFX. Events that
    // came after the end of the gesture start the next one
    void onViewPicked(int id) {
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
            // from the coordinates of the FxView to the coordinates of the native view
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
