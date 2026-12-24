package us.hebi.mobile.incubator.bluetooth;

import java.util.Objects;
import java.util.UUID;

/**
 * A characteristic of a Bluetooth LE service and the operations that it supports. The list of characteristics comes
 * from BleConnection.discoverServices.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class BleCharacteristic {

    public UUID getUuid() {
        return uuid;
    }

    public boolean canRead() {
        return (properties & READ) != 0;
    }

    /** Whether the characteristic supports a write with response */
    public boolean canWrite() {
        return (properties & WRITE) != 0;
    }

    public boolean canWriteWithoutResponse() {
        return (properties & WRITE_WITHOUT_RESPONSE) != 0;
    }

    public boolean canNotify() {
        return (properties & NOTIFY) != 0;
    }

    /**
     * Whether the characteristic supports indications. The phone confirms each one, so they are slower than
     * notifications.
     */
    public boolean canIndicate() {
        return (properties & INDICATE) != 0;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof BleCharacteristic)) {
            return false;
        }
        BleCharacteristic other = (BleCharacteristic) obj;
        return properties == other.properties && uuid.equals(other.uuid);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uuid, properties);
    }

    @Override
    public String toString() {
        return "BleCharacteristic{uuid=" + uuid + (canRead() ? ", read" : "") + (canWrite() ? ", write" : "")
                + (canWriteWithoutResponse() ? ", writeWithoutResponse" : "") + (canNotify() ? ", notify" : "")
                + (canIndicate() ? ", indicate" : "") + "}";
    }

    BleCharacteristic(UUID uuid, int properties) {
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.properties = properties & (READ | WRITE | WRITE_WITHOUT_RESPONSE | NOTIFY | INDICATE);
    }

    private final UUID uuid;
    private final int properties;

    // The bits used by the native code
    static final int READ = 1, WRITE = 2, WRITE_WITHOUT_RESPONSE = 4, NOTIFY = 8, INDICATE = 16;

}
