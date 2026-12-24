package us.hebi.mobile.incubator.bluetooth;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A service of a Bluetooth LE device with its characteristics, found by BleConnection.discoverServices
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class BleService {

    public UUID getUuid() {
        return uuid;
    }

    /**
     * @return the characteristics in the order of the device. 16 and 32 bit UUIDs are expanded to the full UUID.
     */
    public List<BleCharacteristic> getCharacteristics() {
        return characteristics;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof BleService)) {
            return false;
        }
        BleService other = (BleService) obj;
        return uuid.equals(other.uuid) && characteristics.equals(other.characteristics);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uuid, characteristics);
    }

    @Override
    public String toString() {
        return "BleService{uuid=" + uuid + ", characteristics=" + characteristics + "}";
    }

    BleService(UUID uuid, List<BleCharacteristic> characteristics) {
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.characteristics = List.copyOf(characteristics);
    }

    // The UTF-8 text from the native code: "service:characteristic/bits,characteristic/bits;service:...", with the bits
    // of BleCharacteristic. Skips empty and invalid entries
    static List<BleService> parseServices(byte[] utf8) {
        List<BleService> services = new ArrayList<>();
        for (String service : new String(utf8, StandardCharsets.UTF_8).split(";")) {
            int colon = service.indexOf(':');
            UUID uuid = colon < 0 ? null : ScanResult.parseUuid(service.substring(0, colon));
            if (uuid == null) {
                continue;
            }
            List<BleCharacteristic> characteristics = new ArrayList<>();
            for (String characteristic : service.substring(colon + 1).split(",")) {
                int slash = characteristic.indexOf('/');
                UUID characteristicUuid = slash < 0 ? null : ScanResult.parseUuid(characteristic.substring(0, slash));
                if (characteristicUuid == null) {
                    continue;
                }
                try {
                    characteristics.add(new BleCharacteristic(characteristicUuid,
                            Integer.parseInt(characteristic.substring(slash + 1))));
                } catch (NumberFormatException e) {
                    // not bits
                }
            }
            services.add(new BleService(uuid, characteristics));
        }
        return List.copyOf(services);
    }

    private final UUID uuid;
    private final List<BleCharacteristic> characteristics;

}
