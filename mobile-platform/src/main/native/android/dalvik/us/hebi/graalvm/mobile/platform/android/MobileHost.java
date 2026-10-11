package us.hebi.graalvm.mobile.platform.android;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * Starts a native-image built library in an Android app and keeps it informed about the app state.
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
    public static long start(Context context) {
        if (thread != 0) {
            return thread;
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
        return start(context, library);
    }

    /**
     * Same as the three argument start with System.out and System.err in logcat
     */
    public static long start(Context context, String libraryName) {
        return start(context, libraryName, true);
    }

    /**
     * Loads lib&lt;libraryName&gt;.so, creates its isolate and hands over the app's directories.
     * Call on the main thread, later calls return the first result.
     *
     * @param logOutput sends the library's System.out and System.err to logcat, Android drops them otherwise
     * @return the isolate thread of the main thread, which calls into the library pass back
     */
    public static long start(Context context, String libraryName, boolean logOutput) {
        if (thread != 0) {
            return thread;
        }
        System.loadLibrary(libraryName);
        Context app = context.getApplicationContext();
        thread = nativeStart(app, app.getCacheDir().getAbsolutePath(), app.getFilesDir().getAbsolutePath(),
                app.getCacheDir().getAbsolutePath(), app.getApplicationInfo().nativeLibraryDir, logOutput);
        ((Application) app).registerActivityLifecycleCallbacks(new AppState());
        if (context instanceof Activity) {
            current = (Activity) context;
            nativeActivity(current);
        }
        return thread;
    }

    // The ints of MobilePlatform in the image, and the Activity natives in the image reach the UI through
    private static final class AppState implements Application.ActivityLifecycleCallbacks {

        @Override
        public void onActivityResumed(Activity activity) {
            setCurrent(activity);
            nativeAppState(0);
        }

        @Override
        public void onActivityPaused(Activity activity) {
            nativeAppState(1);
        }

        @Override
        public void onActivityStopped(Activity activity) {
            nativeAppState(2);
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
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

    private static void setCurrent(Activity activity) {
        if (activity != current) {
            current = activity;
            nativeActivity(activity);
        }
    }

    private static native long nativeStart(Context context, String tmp, String files, String cache, String nativeLibDir, boolean logOutput);

    private static native void nativeAppState(int state);

    private static native void nativeActivity(Activity activity);

    private MobileHost() {
    }

    private static long thread;
    private static Activity current;

}
