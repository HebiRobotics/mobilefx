package us.hebi.mobile.incubator.bluetooth;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.incubator.bluetooth.BleConnection.DisconnectListener;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class BleConnectionTest {

    @Test
    public void servicesFromTheNatives() {
        List<BleService> services = BleService.services(("180D:2A37/24,2A38/1;" + CUSTOM + ":" + DATA + "/22,nonsense/3,"
                + "2A00/x;nonsense:2A37/1;1800:").getBytes(StandardCharsets.UTF_8));
        assertEquals(List.of(
                new BleService(HEART_RATE, List.of(new BleCharacteristic(uuid("2a37"), 24), new BleCharacteristic(uuid("2a38"), 1))),
                new BleService(CUSTOM, List.of(new BleCharacteristic(DATA, 22))),
                new BleService(uuid("1800"), List.of())), services);
        assertEquals(List.of(), BleService.services(new byte[0]));

        BleCharacteristic measurement = services.get(0).getCharacteristics().get(0);
        assertTrue(measurement.canNotify());
        assertTrue(measurement.canIndicate());
        assertFalse(measurement.canRead());
        BleCharacteristic data = services.get(1).getCharacteristics().get(0);
        assertTrue(data.canWrite());
        assertTrue(data.canWriteWithoutResponse());
        assertTrue(data.canIndicate());
        assertFalse(data.canNotify());
        assertEquals("BleCharacteristic{uuid=" + DATA + ", write, writeWithoutResponse, indicate}", data.toString());
        assertEquals(new BleCharacteristic(DATA, 22), new BleCharacteristic(DATA, 22 | 64));
        assertThrows(UnsupportedOperationException.class, () -> services.get(0).getCharacteristics().clear());
        assertThrows(UnsupportedOperationException.class, () -> services.clear());
    }

    @Test
    public void desktopCannotConnect() {
        CompletionException failure = assertThrows(CompletionException.class, () -> MobileBluetooth.connect("id").join());
        assertEquals(Reason.UNAVAILABLE, ((MobileServiceException) failure.getCause()).getReason());
    }

    @Test
    public void aConnectTimeoutIsPositive() {
        assertThrows(IllegalArgumentException.class, () -> MobileBluetooth.connect("id", Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> MobileBluetooth.connect("id", Duration.ofSeconds(-1)));
        assertThrows(IllegalArgumentException.class, () -> MobileBluetooth.connect("id", Duration.ofSeconds(Long.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class, () -> MobileBluetooth.connect("id", ChronoUnit.FOREVER.getDuration()));
    }

    @Test
    public void requestsCompleteFromTheirAnswers() {
        BleConnection connection = connect("a");
        try {
            assertTrue(connection.isOpen());
            assertEquals("a", connection.getDeviceId());
            assertEquals(20, connection.getMaxWriteLength(WriteType.WITHOUT_RESPONSE));
            assertEquals(512, connection.getMaxWriteLength(WriteType.WITH_RESPONSE));
            assertThrows(IllegalArgumentException.class, () -> connection.write(CUSTOM, DATA, new byte[21], WriteType.WITHOUT_RESPONSE));

            CompletableFuture<List<BleService>> services = connection.discoverServices();
            CompletableFuture<byte[]> read = connection.read(CUSTOM, DATA);
            CompletableFuture<Void> write = connection.write(CUSTOM, DATA, new byte[20], WriteType.WITHOUT_RESPONSE);
            List<Long> waiting = connection.waiting();
            assertEquals(3, waiting.size());
            answer(connection, waiting.get(1), new byte[]{7});
            BleConnection.answered(connection.getId(), waiting.get(2), MobileBluetooth.FAILURE_FAILED, null, "GATT status 3");
            answer(connection, waiting.get(0), (CUSTOM + ":" + DATA + "/2").getBytes(StandardCharsets.UTF_8));
            assertEquals(List.of(new BleService(CUSTOM, List.of(new BleCharacteristic(DATA, 2)))), services.join());
            assertArrayEquals(new byte[]{7}, read.join());
            assertEquals(Reason.FAILED, reason(write));
            assertEquals("GATT status 3", cause(write).getMessage());

            CompletableFuture<byte[]> unexplained = connection.read(CUSTOM, DATA);
            BleConnection.answered(connection.getId(), connection.waiting().get(0), MobileBluetooth.FAILURE_FAILED, null,
                    null);
            assertEquals("the system failed", cause(unexplained).getMessage());

            // answered twice or for nothing
            answer(connection, waiting.get(1), new byte[]{8});
            answer(connection, 999, new byte[0]);
            assertEquals(List.of(), connection.waiting());
        } finally {
            connection.close();
        }
    }

    @Test
    public void subscribeTakesTheCallersPacketId() {
        BleConnection connection = connect("a");
        try {
            CompletableFuture<Void> subscribed = connection.subscribe(CUSTOM, DATA, 0xFFFF);
            answer(connection, connection.waiting().get(0), new byte[0]);
            assertNull(subscribed.join());
            assertThrows(IllegalArgumentException.class, () -> connection.subscribe(CUSTOM, DATA, -1));
            assertThrows(IllegalArgumentException.class, () -> connection.subscribe(CUSTOM, DATA, 0x10000));
            CompletableFuture<Void> off = connection.unsubscribe(CUSTOM, DATA);
            answer(connection, connection.waiting().get(0), new byte[0]);
            assertNull(off.join());

            ByteBuffer packets = ByteBuffer.allocate(BleConnection.MAX_PACKET).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(0, connection.readNotifications(packets, 0));
            assertEquals(0, connection.getDroppedNotifications());
            assertThrows(IllegalArgumentException.class, () -> connection.readNotifications(
                    ByteBuffer.allocate(BleConnection.MAX_PACKET - 1).order(ByteOrder.LITTLE_ENDIAN), 0));
            assertThrows(IllegalArgumentException.class,
                    () -> connection.readNotifications(ByteBuffer.allocate(BleConnection.MAX_PACKET), 0));
            assertThrows(IllegalArgumentException.class, () -> connection.readNotifications(packets, -1));
        } finally {
            connection.close();
        }
    }

    @Test
    public void aDisconnectFailsTheRequestsAndTellsTheListenersOnce() {
        BleConnection connection = connect("a");
        List<Reason> heard = new ArrayList<>();
        DisconnectListener listener = reason -> heard.add(reason.getReason());
        DisconnectListener removed = reason -> heard.add(Reason.UNAVAILABLE);
        connection.addDisconnectListener(listener, Runnable::run);
        connection.addDisconnectListener(removed, Runnable::run);
        connection.removeDisconnectListener(removed);
        CompletableFuture<byte[]> read = connection.read(CUSTOM, DATA);

        BleConnection.connected(connection.getId(), MobileBluetooth.FAILURE_BLUETOOTH_OFF, null);
        BleConnection.connected(connection.getId(), MobileBluetooth.FAILURE_FAILED, "again");
        assertFalse(connection.isOpen());
        assertEquals(List.of(Reason.DISABLED), heard);
        assertEquals(Reason.DISABLED, reason(read));
        assertEquals(Reason.DISABLED, reason(connection.read(CUSTOM, DATA)));
        assertEquals(0, connection.getMaxWriteLength(WriteType.WITH_RESPONSE));
        assertNull(BleConnection.find(connection.getId()));

        // a read returns at once once disconnected
        assertEquals(0, connection.readNotifications(
                ByteBuffer.allocate(BleConnection.MAX_PACKET).order(ByteOrder.LITTLE_ENDIAN), Long.MAX_VALUE));

        List<Runnable> queued = new ArrayList<>();
        connection.addDisconnectListener(listener, queued::add);
        queued.forEach(Runnable::run);
        assertEquals(List.of(Reason.DISABLED, Reason.DISABLED), heard);

        connection.close();
        connection.close();
        connection.addDisconnectListener(listener, Runnable::run);
        assertEquals(2, heard.size());
    }

    @Test
    public void closeFailsTheRequestsWithoutTheListeners() {
        BleConnection connection = connect("a");
        List<MobileServiceException> heard = new ArrayList<>();
        connection.addDisconnectListener(heard::add, Runnable::run);
        CompletableFuture<Void> subscribed = connection.subscribe(CUSTOM, DATA, 1);
        long request = connection.waiting().get(0);

        connection.close();
        assertFalse(connection.isOpen());
        assertEquals(Reason.FAILED, reason(subscribed));
        assertEquals("the connection was closed", cause(subscribed).getMessage());
        answer(connection, request, new byte[0]);
        BleConnection.connected(connection.getId(), MobileBluetooth.FAILURE_FAILED, "late");
        assertEquals(List.of(), heard);
        assertEquals(0, connection.readNotifications(
                ByteBuffer.allocate(BleConnection.MAX_PACKET).order(ByteOrder.LITTLE_ENDIAN), 0));

        // the device is free for the next connection
        connect("a").close();
    }

    @Test
    public void connectingEndsWithTheNativesFailureOrTheCaller() {
        CompletableFuture<BleConnection> refused = BleConnection.open("a", BleConnection.CONNECT_TIMEOUT);
        int refusedId = BleConnection.lastId;
        assertThrows(IllegalStateException.class, () -> BleConnection.open("a", BleConnection.CONNECT_TIMEOUT));
        BleConnection.connected(refusedId, MobileBluetooth.FAILURE_UNAUTHORIZED, null);
        assertEquals(Reason.NOT_PERMITTED, reason(refused));
        assertNull(BleConnection.find(refusedId));

        CompletableFuture<BleConnection> cancelled = BleConnection.open("a", BleConnection.CONNECT_TIMEOUT);
        int cancelledId = BleConnection.lastId;
        BleConnection connection = BleConnection.find(cancelledId);
        assertTrue(cancelled.cancel(false));
        assertNull(BleConnection.find(cancelledId));
        BleConnection.connected(cancelledId, BleConnection.DONE, null);
        assertFalse(connection.isOpen());
    }

    @Test
    public void aTimedOutConnectLeavesTheDeviceFreeForItsHandlers() {
        CompletableFuture<BleConnection> timedOut = BleConnection.open("a", BleConnection.CONNECT_TIMEOUT);
        BleConnection connection = BleConnection.find(BleConnection.lastId);
        List<CompletableFuture<BleConnection>> retries = new ArrayList<>();
        timedOut.whenComplete((opened, failure) -> retries.add(BleConnection.open("a", BleConnection.CONNECT_TIMEOUT)));
        connection.timedOut(BleConnection.CONNECT_TIMEOUT);
        assertEquals("not connected within 10 s", timeout(timedOut).getMessage());
        assertEquals(1, retries.size());
        BleConnection retry = BleConnection.find(BleConnection.lastId);
        assertNotSame(connection, retry);

        // too late for one that connected
        BleConnection.connected(BleConnection.lastId, BleConnection.DONE, null);
        retry.timedOut(BleConnection.CONNECT_TIMEOUT);
        assertTrue(retry.isOpen());
        retry.close();
    }

    @Test
    public void aConnectEndsAfterItsOwnTimeout() {
        CompletableFuture<BleConnection> timedOut = BleConnection.open("a", Duration.ofMillis(1));
        int id = BleConnection.lastId;
        assertEquals("not connected within 1 ms",
                assertTimeoutPreemptively(Duration.ofSeconds(3), () -> timeout(timedOut)).getMessage());
        assertNull(BleConnection.find(id));

        CompletableFuture<BleConnection> belowOneMilli = BleConnection.open("a", Duration.ofNanos(500));
        assertEquals("not connected within 1 ms",
                assertTimeoutPreemptively(Duration.ofSeconds(3), () -> timeout(belowOneMilli)).getMessage());
    }

    private static BleConnection connect(String deviceId) {
        CompletableFuture<BleConnection> opened = BleConnection.open(deviceId, BleConnection.CONNECT_TIMEOUT);
        assertFalse(opened.isDone());
        BleConnection.connected(BleConnection.lastId, BleConnection.DONE, null);
        return opened.join();
    }

    private static void answer(BleConnection connection, long request, byte[] value) {
        BleConnection.answered(connection.getId(), request, BleConnection.DONE, value, null);
    }

    private static MobileServiceException cause(CompletableFuture<?> future) {
        CompletionException failure = assertThrows(CompletionException.class, future::join);
        return (MobileServiceException) failure.getCause();
    }

    private static TimeoutException timeout(CompletableFuture<?> future) {
        CompletionException failure = assertThrows(CompletionException.class, future::join);
        return assertInstanceOf(TimeoutException.class, failure.getCause());
    }

    private static Reason reason(CompletableFuture<?> future) {
        return cause(future).getReason();
    }

    private static UUID uuid(String short16) {
        return UUID.fromString("0000" + short16 + "-0000-1000-8000-00805f9b34fb");
    }

    private static final UUID HEART_RATE = uuid("180d");
    private static final UUID CUSTOM = UUID.fromString("a7bdef44-a80c-11e7-abc4-cec278b6b50a");
    private static final UUID DATA = UUID.fromString("a7bdf2aa-a80c-11e7-abc4-cec278b6b50a");

}
