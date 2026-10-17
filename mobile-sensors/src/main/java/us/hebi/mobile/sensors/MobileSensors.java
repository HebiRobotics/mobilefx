package us.hebi.mobile.sensors;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.UnmanagedMemory;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.VoidPointer;
import us.hebi.mobile.platform.MobilePlatform.PermissionStatus;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * The phone's motion sensors. A thread of the image pulls the samples from the OS and calls the
 * listeners, so a sample costs no allocation and crosses no other VM. Axes are the phone's: x to
 * the right, y up along the screen, z out of the screen.
 * <p>
 * Each method names the thread it calls back on, MobilePlatform's class doc has how to move a
 * future to another.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileSensors {

    public enum Sensor {
        /** [m/s^2] x, y, z including gravity, about +9.81 along z when lying face up (Android's sign on both systems) */
        ACCELEROMETER,
        /** [m/s^2] x, y, z with gravity removed */
        LINEAR_ACCELERATION,
        /** [rad/s] x, y, z */
        GYROSCOPE,
        /** [uT] x, y, z */
        MAGNETOMETER,
        /** Quaternion w, x, y, z of the rotation from the phone to a gravity aligned frame with arbitrary yaw */
        ORIENTATION,
        /** [kPa] barometric, in the first value. On iOS about one a second whatever the rate, and none before requestMotionPermission was allowed */
        PRESSURE
    }

    public interface SampleListener {

        /**
         * @param nanos [ns] the OS's time of the sample on MobilePlatform.clockNanos()
         */
        void onSample(long nanos, double a, double b, double c, double d);

    }

    /**
     * False for every sensor on the desktop
     */
    public static boolean isAvailable(Sensor sensor) {
        return isAvailable0(sensor.ordinal()) != 0;
    }

    /**
     * Starts a sensor, or changes the rate and listener of a running one. Does nothing for a
     * sensor that is not available. Some phones derive one sensor from another and then limit the
     * other's rate (the S20's accelerometer to 100 Hz), unless the derived one registers first:
     * sensors started in one go register with the linear acceleration first.
     *
     * @param rateHz   [Hz] the wanted rate, the OS picks the nearest it has. Android gives at most
     *                 200 Hz without the HIGH_SAMPLING_RATE_SENSORS permission. On iOS the
     *                 accelerometer, linear acceleration, gyroscope and orientation come from one
     *                 update and share the highest rate asked of the four
     * @param listener called on the module's thread, the same for all sensors
     */
    public static void start(Sensor sensor, double rateHz, SampleListener listener) {
        Objects.requireNonNull(listener, "listener");
        if (!(rateHz > 0)) {
            throw new IllegalArgumentException("rate " + rateHz + " Hz");
        }
        if (!isAvailable(sensor)) {
            return;
        }
        synchronized (LOCK) {
            setListener(sensor, listener);
            setPeriod0(sensor.ordinal(), (int) Math.round(1E6 / rateHz));
            if (thread == null) {
                thread = new Thread(MobileSensors::pull, "mobile-sensors");
                thread.setDaemon(true);
                thread.start();
            }
        }
    }

    /**
     * Does nothing for a sensor that is not running. Samples the thread has read already may
     * still reach the listener after this returns
     */
    public static void stop(Sensor sensor) {
        if (!isAvailable(sensor)) {
            return;
        }
        synchronized (LOCK) {
            setListener(sensor, null);
            setPeriod0(sensor.ordinal(), 0);
        }
    }

    /**
     * Whether the pressure may be started, from any thread: Motion and Fitness on iOS, BLOCKED once
     * the user denied it. Android needs nothing, GRANTED there when the phone has the sensor. DENIED
     * without one on both
     */
    public static PermissionStatus checkMotionPermission() {
        return PermissionStatus.values()[motionPermission0()];
    }

    /**
     * Asks the user for what the pressure needs, Motion and Fitness on iOS. Android needs nothing.
     *
     * @return GRANTED, otherwise what checkMotionPermission() answers after the question. Completed
     * already unless the user is asked, then on a thread of its own
     */
    public static CompletableFuture<PermissionStatus> requestMotionPermission() {
        int state = requestPressure0();
        if (state >= 0) {
            return CompletableFuture.completedFuture(state > 0 ? PermissionStatus.GRANTED : checkMotionPermission());
        }
        // iOS reports no answer, so this polls until there is one. Rare, once per installation
        return CompletableFuture.supplyAsync(() -> {
            int answer;
            while ((answer = requestPressure0()) < 0) {
                try {
                    Thread.sleep(REQUEST_POLL_MILLIS);
                } catch (InterruptedException e) {
                    return checkMotionPermission();
                }
            }
            return answer > 0 ? PermissionStatus.GRANTED : checkMotionPermission();
        }, task -> {
            Thread waiting = new Thread(task, "mobile-sensors-request");
            waiting.setDaemon(true);
            waiting.start();
        });
    }

    // Copied on write, the pulling thread reads it without the lock
    private static void setListener(Sensor sensor, SampleListener listener) {
        SampleListener[] copy = listeners.clone();
        copy[sensor.ordinal()] = listener;
        listeners = copy;
    }

    // Ends with the last sensor, the next start makes a new thread
    private static void pull() {
        VoidPointer records = UnmanagedMemory.malloc(BATCH_RECORDS * SensorRecords.BYTES);
        ByteBuffer buffer = CTypeConversion.asByteBuffer(records, BATCH_RECORDS * SensorRecords.BYTES).order(ByteOrder.nativeOrder());
        try {
            while (true) {
                synchronized (LOCK) {
                    boolean running = false;
                    for (SampleListener listener : listeners) {
                        running |= listener != null;
                    }
                    if (!running) {
                        close0();
                        thread = null;
                        return;
                    }
                }
                await0(AWAIT_MILLIS);
                int count;
                do {
                    count = read0(records, BATCH_RECORDS);
                    SensorRecords.dispatch(buffer, count, listeners);
                } while (count == BATCH_RECORDS);
            }
        } finally {
            UnmanagedMemory.free(records);
        }
    }

    private MobileSensors() {
    }

    private static final Object LOCK = new Object();
    private static final int BATCH_RECORDS = 64;
    private static final int AWAIT_MILLIS = 1000;
    private static final int REQUEST_POLL_MILLIS = 200;
    private static volatile SampleListener[] listeners = new SampleListener[Sensor.values().length];
    private static Thread thread;

    // ================== NATIVE SECTION ==================

    private static int isAvailable0(int sensor) {
        return 0;
    }

    // Writes up to capacity records and returns their number, fewer than capacity once none are pending
    private static int read0(VoidPointer records, int capacity) {
        return 0;
    }

    // iOS only: 1 allowed, 0 not, -1 while the user has not answered the question it shows. The
    // others ask nothing, 0 has the caller answer checkMotionPermission()
    private static int requestPressure0() {
        return 0;
    }

    // iOS only: the ordinal of PermissionStatus without asking, from any thread. The others need
    // nothing, GRANTED with the sensor
    private static int motionPermission0() {
        return (isAvailable(Sensor.PRESSURE) ? PermissionStatus.GRANTED : PermissionStatus.DENIED).ordinal();
    }

    private static void setPeriod0(int sensor, int periodMicros) {
    }

    private static void await0(int timeoutMillis) {
    }

    private static void close0() {
    }

}

// see src/main/native/android/mobile_sensors.c and ios/mobile_sensors.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileSensors.class)
final class MobileSensorsSubstitutions {

    @Substitute
    @CFunction("mobile_sensors_is_available")
    private static native int isAvailable0(int sensor);

    @Substitute
    @CFunction("mobile_sensors_set_period")
    private static native void setPeriod0(int sensor, int periodMicros);

    @Substitute
    @CFunction("mobile_sensors_await")
    private static native void await0(int timeoutMillis);

    @Substitute
    @CFunction("mobile_sensors_read")
    private static native int read0(VoidPointer records, int capacity);

    @Substitute
    @CFunction("mobile_sensors_close")
    private static native void close0();

}

// see src/main/native/ios/mobile_sensors.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileSensors.class)
final class MobileSensorsIos {

    @Substitute
    @CFunction("mobile_sensors_request_pressure")
    private static native int requestPressure0();

    @Substitute
    @CFunction("mobile_sensors_motion_permission")
    private static native int motionPermission0();

}
