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
 * Reads the motion sensors, the magnetometer, and the barometer of the phone. Apps can get each sample through a
 * listener, or read the samples in batches on a separate thread. Reading in batches is meant for high rates.
 * <p>
 * The samples come directly from the OS without passing through the Android runtime, and reading them does not allocate
 * memory. The axes are the axes of the phone: x points to the right, y up along the screen, and z out of the screen.
 * <p>
 * Each method says which thread it calls back on. The Javadoc of MobilePlatform explains how to move a future to
 * another thread.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileSensors {

    public enum Sensor {
        /**
         * [m/s^2] x, y, z including gravity, about +9.81 along z when lying face up. The sign is the one of Android on
         * both systems.
         */
        ACCELEROMETER,
        /** [m/s^2] x, y, z with gravity removed */
        LINEAR_ACCELERATION,
        /** [rad/s] x, y, z */
        GYROSCOPE,
        /** [uT] x, y, z */
        MAGNETOMETER,
        /** Quaternion w, x, y, z of the rotation from the phone to a gravity aligned frame with arbitrary yaw */
        ORIENTATION,
        /**
         * [kPa] air pressure in the first value. On iOS about one sample per second regardless of the rate, and none
         * before requestPermission was allowed.
         */
        PRESSURE
    }

    public interface SampleListener {

        /**
         * @param nanos [ns] the timestamp that the OS gave the sample, on the clock of MobilePlatform.clockNanos()
         */
        void onSample(long nanos, double a, double b, double c, double d);

    }

    /**
     * Whether the phone has the sensor. Always false on the desktop.
     */
    public static boolean isAvailable(Sensor sensor) {
        return isAvailable0(sensor.ordinal()) != 0;
    }

    /**
     * Starts a sensor, or changes the rate and the listener of a running one.
     * <p>
     * Some phones compute one sensor from another one, which can limit the rate of the other sensor. For example, the
     * linear acceleration limits the accelerometer of a Galaxy S20 to 100 Hz, unless the linear acceleration is
     * registered first. Sensors that are started together are therefore registered with the linear acceleration first.
     *
     * @param rateHz   [Hz] the wanted rate. The OS picks the nearest rate that it supports.
     *                 <ul>
     *                 <li>iOS: the accelerometer, linear acceleration, gyroscope, and orientation come from the same
     *                 update, so all four use the highest rate requested for any of them</li>
     *                 <li>Android 12 and later: at most 200 Hz without the HIGH_SAMPLING_RATE_SENSORS permission. The
     *                 module does not declare it, so an app that needs more has to add it to the manifest</li>
     *                 </ul>
     * @param listener called on a thread of the module, which is the same for all sensors
     * @return false if the sensor is not available. Nothing is started in this case
     * @throws IllegalStateException if sensors are pulled with read. After the last stop this is still the case until
     *                               the queue is closed, see read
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
     * Starts a sensor whose samples the app pulls with read, or changes the rate of a running one. The rates and the
     * availability are the same as with a listener.
     *
     * @return false if the sensor is not available. Nothing is started in this case
     * @throws IllegalStateException if sensors are running with listeners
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
     * Waits for samples of the pulled sensors and reads as many as fit into the batch. Returns 0 immediately if no
     * sensor is pulled.
     * <p>
     * All reads have to come from the same thread while sensors are running, because on Android the queue belongs to
     * the looper of the reading thread. Other threads can start and stop sensors or change the rate, which takes effect
     * during a read.
     * <p>
     * The queue closes after the last sensor was stopped. If the reading thread calls stop, the queue closes
     * immediately. Otherwise, it closes during the read that is currently waiting, or during the next read of the same
     * thread. After that, sensors can be started again and read from another thread.
     *
     * @param timeout rounded up to milliseconds
     * @return the number of samples in the batch. 0 if there were none before the timeout, or if a start or stop ended
     * the wait. The batch may include samples of a sensor that was stopped since the last read
     * @throws IllegalStateException if sensors are running with listeners, or if the queue is still open on another
     *                               thread that read before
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
                return 0; // the last stop woke the listener thread, which closes the queue when it ends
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
     * Stops a sensor that was started with or without a listener. Does nothing if the sensor is not running. Samples
     * that have already been read from the OS may still reach the listener after this returns.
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

    // Called with LOCK on the reading thread, which owns the queue on Android
    private static void closeReader() {
        if (reader != null) {
            close0();
            reader = null;
        }
    }

    /**
     * Whether the app may read the pressure sensor. Can be called from any thread.
     * <ul>
     * <li>iOS: needs the Motion and Fitness permission, which is BLOCKED once the user denied it</li>
     * <li>Android: needs no permission, so this is always GRANTED if the phone has the sensor</li>
     * </ul>
     * Without a pressure sensor this is always DENIED.
     */
    public static PermissionStatus checkPermission() {
        return MOTION.check();
    }

    /**
     * Asks the user for the permission that the pressure sensor needs. This is Motion and Fitness on iOS. Android does
     * not need a permission.
     *
     * @return GRANTED, or the result of checkPermission() after the user answered. The future is already completed if
     *         the user is not asked. Otherwise it completes on the platform thread, see MobilePlatform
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

    // Copied on write, so the listener thread can read it without the lock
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

    // The natives have one queue, so the sensors either call listeners or are pulled by the reads of the app
    private static final Object LOCK = new Object();
    private static final int BATCH_RECORDS = 64;
    private static final int AWAIT_MILLIS = 1000;
    private static final MobilePermission MOTION = MobilePermission.of(() -> motionPermission0(), request -> requestPressure0(request));
    private static volatile SampleListener[] listeners = new SampleListener[Sensor.values().length];
    private static final boolean[] pulled = new boolean[Sensor.values().length];
    private static Thread thread; // calls the listeners, null once it closed the queue
    private static Thread reader; // reads the pulled sensors, null once the queue is closed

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

    // iOS: the earlier answer, or -1 if the user is asked and mobile_platform_permission_result follows. The other
    // platforms ask nothing and allow it if the sensor exists
    private static int requestPressure0(long request) {
        return motionPermission0() == PermissionStatus.GRANTED.ordinal() ? 1 : 0;
    }

    // iOS: the ordinal of PermissionStatus without asking, from any thread. The other platforms need no permission, so
    // it is GRANTED if the sensor exists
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

// The JDK keeps the address of a direct buffer private. MemorySegment has it, but reading the field directly needs no
// segment for the buffer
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
