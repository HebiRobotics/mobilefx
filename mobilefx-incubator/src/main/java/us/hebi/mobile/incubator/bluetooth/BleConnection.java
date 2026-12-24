package us.hebi.mobile.incubator.bluetooth;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.CTypeConversion.CCharPointerHolder;
import org.graalvm.word.WordFactory;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;
import us.hebi.mobile.platform.internal.Listeners;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;
import java.util.function.LongConsumer;

/**
 * A connection to a Bluetooth LE device, opened by MobileBluetooth.connect. It discovers the services of the device,
 * reads and writes the characteristics, and receives notifications. The phone always has the role of the central.
 * <p>
 * The app needs to call discoverServices before any other request. Requests select a characteristic by the UUID of the
 * service and the UUID of the characteristic. If a device has several with the same UUID, the first one is used.
 * Android runs one operation at a time, so a request waits for the ones before it. iOS queues the requests itself.
 * <p>
 * The futures complete on a thread of the system (iOS: the queue of the central, Android: the Bluetooth thread), so
 * code that depends on them must not block. thenAcceptAsync(..., Platform::runLater) moves such code to the JavaFX
 * thread. The futures fail with a MobileServiceException:
 * <ul>
 * <li>FAILED if the device refused the request, or if the connection ended or was closed</li>
 * <li>DISABLED if the connection ended because Bluetooth was switched off</li>
 * <li>NOT_PERMITTED if the connection ended because iOS revoked the permission</li>
 * </ul>
 * If the device does not answer a request, the requests behind it are blocked until the connection ends. Then all of
 * them fail:
 * <ul>
 * <li>Android: after 10 seconds without an answer, with the reason FAILED and a message such as "disconnected, the
 * device did not answer the read of ...". A new connection first asks the device for a larger MTU, and the requests
 * wait for this answer as well. If the device does not answer within 30 seconds, the connection ends.</li>
 * <li>iOS: the system ends the connection after about 30 seconds</li>
 * </ul>
 * Apps that need a shorter limit can use orTimeout and close().
 * <p>
 * A device may send hundreds of notifications per second, so the app polls them instead of getting a call for each one.
 * subscribe turns the notifications on. They wait in a native ring buffer until readNotifications moves them into the
 * buffer of the app, typically on a separate thread or from a timer. Every connection has a separate ring buffer.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class BleConnection implements AutoCloseable {

    public interface DisconnectListener {

        /**
         * Called once if the device or the system ended the connection, but never after close(). The reason is DISABLED
         * if Bluetooth was switched off, NOT_PERMITTED if iOS revoked the permission, and FAILED otherwise.
         */
        void onDisconnected(MobileServiceException reason);

    }

    /**
     * @return the device id that was passed to MobileBluetooth.connect
     */
    public String getDeviceId() {
        return deviceId;
    }

    /**
     * @return false once the connection has ended or close() was called
     */
    public boolean isOpen() {
        synchronized (lock) {
            return state == OPEN;
        }
    }

    /**
     * Finds the services and characteristics of the device. All other requests need them, so this has to be called
     * first. Calling it again returns the current services of the device.
     */
    public CompletableFuture<List<BleService>> discoverServices() {
        return sendRequest(BleService::parseServices, request -> discover0(id, request));
    }

    /**
     * @return the value of the characteristic, as answered by the device. On iOS the next value of a subscribed
     * characteristic also completes a read, no matter if it was read or notified. That value also goes into the
     * notification packets.
     */
    public CompletableFuture<byte[]> read(UUID service, UUID characteristic) {
        String serviceUuid = service.toString();
        String characteristicUuid = characteristic.toString();
        return sendRequest(value -> value, request -> read0(id, request, serviceUuid, characteristicUuid));
    }

    /**
     * Writes a value. The array is copied during the call. A write with response completes when the device has
     * confirmed it. A write without response completes when the system has accepted it, which can take a while if the
     * buffer of the system is full. A sender that waits for each future can therefore not overrun the buffer.
     *
     * @param value at most getMaxWriteLength(type) bytes
     */
    public CompletableFuture<Void> write(UUID service, UUID characteristic, byte[] value, WriteType type) {
        String serviceUuid = service.toString();
        String characteristicUuid = characteristic.toString();
        int max = getMaxWriteLength(type);
        boolean withResponse = type == WriteType.WITH_RESPONSE;
        if (value.length > max && max > 0) { // 0 once the connection ended, which fails the request
            throw new IllegalArgumentException(value.length + " bytes, at most " + max + " go in one write "
                    + (withResponse ? "with" : "without") + " response");
        }
        return sendRequest(none -> null, request -> write0(id, request, serviceUuid, characteristicUuid, value, withResponse));
    }

    /**
     * @return the maximum number of bytes for a single write, or 0 if the connection is not open. With response this is
     * 512. Without response it depends on the MTU, and it is 20 until the phone and the device have agreed on a larger
     * one. Android asks for the largest MTU when it connects, and iOS negotiates the MTU itself. On iOS this call and
     * every write wait for the queue of the central.
     */
    public int getMaxWriteLength(WriteType type) {
        Objects.requireNonNull(type, "type");
        return isOpen() ? maxWriteLength0(id, type == WriteType.WITH_RESPONSE ? 1 : 0) : 0;
    }

    /**
     * Turns on the notifications of a characteristic, or the indications if it has no notifications. The app gets them
     * from readNotifications, where each packet has the given id. Several characteristics may use the same id.
     *
     * @param packetId 0 to 65535, marks the packets of this characteristic
     */
    public CompletableFuture<Void> subscribe(UUID service, UUID characteristic, int packetId) {
        String serviceUuid = service.toString();
        String characteristicUuid = characteristic.toString();
        if (packetId < 0 || packetId > 0xFFFF) {
            throw new IllegalArgumentException("packet id " + packetId + ", 0 to 65535");
        }
        return sendRequest(none -> null,
                request -> subscribe0(id, request, serviceUuid, characteristicUuid, packetId, true));
    }

    /**
     * Turns off the notifications of a characteristic. Packets that arrived earlier can still be read.
     */
    public CompletableFuture<Void> unsubscribe(UUID service, UUID characteristic) {
        String serviceUuid = service.toString();
        String characteristicUuid = characteristic.toString();
        return sendRequest(none -> null, request -> subscribe0(id, request, serviceUuid, characteristicUuid, 0, false));
    }

    /**
     * Moves the waiting notifications into the buffer, as many whole packets as fit. If there are none, this waits for
     * the first ones up to the timeout. Only one thread may call this at a time.
     * <p>
     * The buffer has to be direct or array-backed, and in little endian order. The position moves behind the packets.
     * Each packet consists of:
     * <ol>
     * <li>[ns] the time on the clock of MobilePlatform.clockNanos(), as a long</li>
     * <li>the id that was passed to subscribe, as an unsigned short</li>
     * <li>the length of the value, as an unsigned short</li>
     * <li>the value</li>
     * </ol>
     * The time is when the process of the app received the packet, not when the device sent it. The packets of one
     * connection event are within a few milliseconds.
     * <p>
     * After a disconnect the remaining packets can still be read, and the call does not wait anymore. After close()
     * there are no packets.
     *
     * @param into         needs room for at least MAX_PACKET bytes, so the longest value fits
     * @param timeout      0 only reads the packets that are already there
     * @return the number of packets, 0 when none came before the timeout
     */
    public int readNotifications(ByteBuffer into, long timeout, TimeUnit unit) {
        if (timeout < 0) {
            throw new IllegalArgumentException("timeout " + timeout + " " + unit);
        }
        long timeoutNanos = unit.toNanos(timeout);
        if (into.isReadOnly()) {
            throw new ReadOnlyBufferException();
        }
        if (into.order() != ByteOrder.LITTLE_ENDIAN || !into.isDirect() && !into.hasArray()) {
            throw new IllegalArgumentException("a direct buffer or one with an array, in little endian order");
        }
        if (into.remaining() < MAX_PACKET) {
            throw new IllegalArgumentException("room for " + into.remaining() + " bytes, a packet takes up to "
                    + MAX_PACKET);
        }
        long start = System.nanoTime();
        while (true) {
            int packets = readPackets(into);
            long left = timeoutNanos - (System.nanoTime() - start);
            if (packets > 0 || left <= 0 || !isOpen()) {
                return packets;
            }
            LockSupport.parkNanos(Math.min(left, POLL_NANOS));
        }
    }

    /**
     * @return the number of notifications that were dropped because the ring buffer was full. This happens if
     * readNotifications is not called often enough.
     */
    public long getDroppedNotifications() {
        return ringDropped0(id);
    }

    /**
     * @param listener called once when the device or the system ends the connection, or immediately if it has already
     *                 ended. Never called after close()
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the thread of the system
     */
    public void addDisconnectListener(DisconnectListener listener, Executor executor) {
        Objects.requireNonNull(listener, "listener");
        Objects.requireNonNull(executor, "executor");
        MobileServiceException reason;
        synchronized (lock) {
            if (state == CLOSED) {
                return;
            }
            if (state != DISCONNECTED) {
                listeners.add(listener, executor);
                return;
            }
            reason = ended;
        }
        executor.execute(() -> listener.onDisconnected(reason));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public void removeDisconnectListener(DisconnectListener listener) {
        listeners.remove(listener);
    }

    /**
     * Disconnects and frees what the system holds for the connection. Waiting requests fail, and the disconnect
     * listeners are not called. After this call getDroppedNotifications() returns 0. Closing a connection twice does
     * nothing.
     * <p>
     * A connection that was ended by the device or the system keeps the ring buffer of 64 KiB until this call, because
     * the app may still read the packets. Apps should therefore close the old connection before they connect again.
     */
    @Override
    public void close() {
        close(new MobileServiceException(Reason.FAILED, "the connection was closed"), false);
    }

    @Override
    public String toString() {
        return "BleConnection{deviceId=" + deviceId + ", open=" + isOpen() + "}";
    }

    // the part of MobileBluetooth.connect that only runs on a phone
    static CompletableFuture<BleConnection> open(String deviceId, Duration timeout) {
        BleConnection connection;
        synchronized (connections) {
            for (BleConnection open : connections.values()) {
                if (open.deviceId.equals(deviceId)) {
                    throw new IllegalStateException("a connection to " + deviceId + " is open");
                }
            }
            connection = new BleConnection(++lastId, deviceId);
            connections.put(connection.id, connection);
        }
        // closes the connection if the app cancels the future, also if the device connects after that
        connection.opened.whenComplete((opened, failure) -> {
            if (failure != null) {
                connection.close();
            }
        });
        ringOpen0(connection.id, RING_BYTES);
        connect0(connection.id, deviceId);
        // after connect0, so a short timeout closes what the natives opened
        CompletableFuture.delayedExecutor(timeout.toNanos(), TimeUnit.NANOSECONDS).execute(() -> connection.closeIfConnecting(timeout));
        return connection.opened;
    }

    // Ends a connect that is still under way
    void closeIfConnecting(Duration timeout) {
        String within = timeout.getNano() == 0 ? timeout.getSeconds() + " s"
                : timeout.toMillis() + (timeout.getNano() % 1_000_000 == 0 ? 0 : 1) + " ms";
        close(new TimeoutException("not connected within " + within), true);
    }

    // The connection for an upcall, null once it is closed or has ended
    static BleConnection find(int id) {
        return connections.get(id);
    }

    static void deliverConnection(int connection, int code, String reason) {
        BleConnection open = find(connection);
        if (open != null) {
            open.onConnection(code, reason);
        }
    }

    static void deliverResult(int connection, long request, int code, byte[] value, String reason) {
        BleConnection open = find(connection);
        if (open == null) {
            return;
        }
        Request<?> answered;
        synchronized (open.lock) {
            answered = open.requests.remove(request);
        }
        if (answered == null) {
            return;
        }
        if (code == DONE) {
            answered.complete(value);
        } else {
            answered.future.completeExceptionally(createException(code, reason));
        }
    }

    // The requests waiting for an answer, for the tests
    List<Long> getWaitingRequests() {
        synchronized (lock) {
            return new ArrayList<>(requests.keySet());
        }
    }

    int getId() {
        return id;
    }

    private BleConnection(int id, String deviceId) {
        this.id = id;
        this.deviceId = deviceId;
    }

    // With the reason from the native code, or a generic text if there is none
    private static MobileServiceException createException(int code, String reason) {
        return MobileBluetooth.createException(code, reason != null ? reason : "the system failed");
    }

    // Closes the connection before the waiting requests fail, so a handler that connects again finds the device free.
    // If connecting is true, this only closes a connection that is still connecting
    private void close(Throwable failure, boolean connecting) {
        List<Request<?>> failed;
        boolean connected;
        synchronized (lock) {
            if (state == CLOSED || connecting && state != CONNECTING) {
                return;
            }
            connected = state != DISCONNECTED;
            state = CLOSED;
            failed = new ArrayList<>(requests.values());
            requests.clear();
        }
        connections.remove(id);
        if (connected) {
            disconnect0(id);
        }
        ringClose0(id);
        opened.completeExceptionally(failure);
        failed.forEach(request -> request.future.completeExceptionally(failure));
    }

    // Moves the packets that fit into the buffer and advances the position
    private int readPackets(ByteBuffer into) {
        if (!MobilePlatform.isMobile()) {
            return 0;
        }
        int packets;
        int room = into.remaining();
        if (into.isDirect()) {
            packets = ringRead0(id, WordFactory.pointer(address0(into) + into.position()), room);
        } else {
            try (PinnedObject pinned = PinnedObject.create(into.array())) {
                packets = ringRead0(id, pinned.addressOfArrayElement(into.arrayOffset() + into.position()), room);
            }
        }
        int position = into.position();
        for (int i = 0; i < packets; i++) {
            position += HEADER + (into.getShort(position + 10) & 0xFFFF);
        }
        into.position(position);
        return packets;
    }

    private void onConnection(int code, String reason) {
        if (code == DONE) {
            synchronized (lock) {
                if (state != CONNECTING) {
                    return;
                }
                state = OPEN;
            }
            if (!opened.complete(this)) {
                close(); // canceled or timed out just now
            }
            return;
        }
        MobileServiceException failure = createException(code, reason);
        boolean wasOpen;
        List<Request<?>> failed;
        synchronized (lock) {
            if (state == CLOSED || state == DISCONNECTED) {
                return;
            }
            wasOpen = state == OPEN;
            state = wasOpen ? DISCONNECTED : CLOSED;
            ended = failure;
            failed = new ArrayList<>(requests.values());
            requests.clear();
        }
        connections.remove(id);
        if (!wasOpen) {
            ringClose0(id); // never handed out
        }
        failed.forEach(request -> request.future.completeExceptionally(failure));
        if (wasOpen) {
            listeners.deliver(listener -> listener.onDisconnected(failure));
        } else {
            opened.completeExceptionally(failure);
        }
    }

    // Registers the request and then calls start outside of the lock, which passes the request number to the native
    // code
    private <T> CompletableFuture<T> sendRequest(Function<byte[], T> result, LongConsumer start) {
        Request<T> request = new Request<>(result);
        long number = 0;
        MobileServiceException failure = null;
        synchronized (lock) {
            if (state == OPEN) {
                number = ++lastRequest;
                requests.put(number, request);
            } else {
                failure = ended != null ? ended : new MobileServiceException(Reason.FAILED, "the connection was closed");
            }
        }
        if (failure != null) {
            request.future.completeExceptionally(failure);
        } else {
            start.accept(number);
        }
        return request.future;
    }

    private static final class Request<T> {

        Request(Function<byte[], T> result) {
            this.result = result;
        }

        void complete(byte[] value) {
            future.complete(result.apply(value));
        }

        final CompletableFuture<T> future = new CompletableFuture<>();
        final Function<byte[], T> result;

    }

    // Upcalls on a thread of the system, which the natives attach to the image

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onConnection(IsolateThread thread, int connection, int code, CCharPointer reason) {
        deliverConnection(connection, code, reason.isNull() ? null : CTypeConversion.toJavaString(reason));
    }

    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onResult(IsolateThread thread, int connection, long request, int code, CCharPointer bytes, int length,
                         CCharPointer reason) {
        deliverResult(connection, request, code, copyBytes(bytes, length), reason.isNull() ? null : CTypeConversion.toJavaString(reason));
    }

    private static byte[] copyBytes(CCharPointer bytes, int length) {
        byte[] copy = new byte[length];
        for (int i = 0; i < length; i++) {
            copy[i] = bytes.read(i);
        }
        return copy;
    }

    /** The maximum size of a packet from readNotifications: a header of 12 bytes and a value of 512 bytes */
    public static final int MAX_PACKET = 524;

    // The code for a success in the native code. All other values are failure codes of MobileBluetooth
    static final int DONE = -1;

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int RING_BYTES = 64 * 1024;
    private static final int HEADER = 12;
    private static final long POLL_NANOS = 1_000_000;

    // state
    private static final int CONNECTING = 0, OPEN = 1, DISCONNECTED = 2, CLOSED = 3;

    private static final Map<Integer, BleConnection> connections = new ConcurrentHashMap<>(); // open or connecting
    static int lastId; // of the newest connection, guarded by connections

    private final int id;
    private final String deviceId;
    private final CompletableFuture<BleConnection> opened = new CompletableFuture<>();
    private final Listeners<DisconnectListener> listeners = new Listeners<>();
    private final Object lock = new Object();
    private final Map<Long, Request<?>> requests = new LinkedHashMap<>(); // waiting for an answer, guarded by lock
    private long lastRequest; // guarded by lock
    private int state = CONNECTING; // guarded by lock
    private MobileServiceException ended; // why the connection ended or failed, guarded by lock

    // ================== NATIVE SECTION ==================

    private static void connect0(int connection, String deviceId) {
        MobileNatives.requireLinked();
    }

    private static void disconnect0(int connection) {
        MobileNatives.requireLinked();
    }

    private static void discover0(int connection, long request) {
        MobileNatives.requireLinked();
    }

    private static void read0(int connection, long request, String service, String characteristic) {
        MobileNatives.requireLinked();
    }

    private static void write0(int connection, long request, String service, String characteristic, byte[] value,
                               boolean withResponse) {
        MobileNatives.requireLinked();
    }

    // packetId is 0 when on is false
    private static void subscribe0(int connection, long request, String service, String characteristic,
                                   int packetId, boolean on) {
        MobileNatives.requireLinked();
    }

    private static int maxWriteLength0(int connection, int withResponse) {
        MobileNatives.requireLinked();
        return withResponse != 0 ? 512 : 20;
    }

    // see META-INF/mobile/native/common/mobile_bluetooth_ring.h
    private static void ringOpen0(int connection, int capacity) {
        MobileNatives.requireLinked();
    }

    // Returns the number of packets that were moved into dst
    private static int ringRead0(int connection, CCharPointer dst, int room) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static long ringDropped0(int connection) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void ringClose0(int connection) {
        MobileNatives.requireLinked();
    }

    // The memory of a direct buffer, freed with the buffer
    private static long address0(ByteBuffer direct) {
        MobileNatives.requireLinked();
        return 0;
    }

}

