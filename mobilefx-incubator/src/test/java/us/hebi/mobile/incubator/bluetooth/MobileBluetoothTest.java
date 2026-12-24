package us.hebi.mobile.incubator.bluetooth;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.incubator.bluetooth.MobileBluetooth.AdapterState;
import us.hebi.mobile.incubator.bluetooth.MobileBluetooth.AdapterStateListener;
import us.hebi.mobile.incubator.bluetooth.MobileBluetooth.ScanListener;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;
import us.hebi.mobile.platform.PermissionStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobileBluetoothTest {

    @Test
    public void resultsFromTheNatives() {
        assertEquals(List.of(HEART_RATE, UUID.fromString("12345678-0000-1000-8000-00805f9b34fb"), CUSTOM),
                ScanResult.parseUuids("180D,12345678," + CUSTOM.toString().toUpperCase() + ",nonsense,"));
        assertEquals(List.of(), ScanResult.parseUuids(""));

        Map<Integer, byte[]> data = ScanResult.parseManufacturerData(new byte[]{0x4C, 0x00, 2, 0, 7, 8, (byte) 0xFF, (byte) 0xFF, 0, 0, 9});
        assertEquals(Set.of(0x004C, 0xFFFF), data.keySet());
        assertArrayEquals(new byte[]{7, 8}, data.get(0x004C));
        assertArrayEquals(new byte[0], data.get(0xFFFF));
        assertEquals(Map.of(), ScanResult.parseManufacturerData(new byte[]{0x4C, 0x00, 5, 0, 1}));
    }

    @Test
    public void resultsAreValues() {
        byte[] bytes = {1, 2};
        ScanResult result = new ScanResult("id", "Robot", -60, List.of(HEART_RATE), Map.of(0x004C, bytes), 42);
        bytes[0] = 9;
        assertArrayEquals(new byte[]{1, 2}, result.getManufacturerData().get(0x004C));
        result.getManufacturerData().get(0x004C)[0] = 9;
        assertArrayEquals(new byte[]{1, 2}, result.getManufacturerData().get(0x004C));
        assertThrows(UnsupportedOperationException.class, () -> result.getServices().add(CUSTOM));

        assertEquals(result, new ScanResult("id", "Robot", -60, List.of(HEART_RATE), Map.of(0x004C, new byte[]{1, 2}), 42));
        assertEquals(result.hashCode(), new ScanResult("id", "Robot", -60, List.of(HEART_RATE), Map.of(0x004C, new byte[]{1, 2}), 42).hashCode());
        assertNotEquals(result, new ScanResult("id", "Robot", -60, List.of(HEART_RATE), Map.of(0x004C, new byte[]{1, 3}), 42));
        assertNotEquals(result, new ScanResult("id", null, -60, List.of(HEART_RATE), Map.of(0x004C, new byte[]{1, 2}), 42));
        assertTrue(result.toString().contains("76=0102"), result.toString());
    }

    @Test
    public void filtersPassServicesAndNames() {
        ScanResult robot = result("a", "HEBI robot", HEART_RATE);
        ScanResult other = result("b", null, CUSTOM);
        assertTrue(ScanFilter.ALL.matches(robot));
        assertTrue(ScanFilter.ALL.matches(other));
        assertTrue(ScanFilter.ALL.withServices(CUSTOM, HEART_RATE).matches(robot));
        assertFalse(ScanFilter.ALL.withServices(CUSTOM).matches(robot));
        assertTrue(ScanFilter.ALL.withNamePrefix("HEBI").matches(robot));
        assertFalse(ScanFilter.ALL.withNamePrefix("hebi").matches(robot));
        assertFalse(ScanFilter.ALL.withNamePrefix("HEBI").matches(other));
        assertFalse(ScanFilter.ALL.withServices(HEART_RATE).withNamePrefix("Other").matches(robot));

        assertEquals(ScanFilter.ALL.withServices(HEART_RATE).withNamePrefix("HEBI"),
                ScanFilter.ALL.withNamePrefix("HEBI").withServices(HEART_RATE));
        assertNotEquals(ScanFilter.ALL, ScanFilter.ALL.withNamePrefix(""));
        assertEquals(Set.of(), ScanFilter.ALL.getServices());
    }

    @Test
    public void desktopHasNoBluetooth() {
        assertFalse(MobileBluetooth.isAvailable());
        assertEquals(AdapterState.UNSUPPORTED, MobileBluetooth.getAdapterState());
        assertEquals(PermissionStatus.DENIED, MobileBluetooth.checkPermission());
        assertEquals(PermissionStatus.DENIED, MobileBluetooth.requestPermission().join());

        Recorder recorder = new Recorder();
        try (ScanSession session = MobileBluetooth.scan(ScanFilter.ALL, recorder, Runnable::run)) {
            assertFalse(session.isOpen());
            assertNull(MobileBluetooth.getScannedServices());
            MobileBluetooth.deliver(result("a", null));
            assertEquals(List.of(), recorder.results);
            assertEquals(List.of(Reason.UNAVAILABLE), recorder.failures);
        }
    }

    @Test
    public void deviceIdsHaveTheFormatOfTheirSystem() {
        MobileBluetooth.checkDeviceId("AA:BB:CC:DD:EE:FF", true);
        MobileBluetooth.checkDeviceId("01:23:45:67:89:AB", true);
        for (String invalid : List.of("aa:bb:cc:dd:ee:ff", "AA:BB:CC:DD:EE", "AA:BB:CC:DD:EE:FF:", "AA-BB-CC-DD-EE-FF",
                "AA:BB:CC:DD:EE:FG", "A5F0C2E4-9D6B-4B3A-8E1F-2C7D9A0B6E31")) {
            assertThrows(IllegalArgumentException.class, () -> MobileBluetooth.checkDeviceId(invalid, true), invalid);
        }

        MobileBluetooth.checkDeviceId("A5F0C2E4-9D6B-4B3A-8E1F-2C7D9A0B6E31", false);
        MobileBluetooth.checkDeviceId("a5f0c2e4-9d6b-4b3a-8e1f-2c7d9a0b6e31", false);
        for (String invalid : List.of("1-1-1-1-1", "A5F0C2E49D6B4B3A8E1F2C7D9A0B6E31", "A5F0C2E4-9D6B-4B3A-8E1F-2C7D9A0B6E3",
                "A5F0C2E4-9D6B-4B3A-8E1F-2C7D9A0B6E310", "A5F0C2E4-9D6B-4B3A-8E1F-2C7D9A0B6E3X", "AA:BB:CC:DD:EE:FF")) {
            assertThrows(IllegalArgumentException.class, () -> MobileBluetooth.checkDeviceId(invalid, false), invalid);
        }
    }

    @Test
    public void theNativesCodesBecomeReasons() {
        assertEquals(Reason.UNAVAILABLE, MobileBluetooth.createException(MobileBluetooth.FAILURE_UNSUPPORTED, null).getReason());
        assertEquals(Reason.NOT_PERMITTED, MobileBluetooth.createException(MobileBluetooth.FAILURE_UNAUTHORIZED, null).getReason());
        assertEquals(Reason.DISABLED, MobileBluetooth.createException(MobileBluetooth.FAILURE_BLUETOOTH_OFF, null).getReason());
        MobileServiceException location = MobileBluetooth.createException(MobileBluetooth.FAILURE_LOCATION_OFF, null);
        assertEquals(Reason.DISABLED, location.getReason());
        assertEquals("the location is switched off", location.getMessage());
        MobileServiceException failed = MobileBluetooth.createException(MobileBluetooth.FAILURE_FAILED, "GATT status 3");
        assertEquals(Reason.FAILED, failed.getReason());
        assertEquals("GATT status 3", failed.getMessage());
        assertEquals(Reason.FAILED, MobileBluetooth.createException(99, null).getReason());
    }

    @Test
    public void sessionsGetTheResultsOfTheirFilterUntilClosed() {
        Recorder all = new Recorder();
        Recorder heartRate = new Recorder();
        ScanSession first = open(ScanFilter.ALL.withServices(HEART_RATE), heartRate);
        ScanSession second = open(ScanFilter.ALL, all);
        try {
            ScanResult robot = result("a", "robot", HEART_RATE);
            ScanResult other = result("b", "other", CUSTOM);
            MobileBluetooth.deliver(robot);
            MobileBluetooth.deliver(other);
            assertEquals(List.of(robot), heartRate.results);
            assertEquals(List.of(robot, other), all.results);

            first.close();
            assertFalse(first.isOpen());
            first.close();
            MobileBluetooth.deliver(robot);
            assertEquals(List.of(robot), heartRate.results);
            assertEquals(List.of(robot, other, robot), all.results);
        } finally {
            first.close();
            second.close();
        }
        assertNull(MobileBluetooth.getScannedServices());
        MobileBluetooth.deliver(result("c", null));
        assertEquals(3, all.results.size());
        assertEquals(List.of(), all.failures);
    }

    @Test
    public void theSystemScanRestartsOnlyForMoreServices() {
        ScanSession heartRate = open(ScanFilter.ALL.withServices(HEART_RATE), new Recorder());
        assertEquals(Set.of(HEART_RATE), MobileBluetooth.getScannedServices());
        ScanSession both = open(ScanFilter.ALL.withServices(HEART_RATE, CUSTOM), new Recorder());
        assertEquals(Set.of(HEART_RATE, CUSTOM), MobileBluetooth.getScannedServices());
        both.close();
        ScanSession custom = open(ScanFilter.ALL.withServices(CUSTOM), new Recorder());
        assertEquals(Set.of(HEART_RATE, CUSTOM), MobileBluetooth.getScannedServices());
        ScanSession all = open(ScanFilter.ALL.withNamePrefix("HEBI"), new Recorder());
        assertEquals(Set.of(), MobileBluetooth.getScannedServices());
        heartRate.close();
        custom.close();
        assertEquals(Set.of(), MobileBluetooth.getScannedServices());
        all.close();
        assertNull(MobileBluetooth.getScannedServices());
    }

    @Test
    public void aFailureEndsEverySessionOnce() {
        Recorder one = new Recorder();
        Recorder two = new Recorder();
        List<Runnable> queued = new ArrayList<>();
        ScanSession first = open(ScanFilter.ALL, one);
        ScanSession second = new ScanSession(ScanFilter.ALL, two, queued::add);
        MobileBluetooth.start(second);

        MobileBluetooth.fail(MobileBluetooth.FAILURE_LOCATION_OFF, null);
        assertFalse(first.isOpen());
        assertFalse(second.isOpen());
        assertNull(MobileBluetooth.getScannedServices());
        assertEquals(List.of(Reason.DISABLED), one.failures);
        queued.forEach(Runnable::run);
        assertEquals(List.of(Reason.DISABLED), two.failures);

        MobileBluetooth.fail(MobileBluetooth.FAILURE_FAILED, "error 2");
        MobileBluetooth.deliver(result("a", null));
        first.close();
        assertEquals(List.of(Reason.DISABLED), one.failures);
        assertEquals(List.of(), one.results);
    }

    @Test
    public void aResultQueuedBeforeTheCloseIsDropped() {
        Recorder recorder = new Recorder();
        List<Runnable> queued = new ArrayList<>();
        ScanSession session = new ScanSession(ScanFilter.ALL, recorder, queued::add);
        MobileBluetooth.start(session);
        MobileBluetooth.deliver(result("a", null));
        session.close();
        queued.forEach(Runnable::run);
        assertEquals(List.of(), recorder.results);
    }

    @Test
    public void bluetoothSwitchedOffEndsTheScan() {
        Recorder recorder = new Recorder();
        ScanSession session = open(ScanFilter.ALL, recorder);
        MobileBluetooth.deliverAdapterState(AdapterState.UNKNOWN);
        MobileBluetooth.deliverAdapterState(AdapterState.ON);
        assertTrue(session.isOpen());
        MobileBluetooth.deliverAdapterState(AdapterState.OFF);
        assertFalse(session.isOpen());
        assertEquals(List.of(Reason.DISABLED), recorder.failures);
        assertNull(MobileBluetooth.getScannedServices());

        Recorder unauthorized = new Recorder();
        open(ScanFilter.ALL, unauthorized);
        MobileBluetooth.deliverAdapterState(AdapterState.UNAUTHORIZED);
        assertEquals(List.of(Reason.NOT_PERMITTED), unauthorized.failures);
    }

    @Test
    public void adapterListenersGetTheFirstStateThenEachNewOne() {
        List<AdapterState> states = new ArrayList<>();
        AdapterStateListener listener = states::add;
        MobileBluetooth.deliverAdapterState(AdapterState.ON);
        MobileBluetooth.addAdapterStateListener(listener, Runnable::run);
        try {
            assertEquals(List.of(), states);
            MobileBluetooth.deliverAdapterState(AdapterState.UNKNOWN);
            MobileBluetooth.deliverAdapterState(AdapterState.UNKNOWN);
            MobileBluetooth.deliverAdapterState(AdapterState.ON);
            MobileBluetooth.deliverAdapterState(AdapterState.ON);
            MobileBluetooth.deliverAdapterState(AdapterState.OFF);
            assertEquals(List.of(AdapterState.UNKNOWN, AdapterState.ON, AdapterState.OFF), states);

            List<AdapterState> later = new ArrayList<>();
            List<Runnable> queued = new ArrayList<>();
            AdapterStateListener second = later::add;
            MobileBluetooth.addAdapterStateListener(second, queued::add);
            assertEquals(1, queued.size());
            queued.get(0).run();
            assertEquals(List.of(AdapterState.OFF), later);
            MobileBluetooth.removeAdapterStateListener(second);
        } finally {
            MobileBluetooth.removeAdapterStateListener(listener);
        }
        MobileBluetooth.deliverAdapterState(AdapterState.ON);
        assertEquals(List.of(AdapterState.UNKNOWN, AdapterState.ON, AdapterState.OFF), states);

        MobileBluetooth.addAdapterStateListener(listener, Runnable::run);
        try {
            MobileBluetooth.deliverAdapterState(AdapterState.OFF);
            assertEquals(List.of(AdapterState.UNKNOWN, AdapterState.ON, AdapterState.OFF, AdapterState.OFF), states);
        } finally {
            MobileBluetooth.removeAdapterStateListener(listener);
        }
    }

    private static ScanSession open(ScanFilter filter, ScanListener listener) {
        ScanSession session = new ScanSession(filter, listener, Runnable::run);
        MobileBluetooth.start(session);
        return session;
    }

    private static ScanResult result(String id, String name, UUID... services) {
        return new ScanResult(id, name, -70, List.of(services), Map.of(), 0);
    }

    private static class Recorder implements ScanListener {

        @Override
        public void onScanResult(ScanResult result) {
            results.add(result);
        }

        @Override
        public void onScanFailed(MobileServiceException failure) {
            failures.add(failure.getReason());
        }

        final List<ScanResult> results = new ArrayList<>();
        final List<Reason> failures = new ArrayList<>();

    }

    private static final UUID HEART_RATE = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb");
    private static final UUID CUSTOM = UUID.fromString("a7bdef44-a80c-11e7-abc4-cec278b6b50a");

}
