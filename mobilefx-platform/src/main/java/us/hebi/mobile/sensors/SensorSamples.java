package us.hebi.mobile.sensors;

import us.hebi.mobile.sensors.MobileSensors.Sensor;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;

/**
 * A batch of samples that is filled by MobileSensors.read. The caller owns the batch and can reuse it for every read.
 * The samples are kept in a direct buffer, so reading them does not allocate memory. The GC frees the buffer together
 * with this object.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public final class SensorSamples {

    public SensorSamples(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity " + capacity);
        }
        this.capacity = capacity;
        buffer = ByteBuffer.allocateDirect(Math.multiplyExact(capacity, SensorRecords.BYTES)).order(ByteOrder.nativeOrder());
    }

    public int capacity() {
        return capacity;
    }

    /**
     * The number of samples returned by the last read
     */
    public int size() {
        return size;
    }

    public Sensor getSensor(int i) {
        return SENSORS[buffer.getInt(getByteOffset(i) + SensorRecords.KIND)];
    }

    /**
     * @return [ns] the timestamp that the OS gave the sample, on the clock of MobilePlatform.clockNanos()
     */
    public long getTimestampNanos(int i) {
        return buffer.getLong(getByteOffset(i));
    }

    /**
     * @param index 0 to 3, in the order listed in Sensor: x, y, z for a vector, w, x, y, z for the orientation, and
     *              only the first value for the pressure
     */
    public double getValue(int i, int index) {
        return buffer.getDouble(getByteOffset(i) + SensorRecords.VALUES + Objects.checkIndex(index, 4) * Double.BYTES);
    }

    private int getByteOffset(int i) {
        return Objects.checkIndex(i, size) * SensorRecords.BYTES;
    }

    private static final Sensor[] SENSORS = Sensor.values();
    private final int capacity;
    final ByteBuffer buffer; // in the layout of mobile_sensors.h
    int size;

}
