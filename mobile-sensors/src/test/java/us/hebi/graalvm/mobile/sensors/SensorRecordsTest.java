package us.hebi.graalvm.mobile.sensors;

import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.sensors.MobileSensors.SampleListener;
import us.hebi.graalvm.mobile.sensors.MobileSensors.Sensor;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class SensorRecordsTest {

    @Test
    void recordsReachTheListenerOfTheirSensor() {
        ByteBuffer buffer = ByteBuffer.allocateDirect(4 * SensorRecords.BYTES).order(ByteOrder.nativeOrder());
        put(buffer, 0, 1_000L, Sensor.GYROSCOPE.ordinal(), 0.1, 0.2, 0.3, 0);
        put(buffer, 1, 2_000L, Sensor.ORIENTATION.ordinal(), 1, 0, 0.5, -0.5);
        put(buffer, 2, 3_000L, Sensor.GYROSCOPE.ordinal(), 0.4, 0.5, 0.6, 0);
        put(buffer, 3, 4_000L, Sensor.PRESSURE.ordinal(), 101.3, 0, 0, 0); // past the count

        List<String> gyro = new ArrayList<>();
        List<String> orientation = new ArrayList<>();
        SampleListener[] listeners = new SampleListener[Sensor.values().length];
        listeners[Sensor.GYROSCOPE.ordinal()] = (nanos, a, b, c, d) -> gyro.add(nanos + " " + a + " " + b + " " + c + " " + d);
        listeners[Sensor.ORIENTATION.ordinal()] = (nanos, a, b, c, d) -> orientation.add(nanos + " " + a + " " + b + " " + c + " " + d);
        listeners[Sensor.PRESSURE.ordinal()] = (nanos, a, b, c, d) -> gyro.add("pressure");
        SensorRecords.dispatch(buffer, 3, listeners);

        assertEquals(List.of("1000 0.1 0.2 0.3 0.0", "3000 0.4 0.5 0.6 0.0"), gyro);
        assertEquals(List.of("2000 1.0 0.0 0.5 -0.5"), orientation);
    }

    @Test
    void recordsWithoutListenerAreSkipped() {
        ByteBuffer buffer = ByteBuffer.allocateDirect(4 * SensorRecords.BYTES).order(ByteOrder.nativeOrder());
        put(buffer, 0, 1_000L, Sensor.MAGNETOMETER.ordinal(), 1, 2, 3, 0); // stopped
        put(buffer, 1, 2_000L, 17, 1, 2, 3, 0); // no sensor
        put(buffer, 2, 3_000L, -1, 1, 2, 3, 0);
        put(buffer, 3, 4_000L, Sensor.ACCELEROMETER.ordinal(), 0, 0, 9.81, 0);

        List<Long> times = new ArrayList<>();
        SampleListener[] listeners = new SampleListener[Sensor.values().length];
        listeners[Sensor.ACCELEROMETER.ordinal()] = (nanos, a, b, c, d) -> times.add(nanos);
        SensorRecords.dispatch(buffer, 4, listeners);

        assertEquals(List.of(4_000L), times);
    }

    @Test
    void throwingListenerKeepsTheLaterRecords() {
        ByteBuffer buffer = ByteBuffer.allocateDirect(2 * SensorRecords.BYTES).order(ByteOrder.nativeOrder());
        put(buffer, 0, 1_000L, Sensor.GYROSCOPE.ordinal(), 0, 0, 0, 0);
        put(buffer, 1, 2_000L, Sensor.ACCELEROMETER.ordinal(), 0, 0, 9.81, 0);

        List<Long> times = new ArrayList<>();
        SampleListener[] listeners = new SampleListener[Sensor.values().length];
        listeners[Sensor.GYROSCOPE.ordinal()] = (nanos, a, b, c, d) -> {
            throw new IllegalStateException("thrown by the test");
        };
        listeners[Sensor.ACCELEROMETER.ordinal()] = (nanos, a, b, c, d) -> times.add(nanos);
        SensorRecords.dispatch(buffer, 2, listeners);

        assertEquals(List.of(2_000L), times);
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
