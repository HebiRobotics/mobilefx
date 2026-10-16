package us.hebi.mobile.example.natives.inimage;

/**
 * Try-out service whose native code is part of the image: src/main/native is compiled into an
 * archive in this jar and NativeArchiveFeature links it in. Everything else it needs is in the jar's
 * META-INF/substrate, which AttachFeature reads. Same service as HostLibStub.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public final class InImageStub {

    static {
        System.loadLibrary("mobile_stub_inimage");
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

    private InImageStub() {
    }

    private static final Object LOCK = new Object();
    private static int tickCount;
    private static String tickThread;

}
