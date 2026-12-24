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
 * Provides the state of the phone and the app, such as the directories, the device, the screen, the battery, and
 * whether the app is in the foreground. It also has settings like the orientation lock, and receives the files and URLs
 * that open the app.
 * <p>
 * Listeners run on the executor that they were added with, such as Platform::runLater in an app with JavaFX. Futures
 * typically complete on the platform thread, which is the UI thread of the app on Android and the main thread of UIKit
 * on iOS. Methods that use a different thread say so. A future moves to another thread with thenAcceptAsync(action,
 * executor).
 * <p>
 * The host creates the isolate when it starts (MobileHost.start on Android, mobile_platform_start on iOS) and calls
 * mobile_platform_init before any other Java code runs.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobilePlatform {

    /** The state of the app, in the order of the codes of mobile_platform_app_state */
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
     * The charging state of the battery. UNKNOWN while the system does not report it, e.g., in a simulator.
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
     * How much the system slows the phone down because of heat, on the scale of NSProcessInfoThermalState in iOS. On
     * Android, light and moderate map to FAIR, severe to SERIOUS, and everything above to CRITICAL.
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
     * App-private directory for temporary files, which is also java.io.tmpdir
     * <ul>
     * <li>Android: cacheDir
     * <li>iOS: NSTemporaryDirectory
     * <li>Desktop: java.io.tmpdir
     * </ul>
     */
    public static Path getTempDirectory() {
        return getDirectoryOrProperty(tempDirectory, "java.io.tmpdir");
    }

    /**
     * App-private directory for files that persist. On the phones it is also user.home.
     * <ul>
     * <li>Android: filesDir
     * <li>iOS: Library
     * <li>Desktop: a directory with the name in mobile.app.name in the data directory of the system (%APPDATA%,
     * ~/Library/Application Support, or $XDG_DATA_HOME). It is created if it is missing. Without mobile.app.name it is
     * user.dir.
     * </ul>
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
        // the XDG spec ignores a relative path
        String data = env.get("XDG_DATA_HOME");
        return data != null && data.startsWith("/") ? Path.of(data, name) : Path.of(home, ".local", "share", name);
    }

    /**
     * App-private directory that the system may clear. On the desktop it is java.io.tmpdir.
     */
    public static Path getCacheDirectory() {
        return getDirectoryOrProperty(cacheDirectory, "java.io.tmpdir");
    }

    /**
     * Directory for the files of the user
     * <ul>
     * <li>Android: the support directory, since Android has no such folder for an app
     * <li>iOS: Documents. The Files app shows it if the Info.plist of the app has UIFileSharingEnabled and
     * LSSupportsOpeningDocumentsInPlace.
     * <li>Desktop: user.home
     * </ul>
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
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the platform
     *                 thread
     */
    public static void addAppStateListener(Consumer<AppState> listener, Executor executor) {
        appStateListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeAppStateListener(Consumer<AppState> listener) {
        appStateListeners.remove(listener);
    }

    /**
     * Whether the app runs on a phone or a tablet, empty on the desktop. On iOS this is the difference between an
     * iPhone and an iPad. On Android a tablet has a smallest width of 600 dp or more, like in Compose.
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
     * @return the version name of the app, e.g. "1.2.0". This is versionName on Android, CFBundleShortVersionString on
     * iOS, and the Implementation-Version in the jar of the main class on the desktop. Empty for a jar without a
     * version and under exec:java.
     */
    public static Optional<String> getAppVersion() {
        String version = appVersion;
        if (version == null && !isMobile()) {
            appVersion = version = readManifestVersion(System.getProperty("sun.java.command", ""));
        }
        return version == null || version.isEmpty() ? Optional.empty() : Optional.of(version);
    }

    /**
     * @return the build number of the app, e.g. "42". This is versionCode on Android and CFBundleVersion on iOS. Empty
     * on the desktop.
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
     * @return the text size setting of the system relative to the default size, not limited to a range. This is
     * Configuration.fontScale on Android, and the point size of the Body text style divided by 17 on iOS. 1.0 on the
     * desktop and before the first report.
     */
    public static double getFontScale() {
        return fontScale;
    }

    /**
     * Whether the interface of the app is turned sideways. This is not the orientation of the phone, since a phone that
     * lies flat does not report one.
     */
    public static boolean isLandscape() {
        return landscape;
    }

    /**
     * @return [deg] the rotation of the interface, which is 0, 90, 180, or 270. It is how far the phone is turned
     * counterclockwise from its natural orientation, so at 90 the top edge of the phone is at the left. 0 on the
     * desktop and before the first report.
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
     * Whether the system asks apps to leave out animations. The setting is Reduce Motion on iOS, and Remove animations
     * (animator duration scale 0) on Android.
     */
    public static boolean isReducedMotion() {
        return reducedMotion;
    }

    /**
     * Whether Prefer Cross-Fade Transitions is turned on, which is an option of Reduce Motion on iOS. Always false on
     * Android.
     */
    public static boolean isCrossFade() {
        return crossFade;
    }

    /**
     * Whether a password field shows the last typed character for a moment. On Android this is the Show passwords
     * setting. iOS has no such setting and always shows the character, so the value is true there. On the desktop it is
     * false.
     */
    public static boolean isShowPasswords() {
        return showPasswords;
    }

    /**
     * @param listener called after the screen size, the density, the text size, the orientation, the display rotation,
     *                 the dark appearance, reduced motion, cross-fade, or show passwords changed. The getters already
     *                 return the new values.
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the platform
     *                 thread
     */
    public static void addDisplayListener(Runnable listener, Executor executor) {
        displayListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeDisplayListener(Runnable listener) {
        displayListeners.remove(listener);
    }

    /**
     * @return [%] charge of the battery from 0 to 100. NaN while the system does not report it, e.g., in a simulator.
     */
    public static double getBatteryLevel() {
        return batteryLevel;
    }

    /**
     * Whether the battery is charging. UNKNOWN while the system does not report it, e.g., in a simulator.
     */
    public static BatteryState getBatteryState() {
        return batteryState;
    }

    /**
     * How much the system slows the phone down because of heat. Always NOMINAL before Android 10.
     */
    public static ThermalState getThermalState() {
        return thermalState;
    }

    /**
     * @param listener called after the battery or the thermal state changed. The getters already return the new values.
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the platform
     *                 thread
     */
    public static void addPowerListener(Runnable listener, Executor executor) {
        powerListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removePowerListener(Runnable listener) {
        powerListeners.remove(listener);
    }

    /**
     * The orientations that the app can be limited to. The landscape sides are named after the direction in which the
     * phone is turned from portrait.
     */
    public enum OrientationLock {
        /**
         * Any orientation that the app declares, depending on how the phone is held
         */
        ANY,
        PORTRAIT,
        PORTRAIT_UPSIDE_DOWN,
        /**
         * Landscape with the phone turned a quarter to the left, so the top edge of the phone is at the left
         */
        LANDSCAPE_LEFT,
        /**
         * Landscape with the phone turned a quarter to the right, so the top edge of the phone is at the right
         */
        LANDSCAPE_RIGHT,
        /**
         * Both landscape sides, depending on how the phone is held
         */
        LANDSCAPE,
        /**
         * Every orientation including upside down, depending on how the phone is held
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
     * Keeps the screen from dimming and locking until it is turned off again. Can be called from any thread.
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
     * Sets the appearance for apps with a separate light or dark setting. On Android it changes the icons of the status
     * and the navigation bar. On iOS it changes the style of the windows, which the status bar, the keyboard, and the
     * sheets of the system follow. isDark still reports the setting of the system. Can be called from any thread.
     *
     * @param appearance SYSTEM follows the system, which is the default
     */
    public static void setAppearance(Appearance appearance) {
        setAppearance0(switch (appearance) {
            case SYSTEM -> -1;
            case LIGHT -> 0;
            case DARK -> 1;
        });
    }

    /**
     * Sets a handler for the system back of Android. Apps with JavaFX use MobileFx.setBackHandler, which calls the
     * handler on the FX thread.
     *
     * @param handler called on the platform thread. It returns true if the app went back. If it returns false or
     *                if the handler is null, the app goes to the background, as the system does for the root launcher
     *                activity of an app since Android 12. iOS has no system back
     */
    public static void setBackHandler(BooleanSupplier handler) {
        backHandler = handler;
    }

    /**
     * Sends the app to the background, like the system back does for the root launcher activity of an app. Android
     * only, since iOS has no such call. Can be called from any thread.
     */
    public static void moveToBackground() {
        moveToBack0();
    }

    /**
     * Kinds of haptic feedback, played like in the controls of the system. On Android they follow the touch feedback
     * setting of the system and need no VIBRATE permission.
     */
    public enum Haptic {
        /** a press: UIImpactFeedbackGenerator light, KEYBOARD_TAP */
        TAP,
        /** a value moved one step under the finger, e.g. a row of a wheel: UISelectionFeedbackGenerator, CLOCK_TICK */
        SELECTION,
        /** a long press that opened a menu: UIImpactFeedbackGenerator medium, LONG_PRESS */
        LONG_PRESS,
        /**
         * a drag went past the point where releasing it acts: UIImpactFeedbackGenerator medium,
         * GESTURE_THRESHOLD_ACTIVATE from Android 14
         */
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
     * Plays haptic feedback. Older Android versions play the nearest kind if they do not have the requested one. Can be
     * called from any thread.
     */
    public static void playHaptic(Haptic kind) {
        playHaptic0(kind.ordinal());
    }

    /**
     * The monotonic clock of the OS that is used for the timestamps of sensor samples, locations, and camera frames,
     * and on iOS also for touches. This is not the clock of System.nanoTime.
     *
     * @return [ns] the current time. On Android this is elapsedRealtimeNanos, which counts deep sleep. On iOS it is
     * mach_absolute_time in ns, which stops while the phone sleeps. On the desktop it is System.nanoTime.
     */
    public static long clockNanos() {
        return clockNanos0();
    }

    /**
     * Opens the page of the app in the system settings, where users can grant a permission that they denied earlier
     */
    public static void openAppSettings() {
        openAppSettings0();
    }

    /**
     * The pattern that the system uses to format a date, a time, or both with the locale and settings of the user. Can
     * be called from any thread.
     * <p>
     * The controls in UIKit use NSDateFormatter, which has a separate table of styles. For example, the medium date for
     * English in Austria is "dd.MM.y", while CLDR in the JDK has "d MMM y". The controls on Android format with CLDR
     * like the JDK, so there is no pattern on Android.
     *
     * @param dateStyle null for no date
     * @param timeStyle null for no time
     * @return an ICU pattern. Null on Android, on the desktop, and if both styles are null.
     */
    public static String getDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle) {
        int dateCode = getStyleCode(dateStyle);
        int timeCode = getStyleCode(timeStyle);
        return MobileNatives.toJavaString(256, (chars, capacity) -> dateTimePattern0(dateCode, timeCode, chars, capacity));
    }

    /**
     * Whether the times of the user are on a 24-hour clock. On Android and iOS, the hosts pass the setting to the image
     * at the start as the hour cycle of the format locale (u-hc in user.extensions.format). A later change of the
     * setting only shows after a restart, which also applies to the formats of the JDK. On the desktop it is the hour
     * cycle of the default format locale. A locale without an hour cycle uses the hours in its short time format.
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
     * Opens a URL in the app that the system has for it, such as the browser for https, mail for mailto, and the phone
     * for tel. On a phone this returns immediately and does not report whether an app opened the URL. The host logs an
     * error if there was none. On the desktop it uses java.awt.Desktop. Can be called from any thread.
     *
     * @return false on a desktop that cannot browse or did not take the URL, otherwise true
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
     * Adds a listener for files that other apps open this app with. This includes Open with and Share on Android, and
     * Open in and AirDrop on iOS. The manifest or the Info.plist of the app declares the accepted types.
     * <p>
     * The host copies each file into the folder "opened" in the temp directory, while the system still allows reading
     * the original. The listener owns the copies and may move or delete them. A copy keeps the name of the original, so
     * a later file with the same name replaces it. If two files with the same name arrive together, the second one
     * becomes name-1.pdf.
     *
     * @param listener called once per share with all copies, after the last one is copied. The files are in the order
     *                 of the share on Android, and in any order on iOS. A file that could not be copied is logged and
     *                 left out, and a share without any copies gets no call. Files that arrived before the first
     *                 listener, such as those that the app was started with, go to that listener when it is added, also
     *                 with one call per share.
     * @param executor runs the listener, also for the files that arrived before. Platform::runLater for the
     *                 JavaFX thread or Runnable::run for the platform thread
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

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeFileOpenListener(Consumer<List<Path>> listener) {
        openListeners.remove(listener);
    }

    /**
     * Adds a listener for URLs that open the app:
     * <ul>
     * <li>URLs with a custom scheme, which is declared in the Info.plist of the app (CFBundleURLTypes) or in the
     * manifest (an intent filter of the activity for VIEW, DEFAULT, and BROWSABLE with the scheme)
     * <li>universal links or Android App Links of a domain that is associated with the app
     * </ul>
     * Files go to the file open listeners instead.
     *
     * @param listener called with the URL as the system gave it. URLs that arrived before the first listener, such as
     *                 the one that the app was started with, go to that listener when it is added.
     * @param executor runs the listener, also for the URLs that arrived before. Platform::runLater for the
     *                 JavaFX thread or Runnable::run for the platform thread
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

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeUrlOpenListener(Consumer<String> listener) {
        urlListeners.remove(listener);
    }


    // Checks one Android permission for MobilePermission
    static PermissionStatus checkPermission(String permission) {
        try (CTypeConversion.CCharPointerHolder name = MobileNatives.toCString(permission)) {
            return PermissionStatus.values()[checkPermission0(name.get())];
        }
    }

    // Requests Android permissions for MobilePermission. The result is 1 if all are granted, -1 if nobody can be asked,
    // and 0 if the answer comes later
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
        // Android has no /tmp that an app can write to. The temp files of the JDK keep the value from startup, and
        // System.setProperty does not change it
        SystemPropertiesSupport.singleton().initializeProperty("java.io.tmpdir", tempDirectory.toString());
        SystemPropertiesSupport.singleton().initializeProperty("user.home", supportDirectory.toString());
        // Also sets the language of the app for a background handler, which runs before main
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

    // Answers the requests of MobilePermission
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
    // the device kind as sent by the host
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
    // the main class of exec:java, which runs the app inside Maven. Its version would be the one of Maven
    private static final String MAVEN_LAUNCHER = "org.codehaus.plexus.classworlds.launcher.Launcher";
    private static final Listeners<Runnable> displayListeners = new Listeners<>();
    private static final Listeners<Consumer<AppState>> appStateListeners = new Listeners<>();
    private static final Listeners<Runnable> powerListeners = new Listeners<>();
    private static final Listeners<Consumer<List<Path>>> openListeners = new Listeners<>();
    private static final List<List<Path>> openedBefore = new ArrayList<>(); // also the lock for adding a listener
    private static final Listeners<Consumer<String>> urlListeners = new Listeners<>();
    private static final List<String> urlsBefore = new ArrayList<>(); // locked the same way as openedBefore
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

    // openUrl on the desktop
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
