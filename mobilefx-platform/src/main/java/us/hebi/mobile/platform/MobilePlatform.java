package us.hebi.mobile.platform;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.oracle.svm.core.jdk.SystemPropertiesSupport;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CCharPointerPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.internal.AppLanguages;
import us.hebi.mobile.platform.internal.Listeners;

import java.awt.Desktop;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the host app tells the image: where it may write, which device and screen it runs on,
 * and whether it is in the foreground. The host creates the isolate at its start (MobileHost.start
 * on Android, mobile_platform_start on iOS) and calls mobile_platform_init before any other Java
 * code runs.
 * <p>
 * Listeners are called and futures are completed on the platform's thread. That is the main thread
 * on both systems, UIKit's on iOS and the app's UI thread on Android. A listener added with an
 * executor runs on that executor instead, such as Platform::runLater in an FX app. A future moves to
 * another thread with thenAcceptAsync(action, executor).
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobilePlatform {

    /** Values of getAppState, in the order of the codes of mobile_platform_app_state */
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
     * Values of getBatteryState. UNKNOWN while the system does not report it, as in a simulator
     */
    public enum BatteryState {
        UNKNOWN,
        CHARGING,
        DISCHARGING,
        FULL,
        CONNECTED_NOT_CHARGING;

        static BatteryState of(int code) {
            return values()[code];
        }
    }

    /**
     * Values of getThermalState, on the scale of iOS's NSProcessInfoThermalState. On Android, light
     * and moderate map to FAIR, severe to SERIOUS, and everything above to CRITICAL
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
     * Whether this is an Android image, a constant at image build time
     */
    public static boolean isAndroid() {
        return isInImage() && Platform.includedIn(Platform.ANDROID.class);
    }

    /**
     * Whether this is an iOS image, a constant at image build time
     */
    public static boolean isIos() {
        return isInImage() && Platform.includedIn(Platform.IOS.class);
    }

    /**
     * Whether this is an Android or iOS image
     */
    public static boolean isMobile() {
        return isAndroid() || isIos();
    }

    // ImageInfo.inImageCode for phone images, callable on a desktop class path without the provided nativeimage jar.
    // MobilePlatformSubstitutions makes it true
    static boolean isInImage() {
        return false;
    }

    /**
     * App-private storage for temporary files, also java.io.tmpdir: Android's cacheDir, iOS's
     * NSTemporaryDirectory. java.io.tmpdir on the desktop
     */
    public static Path getTempDirectory() {
        return getDirectoryOrProperty(tempDirectory, "java.io.tmpdir");
    }

    /**
     * App-private storage that persists, also user.home: Android's filesDir, iOS's Library. On the
     * desktop the data directory named after mobile.app.name (%APPDATA%, ~/Library/Application Support,
     * or $XDG_DATA_HOME), created if missing, or user.dir without mobile.app.name
     */
    public static Path getSupportDirectory() {
        Path directory = supportDirectory;
        if (directory == null) {
            String name = System.getProperty("mobile.app.name");
            if (name == null || name.isBlank()) {
                return Path.of(System.getProperty("user.dir"));
            }
            directory = getDesktopSupportDirectory(System.getProperty("os.name", ""), System.getenv(),
                    System.getProperty("user.home"), name);
            try {
                Files.createDirectories(directory);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            supportDirectory = directory;
        }
        return directory;
    }

    // The directory for the app in the data directory of the system. It has the name of the app
    static Path getDesktopSupportDirectory(String os, Map<String, String> env, String home, String name) {
        if (os.startsWith("Windows")) {
            String appData = env.get("APPDATA");
            return appData != null ? Path.of(appData, name) : Path.of(home, "AppData", "Roaming", name);
        } else if (os.startsWith("Mac")) {
            return Path.of(home, "Library", "Application Support", name);
        }
        // the XDG spec ignores a relative one
        String data = env.get("XDG_DATA_HOME");
        return data != null && data.startsWith("/") ? Path.of(data, name) : Path.of(home, ".local", "share", name);
    }

    /**
     * App-private storage the system may clear, java.io.tmpdir on the desktop
     */
    public static Path getCacheDirectory() {
        return getDirectoryOrProperty(cacheDirectory, "java.io.tmpdir");
    }

    /**
     * Storage for the user's files. On iOS it is Documents, shown in the Files app when the app's
     * Info.plist has UIFileSharingEnabled and LSSupportsOpeningDocumentsInPlace. Android has no
     * such folder for an app, so on Android it is the support directory. user.home on the desktop
     */
    public static Path getDocumentsDirectory() {
        return getDirectoryOrProperty(documentsDirectory, "user.home");
    }

    // the directory in the property on the desktop, where mobile_platform_init does not set one
    private static Path getDirectoryOrProperty(Path directory, String property) {
        return directory != null ? directory : Path.of(System.getProperty(property));
    }

    public static AppState getAppState() {
        return appState;
    }

    /**
     * @param listener called with the new state
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 platform's thread
     */
    public static void addAppStateListener(Consumer<AppState> listener, Executor executor) {
        appStateListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeAppStateListener(Consumer<AppState> listener) {
        appStateListeners.remove(listener);
    }

    /**
     * Whether the app runs on a phone or a tablet: an iPhone or an iPad on iOS, on Android a smallest width of 600 dp
     * or more, Compose's tablet threshold. Empty on the desktop.
     */
    public static Optional<DeviceKind> getDeviceKind() {
        return Optional.ofNullable(computeDeviceKind(deviceKind, screenWidth, screenHeight, screenDensity));
    }

    public enum DeviceKind {
        PHONE,
        TABLET
    }

    // kind is "iPhone", "iPad", or "Android" as sent by the host, or null for none
    static DeviceKind computeDeviceKind(String kind, int width, int height, double density) {
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case "iPhone" -> DeviceKind.PHONE;
            case "iPad" -> DeviceKind.TABLET;
            default -> density > 0 && Math.min(width, height) / density >= TABLET_WIDTH ? DeviceKind.TABLET : DeviceKind.PHONE;
        };
    }

    /**
     * @return the model id like "iPhone15,2", Build.MODEL like "SM-G981B" on Android. Empty on the desktop
     */
    public static Optional<String> getDeviceModel() {
        return Optional.ofNullable(deviceModel);
    }

    /**
     * @return "iOS", "iPadOS", or "Android". Empty on the desktop
     */
    public static Optional<String> getOsName() {
        return Optional.ofNullable(osName);
    }

    /**
     * @return e.g. "26.0" or "15". Empty on the desktop
     */
    public static Optional<String> getOsVersion() {
        return Optional.ofNullable(osVersion);
    }

    /**
     * @return the app's version name, e.g. "1.2.0": versionName on Android, CFBundleShortVersionString on iOS.
     * The Implementation-Version of the main class's jar on the desktop, empty without one and under exec:java
     */
    public static Optional<String> getAppVersion() {
        String version = appVersion;
        if (version == null && !isMobile()) {
            appVersion = version = readManifestVersion(System.getProperty("sun.java.command", ""));
        }
        return version == null || version.isEmpty() ? Optional.empty() : Optional.of(version);
    }

    /**
     * @return the app's build number, e.g. "42": versionCode on Android, CFBundleVersion on iOS. Empty on the desktop
     */
    public static Optional<String> getAppBuild() {
        String build = appBuild;
        return build == null || build.isEmpty() ? Optional.empty() : Optional.of(build);
    }

    // The Implementation-Version of the -jar file or main class in sun.java.command. Empty for none
    static String readManifestVersion(String command) {
        Matcher jarFile = JAR_COMMAND.matcher(command);
        String main = command.split(" ", 2)[0];
        String version = null;
        try {
            if (jarFile.find()) {
                try (JarFile jar = new JarFile(jarFile.group(1))) {
                    Manifest manifest = jar.getManifest();
                    version = manifest == null ? null : manifest.getMainAttributes().getValue("Implementation-Version");
                }
            } else if (!main.isEmpty() && !main.equals(MAVEN_LAUNCHER)) {
                // -m passes module/class
                String name = main.substring(main.indexOf('/') + 1);
                version = Class.forName(name, false, ClassLoader.getSystemClassLoader()).getPackage().getImplementationVersion();
            }
        } catch (IOException | ClassNotFoundException | LinkageError e) {
            return "";
        }
        return version != null ? version : "";
    }

    /**
     * @return [px] width of the whole screen in its current orientation
     */
    public static int getScreenWidth() {
        return screenWidth;
    }

    /**
     * @return [px] height of the whole screen in its current orientation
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
     * @return the system's text size setting, unclamped: Android's Configuration.fontScale, on iOS the point
     * size of the Body text style divided by 17. 1.0 on the desktop and before the first report
     */
    public static double getFontScale() {
        return fontScale;
    }

    /**
     * Whether the app's interface is turned sideways. It follows the interface, since a phone lying flat
     * does not report an orientation
     */
    public static boolean isLandscape() {
        return landscape;
    }

    /**
     * @return [deg] 0, 90, 180 or 270: how far the phone is turned counterclockwise from its natural orientation with
     * the interface following, 90 with its top edge at the left. 0 on the desktop and before the first report
     */
    public static int getDisplayRotation() {
        return displayRotation;
    }

    /**
     * Whether the system is set to its dark appearance
     */
    public static boolean isSystemDark() {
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
     * Whether a password field shows the last typed character for a moment: Android's Show passwords setting,
     * always true on iOS, which has no such setting, and false on the desktop.
     */
    public static boolean isShowPasswords() {
        return showPasswords;
    }

    /**
     * @param listener called after the screen size, the density, the text size, the orientation, the display
     *                 rotation, the dark appearance, reduced motion, cross-fade, or show passwords changed, with the
     *                 getters already updated
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 platform's thread
     */
    public static void addDisplayListener(Runnable listener, Executor executor) {
        displayListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeDisplayListener(Runnable listener) {
        displayListeners.remove(listener);
    }

    /**
     * @return [%] charge of the battery from 0 to 100, NaN while the system does not report it, as in a simulator
     */
    public static double getBatteryLevel() {
        return batteryLevel;
    }

    /**
     * Whether the battery charges, UNKNOWN while the system does not report it, as in a simulator
     */
    public static BatteryState getBatteryState() {
        return batteryState;
    }

    /**
     * How much the system slows the phone down because of heat. NOMINAL before Android 10
     */
    public static ThermalState getThermalState() {
        return thermalState;
    }

    /**
     * @param listener called after the battery or the thermal state changed, with the getters
     *                 already updated
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 platform's thread
     */
    public static void addPowerListener(Runnable listener, Executor executor) {
        powerListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removePowerListener(Runnable listener) {
        powerListeners.remove(listener);
    }

    /**
     * The orientations the app stays in. A landscape side is named after the direction the phone is turned from
     * portrait
     */
    public enum OrientationLock {
        /**
         * Turns as the phone is held, within the orientations the app declares
         */
        ANY,
        PORTRAIT,
        PORTRAIT_UPSIDE_DOWN,
        /**
         * The phone turned a quarter to the left, its top edge at the left
         */
        LANDSCAPE_LEFT,
        /**
         * The phone turned a quarter to the right, its top edge at the right
         */
        LANDSCAPE_RIGHT,
        /**
         * Left or right as the phone is held
         */
        LANDSCAPE,
        /**
         * Every orientation as the phone is held, upside down too
         */
        ALL

        // MobileHost and mobile_platform.m use the ordinals
    }

    /**
     * Limits the app to the given orientations until it is called with ANY. Can be called from any thread.
     */
    public static void setOrientationLock(OrientationLock lock) {
        setOrientationLock0(lock.ordinal());
    }

    /**
     * Keeps the screen from dimming and locking until turned off again, from any thread
     */
    public static void setKeepScreenOn(boolean on) {
        setKeepScreenOn0(on ? 1 : 0);
    }

    /** Values for setAppearance */
    public enum Appearance {
        SYSTEM,
        LIGHT,
        DARK
    }

    /**
     * For an app with its own light or dark setting, from any thread. On Android it sets the icons of the
     * status and the navigation bar. On iOS it sets the style of the windows, which their status bar, the
     * keyboard, and the system's sheets follow. isDark still reports the system's setting
     *
     * @param appearance SYSTEM follows the system, as without a call
     */
    public static void setAppearance(Appearance appearance) {
        setAppearance0(switch (appearance) {
            case SYSTEM -> -1;
            case LIGHT -> 0;
            case DARK -> 1;
        });
    }

    /**
     * Apps with JavaFX use MobileFx.setBackHandler, which calls the handler on the FX thread
     *
     * @param handler called on the platform's thread for Android's system back. Returns true if the app went
     *                back itself. Without a handler or on false the app goes to the background, as the system
     *                does for a launcher's root activity since Android 12. iOS has no system back
     */
    public static void setBackHandler(BooleanSupplier handler) {
        backHandler = handler;
    }

    /**
     * Sends the app to the background as the system back does at a launcher's root activity, from any
     * thread. Android only, iOS has no such call
     */
    public static void moveToBackground() {
        moveToBack0();
    }

    /**
     * Kinds of haptic feedback, played as the system plays them for its own controls. On Android
     * they follow the system's touch feedback setting and need no VIBRATE permission
     */
    public enum Haptic {
        /** a press: UIImpactFeedbackGenerator light, KEYBOARD_TAP */
        TAP,
        /** a value moved one step under the finger, e.g. a wheel's row: UISelectionFeedbackGenerator, CLOCK_TICK */
        SELECTION,
        /** a long press that opened a menu: UIImpactFeedbackGenerator medium, LONG_PRESS */
        LONG_PRESS,
        /** a drag went past the point where releasing it acts: UIImpactFeedbackGenerator medium, GESTURE_THRESHOLD_ACTIVATE from Android 14 */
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
     * Plays the feedback from any thread. On older Android versions a missing kind plays the nearest one
     */
    public static void playHaptic(Haptic kind) {
        playHaptic0(kind.ordinal());
    }

    /**
     * The OS's monotonic clock used for the timestamps of sensor samples, locations, camera frames, and
     * touches on iOS. Not the clock of System.nanoTime
     *
     * @return [ns] now: elapsedRealtimeNanos on Android, which counts deep sleep, and
     * mach_absolute_time in ns on iOS, which stops while the phone sleeps. System.nanoTime on the desktop
     */
    public static long clockNanos() {
        return clockNanos0();
    }

    /**
     * Opens the app's page in the system's settings, where the user can grant a permission that was
     * denied earlier
     */
    public static void openAppSettings() {
        openAppSettings0();
    }

    /**
     * The pattern of the system's formatter for a date, a time, or both in the user's locale and settings, from
     * any thread. iOS's NSDateFormatter, used by UIKit's controls, has its own table of styles, e.g. "dd.MM.y" for
     * the medium date of English in Austria where the JDK's CLDR has "d MMM y". Android's controls format with
     * CLDR like the JDK, so there is no pattern on Android.
     *
     * @param dateStyle null for no date
     * @param timeStyle null for no time
     * @return an ICU pattern, null on Android, on the desktop and for neither
     */
    public static String getDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle) {
        int dateCode = getStyleCode(dateStyle);
        int timeCode = getStyleCode(timeStyle);
        return MobileNatives.toJavaString(256, (chars, capacity) -> dateTimePattern0(dateCode, timeCode, chars, capacity));
    }

    /**
     * Whether the user's times are on a 24-hour clock. On Android and iOS the hosts pass the 24-hour setting to the
     * image at its start as the hour cycle of the format locale (u-hc in user.extensions.format). A later change of
     * the setting shows after a restart, as in the JDK's formats. On the desktop it is the hour cycle of the default
     * format locale, or else the hours of its short time
     */
    public static boolean is24HourFormat() {
        return is24HourFormat(Locale.getDefault(Locale.Category.FORMAT));
    }

    static boolean is24HourFormat(Locale locale) {
        String cycle = locale.getUnicodeLocaleType("hc");
        if (cycle != null) {
            return cycle.equals("h23") || cycle.equals("h24");
        }
        String time = DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, FormatStyle.SHORT, IsoChronology.INSTANCE, locale);
        // letters in quotes are text, "HH 'h' mm" in French Canada
        String letters = time.replaceAll("'[^']*'", "");
        return letters.indexOf('H') >= 0 || letters.indexOf('k') >= 0;
    }

    // NSDateFormatterStyle: none, short, medium, long, full
    private static int getStyleCode(FormatStyle style) {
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
     * for mailto, and the phone for tel. On a phone it returns at once and does not report whether an
     * app opened it. The host logs when none could. On the desktop java.awt.Desktop browses to it.
     *
     * @return false on a desktop that cannot browse or did not take the URL, else true
     */
    public static boolean openUrl(String url) {
        Objects.requireNonNull(url, "url");
        if (!isMobile()) {
            return browse(url);
        }
        try (CTypeConversion.CCharPointerHolder chars = MobileNatives.toCString(url)) {
            launchUrl0(chars.get());
        }
        return true;
    }

    /**
     * Files that another app hands to this one: Open with and Share on Android, Open in and AirDrop
     * on iOS, for the types the app's manifest or Info.plist accepts. The host copies each file into
     * the folder "opened" in the temp directory while the system allows reading the original. A copy
     * keeps the original's name, so a later file of that name replaces it. Of two files with the same
     * name that arrive together, the second becomes name-1.pdf. The listener owns the copies and may
     * move or delete them.
     *
     * @param listener called once per share with all its copies, after the last one is copied. In the
     *                 order of the share on Android, in any order on iOS. A file that could not be copied
     *                 is logged and left out, and a share without any copies gets no call. Files that
     *                 arrived before the first listener, such as those the app was started with, go to
     *                 that listener when it is added, still one call per share
     * @param executor runs the listener, also for the files that arrived before. Platform::runLater for the
     *                 JavaFX thread or Runnable::run for the platform's thread
     */
    public static void addFileOpenListener(Consumer<List<Path>> listener, Executor executor) {
        addOpenListener(listener, Objects.requireNonNull(executor, "executor"));
    }

    private static void addOpenListener(Consumer<List<Path>> listener, Executor executor) {
        List<List<Path>> waiting;
        synchronized (openedBefore) {
            openListeners.add(listener, executor);
            waiting = List.copyOf(openedBefore);
            openedBefore.clear();
        }
        for (List<Path> files : waiting) {
            executor.execute(() -> listener.accept(files));
        }
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeFileOpenListener(Consumer<List<Path>> listener) {
        openListeners.remove(listener);
    }

    /**
     * URLs that open the app. These are URLs of a custom scheme declared in the app's Info.plist
     * (CFBundleURLTypes) or manifest (an intent filter of the activity for VIEW, DEFAULT, and BROWSABLE
     * with the scheme), and universal links or Android App Links of a domain associated with the app.
     * Files go to the file open listeners.
     *
     * @param listener called with the URL as the system gave it. URLs that arrived before the first
     *                 listener, such as the one the app was started with, go to that listener when it is added
     * @param executor runs the listener, also for the URLs that arrived before. Platform::runLater for the
     *                 JavaFX thread or Runnable::run for the platform's thread
     */
    public static void addUrlOpenListener(Consumer<String> listener, Executor executor) {
        addUrlListener(listener, Objects.requireNonNull(executor, "executor"));
    }

    private static void addUrlListener(Consumer<String> listener, Executor executor) {
        List<String> waiting;
        synchronized (urlsBefore) {
            urlListeners.add(listener, executor);
            waiting = List.copyOf(urlsBefore);
            urlsBefore.clear();
        }
        for (String url : waiting) {
            executor.execute(() -> listener.accept(url));
        }
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeUrlOpenListener(Consumer<String> listener) {
        urlListeners.remove(listener);
    }


    // MobilePermission's Android check of one name
    static PermissionStatus checkPermission(String permission) {
        try (CTypeConversion.CCharPointerHolder name = MobileNatives.toCString(permission)) {
            return PermissionStatus.values()[checkPermission0(name.get())];
        }
    }

    // MobilePermission's Android request, answered as requestPermissions0
    static int requestPermissions(String[] permissions, long request) {
        try (CTypeConversion.CCharPointerPointerHolder names = MobileNatives.toCStrings(permissions)) {
            return requestPermissions0(names.get(), permissions.length, request);
        }
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_init")
    static void init(IsolateThread thread, CCharPointer tmp, CCharPointer files, CCharPointer cache, CCharPointer documents,
                     CCharPointer nativeLibDir) {
        tempDirectory = Path.of(CTypeConversion.toJavaString(tmp));
        supportDirectory = Path.of(CTypeConversion.toJavaString(files));
        cacheDirectory = Path.of(CTypeConversion.toJavaString(cache));
        documentsDirectory = Path.of(CTypeConversion.toJavaString(documents));
        // Android has no /tmp that an app can write. The JDK's temp files keep the value from startup, and
        // System.setProperty does not change it
        SystemPropertiesSupport.singleton().initializeProperty("java.io.tmpdir", tempDirectory.toString());
        SystemPropertiesSupport.singleton().initializeProperty("user.home", supportDirectory.toString());
        // Also sets the app's language for a background handler, which runs before main
        AppLanguages.setDefaultLocale();
        observe0();
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_device")
    static void onDevice(IsolateThread thread, CCharPointer kind, CCharPointer model, CCharPointer os, CCharPointer version,
                       CCharPointer appVersionName, CCharPointer appBuildNumber) {
        deviceKind = CTypeConversion.toJavaString(kind);
        deviceModel = CTypeConversion.toJavaString(model);
        osName = CTypeConversion.toJavaString(os);
        osVersion = CTypeConversion.toJavaString(version);
        appVersion = CTypeConversion.toJavaString(appVersionName);
        appBuild = CTypeConversion.toJavaString(appBuildNumber);
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_display")
    static void onDisplay(IsolateThread thread, int widthPixels, int heightPixels, double density, double fontScale,
                        int isLandscape, int rotation, int isDark, int isReducedMotion, int isCrossFade,
                        int isShowPasswords) {
        boolean changed = widthPixels != screenWidth || heightPixels != screenHeight || density != screenDensity
                || fontScale != MobilePlatform.fontScale || (isLandscape != 0) != landscape || rotation != displayRotation
                || (isDark != 0) != dark || (isReducedMotion != 0) != reducedMotion || (isCrossFade != 0) != crossFade
                || (isShowPasswords != 0) != showPasswords;
        screenWidth = widthPixels;
        screenHeight = heightPixels;
        screenDensity = density;
        MobilePlatform.fontScale = fontScale;
        landscape = isLandscape != 0;
        displayRotation = rotation;
        dark = isDark != 0;
        reducedMotion = isReducedMotion != 0;
        crossFade = isCrossFade != 0;
        showPasswords = isShowPasswords != 0;
        if (changed) {
            displayListeners.deliver(Runnable::run);
        }
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_power")
    static void onPower(IsolateThread thread, double batteryPercent, double batteryCelsius, int batteryCode,
                      int thermalCode) {
        BatteryState battery = BatteryState.of(batteryCode);
        ThermalState thermal = ThermalState.of(thermalCode);
        // compare treats NaN as equal to itself
        boolean changed = Double.compare(batteryPercent, batteryLevel) != 0 || battery != batteryState
                || thermal != thermalState;
        batteryLevel = batteryPercent;
        batteryState = battery;
        thermalState = thermal;
        if (changed) {
            powerListeners.deliver(Runnable::run);
        }
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_app_state")
    static void onAppState(IsolateThread thread, int code) {
        AppState state = AppState.of(code);
        appState = state;
        appStateListeners.deliver(listener -> listener.accept(state));
    }

    // For a host that copies the files itself. The paths are the copies of one share in the storage of the app. The
    // other hosts leave this to MobileHost.deliverIntent, mobile_platform_handle_open_url, and
    // mobile_platform_handle_open_url_contexts.
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_opened")
    static void onFilesOpened(IsolateThread thread, CCharPointerPointer paths, int count) {
        List<Path> files = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            files.add(Path.of(CTypeConversion.toJavaString(paths.read(i))));
        }
        deliverFiles(List.copyOf(files));
    }

    static void deliverFiles(List<Path> files) {
        synchronized (openedBefore) {
            if (openListeners.isEmpty()) {
                openedBefore.add(files);
                return;
            }
        }
        openListeners.deliver(listener -> listener.accept(files));
    }

    // Called by mobile_platform_handle_open_url and mobile_platform_handle_open_url_contexts on iOS and by MobileHost.deliverIntent on
    // Android, with a URL that is not a file
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_opened_url")
    static void onUrlOpened(IsolateThread thread, CCharPointer chars) {
        String url = CTypeConversion.toJavaString(chars);
        synchronized (urlsBefore) {
            if (urlListeners.isEmpty()) {
                urlsBefore.add(url);
                return;
            }
        }
        urlListeners.deliver(listener -> listener.accept(url));
    }

    // Answers MobilePermission's requests
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_permission_result")
    static void onPermissionResult(IsolateThread thread, long request, int granted) {
        CompletableFuture<Boolean> result = MobilePermission.requests.remove(request);
        if (result != null) {
            result.complete(granted != 0);
        }
    }

    // Called by MobileHost.back on Android. An exception of the handler is logged, as for the listeners, and the app
    // stays in front
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_back")
    static void onBack(IsolateThread thread) {
        BooleanSupplier handler = backHandler;
        try {
            if (handler == null || !handler.getAsBoolean()) {
                moveToBack0();
            }
        } catch (Throwable t) {
            System.getLogger("mobile-platform").log(System.Logger.Level.ERROR, "the back handler threw", t);
        }
    }

    private MobilePlatform() {
    }

    private static volatile Path tempDirectory;
    private static volatile Path supportDirectory;
    private static volatile Path cacheDirectory;
    private static volatile Path documentsDirectory;
    private static volatile AppState appState = AppState.ACTIVE;
    // the host's name for the device kind
    private static volatile String deviceKind;
    private static volatile String deviceModel;
    private static volatile String osName;
    private static volatile String osVersion;
    private static volatile String appVersion;
    private static volatile String appBuild;
    private static volatile int screenWidth;
    private static volatile int screenHeight;
    private static volatile double screenDensity;
    private static volatile double fontScale = 1.0;
    private static volatile boolean landscape;
    private static volatile int displayRotation;
    private static volatile boolean dark;
    private static volatile boolean reducedMotion;
    private static volatile boolean crossFade;
    private static volatile boolean showPasswords;
    private static volatile double batteryLevel = Double.NaN;
    private static volatile BatteryState batteryState = BatteryState.UNKNOWN;
    private static volatile ThermalState thermalState = ThermalState.NOMINAL;
    // [dp] the smallest width of an Android tablet, Compose's medium width
    private static final double TABLET_WIDTH = 600;
    // a path up to .jar, which may contain spaces, then the arguments
    private static final Pattern JAR_COMMAND = Pattern.compile("^(.+?\\.jar)(?: |$)");
    // the main class of exec:java, which runs the app inside Maven. Its version would be Maven's
    private static final String MAVEN_LAUNCHER = "org.codehaus.plexus.classworlds.launcher.Launcher";
    private static final Listeners<Runnable> displayListeners = new Listeners<>();
    private static final Listeners<Consumer<AppState>> appStateListeners = new Listeners<>();
    private static final Listeners<Runnable> powerListeners = new Listeners<>();
    private static final Listeners<Consumer<List<Path>>> openListeners = new Listeners<>();
    private static final List<List<Path>> openedBefore = new ArrayList<>(); // its lock also guards the first listener's arrival
    private static final Listeners<Consumer<String>> urlListeners = new Listeners<>();
    private static final List<String> urlsBefore = new ArrayList<>(); // as openedBefore
    private static volatile BooleanSupplier backHandler;

    // ================== NATIVE SECTION ==================

    // Android only: 1 all granted, -1 nobody to ask, 0 the answer comes later as mobile_platform_permission_result
    private static int requestPermissions0(CCharPointerPointer names, int count, long request) {
        MobileNatives.requireLinked();
        return -1;
    }

    // Android only: the ordinal of PermissionStatus, from any thread
    private static int checkPermission0(CCharPointer name) {
        MobileNatives.requireLinked();
        return PermissionStatus.DENIED.ordinal();
    }

    // From any thread
    private static long clockNanos0() {
        MobileNatives.requireLinked();
        return System.nanoTime();
    }

    // The length of the UTF-8 pattern written to chars, 0 for none or one longer than capacity
    private static int dateTimePattern0(int dateStyle, int timeStyle, CCharPointer chars, int capacity) {
        MobileNatives.requireLinked();
        return 0;
    }

    // The ordinal of Haptic, from any thread
    private static void playHaptic0(int kind) {
        MobileNatives.requireLinked();
    }

    // From any thread
    private static void openAppSettings0() {
        MobileNatives.requireLinked();
    }

    // From any thread
    private static void launchUrl0(CCharPointer url) {
        MobileNatives.requireLinked();
    }

    // The desktop's openUrl
    private static boolean browse(String url) {
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            return false;
        }
        try {
            Desktop.getDesktop().browse(URI.create(url));
            return true;
        } catch (IOException | IllegalArgumentException | UnsupportedOperationException | SecurityException e) {
            System.getLogger("mobile-platform").log(System.Logger.Level.WARNING, "the desktop did not open " + url, e);
            return false;
        }
    }

    // The ordinal of OrientationLock, from any thread
    private static void setOrientationLock0(int lock) {
        MobileNatives.requireLinked();
    }

    // From any thread
    private static void setKeepScreenOn0(int on) {
        MobileNatives.requireLinked();
    }

    // From any thread: 1 dark, 0 light, -1 follows the system
    private static void setAppearance0(int dark) {
        MobileNatives.requireLinked();
    }

    // Android only, from any thread
    private static void moveToBack0() {
    }

    // iOS only: reports the device and the display on the main thread, the display again when it changes
    private static void observe0() {
    }

}

// see META-INF/mobile/native/android/mobile_platform.c and ios/mobile_platform.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobilePlatform.class)
final class MobilePlatformSubstitutions {

    @Substitute
    static boolean isInImage() {
        return true;
    }

    @Substitute
    @CFunction("mobile_platform_play_haptic")
    private static native void playHaptic0(int kind);

    @Substitute
    @CFunction("mobile_platform_clock_nanos")
    private static native long clockNanos0();

    @Substitute
    @CFunction("mobile_platform_open_app_settings")
    private static native void openAppSettings0();

    @Substitute
    @CFunction("mobile_platform_date_time_pattern")
    private static native int dateTimePattern0(int dateStyle, int timeStyle, CCharPointer chars, int capacity);

    @Substitute
    @CFunction("mobile_platform_launch_url")
    private static native void launchUrl0(CCharPointer url);

    @Substitute
    private static boolean browse(String url) {
        return false;
    }

    @Substitute
    @CFunction("mobile_platform_set_orientation_lock")
    private static native void setOrientationLock0(int lock);

    @Substitute
    @CFunction("mobile_platform_set_keep_screen_on")
    private static native void setKeepScreenOn0(int on);

    @Substitute
    @CFunction("mobile_platform_set_appearance")
    private static native void setAppearance0(int dark);

}

// see META-INF/mobile/native/android/mobile_platform.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobilePlatform.class)
final class MobilePlatformAndroid {

    @Substitute
    @CFunction("mobile_platform_check_permission")
    private static native int checkPermission0(CCharPointer name);

    @Substitute
    @CFunction("mobile_platform_request_permissions")
    private static native int requestPermissions0(CCharPointerPointer names, int count, long request);

    @Substitute
    @CFunction("mobile_platform_move_to_background")
    private static native void moveToBack0();

}

// see META-INF/mobile/native/ios/mobile_platform.m
@Platforms(Platform.IOS.class)
@TargetClass(MobilePlatform.class)
final class MobilePlatformIos {

    @Substitute
    @CFunction("mobile_platform_observe")
    private static native void observe0();

}
