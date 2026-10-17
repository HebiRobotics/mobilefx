package us.hebi.mobile.platform;

import com.oracle.svm.core.jdk.SystemPropertiesSupport;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CCharPointerPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * What the host app tells the image: where it may write, which device and screen it runs on,
 * and whether it is in the foreground. The host's start (MobileHost.start on Android,
 * mobile_platform_start on iOS) creates the isolate and calls mobile_platform_init before any
 * other Java code runs.
 * <p>
 * The platform's thread, which calls the listeners and completes the futures, is the main thread on
 * both systems: UIKit's on iOS and the app's UI thread on Android. A listener added with an executor
 * runs on that instead, Platform::runLater for an FX app, and a future moves on with
 * thenAcceptAsync(action, executor).
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobilePlatform {

    /** What getAppState answers, in the order of mobile_platform_app_state's codes */
    public enum AppState {
        /** in front and taking input */
        ACTIVE,
        /** visible but not taking input, also on the way to the background */
        INACTIVE,
        BACKGROUND;

        static AppState of(int code) {
            return values()[code];
        }
    }

    /**
     * What getThermalState answers, on the scale of iOS's NSProcessInfoThermalState. Android's
     * light and moderate are fair, its severe is serious and all above is critical
     */
    public enum ThermalState {
        NOMINAL,
        FAIR,
        SERIOUS,
        CRITICAL;

        static ThermalState of(int code) {
            return values()[code];
        }
    }

    /**
     * App-private storage for temporary files, also java.io.tmpdir: Android's cacheDir, iOS's
     * NSTemporaryDirectory
     */
    public static Path getTempDirectory() {
        return tempDirectory;
    }

    /**
     * App-private storage that stays, also user.home: Android's filesDir, iOS's Library
     */
    public static Path getSupportDirectory() {
        return supportDirectory;
    }

    /**
     * App-private storage the system may clear
     */
    public static Path getCacheDirectory() {
        return cacheDirectory;
    }

    /**
     * Storage for the user's files: Documents on iOS, which the Files app shows when the app's
     * Info.plist has UIFileSharingEnabled and LSSupportsOpeningDocumentsInPlace. Android has no
     * such folder for an app, there it is the support directory
     */
    public static Path getDocumentsDirectory() {
        return documentsDirectory;
    }

    public static AppState getAppState() {
        return appState;
    }

    /**
     * @param listener called with the new state
     * @param executor runs the listener
     */
    public static void addAppStateListener(Consumer<AppState> listener, Executor executor) {
        appStateListeners.add(new Registration<>(listener, Objects.requireNonNull(executor, "executor")));
    }

    /**
     * @param listener called with the new state on the platform's thread
     */
    public static void addAppStateListener(Consumer<AppState> listener) {
        appStateListeners.add(new Registration<>(listener, null));
    }

    public static void removeAppStateListener(Consumer<AppState> listener) {
        remove(appStateListeners, listener);
    }

    /**
     * @return "iPhone", "iPad" or "Android"
     */
    public static String getDeviceKind() {
        return deviceKind;
    }

    /**
     * @return the model id like "iPhone15,2", Build.MODEL like "SM-G981B" on Android
     */
    public static String getDeviceModel() {
        return deviceModel;
    }

    /**
     * @return "iOS", "iPadOS" or "Android"
     */
    public static String getOsName() {
        return osName;
    }

    /**
     * @return e.g. "26.0" or "15"
     */
    public static String getOsVersion() {
        return osVersion;
    }

    /**
     * @return [px] width of the whole screen the way it is turned now
     */
    public static int getScreenWidth() {
        return screenWidth;
    }

    /**
     * @return [px] height of the whole screen the way it is turned now
     */
    public static int getScreenHeight() {
        return screenHeight;
    }

    /**
     * @return pixels per dp on Android and per point on iOS
     */
    public static double getScreenDensity() {
        return screenDensity;
    }

    /**
     * Whether the app's interface is turned sideways, which a phone lying flat does not tell
     */
    public static boolean isLandscape() {
        return landscape;
    }

    /**
     * Whether the system is set to its dark appearance
     */
    public static boolean isDark() {
        return dark;
    }

    /**
     * Whether the system asks apps to leave out animations: Reduce Motion on iOS, Remove
     * animations (animator duration scale 0) on Android
     */
    public static boolean isReducedMotion() {
        return reducedMotion;
    }

    /**
     * Whether iOS's Prefer Cross-Fade Transitions is on, a part of Reduce Motion. Always false on Android.
     */
    public static boolean isCrossFade() {
        return crossFade;
    }

    /**
     * @param listener called after the screen size, the density, the orientation, the dark
     *                 appearance, reduced motion or cross-fade changed, with the getters already updated
     * @param executor runs the listener
     */
    public static void addDisplayListener(Runnable listener, Executor executor) {
        displayListeners.add(new Registration<>(listener, Objects.requireNonNull(executor, "executor")));
    }

    /**
     * @param listener called on the platform's thread, as for addDisplayListener(listener, executor)
     */
    public static void addDisplayListener(Runnable listener) {
        displayListeners.add(new Registration<>(listener, null));
    }

    public static void removeDisplayListener(Runnable listener) {
        remove(displayListeners, listener);
    }

    /**
     * @return [%] charge of the battery from 0 to 100, NaN while the system does not tell, as in a simulator
     */
    public static double getBatteryLevel() {
        return batteryLevel;
    }

    /**
     * How far the system is into slowing the phone down for its heat. NOMINAL before Android 10
     */
    public static ThermalState getThermalState() {
        return thermalState;
    }

    /**
     * @param listener called after the battery or the thermal state changed, with the getters
     *                 already updated
     * @param executor runs the listener
     */
    public static void addPowerListener(Runnable listener, Executor executor) {
        powerListeners.add(new Registration<>(listener, Objects.requireNonNull(executor, "executor")));
    }

    /**
     * @param listener called on the platform's thread, as for addPowerListener(listener, executor)
     */
    public static void addPowerListener(Runnable listener) {
        powerListeners.add(new Registration<>(listener, null));
    }

    public static void removePowerListener(Runnable listener) {
        remove(powerListeners, listener);
    }

    /**
     * What a haptic feedback tells, played as the system plays it for its own controls. On Android
     * they follow the system's touch feedback setting and need no VIBRATE permission
     */
    public enum Haptic {
        /** a press: UIImpactFeedbackGenerator light, KEYBOARD_TAP */
        TAP,
        /** a value moved one step under the finger, e.g. a wheel's row: UISelectionFeedbackGenerator, CLOCK_TICK */
        SELECTION,
        /** a long press that opened a menu: UIImpactFeedbackGenerator medium, LONG_PRESS */
        LONG_PRESS,
        /** a drag went past the point where letting go acts: UIImpactFeedbackGenerator medium, GESTURE_THRESHOLD_ACTIVATE from Android 14 */
        THRESHOLD,
        /** a switch turned on: UIImpactFeedbackGenerator light, TOGGLE_ON from Android 14 */
        TOGGLE_ON,
        /** a switch turned off: UIImpactFeedbackGenerator light, TOGGLE_OFF from Android 14 */
        TOGGLE_OFF,
        /** something worked out: UINotificationFeedbackGenerator success, CONFIRM from Android 11 */
        SUCCESS,
        /** something failed: UINotificationFeedbackGenerator error, REJECT from Android 11 */
        ERROR,
        /** a vibration that calls for attention: kSystemSoundID_Vibrate, the short tick of LONG_PRESS on Android */
        VIBRATE
    }

    /**
     * Plays the feedback from any thread. The kinds that an older Android lacks play its nearest
     */
    public static void haptic(Haptic kind) {
        hapticNative(kind.ordinal());
    }

    /**
     * The OS's monotonic clock that stamps sensor samples, locations and camera frames, and touches
     * on iOS. Not System.nanoTime's
     *
     * @return [ns] now: elapsedRealtimeNanos on Android, which counts deep sleep, and
     * mach_absolute_time in ns on iOS, which stops while the phone sleeps
     */
    public static long clockNanos() {
        return clockNanosNative();
    }

    /**
     * Opens the app's page of the system's settings, where the user grants a permission that an
     * earlier question was denied
     */
    public static void openAppSettings() {
        openSettings();
    }

    /**
     * The pattern of the system's formatter for a date, a time or both in the user's locale and settings, from
     * any thread. iOS's NSDateFormatter, which UIKit's controls write with, has a table of the styles of its own,
     * e.g. "dd.MM.y" for the medium date of English in Austria where the JDK's CLDR has "d MMM y". Android's
     * controls format with CLDR as the JDK does, so it has none.
     *
     * @param dateStyle null for no date
     * @param timeStyle null for no time
     * @return an ICU pattern, null on Android and for neither
     */
    public static String getDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle) {
        byte[] chars = new byte[256];
        int length;
        try (PinnedObject pinned = PinnedObject.create(chars)) {
            length = dateTimePattern(styleCode(dateStyle), styleCode(timeStyle), pinned.addressOfArrayElement(0), chars.length);
        }
        return length == 0 ? null : new String(chars, 0, length, StandardCharsets.UTF_8);
    }

    // NSDateFormatterStyle: none, short, medium, long, full
    private static int styleCode(FormatStyle style) {
        if (style == null) {
            return 0;
        }
        return switch (style) {
            case SHORT -> 1;
            case MEDIUM -> 2;
            case LONG -> 3;
            case FULL -> 4;
        };
    }

    /**
     * Opens a URL in the app the system has for it, from any thread: the browser for https, mail
     * for mailto and the phone for tel. Returns at once and does not tell whether an app took it,
     * the host logs when none could.
     */
    public static void openUrl(String url) {
        Objects.requireNonNull(url, "url");
        try (CTypeConversion.CCharPointerHolder chars = CTypeConversion.toCString(url)) {
            launchUrl(chars.get());
        }
    }

    /**
     * Files that another app hands to this one: Open with and Share on Android, Open in and AirDrop
     * on iOS, for the types the app's manifest or Info.plist takes. The host copies each into the
     * temp directory's "opened" while the system lets it read the original, under the original's
     * name, so a later file of that name replaces it. Of two that arrive together the second is
     * name-1.pdf. The copy is the listener's to move or delete.
     *
     * @param listener called with the copy. Files that arrived before the first listener, as the
     *                 one the app was started with, go to that one right here
     * @param executor runs the listener, also for the files that arrived before
     */
    public static void addFileOpenListener(Consumer<Path> listener, Executor executor) {
        addFileOpenListener(new Registration<>(listener, Objects.requireNonNull(executor, "executor")));
    }

    /**
     * @param listener called on the platform's thread, as for addFileOpenListener(listener, executor)
     */
    public static void addFileOpenListener(Consumer<Path> listener) {
        addFileOpenListener(new Registration<>(listener, null));
    }

    private static void addFileOpenListener(Registration<Consumer<Path>> registration) {
        List<Path> waiting;
        synchronized (openedBefore) {
            openListeners.add(registration);
            waiting = List.copyOf(openedBefore);
            openedBefore.clear();
        }
        for (Path file : waiting) {
            registration.deliver(() -> registration.listener.accept(file));
        }
    }

    public static void removeFileOpenListener(Consumer<Path> listener) {
        remove(openListeners, listener);
    }

    /**
     * URLs that open the app: one of a custom scheme that the app's Info.plist (CFBundleURLTypes)
     * or its manifest (an intent filter of the activity for VIEW, DEFAULT and BROWSABLE with the
     * scheme) declares, and a universal link or an Android App Link of a domain associated with
     * the app. Files go to the file open listeners.
     *
     * @param listener called with the URL as the system gave it. URLs that arrived before the first
     *                 listener, as the one the app was started with, go to that one right here
     * @param executor runs the listener, also for the URLs that arrived before
     */
    public static void addUrlOpenListener(Consumer<String> listener, Executor executor) {
        addUrlOpenListener(new Registration<>(listener, Objects.requireNonNull(executor, "executor")));
    }

    /**
     * @param listener called on the platform's thread, as for addUrlOpenListener(listener, executor)
     */
    public static void addUrlOpenListener(Consumer<String> listener) {
        addUrlOpenListener(new Registration<>(listener, null));
    }

    private static void addUrlOpenListener(Registration<Consumer<String>> registration) {
        List<String> waiting;
        synchronized (urlsBefore) {
            urlListeners.add(registration);
            waiting = List.copyOf(urlsBefore);
            urlsBefore.clear();
        }
        for (String url : waiting) {
            registration.deliver(() -> registration.listener.accept(url));
        }
    }

    public static void removeUrlOpenListener(Consumer<String> listener) {
        remove(urlListeners, listener);
    }

    /**
     * Asks the user for Android runtime permissions by their manifest strings such as
     * android.permission.CAMERA, which the app's manifest has to list as well (a module's
     * android-permissions.txt does that). Only what is not granted yet shows a question, over
     * whichever activity the app has in front. The services' own requests (MobileCamera,
     * MobileLocation) take care of iOS as well.
     *
     * @return GRANTED when all are granted now, otherwise BLOCKED if checkAndroidPermission reads
     * any of them as blocked, else DENIED. Without a question it is completed already, otherwise on
     * the host's main thread. GRANTED without asking on iOS, which asks when an API is first used
     */
    public static CompletableFuture<PermissionStatus> requestAndroidPermissions(String... permissions) {
        if (!Platform.includedIn(Platform.ANDROID.class)) {
            return CompletableFuture.completedFuture(PermissionStatus.GRANTED);
        }
        CompletableFuture<Boolean> granted = new CompletableFuture<>();
        long request = lastPermissionRequest.incrementAndGet();
        permissionRequests.put(request, granted);
        int state;
        try (CTypeConversion.CCharPointerPointerHolder names = CTypeConversion.toCStrings(permissions)) {
            state = requestPermissionsNative(names.get(), permissions.length, request);
        }
        if (state != 0) {
            permissionRequests.remove(request);
            granted.complete(state > 0);
        }
        return granted.thenApply(all -> all ? PermissionStatus.GRANTED : checkAndroidPermissions(permissions));
    }

    // BLOCKED if any is, DENIED otherwise, for permissions that are not all granted
    private static PermissionStatus checkAndroidPermissions(String... permissions) {
        for (String permission : permissions) {
            if (checkAndroidPermission(permission) == PermissionStatus.BLOCKED) {
                return PermissionStatus.BLOCKED;
            }
        }
        return PermissionStatus.DENIED;
    }

    /** What the permission checks and requests answer */
    public enum PermissionStatus {
        GRANTED,
        /** not granted, a request asks the user */
        DENIED,
        /** not granted and no question shows any more, only the app's page of the settings changes it */
        BLOCKED
    }

    /**
     * Whether the app has a permission, so it can tell a question it may ask again from one that
     * only openAppSettings leaves to the user. On Android a runtime permission by its manifest
     * string such as android.permission.CAMERA, which reads as blocked once the user denied a
     * question of requestAndroidPermissions for good. One that was blocked in the system's settings
     * without a question reads as denied, and a request then completes DENIED without one. iOS takes
     * the same names for the camera (CAMERA), the microphone (RECORD_AUDIO) and the location
     * (ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION), where not asked yet is denied, asked and
     * denied or restricted is blocked as iOS never asks twice, and any other name is granted, as
     * requestAndroidPermissions completes. From any thread.
     */
    public static PermissionStatus checkAndroidPermission(String permission) {
        Objects.requireNonNull(permission, "permission");
        try (CTypeConversion.CCharPointerHolder name = CTypeConversion.toCString(permission)) {
            return PermissionStatus.values()[checkPermissionNative(name.get())];
        }
    }

    @CEntryPoint(name = "mobile_platform_init")
    static void init(IsolateThread thread, CCharPointer tmp, CCharPointer files, CCharPointer cache, CCharPointer documents,
                     CCharPointer nativeLibDir) {
        tempDirectory = Path.of(CTypeConversion.toJavaString(tmp));
        supportDirectory = Path.of(CTypeConversion.toJavaString(files));
        cacheDirectory = Path.of(CTypeConversion.toJavaString(cache));
        documentsDirectory = Path.of(CTypeConversion.toJavaString(documents));
        // Android has no /tmp an app can write. The JDK's temp files keep the value from startup, which
        // System.setProperty does not change
        SystemPropertiesSupport.singleton().initializeProperty("java.io.tmpdir", tempDirectory.toString());
        SystemPropertiesSupport.singleton().initializeProperty("user.home", supportDirectory.toString());
        if (Platform.includedIn(Platform.IOS.class)) {
            observe();
        }
    }

    @CEntryPoint(name = "mobile_platform_device")
    static void device(IsolateThread thread, CCharPointer kind, CCharPointer model, CCharPointer os, CCharPointer version) {
        deviceKind = CTypeConversion.toJavaString(kind);
        deviceModel = CTypeConversion.toJavaString(model);
        osName = CTypeConversion.toJavaString(os);
        osVersion = CTypeConversion.toJavaString(version);
    }

    @CEntryPoint(name = "mobile_platform_display")
    static void display(IsolateThread thread, int widthPixels, int heightPixels, double density, int isLandscape, int isDark,
                        int isReducedMotion, int isCrossFade) {
        boolean changed = widthPixels != screenWidth || heightPixels != screenHeight || density != screenDensity
                || (isLandscape != 0) != landscape || (isDark != 0) != dark || (isReducedMotion != 0) != reducedMotion
                || (isCrossFade != 0) != crossFade;
        screenWidth = widthPixels;
        screenHeight = heightPixels;
        screenDensity = density;
        landscape = isLandscape != 0;
        dark = isDark != 0;
        reducedMotion = isReducedMotion != 0;
        crossFade = isCrossFade != 0;
        if (changed) {
            for (Registration<Runnable> registration : displayListeners) {
                run(registration, registration.listener);
            }
        }
    }

    @CEntryPoint(name = "mobile_platform_power")
    static void power(IsolateThread thread, double batteryPercent, double batteryCelsius, int thermalCode) {
        ThermalState thermal = ThermalState.of(thermalCode);
        // compare treats NaN as equal to itself
        boolean changed = Double.compare(batteryPercent, batteryLevel) != 0 || thermal != thermalState;
        batteryLevel = batteryPercent;
        thermalState = thermal;
        if (changed) {
            for (Registration<Runnable> registration : powerListeners) {
                run(registration, registration.listener);
            }
        }
    }

    @CEntryPoint(name = "mobile_platform_app_state")
    static void appState(IsolateThread thread, int code) {
        AppState state = AppState.of(code);
        appState = state;
        for (Registration<Consumer<AppState>> registration : appStateListeners) {
            run(registration, () -> registration.listener.accept(state));
        }
    }

    // A host that takes the files itself calls it with a copy in the app's own storage, the others
    // leave it to MobileHost.opened and mobile_platform_open_url
    @CEntryPoint(name = "mobile_platform_opened")
    static void opened(IsolateThread thread, CCharPointer path) {
        Path file = Path.of(CTypeConversion.toJavaString(path));
        synchronized (openedBefore) {
            if (openListeners.isEmpty()) {
                openedBefore.add(file);
                return;
            }
        }
        for (Registration<Consumer<Path>> registration : openListeners) {
            run(registration, () -> registration.listener.accept(file));
        }
    }

    // mobile_platform_open_url on iOS and MobileHost.opened on Android, with a URL that is no file
    @CEntryPoint(name = "mobile_platform_opened_url")
    static void openedUrl(IsolateThread thread, CCharPointer chars) {
        String url = CTypeConversion.toJavaString(chars);
        synchronized (urlsBefore) {
            if (urlListeners.isEmpty()) {
                urlsBefore.add(url);
                return;
            }
        }
        for (Registration<Consumer<String>> registration : urlListeners) {
            run(registration, () -> registration.listener.accept(url));
        }
    }

    // The entry points are the host's threads, which have no Java frame below to catch it
    private static void run(Registration<?> registration, Runnable call) {
        try {
            registration.deliver(call);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static final class Registration<T> {

        Registration(T listener, Executor executor) {
            this.listener = Objects.requireNonNull(listener, "listener");
            this.executor = executor;
        }

        void deliver(Runnable call) {
            if (executor == null) {
                call.run();
            } else {
                executor.execute(call);
            }
        }

        final T listener;
        final Executor executor; // null runs it directly

    }

    private static <T> void remove(List<Registration<T>> registrations, T listener) {
        for (Registration<T> registration : registrations) {
            if (registration.listener.equals(listener)) {
                registrations.remove(registration);
                return;
            }
        }
    }

    @CEntryPoint(name = "mobile_platform_permission_result")
    static void permissionResult(IsolateThread thread, long request, int granted) {
        CompletableFuture<Boolean> result = permissionRequests.remove(request);
        if (result != null) {
            result.complete(granted != 0);
        }
    }

    // mobile_platform.c: 1 all granted, -1 nobody to ask, 0 the answer comes as mobile_platform_permission_result
    @CFunction("mobile_platform_request_permissions")
    private static native int requestPermissionsNative(CCharPointerPointer names, int count, long request);

    // mobile_platform.c and .m: the ordinal of PermissionStatus, from any thread
    @CFunction("mobile_platform_check_permission")
    private static native int checkPermissionNative(CCharPointer name);

    // mobile_platform.c and .m: the ordinal of Haptic, from any thread
    @CFunction("mobile_platform_haptic")
    private static native void hapticNative(int kind);

    // mobile_platform.c and .m, from any thread
    @CFunction("mobile_platform_clock_nanos")
    private static native long clockNanosNative();

    // mobile_platform.c and .m, from any thread
    @CFunction("mobile_platform_open_app_settings")
    private static native void openSettings();

    // mobile_platform.c and .m: the length of the UTF-8 pattern written to chars, 0 for none or one longer than capacity
    @CFunction("mobile_platform_date_time_pattern")
    private static native int dateTimePattern(int dateStyle, int timeStyle, CCharPointer chars, int capacity);

    // mobile_platform.c and .m, from any thread
    @CFunction("mobile_platform_launch_url")
    private static native void launchUrl(CCharPointer url);

    // mobile_platform.m: reports the device and the display on the main thread, the display again when it changes
    @CFunction("mobile_platform_observe")
    private static native void observe();

    private MobilePlatform() {
    }

    private static volatile Path tempDirectory;
    private static volatile Path supportDirectory;
    private static volatile Path cacheDirectory;
    private static volatile Path documentsDirectory;
    private static volatile AppState appState = AppState.ACTIVE;
    private static volatile String deviceKind;
    private static volatile String deviceModel;
    private static volatile String osName;
    private static volatile String osVersion;
    private static volatile int screenWidth;
    private static volatile int screenHeight;
    private static volatile double screenDensity;
    private static volatile boolean landscape;
    private static volatile boolean dark;
    private static volatile boolean reducedMotion;
    private static volatile boolean crossFade;
    private static volatile double batteryLevel = Double.NaN;
    private static volatile ThermalState thermalState = ThermalState.NOMINAL;
    private static final List<Registration<Runnable>> displayListeners = new CopyOnWriteArrayList<>();
    private static final List<Registration<Consumer<AppState>>> appStateListeners = new CopyOnWriteArrayList<>();
    private static final List<Registration<Runnable>> powerListeners = new CopyOnWriteArrayList<>();
    private static final List<Registration<Consumer<Path>>> openListeners = new CopyOnWriteArrayList<>();
    private static final List<Path> openedBefore = new ArrayList<>(); // guarded by itself, as is the first listener's arrival
    private static final List<Registration<Consumer<String>>> urlListeners = new CopyOnWriteArrayList<>();
    private static final List<String> urlsBefore = new ArrayList<>(); // as openedBefore
    private static final Map<Long, CompletableFuture<Boolean>> permissionRequests = new ConcurrentHashMap<>();
    private static final AtomicLong lastPermissionRequest = new AtomicLong();

}
