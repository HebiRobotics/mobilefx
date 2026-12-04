package us.hebi.mobile.sensors;

import us.hebi.mobile.sensors.MobileSensors.Sensor;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;

/**
 * The samples of one MobileSensors.read, owned by the caller and reused for the next. The records
 * live in a direct buffer freed by the GC with this object, and reading them allocates nothing.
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

    public Sensor sensor(int i) {
        return SENSORS[buffer.getInt(offset(i) + SensorRecords.KIND)];
    }

    /**
     * @return [ns] the OS's time of the sample on MobilePlatform.clockNanos()
     */
    public long nanos(int i) {
        return buffer.getLong(offset(i));
    }

    /**
     * @param index 0 to 3 of the values listed by the Sensor: x, y, z of a vector, w, x, y, z of the
     *              orientation, or the pressure in the first
     */
    public double value(int i, int index) {
        return buffer.getDouble(offset(i) + SensorRecords.VALUES + Objects.checkIndex(index, 4) * Double.BYTES);
    }

    private int offset(int i) {
        return Objects.checkIndex(i, size) * SensorRecords.BYTES;
    }

    private static final Sensor[] SENSORS = Sensor.values();
    private final int capacity;
    final ByteBuffer buffer; // in the layout of mobile_sensors.h
    int size;

}
