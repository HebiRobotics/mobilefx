package us.hebi.mobile.browser.android;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import us.hebi.mobile.platform.android.MobileHost;

/**
 * The Android API calls of MobileBrowser, called by the image through JNI (mobile_browser.c): a
 * Custom Tab opened with a plain ACTION_VIEW intent, without the androidx.browser library.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikBrowser {

    static boolean isAvailable() {
        Activity activity = MobileHost.current();
        return activity != null && isAvailable(activity);
    }

    private static boolean isAvailable(Context context) {
        return !context.getPackageManager().queryIntentServices(new Intent(ACTION_CUSTOM_TABS_SERVICE), 0).isEmpty();
    }

    // Without a Custom Tabs browser the default browser opens the page without the extras
    static void open(final String url, final boolean hasToolbarColor, final int toolbarArgb, final boolean showTitle) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Activity activity = MobileHost.current();
                if (activity == null) {
                    Log.e(TAG, "no activity to open the browser from");
                    return;
                }
                Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                if (isAvailable(activity)) {
                    // the session extra is what makes it a Custom Tab, a null binder asks for none
                    Bundle extras = new Bundle();
                    extras.putBinder(EXTRA_SESSION, null);
                    view.putExtras(extras);
                    if (hasToolbarColor) {
                        view.putExtra(EXTRA_TOOLBAR_COLOR, toolbarArgb | 0xFF000000);
                    }
                    view.putExtra(EXTRA_TITLE_VISIBILITY, showTitle ? 1 : 0);
                }
                try {
                    activity.startActivity(view);
                } catch (ActivityNotFoundException e) {
                    Log.e(TAG, "no browser for " + url, e);
                    return;
                }
                if (armed == null) {
                    armed = activity.getApplication();
                    armed.registerActivityLifecycleCallbacks(lifecycle);
                }
            }
        });
    }

    // A Custom Tab only the user closes
    static void close() {
    }

    // Calls MobileBrowser.closed in the image (mobile_browser.c), on the main thread
    private static native void nativeClosed();

    // The application while a browser is open, the next resumed activity of the app closes it
    private static Application armed;

    private static final Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks() {

        @Override
        public void onActivityResumed(Activity resumed) {
            if (armed != null) {
                armed.unregisterActivityLifecycleCallbacks(this);
                armed = null;
                nativeClosed();
            }
        }

        @Override
        public void onActivityCreated(Activity created, Bundle savedInstanceState) {
        }

        @Override
        public void onActivityStarted(Activity started) {
        }

        @Override
        public void onActivityPaused(Activity paused) {
        }

        @Override
        public void onActivityStopped(Activity stopped) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity saved, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity destroyed) {
        }

    };

    private static final String ACTION_CUSTOM_TABS_SERVICE = "android.support.customtabs.action.CustomTabsService";
    private static final String EXTRA_SESSION = "android.support.customtabs.extra.SESSION";
    private static final String EXTRA_TOOLBAR_COLOR = "android.support.customtabs.extra.TOOLBAR_COLOR";
    private static final String EXTRA_TITLE_VISIBILITY = "android.support.customtabs.extra.TITLE_VISIBILITY";
    private static final String TAG = "mobile-browser";

    private DalvikBrowser() {
    }

}