// see META-INF/mobile/native/android/mobile_bluetooth.c and ios/mobile_bluetooth.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(BleConnection.class)
final class BleConnectionSubstitutions {

    @Substitute
    private static void connect0(int connection, String deviceId) {
        try (CCharPointerHolder chars = CTypeConversion.toCString(deviceId)) {
            BleConnectionUpcalls.connect(connection, chars.get());
        }
    }

    @Substitute
    @CFunction("mobile_bluetooth_disconnect")
    private static native void disconnect0(int connection);

    @Substitute
    @CFunction("mobile_bluetooth_discover")
    private static native void discover0(int connection, long request);

    @Substitute
    private static void read0(int connection, long request, String service, String characteristic) {
        try (CCharPointerHolder serviceChars = CTypeConversion.toCString(service);
             CCharPointerHolder characteristicChars = CTypeConversion.toCString(characteristic)) {
            BleConnectionUpcalls.read(connection, request, serviceChars.get(), characteristicChars.get());
        }
    }

    @Substitute
    private static void write0(int connection, long request, String service, String characteristic, byte[] value,
                               boolean withResponse) {
        try (CCharPointerHolder serviceChars = CTypeConversion.toCString(service);
             CCharPointerHolder characteristicChars = CTypeConversion.toCString(characteristic);
             PinnedObject pinned = PinnedObject.create(value)) {
            BleConnectionUpcalls.write(connection, request, serviceChars.get(), characteristicChars.get(),
                    pinned.addressOfArrayElement(0), value.length, withResponse ? 1 : 0);
        }
    }

