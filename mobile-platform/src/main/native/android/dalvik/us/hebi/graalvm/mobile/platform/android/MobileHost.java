package us.hebi.graalvm.mobile.platform.android;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.view.Display;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Starts a native-image built library in an Android app and keeps it informed about the app state
 * and the display.
 * The android profile compiles it into the jar's META-INF/substrate/dalvik/precompiled/classes,
 * and AttachFeature puts it into the library it writes next to the image.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobileHost {

    /** Application meta-data with the library name, which the generated library's manifest sets */
    public static final String LIBRARY = "us.hebi.graalvm.mobile.library";

    /**
     * Starts the library that the app's manifest names in {@value #LIBRARY}
     */
    public static void start(Context context) {
        if (started) {
            return;
        }
        Bundle metaData;
        try {
            metaData = context.getPackageManager().getApplicationInfo(context.getPackageName(), PackageManager.GET_META_DATA).metaData;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
        String library = metaData == null ? null : metaData.getString(LIBRARY);
        if (library == null) {
            throw new IllegalStateException("The application has no meta-data " + LIBRARY + " in the manifest");
        }
        start(context, library);
    }

    /**
     * Adds a start parameter in Java command line form, "-Dname=value", "-Xmx256m" or
     * "-XX:Name=value". Call before start, one the library does not know fails the start.
     * The start sets user.timezone, user.language, user.country, user.script and
     * user.extensions.format to the phone's, unless a parameter does.
     */
    public static void addStartParam(String param) {
        if (app != null) {
            throw new IllegalStateException("The library has started, " + param + " comes too late");
        }
        startParams.add(param);
    }

    /**
     * Same as the three argument start with System.out and System.err in logcat
     */
    public static void start(Context context, String libraryName) {
        start(context, libraryName, true);
    }

    /**
     * Loads lib&lt;libraryName&gt;.so, creates its isolate and hands over the app's directories.
     * Call on the main thread, later calls do nothing. Native code then calls into the library
     * from any thread with mobile_platform_thread() of mobile_platform.h. Throws when the isolate
     * does not start.
     *
     * @param logOutput sends the library's System.out and System.err to logcat, Android drops them otherwise
     */
    public static void start(Context context, String libraryName, boolean logOutput) {
        if (started) {
            return;
        }
        System.loadLibrary(libraryName);
        app = context.getApplicationContext();
        // The library's JDK finds neither on Android and starts in GMT and English. The app's parameters
        // come after these, and the last one for a property counts
        Locale locale = Locale.getDefault();
        nativeAddStartParam("-Duser.timezone=" + TimeZone.getDefault().getID());
        nativeAddStartParam("-Duser.language=" + locale.getLanguage());
        nativeAddStartParam("-Duser.country=" + locale.getCountry());
        nativeAddStartParam("-Duser.script=" + locale.getScript());
        // The 24 hour setting as the format locale's hour cycle, which an app's user.extensions replaces as
        // well. The locale's own extension (fw, nu, ca since Android 14) is not passed yet
        boolean extensions = false;
        for (String param : startParams) {
            extensions |= param.startsWith("-Duser.extensions=") || param.startsWith("-Duser.extensions.format=");
        }
        if (!extensions) {
            nativeAddStartParam("-Duser.extensions.format=u-hc-" + (DateFormat.is24HourFormat(app) ? "h23" : "h12"));
        }
        for (String param : startParams) {
            nativeAddStartParam(param);
        }
        if (!nativeStart(app, app.getCacheDir().getAbsolutePath(), app.getFilesDir().getAbsolutePath(),
                app.getCacheDir().getAbsolutePath(), app.getApplicationInfo().nativeLibraryDir, logOutput)) {
            throw new IllegalStateException("lib" + libraryName + ".so did not start, logcat has the reason under mobile-platform");
        }
        started = true;
        ((Application) app).registerActivityLifecycleCallbacks(new AppState());
        nativeDevice("Android", Build.MODEL, "Android", Build.VERSION.RELEASE);
        sendDisplay(app.getResources().getConfiguration());
        app.registerComponentCallbacks(new ComponentCallbacks() {
            @Override
            public void onConfigurationChanged(Configuration configuration) {
                sendDisplay(configuration);
            }

            @Override
            public void onLowMemory() {
            }
        });
        // Remove animations sets the scales to 0, which is no configuration change
        app.getContentResolver().registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false,
                new ContentObserver(new Handler(Looper.getMainLooper())) {
                    @Override
                    public void onChange(boolean selfChange) {
                        sendDisplay(app.getResources().getConfiguration());
                    }
                });
        if (context instanceof Activity) {
            current = (Activity) context;
            nativeActivity(current);
        }
    }

    /**
     * Receives what an activity that startForResult ran handed back
     */
    public interface ActivityResult {

        /**
         * Called on the main thread
         *
         * @param resultCode Activity.RESULT_OK or what else the activity set, RESULT_CANCELED also when none could run the intent
         * @param data       what the activity returned, which may be nothing
         */
        void onResult(int resultCode, Intent data);

    }

    /**
     * Runs an intent for a result, a document picker for example, for a module's Android classes,
     * which have no activity that would get the result. Call after start, on any thread.
     *
     * @return false when the app has no activity in front, the listener is not called then
     */
    public static boolean startForResult(Intent intent, ActivityResult listener) {
        Activity activity = current;
        if (activity == null) {
            return false;
        }
        long request;
        synchronized (activityResults) {
            request = ++lastActivityRequest;
            activityResults.put(request, listener);
        }
        activity.startActivity(new Intent(activity, RequestActivity.class)
                .putExtra(RequestActivity.INTENT, intent)
                .putExtra(RequestActivity.REQUEST, request));
        return true;
    }

    // A process that Android restarted under the other activity has nobody who waits
    static void activityResult(long request, int resultCode, Intent data) {
        ActivityResult listener;
        synchronized (activityResults) {
            listener = activityResults.remove(request);
        }
        if (listener != null) {
            listener.onResult(resultCode, data);
        }
    }

    // MobilePlatform.requestPermissions in the image, on any of its threads: 1 when all are granted, -1 when
    // no activity could show the question, 0 when RequestActivity answers later
    static int requestPermissions(String[] permissions, long request) {
        boolean granted = true;
        for (String permission : permissions) {
            granted &= app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }
        Activity activity = current;
        if (granted || activity == null) {
            return granted ? 1 : -1;
        }
        activity.startActivity(new Intent(activity, RequestActivity.class)
                .putExtra(RequestActivity.PERMISSIONS, permissions)
                .putExtra(RequestActivity.REQUEST, request));
        return 0;
    }

    // A process that Android restarted under the question has no library yet and nobody who waits
    static void permissionResult(long request, boolean granted) {
        if (started) {
            nativePermissionResult(request, granted);
        }
    }

    // The ints of MobilePlatform in the image, and the Activity natives in the image reach the UI through.
    // RequestActivity does not count: the app's activity stays the current one and is paused meanwhile
    private static final class AppState implements Application.ActivityLifecycleCallbacks {

        @Override
        public void onActivityResumed(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            setCurrent(activity);
            nativeAppState(0);
        }

        @Override
        public void onActivityPaused(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            nativeAppState(1);
        }

        @Override
        public void onActivityStopped(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            nativeAppState(2);
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            if (activity instanceof RequestActivity) {
                return;
            }
            setCurrent(activity);
        }

        @Override
        public void onActivityStarted(Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
            if (activity == current) {
                setCurrent(null);
            }
        }

    }

    // The whole screen, which the application's own metrics leave the system bars out of on some versions
    private static void sendDisplay(Configuration configuration) {
        DisplayMetrics metrics = new DisplayMetrics();
        ((DisplayManager) app.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics);
        nativeDisplay(metrics.widthPixels, metrics.heightPixels, metrics.density,
                configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
                (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES,
                Settings.Global.getFloat(app.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0);
    }

    private static void setCurrent(Activity activity) {
        if (activity != current) {
            current = activity;
            nativeActivity(activity);
        }
    }

    private static native void nativeAddStartParam(String param);

    private static native boolean nativeStart(Context context, String tmp, String files, String cache, String nativeLibDir, boolean logOutput);

    private static native void nativeAppState(int state);

    private static native void nativeActivity(Activity activity);

    private static native void nativePermissionResult(long request, boolean granted);

    private static native void nativeDevice(String kind, String model, String os, String version);

    private static native void nativeDisplay(int widthPixels, int heightPixels, double density, boolean landscape, boolean dark,
                                             boolean reducedMotion);

    private MobileHost() {
    }

    private static boolean started;
    private static Context app;
    private static final List<String> startParams = new ArrayList<>();
    private static volatile Activity current;
    private static final Map<Long, ActivityResult> activityResults = new HashMap<>();
    private static long lastActivityRequest; // guarded by activityResults

}
