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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/**
 * Starts a native-image built library in an Android app and keeps it informed about the app state
 * and the display.
 * MobilePackageFeature compiles it when an app builds its image and puts it into the library it
 * writes next to the image.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobileHost {

    /** Application meta-data with the library name, which the generated library's manifest sets */
    public static final String LIBRARY = "us.hebi.mobile.library";

    /** Application meta-data with the image's main class, which the generated library's manifest sets */
    public static final String MAIN_CLASS = "us.hebi.mobile.main";

    /** Intent extra with the id of the notification of MobileNotifications that a tap opened the app with */
    public static final String NOTIFICATION_ID = "us.hebi.mobile.notification.id";

    /** Intent extra with the payload of that notification, none for null */
    public static final String NOTIFICATION_PAYLOAD = "us.hebi.mobile.notification.payload";

    /**
     * Intent extra with the message id of a push message of MobilePush whose notification Firebase showed and a tap
     * opened the app with, the message's data in the other extras
     */
    public static final String PUSH_MESSAGE_ID = "google.message_id";

    /**
     * Starts the library that the app's manifest names in {@value #LIBRARY}, with System.out and System.err in logcat
     * as the tags stdout and stderr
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
     * Starts the library as {@link #start(Context)} does from any thread, for a service, a job or a receiver: on the
     * main thread, which this waits for. True when this call started it, false when it was running. Waits without a
     * timeout, so never call it while the main thread waits for the calling thread
     */
    public static boolean startInBackground(final Context context) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            boolean starting = !started;
            start(context);
            return starting;
        }
        FutureTask<Boolean> start = new FutureTask<>(new Callable<Boolean>() {
            @Override
            public Boolean call() {
                boolean starting = !started;
                start(context);
                return starting;
            }
        });
        new Handler(Looper.getMainLooper()).post(start);
        // The posted start runs anyway, so an interrupt waits it out and stays set for the caller
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return start.get();
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } catch (ExecutionException e) {
            throw e.getCause() instanceof RuntimeException ? (RuntimeException) e.getCause() : new IllegalStateException(e.getCause());
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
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
     * Loads lib&lt;libraryName&gt;.so, creates its isolate and hands over the app's directories.
     * Call on the main thread, later calls do nothing. Native code then calls into the library
     * from any thread with mobile_platform_thread() of mobile_platform.h. Throws when the isolate
     * does not start. A start without an activity reports BACKGROUND until one resumes, so a host with
     * its own activity starts with it: one whose activity is already resumed reads BACKGROUND until its next resume.
     *
     * @param logOutput sends the library's System.out and System.err to logcat as the tags stdout and stderr, Android drops them otherwise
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
        // All of the phone's languages in order, for AppLanguages
        nativeAddStartParam("-Dmobile.user.languages=" + LocaleList.getDefault().toLanguageTags());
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
        // An app has no folder of the user's on Android, so its documents are its files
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
        ((Application) app).registerActivityLifecycleCallbacks(new AppState());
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
        // Remove animations sets the scales to 0, which is no configuration change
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
        // Turning straight from one landscape side to the other keeps the size, which is no configuration change.
        // Other changes of the display, such as its refresh rate, and a turn the configuration already reported send nothing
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
                batteryState = batteryState(intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1),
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
                            thermalState = thermalState(status);
                            nativePower(batteryPercent, batteryCelsius, batteryState, thermalState);
                        }
                    });
        }
        if (context instanceof Activity) {
            current = (Activity) context;
            nativeActivity(current);
        } else {
            // A start from a service or a receiver has no activity in front, until one resumes
            appState(2);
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
     * Gets the taps on notifications that opened hands over
     */
    public interface NotificationTaps {

        /**
         * Called on the main thread, or on the thread of takeNotificationTaps for the taps before it
         *
         * @param extras the intent's, with {@value #NOTIFICATION_ID} and {@value #NOTIFICATION_PAYLOAD} if it has one
         */
        void tapped(Bundle extras);

    }

    /**
     * Gets the taps on notifications of push messages that opened hands over
     */
    public interface PushTaps {

        /**
         * Called on the main thread, or on the thread of takePushTaps for the taps before it
         *
         * @param extras the intent's, with {@value #PUSH_MESSAGE_ID} and the message's data
         */
        void tapped(Bundle extras);

    }

    /**
     * Hands the taps on notifications to the Android class of MobileNotifications (mobilefx-incubator) from now on, the
     * ones that came before right here, on any thread. A second call takes the place of the first
     */
    public static void takeNotificationTaps(NotificationTaps taps) {
        List<Bundle> waiting;
        synchronized (tapsBefore) {
            notificationTaps = taps;
            waiting = takeTaps(false);
        }
        for (Bundle tap : waiting) {
            taps.tapped(tap);
        }
    }

    /**
     * Hands the taps on notifications of push messages to the Android class of MobilePush (mobilefx-incubator) from now
     * on, the ones that came before right here, on any thread. A second call takes the place of the first
     */
    public static void takePushTaps(PushTaps taps) {
        List<Bundle> waiting;
        synchronized (tapsBefore) {
            pushTaps = taps;
            waiting = takeTaps(true);
        }
        for (Bundle tap : waiting) {
            taps.tapped(tap);
        }
    }

    // The kept taps of one kind, under the lock
    private static List<Bundle> takeTaps(boolean push) {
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

    // An intent's extras with NOTIFICATION_ID or PUSH_MESSAGE_ID
    private static void tapped(Bundle extras) {
        boolean push = extras.containsKey(PUSH_MESSAGE_ID);
        NotificationTaps notification;
        PushTaps pushed;
        synchronized (tapsBefore) {
            notification = notificationTaps;
            pushed = pushTaps;
            if (push ? pushed == null : notification == null) {
                // An app that has no MobilePush and gets Firebase's taps itself never takes them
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
            pushed.tapped(extras);
        } else {
            notification.tapped(extras);
        }
    }

    /**
     * The activity in front for a module's Android classes, read inside the call that uses it, on
     * any thread. Null while the app has none
     */
    public static Activity current() {
        return current;
    }

    /**
     * Whether an activity of the app is visible, resumed or paused, as MobilePlatform.getAppState() in the image is
     * not BACKGROUND. On any thread
     */
    public static boolean isVisible() {
        return appState != 2;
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
        try {
            activity.startActivity(new Intent(activity, RequestActivity.class)
                    .putExtra(RequestActivity.INTENT, intent)
                    .putExtra(RequestActivity.REQUEST, request));
        } catch (RuntimeException e) { // e.g. no RequestActivity in the app's manifest
            Log.e(TAG, "could not start the request for " + intent, e);
            synchronized (activityResults) {
                activityResults.remove(request);
            }
            return false;
        }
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

    /**
     * Hands the files of an intent that another app started an activity with to the file open
     * listeners of MobilePlatform in the image: the data of a VIEW, the streams of a SEND or SEND_MULTIPLE.
     * Call after start with getIntent() in onCreate, unless the activity is recreated, and in
     * onNewIntent. The files are copied into "opened" of the cache directory, the image's temp
     * directory, on a thread of their own. A copy that still runs when the activity finishes
     * fails, as the permission to read the file ends with the activity. A VIEW of a URL that is no
     * file, of a custom scheme or an App Link that the activity's intent filters take, goes to the
     * URL open listeners of MobilePlatform as it is, on this thread. The tap on a notification of
     * MobileNotifications, an intent with {@value #NOTIFICATION_ID}, goes to its tap listeners, or waits
     * until the image takes the taps, and so does the tap on a push message's notification of MobilePush, an intent
     * with {@value #PUSH_MESSAGE_ID}, whose link, when it has one, goes on to the URL open listeners. An intent without
     * any of them does nothing.
     */
    public static void opened(Intent intent) {
        if (!started) {
            throw new IllegalStateException("The library has not started, call start before opened");
        }
        // An activity that comes back from the recents gets the intent of its first start again
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return;
        }
        Bundle extras = intent.getExtras();
        if (extras != null && extras.getString(NOTIFICATION_ID) != null) {
            tapped(extras);
            return;
        }
        if (extras != null && extras.getString(PUSH_MESSAGE_ID) != null) {
            tapped(extras);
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
        final List<Uri> uris = urisOf(intent);
        if (uris.isEmpty()) {
            return;
        }
        final Handler main = new Handler(Looper.getMainLooper());
        // A document may come from the network
        new Thread(new Runnable() {
            @Override
            public void run() {
                Set<String> names = new HashSet<>();
                for (int i = 0; i < uris.size(); i++) {
                    final File copy = copyOpened(uris.get(i), i, names);
                    if (copy != null) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                nativeOpened(copy.getAbsolutePath());
                            }
                        });
                    }
                }
            }
        }, "mobile-platform-opened").start();
    }

    private static List<Uri> urisOf(Intent intent) {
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

    // Staged next to "opened", which only ever has whole files, then moved over one of the same name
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
        // Two files of one name in one intent both stay, the second as name-1.txt
        String original = nameOf(resolver, uri, index);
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

    // What the sender calls the file, which a content URI's path does not have to end with
    private static String nameOf(ContentResolver resolver, Uri uri, int index) {
        String name = null;
        if ("file".equals(uri.getScheme())) {
            name = uri.getLastPathSegment();
        } else {
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    name = cursor.getString(0);
                }
            } catch (RuntimeException e) {
                // a provider without the column, the copy tells whether it can be read
            }
        }
        return name == null || name.isEmpty() ? "opened-" + index : name.replace('/', '_');
    }

    // MobilePermission.android in the image, on any of its threads: 1 when all are granted, -1 when
    // no activity could show the question, 0 when RequestActivity answers later. One question shows
    // at a time, the others wait for its answer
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

    // After the answer to the question that shows, the next one that waits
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
            permissionResult(request, state > 0);
        }
    }

    private static int askPermissions(String[] permissions, long request) {
        boolean granted = true;
        for (String permission : permissions) {
            granted &= app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }
        Activity activity = current;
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
        } catch (RuntimeException e) { // e.g. no RequestActivity in the app's manifest
            Log.e(TAG, "could not start the request for " + Arrays.toString(permissions), e);
            return -1;
        }
        return 0;
    }

    // MobilePermission.android in the image, on any of its threads: the ordinal of its PermissionStatus.
    // Android tells a permission denied for good only by the rationale it stops asking for, which a permission
    // never asked for lacks as well, so RequestActivity remembers the ones it saw go
    static int checkPermission(String permission) {
        SharedPreferences blocked = app.getSharedPreferences(BLOCKED, Context.MODE_PRIVATE);
        if (app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            if (blocked.contains(permission)) {
                blocked.edit().remove(permission).apply();
            }
            return 0;
        }
        Activity activity = current;
        boolean rationale = activity != null && activity.shouldShowRequestPermissionRationale(permission);
        return !rationale && blocked.contains(permission) ? 2 : 1;
    }

    // RequestActivity, after a question that was denied with the rationale before and none after it
    static void blocked(String permission) {
        app.getSharedPreferences(BLOCKED, Context.MODE_PRIVATE).edit().putBoolean(permission, true).apply();
    }

    // MobilePlatform.haptic (the ordinal of its Haptic) in the image, on any of its threads. A
    // view's feedback needs no permission, which a Vibrator does
    static void haptic(int kind) {
        final Activity activity = current;
        if (activity == null) {
            return;
        }
        final int feedback = feedback(kind);
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.getWindow().getDecorView().performHapticFeedback(feedback);
            }
        });
    }

    // The constant of a Haptic, the nearest older one where it is new
    private static int feedback(int kind) {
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

    // MobilePlatform.openAppSettings in the image, on any of its threads
    static void openAppSettings() {
        Intent settings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.getPackageName(), null));
        Activity activity = current;
        if (activity != null) {
            activity.startActivity(settings);
        } else {
            app.startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    // MobilePlatform.openUrl in the image, on any of its threads
    static void openUrl(String url) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        Activity activity = current;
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
     * Hands Android's system back to MobilePlatform's back handler in the image, which sends the app to the
     * background without one or when it did not go back. For an activity's onBackPressed and its
     * OnBackInvokedCallback, on the main thread after start. A module's back override runs instead while set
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
     * Takes the system back until cleared, for the library's modules (apps handle back in Java), a fullscreen view
     * that back leaves for example, on the main thread. A later override replaces it
     */
    public static void setBackOverride(Runnable override) {
        backOverride = override;
    }

    /** Ends the override if it is still the one set, for the library's modules, on the main thread */
    public static void clearBackOverride(Runnable override) {
        if (backOverride == override) {
            backOverride = null;
        }
    }

    private static Runnable backOverride; // main thread

    // MobilePlatform in the image, on any of its threads, when the back handler did not go back
    static void moveToBack() {
        final Activity activity = current;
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

    // MobilePlatform.setOrientationLock in the image, on any of its threads: an OrientationLock's order. A
    // rotation keeps the activity if orientation and screenSize are in its configChanges. Unlocked, the sensor
    // turns the app as the phone is held, which a phone lying flat is not, so that one goes back to portrait if
    // the app was before
    static void setOrientationLock(final int lock) {
        final Activity activity = current;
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
                    activity.setRequestedOrientation(requestedOrientationOf(lock));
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
    private static int requestedOrientationOf(int lock) {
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

    // MobilePlatform.setKeepScreenOn in the image, on any of its threads
    static void keepScreenOn(final boolean on) {
        final Activity activity = current;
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

    // MobilePlatform.setAppearance in the image, on any of its threads: 1 dark, 0 light, -1 as the system
    static void appDark(final int dark) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                appDark = dark;
                Activity activity = current;
                if (activity != null) {
                    showBarIcons(activity, activity.getResources().getConfiguration());
                }
            }
        });
    }

    /**
     * Dark icons on the status and the navigation bar unless the system is set to its dark appearance,
     * which an activity that draws below the bars is expected to follow, or the image's
     * MobilePlatform.setAppearance said which of the two the app shows. For such an activity's onCreate
     * and onConfigurationChanged, on the main thread
     */
    public static void showBarIcons(Activity activity, Configuration configuration) {
        boolean dark = appDark < 0
                ? (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                : appDark != 0;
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

    // A process that Android restarted under the question has no library yet and nobody who waits.
    // RequestActivity answers once more as it finishes, which no longer counts
    static void permissionResult(long request, boolean granted) {
        if (started) {
            nativePermissionResult(request, granted);
        }
        askNextPermissions(request);
    }

    // The codes of MobilePlatform.AppState in the image, and the Activity natives in the image reach the UI through.
    // RequestActivity does not count: the app's activity stays the current one and is paused meanwhile
    private static final class AppState implements Application.ActivityLifecycleCallbacks {

        @Override
        public void onActivityResumed(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            setCurrent(activity);
            MobileNativeViews.activityResumed();
            appState(0);
        }

        @Override
        public void onActivityPaused(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            appState(1);
        }

        @Override
        public void onActivityStopped(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            held.disable();
            appState(2);
        }

        // A recreated activity keeps the lock
        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            if (activity instanceof RequestActivity) {
                return;
            }
            setCurrent(activity);
            if (orientationLock != LOCK_NONE) {
                activity.setRequestedOrientation(requestedOrientationOf(orientationLock));
            }
        }

        // The orientation sensor of a lock runs while the app is seen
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
            if (activity == current) {
                setCurrent(null);
            }
        }

    }

    // The app's versionName and versionCode with the device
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

    // The whole screen, which the application's own metrics leave the system bars out of on some versions. Size, landscape
    // and rotation from the display, as its callback and the configuration's arrive in either order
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

    // The ordinals of MobilePlatform.BatteryState in the image: not charging while plugged is connected, else discharging
    private static int batteryState(int status, int plugged) {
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

    // The ordinals of MobilePlatform.ThermalState in the image, iOS's NSProcessInfoThermalState: light and moderate are fair, severe is serious
    private static int thermalState(int status) {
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

    private static void setCurrent(Activity activity) {
        if (activity != current) {
            current = activity;
            nativeActivity(activity);
        }
    }

    private static native void nativeAddStartParam(String param);

    private static native boolean nativeStart(Context context, String tmp, String files, String cache, String documents, String nativeLibDir,
                                              boolean logOutput);

    private static void appState(int state) {
        appState = state;
        nativeAppState(state);
    }

    private static native void nativeAppState(int state);

    private static native void nativeActivity(Activity activity);

    private static native void nativePermissionResult(long request, boolean granted);

    private static native void nativeBack();

    private static native void nativeOpened(String path);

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
    private static volatile Activity current;
    private static volatile int appState = 2; // the code of MobilePlatform.AppState that the image got last
    private static double batteryPercent = Double.NaN; // these four on the main thread
    private static double batteryCelsius = Double.NaN;
    private static int batteryState;
    private static int thermalState;
    private static int sentRotation; // main thread, Surface.ROTATION_*
    private static final Map<Long, ActivityResult> activityResults = new HashMap<>();
    private static long lastActivityRequest; // guarded by activityResults
    private static final Map<Long, String[]> queuedPermissions = new LinkedHashMap<>();
    private static long askingPermissions; // the request that shows, 0 for none, guarded by queuedPermissions
    private static final List<Bundle> tapsBefore = new ArrayList<>(); // intent extras until the image takes them
    private static NotificationTaps notificationTaps; // guarded by tapsBefore, for the process
    private static PushTaps pushTaps; // guarded by tapsBefore, for the process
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
    private static int appDark = -1; // 1 dark, 0 light, -1 as the system
    private static int orientationLock = LOCK_NONE;
    private static boolean portraitBeforeLock;
    private static OrientationEventListener held; // ORIENTATION_UNKNOWN while flat
    private static int heldDegrees;

}
