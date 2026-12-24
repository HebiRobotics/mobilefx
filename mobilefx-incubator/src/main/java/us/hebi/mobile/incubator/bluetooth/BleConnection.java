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
 * A connection to a device as its central, opened by MobileBluetooth.connect: the device's
 * services, reads, writes, and notifications. Android runs one operation at a time, so a request
 * waits for the ones before it. iOS queues them itself. A characteristic is the first of its UUID
 * in the first service of its UUID, after discoverServices found them.
 * <p>
 * The futures complete on the system's thread (iOS: central's queue, Android: Bluetooth thread),
 * so code that depends on them must not block that thread. thenAcceptAsync(...,
 * Platform::runLater) moves such code to the JavaFX thread. The futures fail with a
 * MobileServiceException of reason FAILED when the device refused, or the connection ended or was
 * closed. A request the device does not answer stalls the ones behind it until the connection ends,
 * which fails them all. On Android that happens after 10 seconds without an answer, with reason
 * FAILED and a message such as "disconnected, the device did not answer the read of ...". On iOS
 * the system ends the connection after about 30 seconds. An app that wants a shorter wait uses
 * orTimeout and close().
 * <p>
 * Notifications are polled, since a device may send hundreds a second. subscribe turns them on, and
 * readNotifications drains them into the app's buffer, from a thread of its own or a timer. The
 * notifications wait in a native ring per connection and never enter the app's threads one by one.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class BleConnection implements AutoCloseable {

    public interface DisconnectListener {

        /**
         * Called once when the device or the system ended the connection, never after close().
         * DISABLED when Bluetooth was switched off, NOT_PERMITTED when iOS revoked the permission,
         * otherwise FAILED
         */
        void onDisconnected(MobileServiceException reason);

    }

    /**
     * @return the id that MobileBluetooth.connect got
     */
    public String getDeviceId() {
        return deviceId;
    }

    /**
     * @return false once the device disconnected or close() was called
     */
    public boolean isOpen() {
        synchronized (lock) {
            return state == OPEN;
        }
    }

    /**
     * Finds the device's services and their characteristics, which the other requests need first.
     * Discovering again returns what the device has now
     */
    public CompletableFuture<List<BleService>> discoverServices() {
        return sendRequest(BleService::parseServices, request -> discover0(id, request));
    }

    /**
     * @return the characteristic's value as answered by the device. On iOS a read of a subscribed
     * characteristic is answered by its next value, read or notified, which also goes to the packets
     */
    public CompletableFuture<byte[]> read(UUID service, UUID characteristic) {
        String serviceUuid = service.toString();
        String characteristicUuid = characteristic.toString();
        return sendRequest(value -> value, request -> read0(id, request, serviceUuid, characteristicUuid));
    }

    /**
     * Writes the value, which is copied inside the call. A write with response completes when the
     * device confirmed it. A write without response completes when the system accepted it, which
     * waits while the system's buffer is full. So a sender that waits for each future cannot overrun it.
     *
     * @param value up to getMaxWriteLength(type) bytes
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
     * @return the most bytes one write accepts: 512 with response, and without response what the
     * MTU allows, 20 bytes before the phone and the device agreed on a larger one. Android asks for
     * the largest MTU when it connects, and iOS does so on its own. 0 once closed. On iOS it waits
     * for the central's queue, as each write does
     */
    public int getMaxWriteLength(WriteType type) {
        Objects.requireNonNull(type, "type");
        return isOpen() ? maxWriteLength0(id, type == WriteType.WITH_RESPONSE ? 1 : 0) : 0;
    }

    /**
     * Turns on the characteristic's notifications, or its indications when it has no
     * notifications. They wait for readNotifications, marked with the caller's id. Two
     * characteristics may use the same id.
     *
     * @param packetId 0 to 65535, marks the characteristic's packets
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
     * Turns the characteristic's notifications off. Packets that came before can still be read
     */
    public CompletableFuture<Void> unsubscribe(UUID service, UUID characteristic) {
        String serviceUuid = service.toString();
        String characteristicUuid = characteristic.toString();
        return sendRequest(none -> null, request -> subscribe0(id, request, serviceUuid, characteristicUuid, 0, false));
    }

    /**
     * Waits up to the timeout for notifications and moves the whole packets that fit into the
     * buffer, from one thread of the app at a time. The buffer is a direct one or one with an
     * array, in little endian order like Bluetooth's own numbers, and its position moves past the
     * packets. Each packet has its time, the id passed to subscribe, and the value's length (a long
     * and two unsigned shorts), then the value. The time [ns] on MobilePlatform.clockNanos() is when
     * the app's process received the packet, not when the device sent it, and the packets of one
     * connection event are within a few milliseconds. Packets that came before the device
     * disconnected can still be read, at once and without waiting. None can be read after close().
     *
     * @param into         with room for at least MAX_PACKET bytes, so the longest value fits
     * @param timeout      0 reads what is there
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
     * @return the notifications that did not fit into the waiting packets, since reads came too seldom
     */
    public long getDroppedNotifications() {
        return ringDropped0(id);
    }

    /**
     * @param listener called once when the device or the system ends the connection, or at once when
     *                 it already ended. Never after close()
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for
     *                 the system's thread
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

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public void removeDisconnectListener(DisconnectListener listener) {
        listeners.remove(listener);
    }

    /**
     * Disconnects and frees what the system holds for the connection. Does nothing the second
     * time. Waiting requests fail, and the disconnect listeners are not called. A disconnected
     * connection keeps its ring of 64 KiB for the packets until this call, so an app that connects
     * again should close the old one first. getDroppedNotifications() is 0 afterwards
     */
    @Override
    public void close() {
        close(new MobileServiceException(Reason.FAILED, "the connection was closed"), false);
    }

    @Override
    public String toString() {
        return "BleConnection{deviceId=" + deviceId + ", open=" + isOpen() + "}";
    }

    // MobileBluetooth.connect's on a phone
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
        // a cancel. A late connect is closed again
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

    // The connections that the natives may report on, see the upcalls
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

    // Closes first and then fails the waiting requests, so a handler that connects again finds the device free. With
    // connecting, only a connection that is still connecting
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

    // The packets that fit at the buffer's position, which moves past them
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
                close(); // cancelled or timed out just now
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

    // Upcalls on the OS's thread, which the natives attach to the image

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

    /** The most bytes that readNotifications puts in for one packet, a header of 12 and 512 for the value */
    public static final int MAX_PACKET = 524;

    // The natives' code of a success, otherwise one of MobileBluetooth's failure codes
    static final int DONE = -1;

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int RING_BYTES = 64 * 1024;
    private static final int HEADER = 12;
    private static final long POLL_NANOS = 1_000_000;

    // state
    private static final int CONNECTING = 0, OPEN = 1, DISCONNECTED = 2, CLOSED = 3;

    private static final Map<Integer, BleConnection> connections = new ConcurrentHashMap<>(); // open or connecting
    static int lastId; // the newest connection's, with connections

    private final int id;
    private final String deviceId;
    private final CompletableFuture<BleConnection> opened = new CompletableFuture<>();
    private final Listeners<DisconnectListener> listeners = new Listeners<>();
    private final Object lock = new Object();
    private final Map<Long, Request<?>> requests = new LinkedHashMap<>(); // waiting for the natives, with lock
    private long lastRequest; // with lock
    private int state = CONNECTING; // with lock
    private MobileServiceException ended; // why the natives ended it, with lock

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

    // Off with packetId 0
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

    // The packets moved into dst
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

// The JDK keeps a direct buffer's address private, as in MobileAudio
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(Buffer.class)
final class Target_java_nio_Buffer_Bluetooth {

    @Alias
    long address;

}
