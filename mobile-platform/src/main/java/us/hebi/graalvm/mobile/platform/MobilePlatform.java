package us.hebi.graalvm.mobile.platform;

import com.oracle.svm.core.jdk.SystemPropertiesSupport;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntConsumer;

/**
 * What the host app tells the image: where it may write, where its native libraries are, and
 * whether it is in the foreground. The host calls mobile_platform_init right after it created
 * the isolate, before any other Java code runs.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class MobilePlatform {

    /** App states as mobile_platform_app_state takes them */
    public static final int ACTIVE = 0, INACTIVE = 1, BACKGROUND = 2;

    public static Path getTmpDirectory() {
        return tmpDirectory;
    }

    /**
     * App-private storage that stays, also user.home
     */
    public static Path getFilesDirectory() {
        return filesDirectory;
    }

    /**
     * App-private storage the system may clear
     */
    public static Path getCacheDirectory() {
        return cacheDirectory;
    }

    /**
     * Where the libraries the host packaged are: the APK's extracted lib directory on Android, the
     * app's Frameworks directory on iOS
     */
    public static Path getNativeLibraryDirectory() {
        return nativeLibraryDirectory;
    }

    public static int getAppState() {
        return appState;
    }

    /**
     * @param listener called with the new state on the host's main thread
     */
    public static void addAppStateListener(IntConsumer listener) {
        appStateListeners.add(listener);
    }

    @CEntryPoint(name = "mobile_platform_init")
    static void init(IsolateThread thread, CCharPointer tmp, CCharPointer files, CCharPointer cache, CCharPointer nativeLibDir) {
        tmpDirectory = Path.of(CTypeConversion.toJavaString(tmp));
        filesDirectory = Path.of(CTypeConversion.toJavaString(files));
        cacheDirectory = Path.of(CTypeConversion.toJavaString(cache));
        nativeLibraryDirectory = Path.of(CTypeConversion.toJavaString(nativeLibDir));
        // Android has no /tmp an app can write. The JDK's temp files keep the value from startup, which
        // System.setProperty does not change
        SystemPropertiesSupport.singleton().initializeProperty("java.io.tmpdir", tmpDirectory.toString());
        SystemPropertiesSupport.singleton().initializeProperty("user.home", filesDirectory.toString());
    }

    @CEntryPoint(name = "mobile_platform_app_state")
    static void appState(IsolateThread thread, int state) {
        appState = state;
        for (IntConsumer listener : appStateListeners) {
            listener.accept(state);
        }
    }

    private MobilePlatform() {
    }

    private static volatile Path tmpDirectory;
    private static volatile Path filesDirectory;
    private static volatile Path cacheDirectory;
    private static volatile Path nativeLibraryDirectory;
    private static volatile int appState = ACTIVE;
    private static final List<IntConsumer> appStateListeners = new CopyOnWriteArrayList<>();

}
