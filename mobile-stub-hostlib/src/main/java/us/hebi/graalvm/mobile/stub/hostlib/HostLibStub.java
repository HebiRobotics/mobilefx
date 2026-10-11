package us.hebi.graalvm.mobile.stub.hostlib;

import org.graalvm.nativeimage.Platform;
import us.hebi.graalvm.mobile.platform.MobilePlatform;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Try-out service whose native code is a library of its own, which the host project compiles and
 * packages (android/ with Gradle, ios/ as a Swift package) and the image loads at run time. Same
 * service as InImageStub.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
@Reachable(jniAccessible = true, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
public final class HostLibStub {

    static {
        String library = Platform.includedIn(Platform.IOS.class)
                ? "mobile_stub_hostlib.framework/mobile_stub_hostlib"
                : "libmobile_stub_hostlib.so";
        System.load(MobilePlatform.getNativeLibraryDirectory().resolve(library).toString());
    }

    /**
     * @return [%] charge, -1 where the system does not know (iOS simulator)
     */
    public static double batteryLevel() {
        return batteryLevelNative();
    }

    /**
     * Starts a native thread that calls back count times, forgetting earlier ticks
     */
    public static void startTicks(int count, int periodMs) {
        synchronized (LOCK) {
            tickCount = 0;
            tickThread = null;
        }
        startTicksNative(count, periodMs);
    }

    /**
     * @return the ticks that arrived once there are count of them or the timeout passed
     */
    public static int awaitTicks(int count, int timeoutMs) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        synchronized (LOCK) {
            for (long left = timeoutMs; tickCount < count && left > 0; left = end - System.currentTimeMillis()) {
                LOCK.wait(left);
            }
            return tickCount;
        }
    }

    /**
     * @return the name of the native thread the last tick came from, null before the first
     */
    public static String getTickThread() {
        synchronized (LOCK) {
            return tickThread;
        }
    }

    // Upcall on the native thread, attached to the image for this call
    private static void onTick(int n, String threadName) {
        synchronized (LOCK) {
            tickCount++;
            tickThread = threadName;
            LOCK.notifyAll();
        }
    }

    private static native double batteryLevelNative();

    private static native void startTicksNative(int count, int periodMs);

    private HostLibStub() {
    }

    private static final Object LOCK = new Object();
    private static int tickCount;
    private static String tickThread;

}
