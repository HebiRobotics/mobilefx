package us.hebi.mobile.browser.android;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import us.hebi.mobile.platform.android.MobileHost;

import java.util.List;

/**
 * The Android API calls of MobileBrowser, called by the image through JNI (mobile_browser.c): a
 * Custom Tab opened with a plain ACTION_VIEW intent, without the androidx.browser library, and the
 * sign-in in an Auth Tab or such a Custom Tab.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikBrowser {

    static boolean isAvailable() {
        Activity activity = MobileHost.getCurrentActivity();
        return activity != null && isAvailable(activity);
    }

    private static boolean isAvailable(Context context) {
        return !context.getPackageManager().queryIntentServices(new Intent(ACTION_CUSTOM_TABS_SERVICE), 0).isEmpty();
    }

    // Without a Custom Tabs browser the default browser opens the page without the extras
    static void open(final String url, final boolean hasToolbarColor, final int toolbarArgb, final boolean showTitle,
                     final boolean barCollapsing, final boolean showShareButton) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Activity activity = MobileHost.getCurrentActivity();
                if (activity == null) {
                    Log.e(TAG, "no activity to open the browser from");
                    return;
                }
                Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                if (isAvailable(activity)) {
                    // the session extra makes it a Custom Tab, and a null binder asks for no session
                    Bundle extras = new Bundle();
                    extras.putBinder(EXTRA_SESSION, null);
                    view.putExtras(extras);
                    if (hasToolbarColor) {
                        view.putExtra(EXTRA_TOOLBAR_COLOR, toolbarArgb | 0xFF000000);
                    }
                    view.putExtra(EXTRA_TITLE_VISIBILITY, showTitle ? 1 : 0);
                    view.putExtra(EXTRA_ENABLE_URLBAR_HIDING, barCollapsing);
                    view.putExtra(EXTRA_SHARE_STATE, showShareButton ? SHARE_STATE_ON : SHARE_STATE_OFF);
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

    // The Custom Tab runs in the task of the app, so clearing the task down to the activity of the app closes the tab,
    // and the resume reports it. Reordering the activity to the front would keep the tab behind it
    static void close() {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Activity activity = MobileHost.getCurrentActivity();
                if (armed == null || activity == null) {
                    return;
                }
                Intent back = new Intent(activity, activity.getClass());
                back.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                activity.startActivity(back);
            }
        });
    }

    // Calls MobileBrowser.onClosed in the image (mobile_browser.c), on the main thread
    private static native void nativeClosed();

    // Uses an Auth Tab if the browser has one. Otherwise uses a Custom Tab, which ends when RedirectActivity receives
    // the callback scheme
    static void authenticate(final String url, final String callbackScheme, final long request) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Activity activity = MobileHost.getCurrentActivity();
                if (activity == null) {
                    nativeAuthenticated(request, null, "no activity to show the sign-in over");
                    return;
                }
                String provider = findProvider(activity);
                if (provider != null && hasCategory(activity, provider, CATEGORY_AUTH_TAB)) {
                    Intent authTab = new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .putExtra(EXTRA_LAUNCH_AUTH_TAB, true)
                            .putExtra(EXTRA_REDIRECT_SCHEME, callbackScheme)
                            .setPackage(provider);
                    Bundle extras = new Bundle();
                    extras.putBinder(EXTRA_SESSION, null);
                    authTab.putExtras(extras);
                    boolean started = MobileHost.startForResult(authTab, new MobileHost.ActivityResultListener() {
                        @Override
                        public void onResult(int resultCode, Intent data) {
                            authTabRequest = 0;
                            Uri redirect = resultCode == Activity.RESULT_OK && data != null ? data.getData() : null;
                            nativeAuthenticated(request, redirect != null ? redirect.toString() : null, null);
                        }
                    });
                    if (started) {
                        authTabRequest = request;
                    } else {
                        nativeAuthenticated(request, null, "could not start the Auth Tab");
                    }
                    return;
                }
                Intent callback = new Intent(Intent.ACTION_VIEW, Uri.parse(callbackScheme + "://callback"))
                        .addCategory(Intent.CATEGORY_BROWSABLE)
                        .setPackage(activity.getPackageName());
                if (activity.getPackageManager().queryIntentActivities(callback, 0).isEmpty()) {
                    nativeAuthenticated(request, null, "the browser has no Auth Tab and the app declares no "
                            + callbackScheme + " redirect, set the build property mobile.browser.callbackScheme");
                    return;
                }
                Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                if (provider != null) {
                    Bundle extras = new Bundle();
                    extras.putBinder(EXTRA_SESSION, null);
                    view.putExtras(extras);
                }
                try {
                    activity.startActivity(view);
                } catch (ActivityNotFoundException e) {
                    nativeAuthenticated(request, null, "no browser for " + url);
                    return;
                }
                signIn = request;
                signInActivity = activity.getClass();
                signInScheme = callbackScheme;
                signInApplication = activity.getApplication();
                signInApplication.registerActivityLifecycleCallbacks(signInLifecycle);
            }
        });
    }

    // Neither tab can be closed from outside, so this clears the task like close does. The end of RequestActivity then
    // reports that the Auth Tab was closed, and the resume of the app reports it for the Custom Tab
    static void cancelAuthentication(final long request) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Activity activity = MobileHost.getCurrentActivity();
                boolean pending = authTabRequest == request || (signInApplication != null && signIn == request);
                if (!pending || activity == null) {
                    return;
                }
                Intent back = new Intent(activity, activity.getClass());
                back.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                activity.startActivity(back);
            }
        });
    }

    // Called by RedirectActivity on the main thread. Brings the activity of the app back, since the Custom Tab does not
    // close by itself. RedirectActivity is exported, so this ignores a start by another app or without a pending
    // sign-in
    static void onRedirect(Activity redirect, Uri data) {
        if (signInApplication == null || data == null || !signInScheme.equals(data.getScheme())) {
            return;
        }
        Class<? extends Activity> target = signInActivity;
        long request = signIn;
        endSignIn();
        nativeAuthenticated(request, data.toString(), null);
        redirect.startActivity(new Intent(redirect, target).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private static void endSignIn() {
        signInApplication.unregisterActivityLifecycleCallbacks(signInLifecycle);
        signInApplication = null;
        signInActivity = null;
        signInScheme = null;
        signInCovered = false;
        signIn = 0;
    }

    // The default browser if it offers Custom Tabs, as androidx.browser picks it, otherwise the first that does
    private static String findProvider(Context context) {
        PackageManager packages = context.getPackageManager();
        List<ResolveInfo> services = packages.queryIntentServices(new Intent(ACTION_CUSTOM_TABS_SERVICE), 0);
        if (services.isEmpty()) {
            return null;
        }
        ResolveInfo browser = packages.resolveActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("http://")), 0);
        if (browser != null) {
            for (ResolveInfo service : services) {
                if (service.serviceInfo.packageName.equals(browser.activityInfo.packageName)) {
                    return browser.activityInfo.packageName;
                }
            }
        }
        return services.get(0).serviceInfo.packageName;
    }

    private static boolean hasCategory(Context context, String provider, String category) {
        Intent service = new Intent(ACTION_CUSTOM_TABS_SERVICE).setPackage(provider);
        for (ResolveInfo resolved : context.getPackageManager().queryIntentServices(service, PackageManager.GET_RESOLVED_FILTER)) {
            if (resolved.filter != null && resolved.filter.hasCategory(category)) {
                return true;
            }
        }
        return false;
    }

    // Calls MobileBrowser.onAuthenticated in the image (mobile_browser.c), on the main thread. Both null means the sheet
    // was closed
    private static native void nativeAuthenticated(long request, String redirect, String error);

    // The sign-in request of the Auth Tab while the tab is shown, 0 for none. Main thread only
    private static long authTabRequest;

    // The sign-in request of the Custom Tab while the tab is shown. Main thread only
    private static long signIn;
    private static Class<? extends Activity> signInActivity;
    private static Application signInApplication;
    private static String signInScheme;
    private static boolean signInCovered;

    // If an activity of the app resumes without a redirect, the user closed the tab. This only counts once the activity
    // that started the sign-in was paused, because it may still be resuming when authenticate runs
    private static final Application.ActivityLifecycleCallbacks signInLifecycle = new Application.ActivityLifecycleCallbacks() {

        @Override
        public void onActivityResumed(Activity resumed) {
            if (signInApplication != null && signInCovered && !(resumed instanceof RedirectActivity)) {
                long request = signIn;
                endSignIn();
                nativeAuthenticated(request, null, null);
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
            if (paused.getClass() == signInActivity) {
                signInCovered = true;
            }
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

    // The application while a browser is open. The next activity of the app that resumes reports the browser as closed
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
    private static final String CATEGORY_AUTH_TAB = "androidx.browser.auth.category.AuthTab";
    private static final String EXTRA_LAUNCH_AUTH_TAB = "androidx.browser.auth.extra.LAUNCH_AUTH_TAB";
    private static final String EXTRA_REDIRECT_SCHEME = "androidx.browser.auth.extra.REDIRECT_SCHEME";
    private static final String EXTRA_ENABLE_URLBAR_HIDING = "android.support.customtabs.extra.ENABLE_URLBAR_HIDING";
    private static final String EXTRA_SHARE_STATE = "androidx.browser.customtabs.extra.SHARE_STATE";
    private static final int SHARE_STATE_ON = 1;
    private static final int SHARE_STATE_OFF = 2;
    private static final String TAG = "mobile-browser";

    private DalvikBrowser() {
    }

}
