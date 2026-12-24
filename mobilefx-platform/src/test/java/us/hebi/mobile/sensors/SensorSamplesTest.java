package us.hebi.mobile.sensors;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.sensors.MobileSensors.Sensor;

import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * @author Florian Enner
 * @since 18 Oct 2026
 */
class SensorSamplesTest {

    @Test
    void samplesReadTheRecordsOfTheNatives() {
        SensorSamples samples = new SensorSamples(4);
        put(samples.buffer, 0, 1_000L, Sensor.GYROSCOPE.ordinal(), 0.1, 0.2, 0.3, 0);
        put(samples.buffer, 1, 2_000L, Sensor.ORIENTATION.ordinal(), 1, 0, 0.5, -0.5);
        put(samples.buffer, 2, 3_000L, Sensor.PRESSURE.ordinal(), 101.3, 0, 0, 0);
        samples.size = 3; // as a read of three

        assertEquals(4, samples.capacity());
        assertEquals(3, samples.size());
        assertEquals(Sensor.GYROSCOPE, samples.getSensor(0));
        assertEquals(1_000L, samples.getTimestampNanos(0));
        assertEquals(0.1, samples.getValue(0, 0));
        assertEquals(0.2, samples.getValue(0, 1));
        assertEquals(0.3, samples.getValue(0, 2));
        assertEquals(Sensor.ORIENTATION, samples.getSensor(1));
        assertEquals(2_000L, samples.getTimestampNanos(1));
        assertEquals(1.0, samples.getValue(1, 0));
        assertEquals(0.0, samples.getValue(1, 1));
        assertEquals(0.5, samples.getValue(1, 2));
        assertEquals(-0.5, samples.getValue(1, 3));
        assertEquals(Sensor.PRESSURE, samples.getSensor(2));
        assertEquals(3_000L, samples.getTimestampNanos(2));
        assertEquals(101.3, samples.getValue(2, 0));
    }

    @Test
    void samplesPastTheSizeOrValuesPastFourThrow() {
        SensorSamples samples = new SensorSamples(4);
        put(samples.buffer, 0, 1_000L, Sensor.GYROSCOPE.ordinal(), 0.1, 0.2, 0.3, 0);
        samples.size = 1;

        assertThrows(IndexOutOfBoundsException.class, () -> samples.getTimestampNanos(1));
        assertThrows(IndexOutOfBoundsException.class, () -> samples.getValue(0, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> samples.getValue(0, -1));
        assertThrows(IllegalArgumentException.class, () -> new SensorSamples(0));
    }

    @Test
    void readWithoutPulledSensorsReturnsAtOnce() {
        SensorSamples samples = new SensorSamples(4);
        samples.size = 2; // of an earlier read

        long start = System.nanoTime();
        assertEquals(0, MobileSensors.read(samples, 5, TimeUnit.SECONDS));
        assertEquals(0, samples.size());
        assertEquals(0, (System.nanoTime() - start) / 1_000_000_000L);
        assertThrows(IllegalArgumentException.class, () -> MobileSensors.read(samples, -1, TimeUnit.MILLISECONDS));
    }

    @Test
    void anUnavailableSensorDoesNotStart() {
        assertFalse(MobileSensors.start(Sensor.ACCELEROMETER, 100));
        assertFalse(MobileSensors.start(Sensor.ACCELEROMETER, 100, (nanos, x, y, z, w) -> {}));
    }

    // The layout of mobile_sensors_record in mobile_sensors.h
    private static void put(ByteBuffer buffer, int index, long nanos, int kind, double a, double b, double c, double d) {
        int offset = index * SensorRecords.BYTES;
        buffer.putLong(offset, nanos);
        buffer.putInt(offset + 8, kind);
        buffer.putDouble(offset + 16, a);
        buffer.putDouble(offset + 24, b);
        buffer.putDouble(offset + 32, c);
        buffer.putDouble(offset + 40, d);
    }

}
