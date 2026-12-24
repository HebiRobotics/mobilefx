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
 * The platform views behind NativeViewHandle in the image. A module's Android class adds a view and passes
 * the id to its Java side, and the image places the view in dp. Each view sits where the host's Parent puts it,
 * by default in the activity's content frame after its existing children. A view that goes away with its
 * activity is created again in the app's next one, a Maps view at the position of its factory.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class MobileNativeViews {

    /** Creates the view on the UI thread, again in the next activity when the view went away with its activity */
    public interface Factory {

        View create(Activity activity);

    }

    /** Tears down the view (null if never created) on the UI thread when its id closes, before it leaves its parent */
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

    /** Where views created from now on go. On the UI thread, before the image adds any */
    public static void setParent(Parent parent) {
        MobileNativeViews.parent = parent;
    }

    /**
     * Adds a view that the factory creates on the UI thread once the app has an activity, right away
     * when called on the UI thread. The closer, null for none, runs once when the id is closed. On any thread.
     *
     * @return the view's id at once, which starts at 1 and is never reused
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

    /** The view of an id, null for none and before its factory ran. On the UI thread */
    public static View get(int id) {
        Entry entry = entries.get(id);
        return entry == null ? null : entry.view;
    }

    /** Whether the frame of a shown interactive view holds a point, in dp of the content frame. On the UI thread */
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

    // Creates the view when there is an activity for it, then applies the frame and shown
    private static void update(final int id, Entry entry) {
        if (entry.view == null) {
            Activity activity = MobileHost.getCurrentActivity();
            if (activity == null) {
                return; // waits for a later call
            }
            entry.view = entry.factory.create(activity);
            // the view goes away with its activity's window, and the entry waits for the next activity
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
                    update(id, gone); // at once when another activity resumed before this one went, else on the next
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

    // One view's state, its factory and the frame in dp, null until set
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