    @Substitute
    private static void subscribe0(int connection, long request, String service, String characteristic,
                                   int packetId, boolean on) {
        try (CCharPointerHolder serviceChars = CTypeConversion.toCString(service);
             CCharPointerHolder characteristicChars = CTypeConversion.toCString(characteristic)) {
            BleConnectionUpcalls.subscribe(connection, request, serviceChars.get(), characteristicChars.get(),
                    packetId, on ? 1 : 0);
        }
    }

    @Substitute
    @CFunction("mobile_bluetooth_max_write_length")
    private static native int maxWriteLength0(int connection, int withResponse);

    @Substitute
    @CFunction("mobile_bluetooth_ring_open")
    private static native void ringOpen0(int connection, int capacity);

    @Substitute
    @CFunction("mobile_bluetooth_ring_read")
    private static native int ringRead0(int connection, CCharPointer dst, int room);

    @Substitute
    @CFunction("mobile_bluetooth_ring_dropped")
    private static native long ringDropped0(int connection);

    @Substitute
    @CFunction("mobile_bluetooth_ring_close")
    private static native void ringClose0(int connection);

    @Substitute
    private static long address0(ByteBuffer direct) {
        return ((Target_java_nio_Buffer_Bluetooth) (Object) direct).address;
    }

}

// The JDK keeps the address of a direct buffer private, same as in MobileAudio
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(Buffer.class)
final class Target_java_nio_Buffer_Bluetooth {

    @Alias
    long address;

}
