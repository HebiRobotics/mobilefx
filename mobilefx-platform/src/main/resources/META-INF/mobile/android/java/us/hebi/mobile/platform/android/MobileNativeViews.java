package us.hebi.mobile.platform.android;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Android views behind NativeViewHandle in the image. The Android class of a module adds a view and passes the id
 * to the Java side of the module. The image then places the view in dp.
 * <p>
 * Each view goes where the {@link Parent} of the host puts it. By default that is the content frame of the activity,
 * after the existing children. A view that goes away with its activity is created again in the next activity of the
 * app.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class MobileNativeViews {

    /** Creates the view on the UI thread. Called again in the next activity if the view went away with its activity. */
    public interface Factory {

        View create(Activity activity);

    }

    /**
     * Cleans up the view on the UI thread when the id is closed, before the view leaves its parent. The view is null if
     * there is none, e.g., because the app has no activity.
     */
    public interface Closer {

        void close(View view);

        /**
         * Called on the UI thread if the view went away with its activity. The id stays valid, and the factory runs
         * again in the next activity.
         */
        default void onLost(View view) {
        }

    }

    /** Puts a new view into the activity's window, on the UI thread */
    public interface Parent {

        void add(Activity activity, View view, FrameLayout.LayoutParams params);

    }

    /** Sets where new views go. Must be called on the UI thread, before the image adds any. */
    public static void setParent(Parent parent) {
        MobileNativeViews.parent = parent;
    }

    /**
     * Adds a view, which the factory creates on the UI thread once the app has an activity. If there already is one, a
     * call on the UI thread creates the view immediately. The closer runs once when the id is closed, and can be null.
     * Can be called from any thread and does not wait for the view.
     *
     * @return the id of the view. Ids start at 1 and are never reused.
     */
    public static int add(final Factory factory, final Closer closer) {
        final int id = lastId.incrementAndGet();
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Entry entry = new Entry();
                entry.factory = factory;
                entry.closer = closer;
                entries.put(id, entry);
                update(id, entry);
            }
        });
        return id;
    }

    /** The view of an id. Null if there is none or if the factory has not run yet. Must be called on the UI thread. */
    public static View get(int id) {
        Entry entry = entries.get(id);
        return entry == null ? null : entry.view;
    }

    /** Whether a point is on a shown interactive view, in dp of the content frame. Must be called on the UI thread. */
    public static boolean isInteractiveAt(double x, double y) {
        for (Entry entry : entries.values()) {
            double[] frame = entry.frame;
            if (entry.view != null && entry.shown && entry.interactive && frame != null && x >= frame[0]
                    && y >= frame[1] && x < frame[0] + frame[2] && y < frame[1] + frame[3]) {
                return true;
            }
        }
        return false;
    }

    // Called by NativeViewHandle.setFrame in the image, on any of its threads
    static void setFrame(final int id, final double x, final double y, final double width, final double height) {
        runAfterAdd(id, new Runnable() {
            @Override
            public void run() {
                Entry entry = entries.get(id);
                if (entry != null) {
                    entry.frame = new double[]{x, y, width, height};
                    update(id, entry);
                }
            }
        });
    }

    // Called by NativeViewHandle.setShown in the image, on any of its threads
    static void setShown(final int id, final boolean shown) {
        runAfterAdd(id, new Runnable() {
            @Override
            public void run() {
                Entry entry = entries.get(id);
                if (entry != null) {
                    entry.shown = shown;
                    update(id, entry);
                }
            }
        });
    }

    // Called by NativeViewHandle.setInteractive in the image, on any of its threads. Only the touches read it
    static void setInteractive(final int id, final boolean interactive) {
        runAfterAdd(id, new Runnable() {
            @Override
            public void run() {
                Entry entry = entries.get(id);
                if (entry != null) {
                    entry.interactive = interactive;
                }
            }
        });
    }

    // Called by NativeViewHandle.close in the image, on any of its threads
    static void close(final int id) {
        runAfterAdd(id, new Runnable() {
            @Override
            public void run() {
                Entry entry = entries.remove(id);
                if (entry == null) {
                    return;
                }
                if (entry.closer != null) {
                    entry.closer.close(entry.view);
                }
                if (entry.view != null && entry.view.getParent() != null) {
                    ((ViewGroup) entry.view.getParent()).removeView(entry.view);
                }
            }
        });
    }

    // Called when the current activity of MobileHost resumed. Creates the views that wait for an activity
    static void onActivityResumed() {
        for (int id : new ArrayList<>(entries.keySet())) { // a factory may add or close views
            Entry entry = entries.get(id);
            if (entry != null && entry.view == null) {
                update(id, entry);
            }
        }
    }

    // Creates the view if there is an activity for it, then applies the frame and the visibility
    private static void update(final int id, Entry entry) {
        if (entry.view == null) {
            Activity activity = MobileHost.getCurrentActivity();
            if (activity == null) {
                return; // waits for a later call
            }
            entry.view = entry.factory.create(activity);
            // the view goes away with the window of its activity, and the entry waits for the next activity
            entry.view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View view) {
                }

                @Override
                public void onViewDetachedFromWindow(View view) {
                    // gone with its activity, and close already removed the entry and ran the closer
                    Entry gone = entries.get(id);
                    if (gone == null || gone.view != view) {
                        return;
                    }
                    if (gone.closer != null) {
                        gone.closer.onLost(view);
                    }
                    gone.view = null;
                    update(id, gone); // creates the view immediately if another activity has already resumed, otherwise once the next one resumes
                }
            });
            // the whole content size until the first frame, since a WebView that lays its page out at 1x1 keeps it
            // zoomed in
            parent.add(activity, entry.view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        // invisible keeps a surface
        entry.view.setVisibility(entry.shown && entry.frame != null ? View.VISIBLE : View.INVISIBLE);
        if (entry.frame != null) {
            applyFrame(entry.view, entry.frame);
        }
    }

    // Rounds the origin and the size separately, so a move never resizes the view
    private static void applyFrame(View view, double[] frame) {
        float density = view.getResources().getDisplayMetrics().density;
        int left = (int) Math.round(frame[0] * density);
        int top = (int) Math.round(frame[1] * density);
        int width = Math.max(0, (int) Math.round(frame[2] * density));
        int height = Math.max(0, (int) Math.round(frame[3] * density));
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
        if (params.leftMargin != left || params.topMargin != top || params.width != width || params.height != height) {
            params.leftMargin = left;
            params.topMargin = top;
            params.width = width;
            params.height = height;
            view.setLayoutParams(params);
        }
    }

    // On other threads, add() posts the new entry before it returns the id. A call for an id without an entry is
    // therefore posted as well, so it runs after the entry was added
    private static void runAfterAdd(int id, Runnable task) {
        if (Looper.myLooper() == Looper.getMainLooper() && entries.containsKey(id)) {
            task.run();
        } else {
            MAIN.post(task);
        }
    }

    private static void runOnUiThread(Runnable task) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            MAIN.post(task);
        }
    }

    // The state of a view with its factory and its frame. The frame is in dp and null until it is set
    private static final class Entry {
        Factory factory;
        Closer closer;
        View view;
        double[] frame;
        boolean shown = true;
        boolean interactive = true;
    }

    private MobileNativeViews() {
    }

    private static final AtomicInteger lastId = new AtomicInteger();
    private static final Map<Integer, Entry> entries = new HashMap<>(); // UI thread only
    private static Parent parent = new Parent() { // UI thread only
        @Override
        public void add(Activity activity, View view, FrameLayout.LayoutParams params) {
            ((ViewGroup) activity.findViewById(android.R.id.content)).addView(view, params);
        }
    };
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

}
