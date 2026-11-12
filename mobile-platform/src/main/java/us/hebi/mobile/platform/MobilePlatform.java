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
import java.util.Collection;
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
     * What getBatteryState answers, UNKNOWN while the system does not tell, as in a simulator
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
     * Whether this is an Android image, constant while the image is built
     */
    public static boolean isAndroid() {
        return inImage() && Platform.includedIn(Platform.ANDROID.class);
    }

    /**
     * Whether this is an iOS image, constant while the image is built
     */
    public static boolean isIos() {
        return inImage() && Platform.includedIn(Platform.IOS.class);
    }

    // ImageInfo.inImageCode of a phone's image, which a desktop class path without the provided nativeimage jar can
    // call. True by MobilePlatformSubstitutions
    static boolean inImage() {
        return false;
    }

    /**
     * First line of a native's plain-Java stub: throws on a phone, whose image should have linked the native
     */
    public static void missingNative() {
        if (isAndroid() || isIos()) {
            throw new IllegalStateException("native not linked");
        }
    }

    /**
     * App-private storage for temporary files, also java.io.tmpdir: Android's cacheDir, iOS's
     * NSTemporaryDirectory. java.io.tmpdir on the desktop
     */
    public static Path getTempDirectory() {
        return orProperty(tempDirectory, "java.io.tmpdir");
    }

    /**
     * App-private storage that stays, also user.home: Android's filesDir, iOS's Library. The desktop's
     * config directory named after the main class (%APPDATA%, ~/Library/Application Support or
     * $XDG_CONFIG_HOME), which it creates, or user.dir without a main class
     */
    public static Path getSupportDirectory() {
        Path directory = supportDirectory;
        if (directory == null) {
            String mainClass = desktopMainClass(System.getProperty("sun.java.command", ""), Thread.getAllStackTraces().keySet());
            if (mainClass == null) {
                return Path.of(System.getProperty("user.dir"));
            }
            directory = desktopSupportDirectory(System.getProperty("os.name", ""), System.getenv(),
                    System.getProperty("user.home"), mainClass);
            try {
                Files.createDirectories(directory);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            supportDirectory = directory;
        }
        return directory;
    }

    // The main class of sun.java.command, of its -jar file's manifest or the one exec:java runs inside Maven. Null for none
    static String desktopMainClass(String command, Collection<Thread> threads) {
        Matcher jarFile = JAR_COMMAND.matcher(command);
        String main = command.split(" ", 2)[0];
        if (jarFile.find()) {
            try (JarFile jar = new JarFile(jarFile.group(1))) {
                Manifest manifest = jar.getManifest();
                return manifest == null ? null : manifest.getMainAttributes().getValue("Main-Class");
            } catch (IOException e) {
                return null;
            }
        } else if (main.equals(MAVEN_LAUNCHER)) {
            // exec:java runs main on a thread "<class>.main()" of a thread group named after the class
            for (Thread thread : threads) {
                ThreadGroup group = thread.getThreadGroup();
                if (group != null && thread.getName().equals(group.getName() + ".main()")) {
                    return group.getName();
                }
            }
            return null;
        }
        // -m names module/class
        return main.isEmpty() ? null : main.substring(main.indexOf('/') + 1);
    }

    // The system's config directory for the app, named after its main class as a phone's app id is reverse-DNS
    static Path desktopSupportDirectory(String os, Map<String, String> env, String home, String mainClass) {
        if (os.startsWith("Windows")) {
            String appData = env.get("APPDATA");
            return appData != null ? Path.of(appData, mainClass) : Path.of(home, "AppData", "Roaming", mainClass);
        } else if (os.startsWith("Mac")) {
            return Path.of(home, "Library", "Application Support", mainClass);
        }
        // the XDG spec ignores a relative one
        String config = env.get("XDG_CONFIG_HOME");
        return config != null && config.startsWith("/") ? Path.of(config, mainClass) : Path.of(home, ".config", mainClass);
    }

    /**
     * App-private storage the system may clear, java.io.tmpdir on the desktop
     */
    public static Path getCacheDirectory() {
        return orProperty(cacheDirectory, "java.io.tmpdir");
    }

    /**
     * Storage for the user's files: Documents on iOS, which the Files app shows when the app's
     * Info.plist has UIFileSharingEnabled and LSSupportsOpeningDocumentsInPlace. Android has no
     * such folder for an app, there it is the support directory. user.home on the desktop
     */
    public static Path getDocumentsDirectory() {
        return orProperty(documentsDirectory, "user.home");
    }

    // The desktop's directory until mobile_platform_init sets the phone's
    private static Path orProperty(Path directory, String property) {
        return directory != null ? directory : Path.of(System.getProperty(property));
    }

    public static AppState getAppState() {
        return appState;
    }

    /**
     * @param listener called with the new state
     * @param executor runs the listener
     */
    public static void addAppStateListener(Consumer<AppState> listener, Executor executor) {
        appStateListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /**
     * @param listener called with the new state on the platform's thread
     */
    public static void addAppStateListener(Consumer<AppState> listener) {
        appStateListeners.add(listener, null);
    }

    public static void removeAppStateListener(Consumer<AppState> listener) {
        appStateListeners.remove(listener);
    }

    /**
     * Whether the app runs on a phone or a tablet: an iPhone or an iPad on iOS, on Android a smallest width of 600 dp
     * or more, Compose's tablet threshold. Empty on the desktop.
     */
    public static Optional<DeviceKind> getDeviceKind() {
        return Optional.ofNullable(deviceKind(deviceKind, screenWidth, screenHeight, screenDensity));
    }

    public enum DeviceKind {
        PHONE,
        TABLET
    }

    // from the host's "iPhone", "iPad" or "Android", null for none
    static DeviceKind deviceKind(String kind, int width, int height, double density) {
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
     * @return the app's version name, e.g. "1.2.0": versionName on Android, CFBundleShortVersionString on iOS.
     * The Implementation-Version of the main class's jar on the desktop, empty without one and under exec:java
     */
    public static Optional<String> getAppVersion() {
        String version = appVersion;
        if (version == null && !isAndroid() && !isIos()) {
            appVersion = version = manifestVersion(System.getProperty("sun.java.command", ""));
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

    // The Implementation-Version of the java launcher's -jar file or main class, of sun.java.command. Empty for none
    static String manifestVersion(String command) {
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
                // -m names module/class
                String name = main.substring(main.indexOf('/') + 1);
                version = Class.forName(name, false, ClassLoader.getSystemClassLoader()).getPackage().getImplementationVersion();
            }
        } catch (IOException | ClassNotFoundException | LinkageError e) {
            return "";
        }
        return version != null ? version : "";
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
        displayListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /**
     * @param listener called on the platform's thread, as for addDisplayListener(listener, executor)
     */
    public static void addDisplayListener(Runnable listener) {
        displayListeners.add(listener, null);
    }

    public static void removeDisplayListener(Runnable listener) {
        displayListeners.remove(listener);
    }

    /**
     * @return [%] charge of the battery from 0 to 100, NaN while the system does not tell, as in a simulator
     */
    public static double getBatteryLevel() {
        return batteryLevel;
    }

    /**
     * Whether the battery charges, UNKNOWN while the system does not tell, as in a simulator
     */
    public static BatteryState getBatteryState() {
        return batteryState;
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
        powerListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /**
     * @param listener called on the platform's thread, as for addPowerListener(listener, executor)
     */
    public static void addPowerListener(Runnable listener) {
        powerListeners.add(listener, null);
    }

    public static void removePowerListener(Runnable listener) {
        powerListeners.remove(listener);
    }

    /**
     * The orientations the app keeps to. A landscape side is named by the way the phone is turned from portrait
     */
    public enum OrientationLock {
        /**
         * Turns as the phone is held, within the orientations the app declares
         */
        NONE,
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

        // MobileHost and mobile_platform.m know these by their order
    }

    /**
     * Keeps the app in those orientations until unlocked again with NONE, from any thread
     */
    public static void setOrientationLock(OrientationLock lock) {
        orientationLock0(lock.ordinal());
    }

    /**
     * Keeps the screen from dimming and locking until turned off again, from any thread
     */
    public static void setKeepScreenOn(boolean on) {
        keepScreenOn0(on ? 1 : 0);
    }

    /** What setAppearance takes */
    public enum Appearance {
        SYSTEM,
        LIGHT,
        DARK
    }

    /**
     * For an app with its own light or dark setting, from any thread: the icons of the status and the
     * navigation bar on Android, on iOS the style of the windows, which their status bar, the keyboard
     * and the system's sheets follow. isDark keeps telling what the system is set to
     *
     * @param appearance SYSTEM follows the system, as without a call
     */
    public static void setAppearance(Appearance appearance) {
        appDark0(switch (appearance) {
            case SYSTEM -> -1;
            case LIGHT -> 0;
            case DARK -> 1;
        });
    }

    /**
     * @param handler called on the platform's thread for Android's system back, true if the app went back
     *                itself. Without one or on false the app goes to the background, as the system does for
     *                a launcher's root activity since Android 12. iOS has no system back
     */
    public static void setBackHandler(BooleanSupplier handler) {
        backHandler = handler;
    }

    /**
     * Sends the app to the background as the system back does at a launcher's root activity, from any
     * thread. Android only, iOS has no such call
     */
    public static void moveToBack() {
        moveToBack0();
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
        haptic0(kind.ordinal());
    }

    /**
     * The OS's monotonic clock that stamps sensor samples, locations and camera frames, and touches
     * on iOS. Not System.nanoTime's
     *
     * @return [ns] now: elapsedRealtimeNanos on Android, which counts deep sleep, and
     * mach_absolute_time in ns on iOS, which stops while the phone sleeps. System.nanoTime on the desktop
     */
    public static long clockNanos() {
        return clockNanos0();
    }

    /**
     * Opens the app's page of the system's settings, where the user grants a permission that an
     * earlier question was denied
     */
    public static void openAppSettings() {
        openAppSettings0();
    }

    /**
     * The pattern of the system's formatter for a date, a time or both in the user's locale and settings, from
     * any thread. iOS's NSDateFormatter, which UIKit's controls write with, has a table of the styles of its own,
     * e.g. "dd.MM.y" for the medium date of English in Austria where the JDK's CLDR has "d MMM y". Android's
     * controls format with CLDR as the JDK does, so it has none.
     *
     * @param dateStyle null for no date
     * @param timeStyle null for no time
     * @return an ICU pattern, null on Android, on the desktop and for neither
     */
    public static String getDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle) {
        int dateCode = styleCode(dateStyle);
        int timeCode = styleCode(timeStyle);
        return CStrings.toJavaString(256, (chars, capacity) -> dateTimePattern0(dateCode, timeCode, chars, capacity));
    }

    /**
     * Whether the user's times are on a 24-hour clock: Android's and iOS's 24-hour setting, which the hosts hand to
     * the image at its start as the format locale's hour cycle, user.extensions.format's u-hc. A later change of the
     * setting shows after a restart, as in the JDK's formats. On the desktop the default format locale's hour cycle,
     * else the hours of its short time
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
     * for mailto and the phone for tel. On a phone it returns at once and does not tell whether an
     * app took it, the host logs when none could. On the desktop java.awt.Desktop browses to it.
     *
     * @return false on a desktop that cannot browse or did not take the URL, else true
     */
    public static boolean openUrl(String url) {
        Objects.requireNonNull(url, "url");
        if (!isAndroid() && !isIos()) {
            return browse(url);
        }
        try (CTypeConversion.CCharPointerHolder chars = CStrings.toCString(url)) {
            launchUrl0(chars.get());
        }
        return true;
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
        addOpenListener(listener, Objects.requireNonNull(executor, "executor"));
    }

    /**
     * @param listener called on the platform's thread, as for addFileOpenListener(listener, executor)
     */
    public static void addFileOpenListener(Consumer<Path> listener) {
        addOpenListener(listener, null);
    }

    private static void addOpenListener(Consumer<Path> listener, Executor executor) {
        List<Path> waiting;
        synchronized (openedBefore) {
            openListeners.add(listener, executor);
            waiting = List.copyOf(openedBefore);
            openedBefore.clear();
        }
        for (Path file : waiting) {
            run(executor, () -> listener.accept(file));
        }
    }

    public static void removeFileOpenListener(Consumer<Path> listener) {
        openListeners.remove(listener);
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
        addUrlListener(listener, Objects.requireNonNull(executor, "executor"));
    }

    /**
     * @param listener called on the platform's thread, as for addUrlOpenListener(listener, executor)
     */
    public static void addUrlOpenListener(Consumer<String> listener) {
        addUrlListener(listener, null);
    }

    private static void addUrlListener(Consumer<String> listener, Executor executor) {
        List<String> waiting;
        synchronized (urlsBefore) {
            urlListeners.add(listener, executor);
            waiting = List.copyOf(urlsBefore);
            urlsBefore.clear();
        }
        for (String url : waiting) {
            run(executor, () -> listener.accept(url));
        }
    }

    public static void removeUrlOpenListener(Consumer<String> listener) {
        urlListeners.remove(listener);
    }

    private static void run(Executor executor, Runnable call) {
        if (executor == null) {
            call.run();
        } else {
            executor.execute(call);
        }
    }

    /** What the permission checks and requests answer */
    public enum PermissionStatus {
        GRANTED,
        /** not granted, a request asks the user */
        DENIED,
        /** not granted and no question shows any more, only the app's page of the settings changes it */
        BLOCKED
    }

    // MobilePermission's Android check of one name
    static PermissionStatus checkPermission(String permission) {
        try (CTypeConversion.CCharPointerHolder name = CStrings.toCString(permission)) {
            return PermissionStatus.values()[checkPermission0(name.get())];
        }
    }

    // MobilePermission's Android request, answered as requestPermissions0
    static int requestPermissions(String[] permissions, long request) {
        try (CTypeConversion.CCharPointerPointerHolder names = CStrings.toCStrings(permissions)) {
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
        // Android has no /tmp an app can write. The JDK's temp files keep the value from startup, which
        // System.setProperty does not change
        SystemPropertiesSupport.singleton().initializeProperty("java.io.tmpdir", tempDirectory.toString());
        SystemPropertiesSupport.singleton().initializeProperty("user.home", supportDirectory.toString());
        observe0();
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_device")
    static void device(IsolateThread thread, CCharPointer kind, CCharPointer model, CCharPointer os, CCharPointer version,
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
            displayListeners.deliver(Runnable::run);
        }
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_power")
    static void power(IsolateThread thread, double batteryPercent, double batteryCelsius, int batteryCode,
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
    static void appState(IsolateThread thread, int code) {
        AppState state = AppState.of(code);
        appState = state;
        appStateListeners.deliver(listener -> listener.accept(state));
    }

    // A host that takes the files itself calls it with a copy in the app's own storage, the others
    // leave it to MobileHost.opened and mobile_platform_open_url
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_opened")
    static void opened(IsolateThread thread, CCharPointer path) {
        Path file = Path.of(CTypeConversion.toJavaString(path));
        synchronized (openedBefore) {
            if (openListeners.isEmpty()) {
                openedBefore.add(file);
                return;
            }
        }
        openListeners.deliver(listener -> listener.accept(file));
    }

    // mobile_platform_open_url on iOS and MobileHost.opened on Android, with a URL that is no file
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_opened_url")
    static void openedUrl(IsolateThread thread, CCharPointer chars) {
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
    static void permissionResult(IsolateThread thread, long request, int granted) {
        CompletableFuture<Boolean> result = MobilePermission.requests.remove(request);
        if (result != null) {
            result.complete(granted != 0);
        }
    }

    // MobileHost.back on Android. What the handler throws is logged, as for the listeners, and the app stays
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_platform_back")
    static void back(IsolateThread thread) {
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
    // the host's name for it
    private static volatile String deviceKind;
    private static volatile String deviceModel;
    private static volatile String osName;
    private static volatile String osVersion;
    private static volatile String appVersion;
    private static volatile String appBuild;
    private static volatile int screenWidth;
    private static volatile int screenHeight;
    private static volatile double screenDensity;
    private static volatile boolean landscape;
    private static volatile boolean dark;
    private static volatile boolean reducedMotion;
    private static volatile boolean crossFade;
    private static volatile double batteryLevel = Double.NaN;
    private static volatile BatteryState batteryState = BatteryState.UNKNOWN;
    private static volatile ThermalState thermalState = ThermalState.NOMINAL;
    // [dp] the smallest width of an Android tablet, Compose's medium width
    private static final double TABLET_WIDTH = 600;
    // a path, which may have spaces, up to .jar and the arguments
    private static final Pattern JAR_COMMAND = Pattern.compile("^(.+?\\.jar)(?: |$)");
    // the main class of exec:java, which runs the app inside Maven, whose version it would report
    private static final String MAVEN_LAUNCHER = "org.codehaus.plexus.classworlds.launcher.Launcher";
    private static final Listeners<Runnable> displayListeners = new Listeners<>();
    private static final Listeners<Consumer<AppState>> appStateListeners = new Listeners<>();
    private static final Listeners<Runnable> powerListeners = new Listeners<>();
    private static final Listeners<Consumer<Path>> openListeners = new Listeners<>();
    private static final List<Path> openedBefore = new ArrayList<>(); // guarded by itself, as is the first listener's arrival
    private static final Listeners<Consumer<String>> urlListeners = new Listeners<>();
    private static final List<String> urlsBefore = new ArrayList<>(); // as openedBefore
    private static volatile BooleanSupplier backHandler;

    // ================== NATIVE SECTION ==================

    // Android only: 1 all granted, -1 nobody to ask, 0 the answer comes as mobile_platform_permission_result
    private static int requestPermissions0(CCharPointerPointer names, int count, long request) {
        missingNative();
        return -1;
    }

    // Android only: the ordinal of PermissionStatus, from any thread
    private static int checkPermission0(CCharPointer name) {
        missingNative();
        return PermissionStatus.DENIED.ordinal();
    }

    // From any thread
    private static long clockNanos0() {
        missingNative();
        return System.nanoTime();
    }

    // The length of the UTF-8 pattern written to chars, 0 for none or one longer than capacity
    private static int dateTimePattern0(int dateStyle, int timeStyle, CCharPointer chars, int capacity) {
        missingNative();
        return 0;
    }

    // The ordinal of Haptic, from any thread
    private static void haptic0(int kind) {
        missingNative();
    }

    // From any thread
    private static void openAppSettings0() {
        missingNative();
    }

    // From any thread
    private static void launchUrl0(CCharPointer url) {
        missingNative();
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
    private static void orientationLock0(int lock) {
        missingNative();
    }

    // From any thread
    private static void keepScreenOn0(int on) {
        missingNative();
    }

    // From any thread: 1 dark, 0 light, -1 as the system
    private static void appDark0(int dark) {
        missingNative();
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
    static boolean inImage() {
        return true;
    }

    @Substitute
    @CFunction("mobile_platform_haptic")
    private static native void haptic0(int kind);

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
    private static native void orientationLock0(int lock);

    @Substitute
    @CFunction("mobile_platform_keep_screen_on")
    private static native void keepScreenOn0(int on);

    @Substitute
    @CFunction("mobile_platform_app_dark")
    private static native void appDark0(int dark);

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
    @CFunction("mobile_platform_move_to_back")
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
