package us.hebi.mobile.platform.android;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.os.Parcelable;
import android.os.PowerManager;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.HapticFeedbackConstants;
import android.view.OrientationEventListener;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;

/**
 * Starts a library built with native-image in an Android app, and keeps the library informed about the app state, the
 * display, and the power state.
 * <p>
 * MobilePackageFeature compiles this class when an app builds its image, and puts it into the library module next to
 * the image.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobileHost {

    /** Application meta-data with the library name, set in the manifest of the generated library */
    public static final String LIBRARY = "us.hebi.mobile.library";

    /** Application meta-data with the main class of the image, set in the manifest of the generated library */
    public static final String MAIN_CLASS = "us.hebi.mobile.main";

    /** Intent extra with the id of the MobileNotifications notification that the user tapped to open the app */
    public static final String NOTIFICATION_ID = "us.hebi.mobile.notification.id";

    /** Intent extra with the payload of the tapped notification. Not set for a null payload. */
    public static final String NOTIFICATION_PAYLOAD = "us.hebi.mobile.notification.payload";

    /**
     * Intent extra with the message id of a MobilePush message. It is set if the user opened the app by tapping the
     * notification that Firebase showed for the message. The data of the message is in the other extras.
     */
    public static final String PUSH_MESSAGE_ID = "google.message_id";

    /**
     * Starts the library that the manifest of the app sets in {@value #LIBRARY}. System.out and System.err go to logcat
     * with the tags stdout and stderr.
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
        start(context, library, true);
    }

    /**
     * Adds a start parameter in the form of the Java command line, such as "-Dname=value", "-Xmx256m", or
     * "-XX:Name=value". Must be called before start. An -X or -XX option that the library does not know fails the
     * start, and a parameter that does not start with -D or -X is dropped with an error in the log.
     * <p>
     * The start sets user.timezone, user.language, user.country, user.script, and user.extensions.format to the values
     * of the phone, unless a parameter sets them.
     */
    public static void addStartParam(String param) {
        if (app != null) {
            throw new IllegalStateException("The library has started, " + param + " comes too late");
        }
        startParams.add(param);
    }

    /**
     * Loads lib&lt;libraryName&gt;.so, creates the isolate, and passes the directories of the app. Must be called on
     * the main thread, and later calls do nothing. Throws if the isolate does not start. Native code can then call into
     * the library from any thread with mobile_platform_thread() of mobile_platform.h.
     * <p>
     * A host with an activity should pass the activity as the context. With any other context the app state is
     * BACKGROUND until an activity resumes, and an activity that is already resumed only counts after its next resume.
     *
     * @param logOutput sends System.out and System.err of the library to logcat with the tags stdout and stderr.
     *                  Android drops them otherwise.
     */
    public static void start(Context context, String libraryName, boolean logOutput) {
        if (started) {
            return;
        }
        System.loadLibrary(libraryName);
        app = context.getApplicationContext();
        // The JDK in the library does not find the time zone and the language on Android, and would start in GMT and
        // English. The parameters of the app come after these, and the last one for a property wins.
        Locale locale = Locale.getDefault();
        nativeAddStartParam("-Duser.timezone=" + TimeZone.getDefault().getID());
        nativeAddStartParam("-Duser.language=" + locale.getLanguage());
        nativeAddStartParam("-Duser.country=" + locale.getCountry());
        nativeAddStartParam("-Duser.script=" + locale.getScript());
        // All languages of the phone in order, for AppLanguages
        nativeAddStartParam("-Dmobile.user.languages=" + LocaleList.getDefault().toLanguageTags());
        // The 24-hour setting becomes the hour cycle of the format locale, unless the app passes user.extensions or
        // user.extensions.format. The other extensions of the locale (fw, nu, ca since Android 14) are not passed yet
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
        // An app has no user folder on Android, so its documents are its files
        String files = app.getFilesDir().getAbsolutePath();
        if (!nativeStart(app, app.getCacheDir().getAbsolutePath(), files, app.getCacheDir().getAbsolutePath(), files,
                app.getApplicationInfo().nativeLibraryDir, logOutput)) {
            throw new IllegalStateException("lib" + libraryName + ".so did not start, logcat has the reason under mobile-platform");
        }
        started = true;
        held = new OrientationEventListener(app) {
            @Override
            public void onOrientationChanged(int degrees) {
                heldDegrees = degrees;
            }
        };
        ((Application) app).registerActivityLifecycleCallbacks(new LifecycleCallbacks());
        sendDevice();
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
        // The setting "Remove animations" sets the scales to 0. Android does not report this as a configuration change,
        // so the setting has a separate observer.
        app.getContentResolver().registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false,
                new ContentObserver(new Handler(Looper.getMainLooper())) {
                    @Override
                    public void onChange(boolean selfChange) {
                        sendDisplay(app.getResources().getConfiguration());
                    }
                });
        app.getContentResolver().registerContentObserver(Settings.System.getUriFor(Settings.System.TEXT_SHOW_PASSWORD), false,
                new ContentObserver(new Handler(Looper.getMainLooper())) {
                    @Override
                    public void onChange(boolean selfChange) {
                        sendDisplay(app.getResources().getConfiguration());
                    }
                });
        // If the phone turns straight from one landscape side to the other, the size stays the same. Android does not
        // report this as a configuration change. Other changes of the display, such as its refresh rate, and a turn
        // already reported by the configuration send nothing
        DisplayManager displays = (DisplayManager) app.getSystemService(Context.DISPLAY_SERVICE);
        displays.registerDisplayListener(new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayChanged(int displayId) {
                if (displayId == Display.DEFAULT_DISPLAY && displays.getDisplay(displayId).getRotation() != sentRotation) {
                    sendDisplay(app.getResources().getConfiguration());
                }
            }

            @Override
            public void onDisplayAdded(int displayId) {
            }

            @Override
            public void onDisplayRemoved(int displayId) {
            }
        }, new Handler(Looper.getMainLooper()));
        // Sticky, so the current level arrives right away
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int tenthsCelsius = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                batteryPercent = level < 0 || scale <= 0 ? Double.NaN : 100.0 * level / scale;
                batteryCelsius = tenthsCelsius == Integer.MIN_VALUE ? Double.NaN : tenthsCelsius / 10.0;
                batteryState = getBatteryState(intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1),
                        intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0));
                nativePower(batteryPercent, batteryCelsius, batteryState, thermalState);
            }
        }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        // The current status right away, then every change
        if (Build.VERSION.SDK_INT >= 29) {
            ((PowerManager) app.getSystemService(Context.POWER_SERVICE)).addThermalStatusListener(
                    new PowerManager.OnThermalStatusChangedListener() {
                        @Override
                        public void onThermalStatusChanged(int status) {
                            thermalState = getThermalState(status);
                            nativePower(batteryPercent, batteryCelsius, batteryState, thermalState);
                        }
                    });
        }
        if (context instanceof Activity) {
            // The image starts ACTIVE
            appState = 0;
            currentActivity = (Activity) context;
            nativeActivity(currentActivity);
        } else {
            // A start from a service or a receiver has no activity in front, until one resumes
            setAppState(2);
        }
    }

    /**
     * Receives the result of an activity that was started with startForResult
     */
    public interface ActivityResultListener {

        /**
         * Called on the main thread
         *
         * @param resultCode Activity.RESULT_OK or another code set by the activity.
         *                   RESULT_CANCELED also when no activity could run the intent
         * @param data       what the activity returned, may be null
         */
        void onResult(int resultCode, Intent data);

    }

    /**
     * Receives the taps on notifications that deliverIntent passes on
     */
    public interface NotificationTapListener {

        /**
         * Called on the main thread. Earlier taps arrive on the thread that calls setNotificationTapListener.
         *
         * @param extras the extras of the intent, with {@value #NOTIFICATION_ID}, and {@value #NOTIFICATION_PAYLOAD} if
         *               the notification has a payload
         */
        void onTap(Bundle extras);

    }

    /**
     * Receives the taps on the notifications of push messages that deliverIntent passes on
     */
    public interface PushTapListener {

        /**
         * Called on the main thread. Earlier taps arrive on the thread that calls setPushTapListener.
         *
         * @param extras the extras of the intent, with {@value #PUSH_MESSAGE_ID} and the data of the message
         */
        void onTap(Bundle extras);

    }

    /**
     * Sets the listener for taps on notifications. This is meant for the Android class of MobileNotifications
     * (mobilefx-incubator). Earlier taps are passed on during this call. A second call replaces the first. Can be
     * called from any thread.
     */
    public static void setNotificationTapListener(NotificationTapListener taps) {
        List<Bundle> waiting;
        synchronized (tapsBefore) {
            notificationTapListener = taps;
            waiting = getAndClearTaps(false);
        }
        for (Bundle tap : waiting) {
            taps.onTap(tap);
        }
    }

    /**
     * Sets the listener for taps on the notifications of push messages. This is meant for the Android class of
     * MobilePush (mobilefx-incubator). Earlier taps are passed on during this call. A second call replaces the first.
     * Can be called from any thread.
     */
    public static void setPushTapListener(PushTapListener taps) {
        List<Bundle> waiting;
        synchronized (tapsBefore) {
            pushTapListener = taps;
            waiting = getAndClearTaps(true);
        }
        for (Bundle tap : waiting) {
            taps.onTap(tap);
        }
    }

    // The kept taps of one kind, under the lock
    private static List<Bundle> getAndClearTaps(boolean push) {
        List<Bundle> taken = new ArrayList<>();
        for (Iterator<Bundle> waiting = tapsBefore.iterator(); waiting.hasNext(); ) {
            Bundle tap = waiting.next();
            if (tap.containsKey(PUSH_MESSAGE_ID) == push) {
                taken.add(tap);
                waiting.remove();
            }
        }
        return taken;
    }

    // Takes the extras of an intent with NOTIFICATION_ID or PUSH_MESSAGE_ID
    private static void deliverTap(Bundle extras) {
        boolean push = extras.containsKey(PUSH_MESSAGE_ID);
        NotificationTapListener notification;
        PushTapListener pushed;
        synchronized (tapsBefore) {
            notification = notificationTapListener;
            pushed = pushTapListener;
            if (push ? pushed == null : notification == null) {
                // Without MobilePush, an app that handles the Firebase taps itself never takes them from here
                if (tapsBefore.size() >= TAPS_KEPT) {
                    tapsBefore.remove(0);
                    Log.w(TAG, "dropped the oldest notification tap that the image did not take, the host keeps "
                            + TAPS_KEPT);
                }
                tapsBefore.add(extras);
                return;
            }
        }
        if (push) {
            pushed.onTap(extras);
        } else {
            notification.onTap(extras);
        }
    }

    /**
     * The activity of the app that was created or resumed last, for the Android classes of a module. Null while the app
     * has none. Read it inside the call that uses it. Can be called from any thread.
     */
    public static Activity getCurrentActivity() {
        return currentActivity;
    }

    /**
     * Whether an activity of the app is visible (resumed or paused), so MobilePlatform.getAppState() in the image is
     * not BACKGROUND. Can be called from any thread.
     */
    public static boolean isVisible() {
        return appState != 2;
    }

    /**
     * Runs an intent for a result, for example a document picker. This is for the Android classes of a module, which
     * have no activity to receive the result. Must be called after start, on any thread.
     *
     * @return false if the app has no activity or if the request could not be started. The listener is not called in
     * that case.
     */
    public static boolean startForResult(Intent intent, ActivityResultListener listener) {
        Activity activity = currentActivity;
        if (activity == null) {
            return false;
        }
        long request;
        synchronized (activityResults) {
            request = ++lastActivityRequest;
            activityResults.put(request, listener);
        }
        try {
            activity.startActivity(new Intent(activity, RequestActivity.class)
                    .putExtra(RequestActivity.INTENT, intent)
                    .putExtra(RequestActivity.REQUEST, request));
        } catch (RuntimeException e) { // e.g. no RequestActivity in the manifest of the app
            Log.e(TAG, "could not start the request for " + intent, e);
            synchronized (activityResults) {
                activityResults.remove(request);
            }
            return false;
        }
        return true;
    }

    // Nobody waits for the result if Android restarted the process under the other activity
    static void deliverActivityResult(long request, int resultCode, Intent data) {
        ActivityResultListener listener;
        synchronized (activityResults) {
            listener = activityResults.remove(request);
        }
        if (listener != null) {
            listener.onResult(resultCode, data);
        }
    }

    /**
     * Passes an intent from another app or a notification to the image. Must be called after start with getIntent() in
     * onCreate, unless the activity is recreated, and in onNewIntent. What happens depends on the intent:
     * <ul>
     * <li>Files are the data of a VIEW, or the streams of a SEND or SEND_MULTIPLE. They go to the file open listeners
     * of MobilePlatform. The files are copied on a separate thread into "opened" in the cache directory, which is the
     * temp directory of the image, and the listeners get them together. A copy that still runs when the activity
     * finishes fails, since the permission to read the file ends with the activity.
     * <li>A VIEW of a URL that is not a file goes unchanged to the URL open listeners of MobilePlatform, on the calling
     * thread. This is a custom scheme or an App Link that the intent filters of the activity accept.
     * <li>The tap on a MobileNotifications notification has {@value #NOTIFICATION_ID}. It goes to the notification tap
     * listener, or waits until one is set.
     * <li>The tap on a MobilePush notification has {@value #PUSH_MESSAGE_ID}. It goes to the push tap listener, or
     * waits until one is set. A link in the notification then goes to the URL open listeners.
     * </ul>
     * Any other intent does nothing.
     */
    public static void deliverIntent(Intent intent) {
        if (!started) {
            throw new IllegalStateException("The library has not started, call start before deliverIntent");
        }
        // An activity that comes back from the recents gets the intent of its first start again
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return;
        }
        Bundle extras = intent.getExtras();
        if (extras != null && extras.getString(NOTIFICATION_ID) != null) {
            deliverTap(extras);
            return;
        }
        if (extras != null && extras.getString(PUSH_MESSAGE_ID) != null) {
            deliverTap(extras);
            if (intent.getData() == null) {
                return;
            }
        }
        Uri data = intent.getData();
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && data != null && !"content".equals(data.getScheme())
                && !"file".equals(data.getScheme())) {
            nativeOpenedUrl(data.toString());
            return;
        }
        final List<Uri> uris = getUris(intent);
        if (uris.isEmpty()) {
            return;
        }
        final Handler main = new Handler(Looper.getMainLooper());
        // A document may come from the network
        new Thread(new Runnable() {
            @Override
            public void run() {
                Set<String> names = new HashSet<>();
                List<String> copies = new ArrayList<>();
                for (int i = 0; i < uris.size(); i++) {
                    File copy = copyOpened(uris.get(i), i, names);
                    if (copy != null) {
                        copies.add(copy.getAbsolutePath());
                    }
                }
                if (copies.isEmpty()) {
                    return;
                }
                final String[] paths = copies.toArray(new String[0]);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        nativeOpened(paths);
                    }
                });
            }
        }, "mobile-platform-opened").start();
    }

    private static List<Uri> getUris(Intent intent) {
        List<Uri> uris = new ArrayList<>();
        String action = intent.getAction();
        try {
            if (Intent.ACTION_SEND.equals(action)) {
                Parcelable stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                if (stream instanceof Uri) {
                    uris.add((Uri) stream);
                }
            } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
                ArrayList<Parcelable> streams = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if (streams != null) {
                    for (Parcelable stream : streams) {
                        if (stream instanceof Uri) {
                            uris.add((Uri) stream);
                        }
                    }
                }
            } else if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
                uris.add(intent.getData());
            }
        } catch (RuntimeException e) { // any app can send extras of a class this one does not have
            Log.e(TAG, "could not read the files of " + intent, e);
        }
        return uris;
    }

    // Written next to "opened" first, so "opened" only ever has whole files. Then moved over a file with the same name.
    private static File copyOpened(Uri uri, int index, Set<String> names) {
        ContentResolver resolver = app.getContentResolver();
        File opened = new File(app.getCacheDir(), "opened");
        File staged = new File(app.getCacheDir(), "opened-" + UUID.randomUUID() + ".part");
        try (InputStream in = resolver.openInputStream(uri);
             OutputStream out = new FileOutputStream(staged)) {
            byte[] buffer = new byte[64 * 1024];
            for (int n = in.read(buffer); n != -1; n = in.read(buffer)) {
                out.write(buffer, 0, n);
            }
        } catch (IOException | RuntimeException e) { // a SecurityException, or no stream at all
            Log.e(TAG, "could not copy " + uri, e);
            staged.delete();
            return null;
        }
        // Two files with the same name in one intent are both kept, the second as name-1.txt
        String original = getFileName(resolver, uri, index);
        String name = original;
        int dot = original.lastIndexOf('.');
        for (int n = 1; !names.add(name); n++) {
            name = dot > 0 ? original.substring(0, dot) + '-' + n + original.substring(dot) : original + '-' + n;
        }
        File copy = new File(opened, name);
        if (!opened.isDirectory() && !opened.mkdirs() || copy.exists() && !copy.delete() || !staged.renameTo(copy)) {
            Log.e(TAG, "could not move " + uri + " into " + opened);
            staged.delete();
            return null;
        }
        return copy;
    }

    // The name of the file from the sender. The path of a content URI does not have to end with this name
    private static String getFileName(ContentResolver resolver, Uri uri, int index) {
        String name = null;
        if ("file".equals(uri.getScheme())) {
            name = uri.getLastPathSegment();
        } else {
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    name = cursor.getString(0);
                }
            } catch (RuntimeException e) {
                // a provider without the column. The copy shows whether it can be read
            }
        }
        return name == null || name.isEmpty() ? "opened-" + index : name.replace('/', '_');
    }

    // Called by MobilePermission.ofAndroid in the image, on any of its threads. 1 when all are granted, -1 when
    // no activity could show the question, 0 when RequestActivity answers later. One question shows
    // at a time, and the others wait for its answer
    static int requestPermissions(String[] permissions, long request) {
        synchronized (queuedPermissions) {
            if (askingPermissions != 0) {
                queuedPermissions.put(request, permissions);
                return 0;
            }
            askingPermissions = request;
        }
        int state = askPermissions(permissions, request);
        if (state != 0) {
            askNextPermissions(request);
        }
        return state;
    }

    // After the answer to the shown question, shows the next waiting one
    private static void askNextPermissions(long answered) {
        long request;
        String[] permissions;
        synchronized (queuedPermissions) {
            if (answered != askingPermissions) {
                return;
            }
            askingPermissions = 0;
            Iterator<Map.Entry<Long, String[]>> queued = queuedPermissions.entrySet().iterator();
            if (!queued.hasNext()) {
                return;
            }
            Map.Entry<Long, String[]> next = queued.next();
            queued.remove();
            askingPermissions = request = next.getKey();
            permissions = next.getValue();
        }
        int state = askPermissions(permissions, request);
        if (state != 0) {
            deliverPermissionResult(request, state > 0);
        }
    }

    private static int askPermissions(String[] permissions, long request) {
        boolean granted = true;
        for (String permission : permissions) {
            granted &= app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }
        Activity activity = currentActivity;
        if (granted || activity == null) {
            return granted ? 1 : -1;
        }
        boolean[] rationales = new boolean[permissions.length];
        for (int i = 0; i < permissions.length; i++) {
            rationales[i] = activity.shouldShowRequestPermissionRationale(permissions[i]);
        }
        try {
            activity.startActivity(new Intent(activity, RequestActivity.class)
                    .putExtra(RequestActivity.PERMISSIONS, permissions)
                    .putExtra(RequestActivity.RATIONALES, rationales)
                    .putExtra(RequestActivity.REQUEST, request));
        } catch (RuntimeException e) { // e.g. no RequestActivity in the manifest of the app
            Log.e(TAG, "could not start the request for " + Arrays.toString(permissions), e);
            return -1;
        }
        return 0;
    }

    // Called by MobilePermission.ofAndroid in the image, on any of its threads. Returns the ordinal of its
    // PermissionStatus. If a permission is denied for good, Android only stops asking for a rationale. This looks the
    // same as a permission that was never requested, so RequestActivity remembers the denied ones
    static int checkPermission(String permission) {
        SharedPreferences blocked = app.getSharedPreferences(BLOCKED, Context.MODE_PRIVATE);
        if (app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            if (blocked.contains(permission)) {
                blocked.edit().remove(permission).apply();
            }
            return 0;
        }
        Activity activity = currentActivity;
        boolean rationale = activity != null && activity.shouldShowRequestPermissionRationale(permission);
        return !rationale && blocked.contains(permission) ? 2 : 1;
    }

    // Called by RequestActivity after a question that was denied, with a rationale before and none after it
    static void rememberBlocked(String permission) {
        app.getSharedPreferences(BLOCKED, Context.MODE_PRIVATE).edit().putBoolean(permission, true).apply();
    }

    // Called by MobilePlatform.playHaptic (the ordinal of its Haptic) in the image, on any of its threads. The
    // feedback of a view needs no permission, but a Vibrator does
    static void playHaptic(int kind) {
        final Activity activity = currentActivity;
        if (activity == null) {
            return;
        }
        final int feedback = getFeedbackConstant(kind);
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.getWindow().getDecorView().performHapticFeedback(feedback);
            }
        });
    }

    // The constant of a Haptic, or the nearest older one where it is new
    private static int getFeedbackConstant(int kind) {
        boolean android11 = Build.VERSION.SDK_INT >= 30;
        boolean android14 = Build.VERSION.SDK_INT >= 34;
        switch (kind) {
            case 0: // TAP
                return HapticFeedbackConstants.KEYBOARD_TAP;
            case 1: // SELECTION
                return HapticFeedbackConstants.CLOCK_TICK;
            case 3: // THRESHOLD
                return android14 ? HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE : HapticFeedbackConstants.CONTEXT_CLICK;
            case 4: // TOGGLE_ON
                return android14 ? HapticFeedbackConstants.TOGGLE_ON : HapticFeedbackConstants.CONTEXT_CLICK;
            case 5: // TOGGLE_OFF
                return android14 ? HapticFeedbackConstants.TOGGLE_OFF : HapticFeedbackConstants.CONTEXT_CLICK;
            case 6: // SUCCESS
                return android11 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY;
            case 7: // ERROR
                return android11 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS;
            case 8: // VIBRATE
            default: // LONG_PRESS
                return HapticFeedbackConstants.LONG_PRESS;
        }
    }

    // Called by MobilePlatform.openAppSettings in the image, on any of its threads
    static void openAppSettings() {
        Intent settings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.getPackageName(), null));
        Activity activity = currentActivity;
        if (activity != null) {
            activity.startActivity(settings);
        } else {
            app.startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    // Called by MobilePlatform.openUrl in the image, on any of its threads
    static void openUrl(String url) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        Activity activity = currentActivity;
        try {
            if (activity != null) {
                activity.startActivity(view);
            } else {
                app.startActivity(view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "no app opens " + url, e);
        }
    }

    /**
     * Passes the system back of Android to the back handler of MobilePlatform in the image. The app goes to the
     * background if there is no handler or if the handler returns false. The onBackPressed and the
     * OnBackInvokedCallback of an activity call this on the main thread after start. While a module has set a back
     * override, only the override runs.
     */
    public static void back() {
        Runnable override = backOverride;
        if (override != null) {
            override.run();
        } else {
            nativeBack();
        }
    }

    /**
     * Overrides the system back until it is cleared, for example for a fullscreen view that is closed by going back.
     * Only for the modules of this library, since apps handle back in Java. A later override replaces it. Must be
     * called on the main thread.
     */
    public static void setBackOverride(Runnable override) {
        backOverride = override;
    }

    /** Clears the override if it is still the current one. Only for the modules of this library, on the main thread. */
    public static void clearBackOverride(Runnable override) {
        if (backOverride == override) {
            backOverride = null;
        }
    }

    private static Runnable backOverride; // main thread

    // Called by MobilePlatform in the image, on any of its threads, when the back handler did not go back
    static void moveToBackground() {
        final Activity activity = currentActivity;
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.moveTaskToBack(true);
            }
        });
    }

    // Called by MobilePlatform.setOrientationLock in the image, on any of its threads, with the ordinal of an
    // OrientationLock. A rotation keeps the activity if orientation and screenSize are in its configChanges. Unlocked,
    // the sensor turns the app as the phone is held. A phone lying flat is not held in any orientation, so then the
    // app goes back to portrait if it was in portrait before the lock
    static void setOrientationLock(final int lock) {
        final Activity activity = currentActivity;
        Log.d(TAG, "orientation lock " + lock + (activity == null ? " without an activity" : ""));
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (lock != LOCK_NONE) {
                    if (orientationLock == LOCK_NONE) {
                        portraitBeforeLock = activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
                        heldDegrees = OrientationEventListener.ORIENTATION_UNKNOWN;
                        held.enable();
                    }
                    orientationLock = lock;
                    activity.setRequestedOrientation(toRequestedOrientation(lock));
                } else {
                    orientationLock = LOCK_NONE;
                    held.disable();
                    if (portraitBeforeLock && heldDegrees == OrientationEventListener.ORIENTATION_UNKNOWN) {
                        activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                    }
                    activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                }
                Log.d(TAG, "requested orientation " + activity.getRequestedOrientation());
            }
        });
    }

    // Android's landscape is the phone turned to the left, the reverse one to the right
    private static int toRequestedOrientation(int lock) {
        switch (lock) {
            case LOCK_PORTRAIT: return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
            case LOCK_PORTRAIT_UPSIDE_DOWN: return ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT;
            case LOCK_LANDSCAPE_LEFT: return ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            case LOCK_LANDSCAPE_RIGHT: return ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
            case LOCK_LANDSCAPE: return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            case LOCK_ALL: return ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR;
            default: return ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        }
    }

    // Called by MobilePlatform.setKeepScreenOn in the image, on any of its threads
    static void setKeepScreenOn(final boolean on) {
        final Activity activity = currentActivity;
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (on) {
                    activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } else {
                    activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            }
        });
    }

    // Called by MobilePlatform.setAppearance in the image, on any of its threads: 1 dark, 0 light, -1 follows the
    // system
    static void setAppearance(final int dark) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                appearance = dark;
                Activity activity = currentActivity;
                if (activity != null) {
                    setBarIconColors(activity, activity.getResources().getConfiguration());
                }
            }
        });
    }

    /**
     * Sets dark icons on the status and the navigation bar for the light appearance, and light icons for the dark one.
     * This follows the system unless MobilePlatform.setAppearance in the image chose an appearance for the app. An
     * activity that draws below the bars is expected to have the same appearance. Such an activity calls this in
     * onCreate and onConfigurationChanged, on the main thread.
     */
    public static void setBarIconColors(Activity activity, Configuration configuration) {
        boolean dark = appearance < 0
                ? (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                : appearance != 0;
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            window.getInsetsController().setSystemBarsAppearance(dark ? 0 : light, light);
            return;
        }
        View decor = window.getDecorView();
        int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int flags = decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(dark ? flags & ~light : flags | light);
    }

    // If Android restarted the process under the question, the library has not started yet and nobody waits for the
    // answer. RequestActivity answers once more as it finishes. The second answer is ignored.
    static void deliverPermissionResult(long request, boolean granted) {
        if (started) {
            nativePermissionResult(request, granted);
        }
        askNextPermissions(request);
    }

    // The codes of MobilePlatform.AppState in the image, and the Activity through which natives in the image reach the
    // UI. RequestActivity does not count. While it is shown, the activity of the app is paused but stays current
    private static final class LifecycleCallbacks implements Application.ActivityLifecycleCallbacks {

        @Override
        public void onActivityResumed(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            setCurrentActivity(activity);
            MobileNativeViews.onActivityResumed();
            setAppState(0);
        }

        @Override
        public void onActivityPaused(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            setAppState(1);
        }

        @Override
        public void onActivityStopped(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            held.disable();
            setAppState(2);
        }

        // A recreated activity keeps the lock
        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            if (activity instanceof RequestActivity) {
                return;
            }
            setCurrentActivity(activity);
            if (orientationLock != LOCK_NONE) {
                activity.setRequestedOrientation(toRequestedOrientation(orientationLock));
            }
        }

        // The orientation sensor of a lock runs while the app is visible
        @Override
        public void onActivityStarted(Activity activity) {
            if (!(activity instanceof RequestActivity) && orientationLock != LOCK_NONE) {
                held.enable();
            }
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
            if (activity == currentActivity) {
                setCurrentActivity(null);
            }
        }

    }

    // Sends the device with the versionName and versionCode of the app
    private static void sendDevice() {
        String versionName = "";
        long versionCode = 0;
        try {
            PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
            versionName = info.versionName != null ? info.versionName : "";
            versionCode = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            Log.e(TAG, "no package info", e);
        }
        nativeDevice("Android", Build.MODEL, "Android", Build.VERSION.RELEASE, versionName, Long.toString(versionCode));
    }

    // Sends the size of the whole screen, since the metrics of the application leave out the system bars on some
    // versions. Size, landscape, and rotation come from the display, because the callbacks of the display and of the
    // configuration arrive in either order
    private static void sendDisplay(Configuration configuration) {
        DisplayMetrics metrics = new DisplayMetrics();
        Display display = ((DisplayManager) app.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        display.getRealMetrics(metrics);
        sentRotation = display.getRotation();
        nativeDisplay(metrics.widthPixels, metrics.heightPixels, metrics.density, Math.round(configuration.fontScale * 100) / 100.0,
                metrics.widthPixels > metrics.heightPixels, sentRotation * 90,
                (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES,
                Settings.Global.getFloat(app.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0,
                // On when unset, as in Compose
                Settings.System.getInt(app.getContentResolver(), Settings.System.TEXT_SHOW_PASSWORD, 1) > 0);
    }

    // The ordinals of MobilePlatform.BatteryState in the image: not charging while plugged is connected, else
    // discharging
    private static int getBatteryState(int status, int plugged) {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING:
                return 1;
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
                return 2;
            case BatteryManager.BATTERY_STATUS_FULL:
                return 3;
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:
                return plugged != 0 ? 4 : 2;
            default:
                return 0;
        }
    }

    // The ordinals of MobilePlatform.ThermalState in the image, which has the scale of NSProcessInfoThermalState on
    // iOS. Light and moderate are fair, and severe is serious
    private static int getThermalState(int status) {
        switch (status) {
            case PowerManager.THERMAL_STATUS_NONE:
                return 0;
            case PowerManager.THERMAL_STATUS_LIGHT:
            case PowerManager.THERMAL_STATUS_MODERATE:
                return 1;
            case PowerManager.THERMAL_STATUS_SEVERE:
                return 2;
            default:
                return 3;
        }
    }

    private static void setCurrentActivity(Activity activity) {
        if (activity != currentActivity) {
            currentActivity = activity;
            nativeActivity(activity);
        }
    }

    private static native void nativeAddStartParam(String param);

    private static native boolean nativeStart(Context context, String tmp, String files, String cache, String documents, String nativeLibDir,
                                              boolean logOutput);

    private static void setAppState(int state) {
        appState = state;
        nativeAppState(state);
    }

    private static native void nativeAppState(int state);

    private static native void nativeActivity(Activity activity);

    private static native void nativePermissionResult(long request, boolean granted);

    private static native void nativeBack();

    private static native void nativeOpened(String[] paths);

    private static native void nativeOpenedUrl(String url);

    private static native void nativeDevice(String kind, String model, String os, String version, String appVersion, String appBuild);

    private static native void nativeDisplay(int widthPixels, int heightPixels, double density, double fontScale,
                                             boolean landscape, int rotation, boolean dark, boolean reducedMotion,
                                             boolean showPasswords);

    private static native void nativePower(double batteryPercent, double batteryCelsius, int batteryState, int thermalState);

    private MobileHost() {
    }

    private static final String TAG = "mobile-platform";
    private static final String BLOCKED = "us.hebi.mobile.blocked"; // preferences with the blocked permissions

    private static boolean started;
    private static Context app;
    private static final List<String> startParams = new ArrayList<>();
    private static volatile Activity currentActivity;
    private static volatile int appState = 2; // the code of MobilePlatform.AppState that the image got last
    private static double batteryPercent = Double.NaN; // these four on the main thread
    private static double batteryCelsius = Double.NaN;
    private static int batteryState;
    private static int thermalState;
    private static int sentRotation; // main thread, Surface.ROTATION_*
    private static final Map<Long, ActivityResultListener> activityResults = new HashMap<>();
    private static long lastActivityRequest; // guarded by activityResults
    private static final Map<Long, String[]> queuedPermissions = new LinkedHashMap<>();
    private static long askingPermissions; // the request that shows, 0 for none, guarded by queuedPermissions
    private static final List<Bundle> tapsBefore = new ArrayList<>(); // intent extras until the image takes them
    private static NotificationTapListener notificationTapListener; // guarded by tapsBefore, for the process
    private static PushTapListener pushTapListener; // guarded by tapsBefore, for the process
    private static final int TAPS_KEPT = 100; // MobilePush.KEPT
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    // MobilePlatform.OrientationLock in the image
    private static final int LOCK_NONE = 0;
    private static final int LOCK_PORTRAIT = 1;
    private static final int LOCK_PORTRAIT_UPSIDE_DOWN = 2;
    private static final int LOCK_LANDSCAPE_LEFT = 3;
    private static final int LOCK_LANDSCAPE_RIGHT = 4;
    private static final int LOCK_LANDSCAPE = 5;
    private static final int LOCK_ALL = 6;

    // Main thread only, kept when an activity starts again
    private static int appearance = -1; // 1 dark, 0 light, -1 follows the system
    private static int orientationLock = LOCK_NONE;
    private static boolean portraitBeforeLock;
    private static OrientationEventListener held; // ORIENTATION_UNKNOWN while flat
    private static int heldDegrees;

}
