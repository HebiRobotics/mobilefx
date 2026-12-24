package us.hebi.mobile.sensors;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.UnmanagedMemory;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.VoidPointer;
import org.graalvm.word.WordFactory;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.MobileNatives;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * The phone's motion sensors. The image pulls the samples from the OS, so a sample costs no
 * allocation and crosses no other VM. A high-rate consumer reads them in batches on its own thread.
 * Other consumers get each sample through a listener on a thread of the module. Axes are the
 * phone's: x to the right, y up along the screen, z out of the screen.
 * <p>
 * Each method says which thread it calls back on. MobilePlatform's class doc explains how to move a
 * future to another thread.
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
        /** [kPa] barometric, in the first value. On iOS about one a second regardless of the rate, and none before requestPermission was allowed */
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
     * Starts a sensor, or changes the rate and listener of a running one. Some phones derive one sensor
     * from another and then limit the other's rate (the S20's accelerometer to 100 Hz), unless the derived
     * one registers first. So sensors started in one go register with the linear acceleration first.
     *
     * @param rateHz   [Hz] the wanted rate. The OS picks the nearest rate it has. Android 12 and
     *                 later give at most 200 Hz without the HIGH_SAMPLING_RATE_SENSORS permission.
     *                 The module does not declare it, so an app that wants more adds it to its
     *                 manifest. On iOS the accelerometer, linear acceleration, gyroscope, and
     *                 orientation come from one update and share the highest rate requested of the four
     * @param listener called on the module's thread, the same for all sensors
     * @return false when the sensor is not available, and nothing starts
     * @throws IllegalStateException while sensors are pulled with read, until their queue closed
     *                               after the last stop
     */
    public static boolean start(Sensor sensor, double rateHz, SampleListener listener) {
        Objects.requireNonNull(listener, "listener");
        int periodMicros = computePeriodMicros(rateHz);
        if (!isAvailable(sensor)) {
            return false;
        }
        synchronized (LOCK) {
            if (hasPulledSensors() || reader != null) {
                throw new IllegalStateException("sensors are pulled with read, " + sensor + " cannot start with a listener");
            }
            setListener(sensor, listener);
            setPeriod0(sensor.ordinal(), periodMicros);
            if (thread == null) {
                thread = new Thread(MobileSensors::dispatchSamples, "mobile-sensors");
                thread.setDaemon(true);
                thread.start();
            }
        }
        return true;
    }

    /**
     * Starts a sensor whose samples the app pulls with read, or changes the rate of a running one.
     * Rates and availability are the same as with a listener.
     *
     * @return false when the sensor is not available, and nothing starts
     * @throws IllegalStateException while sensors run with listeners
     */
    public static boolean start(Sensor sensor, double rateHz) {
        int periodMicros = computePeriodMicros(rateHz);
        if (!isAvailable(sensor)) {
            return false;
        }
        synchronized (LOCK) {
            if (hasListeners()) {
                throw new IllegalStateException("sensors run with listeners, " + sensor + " cannot start to be pulled");
            }
            pulled[sensor.ordinal()] = true;
            setPeriod0(sensor.ordinal(), periodMicros);
        }
        return true;
    }

    /**
     * Waits up to the timeout for a sample of the pulled sensors and reads up to the capacity of
     * the batch. Returns 0 at once without a pulled sensor. Call it from one thread of the app while
     * they run, since on Android the queue lives on the looper of the reading thread. Starts, stops,
     * and rate changes take effect inside its wait. The queue closes with the last stop, in the
     * read it wakes, or at once when the reading thread stops it, otherwise in that thread's next
     * read. Once it is closed, the next start may read from another thread.
     *
     * @param timeout rounded up to milliseconds
     * @return the number of samples in the batch, 0 when none came before the timeout or a start or
     * stop woke the wait. Samples of a sensor that stopped since the last read may be among them
     * @throws IllegalStateException while sensors run with listeners, and on another thread while
     *                               the queue is still open on the thread that read before
     */
    public static int read(SensorSamples into, long timeout, TimeUnit unit) {
        if (timeout < 0) {
            throw new IllegalArgumentException("timeout " + timeout + " " + unit);
        }
        long timeoutNanos = unit.toNanos(timeout);
        into.size = 0;
        synchronized (LOCK) {
            if (hasListeners()) {
                throw new IllegalStateException("sensors run with listeners, read has nothing to pull");
            }
            if (!hasPulledSensors()) {
                closeReader();
                return 0;
            }
            if (thread != null) {
                return 0; // the listeners' thread closes their queue as it ends, woken by the last stop
            }
            if (reader != null && reader != Thread.currentThread()) {
                // on Android only the looper thread of the queue may close the queue, and that thread may be about to wait on
                // the queue
                throw new IllegalStateException("the sensors' queue is still open on " + reader.getName()
                        + ", which reads once more after the last stop");
            }
            reader = Thread.currentThread();
        }
        await0((int) Math.min(Math.ceilDiv(timeoutNanos, 1_000_000L), Integer.MAX_VALUE));
        into.size = read0(address0(into.buffer), into.capacity());
        synchronized (LOCK) {
            if (!hasPulledSensors()) {
                closeReader();
            }
        }
        return into.size;
    }

    /**
     * Stops a sensor of either kind. Does nothing for one that is not running. Samples the thread
     * has already read may still reach the listener after this returns
     */
    public static void stop(Sensor sensor) {
        if (!isAvailable(sensor)) {
            return;
        }
        synchronized (LOCK) {
            setListener(sensor, null);
            pulled[sensor.ordinal()] = false;
            setPeriod0(sensor.ordinal(), 0);
            if (reader == Thread.currentThread() && !hasPulledSensors()) {
                closeReader();
            }
        }
    }

    // On the reading thread, which owns the queue on Android. With LOCK
    private static void closeReader() {
        if (reader != null) {
            close0();
            reader = null;
        }
    }

    /**
     * Whether the pressure may be started, from any thread: Motion and Fitness on iOS, BLOCKED once
     * the user denied it. Android needs no permission, so it is GRANTED there when the phone has the
     * sensor. DENIED without the sensor on both
     */
    public static PermissionStatus checkPermission() {
        return MOTION.check();
    }

    /**
     * Asks the user for the permission the pressure needs, Motion and Fitness on iOS. Android needs
     * none.
     *
     * @return GRANTED, otherwise what checkPermission() returns after the question. Already completed
     * unless the user is asked, then completed on the host's main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return MOTION.request();
    }

    private static int computePeriodMicros(double rateHz) {
        if (!(rateHz > 0)) {
            throw new IllegalArgumentException("rate " + rateHz + " Hz");
        }
        return (int) Math.round(1E6 / rateHz);
    }

    // Copied on write, so the pulling thread reads it without the lock
    private static void setListener(Sensor sensor, SampleListener listener) {
        SampleListener[] copy = listeners.clone();
        copy[sensor.ordinal()] = listener;
        listeners = copy;
    }

    private static boolean hasListeners() {
        for (SampleListener listener : listeners) {
            if (listener != null) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasPulledSensors() {
        for (boolean sensor : pulled) {
            if (sensor) {
                return true;
            }
        }
        return false;
    }

    // Ends after the last sensor was stopped. The next start creates a new thread
    private static void dispatchSamples() {
        VoidPointer records = UnmanagedMemory.malloc(BATCH_RECORDS * SensorRecords.BYTES);
        ByteBuffer buffer = CTypeConversion.asByteBuffer(records, BATCH_RECORDS * SensorRecords.BYTES).order(ByteOrder.nativeOrder());
        try {
            while (true) {
                synchronized (LOCK) {
                    if (!hasListeners()) {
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

    // The natives have one queue, so sensors run either with listeners or pulled by the app's reads
    private static final Object LOCK = new Object();
    private static final int BATCH_RECORDS = 64;
    private static final int AWAIT_MILLIS = 1000;
    private static final MobilePermission MOTION = MobilePermission.of(() -> motionPermission0(), request -> requestPressure0(request));
    private static volatile SampleListener[] listeners = new SampleListener[Sensor.values().length];
    private static final boolean[] pulled = new boolean[Sensor.values().length];
    private static Thread thread; // until it closed the listeners' queue
    private static Thread reader; // while the queue of the pulled sensors is open

    // ================== NATIVE SECTION ==================

    private static int isAvailable0(int sensor) {
        MobileNatives.requireLinked();
        return 0;
    }

    // Writes up to capacity records and returns their number, fewer than capacity once none are pending
    private static int read0(VoidPointer records, int capacity) {
        MobileNatives.requireLinked();
        return 0;
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows. The
    // others ask nothing and allow it with the sensor
    private static int requestPressure0(long request) {
        return motionPermission0() == PermissionStatus.GRANTED.ordinal() ? 1 : 0;
    }

    // iOS only: the ordinal of PermissionStatus without asking, from any thread. The others need
    // nothing, GRANTED with the sensor
    private static int motionPermission0() {
        return (isAvailable(Sensor.PRESSURE) ? PermissionStatus.GRANTED : PermissionStatus.DENIED).ordinal();
    }

    // The memory of a direct buffer, freed with the buffer
    private static VoidPointer address0(ByteBuffer direct) {
        MobileNatives.requireLinked();
        return WordFactory.nullPointer();
    }

    private static void setPeriod0(int sensor, int periodMicros) {
        MobileNatives.requireLinked();
    }

    private static void await0(int timeoutMillis) {
        MobileNatives.requireLinked();
    }

    private static void close0() {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobile_sensors.c and ios/mobile_sensors.m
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

    @Substitute
    private static VoidPointer address0(ByteBuffer direct) {
        return WordFactory.pointer(((Target_java_nio_Buffer) (Object) direct).address);
    }

}

// The JDK keeps a direct buffer's address private. MemorySegment has it, but reading the field
// directly needs no segment for the buffer
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(Buffer.class)
final class Target_java_nio_Buffer {

    @Alias
    long address;

}

// see META-INF/mobile/native/ios/mobile_sensors.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileSensors.class)
final class MobileSensorsIos {

    @Substitute
    @CFunction("mobile_sensors_request_pressure")
    private static native int requestPressure0(long request);

    @Substitute
    @CFunction("mobile_sensors_motion_permission")
    private static native int motionPermission0();

}
