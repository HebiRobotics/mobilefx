package us.hebi.mobile.incubator.bluetooth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * An advertisement found by a scan. On iOS a result combines everything that the scan has received from the device so
 * far, so some of the data may be older than this advertisement.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class ScanResult {

    /**
     * @return the opaque id of the device. On iOS it is a UUID that iOS creates for each phone and app, and on Android
     * it is the Bluetooth address. The same device has a different id on another phone.
     */
    public String getDeviceId() {
        return deviceId;
    }

    /**
     * @return the advertised name, otherwise the name that the system knows for the device, or null if there is none
     */
    public String getName() {
        return name;
    }

    /**
     * @return [dBm] signal strength
     */
    public int getRssi() {
        return rssi;
    }

    /**
     * @return the advertised services. 16 and 32 bit UUIDs are expanded to the full UUID.
     */
    public List<UUID> getServices() {
        return services;
    }

    /**
     * @return the manufacturer specific data by company id. Every call returns a new copy. iOS reports at most one
     * company.
     */
    public Map<Integer, byte[]> getManufacturerData() {
        Map<Integer, byte[]> copy = new LinkedHashMap<>();
        manufacturerData.forEach((company, data) -> copy.put(company, data.clone()));
        return copy;
    }

    /**
     * @return [ns] when the advertisement arrived, on the clock of MobilePlatform.clockNanos(). On Android this is the
     * time when the system received it, and on iOS the time when the delegate of the central was called.
     */
    public long getClockNanos() {
        return clockNanos;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ScanResult)) {
            return false;
        }
        ScanResult other = (ScanResult) obj;
        if (rssi != other.rssi || clockNanos != other.clockNanos || !deviceId.equals(other.deviceId)
                || !Objects.equals(name, other.name) || !services.equals(other.services)
                || !manufacturerData.keySet().equals(other.manufacturerData.keySet())) {
            return false;
        }
        for (Map.Entry<Integer, byte[]> entry : manufacturerData.entrySet()) {
            if (!Arrays.equals(entry.getValue(), other.manufacturerData.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        int hash = Objects.hash(deviceId, name, rssi, services, clockNanos);
        for (Map.Entry<Integer, byte[]> entry : manufacturerData.entrySet()) {
            hash += entry.getKey() ^ Arrays.hashCode(entry.getValue());
        }
        return hash;
    }

    @Override
    public String toString() {
        StringBuilder data = new StringBuilder();
        manufacturerData.forEach((company, bytes) -> {
            data.append(data.length() == 0 ? "" : ", ").append(company).append('=')
                    .append(HexFormat.of().formatHex(bytes));
        });
        return "ScanResult{deviceId=" + deviceId + ", name=" + name + ", rssi=" + rssi + ", services=" + services
                + ", manufacturerData={" + data + "}, clockNanos=" + clockNanos + "}";
    }

    ScanResult(String deviceId, String name, int rssi, List<UUID> services, Map<Integer, byte[]> manufacturerData,
               long clockNanos) {
        this.deviceId = Objects.requireNonNull(deviceId, "deviceId");
        this.name = name;
        this.rssi = rssi;
        this.services = List.copyOf(services);
        Map<Integer, byte[]> data = new LinkedHashMap<>();
        manufacturerData.forEach((company, bytes) -> data.put(company, bytes.clone()));
        this.manufacturerData = Collections.unmodifiableMap(data);
        this.clockNanos = clockNanos;
    }

    // The comma separated UUIDs from the native code. iOS has 16 and 32 bit UUIDs in the short form. Skips empty and
    // invalid entries
    static List<UUID> parseUuids(String joined) {
        List<UUID> uuids = new ArrayList<>();
        for (String text : joined.split(",")) {
            UUID uuid = parseUuid(text);
            if (uuid != null) {
                uuids.add(uuid);
            }
        }
        return uuids;
    }

    // One UUID from the native code, which may be in the short form of iOS. Null if it is empty or invalid
    static UUID parseUuid(String text) {
        try {
            if (text.length() == 4) {
                return UUID.fromString("0000" + text + BASE_UUID);
            } else if (text.length() == 8) {
                return UUID.fromString(text + BASE_UUID);
            } else if (!text.isEmpty()) {
                return UUID.fromString(text);
            }
        } catch (IllegalArgumentException e) {
            // not a UUID
        }
        return null;
    }

    // The format of the native code: for each company the id and the length as little endian 16 bit numbers, then the
    // data
    static Map<Integer, byte[]> parseManufacturerData(byte[] packed) {
        Map<Integer, byte[]> data = new LinkedHashMap<>();
        int i = 0;
        while (i + 4 <= packed.length) {
            int company = (packed[i] & 0xFF) | (packed[i + 1] & 0xFF) << 8;
            int length = (packed[i + 2] & 0xFF) | (packed[i + 3] & 0xFF) << 8;
            i += 4;
            if (i + length > packed.length) {
                break;
            }
            data.put(company, Arrays.copyOfRange(packed, i, i + length));
            i += length;
        }
        return data;
    }

    private final String deviceId;
    private final String name;
    private final int rssi;
    private final List<UUID> services;
    private final Map<Integer, byte[]> manufacturerData;
    private final long clockNanos;

    private static final String BASE_UUID = "-0000-1000-8000-00805f9b34fb";

}
