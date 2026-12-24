package us.hebi.mobile.sensors;

import us.hebi.mobile.sensors.MobileSensors.SampleListener;

import java.nio.ByteBuffer;

/**
 * Reads the records written by the natives, see mobile_sensors.h: the timestamp, the ordinal of the sensor, and four
 * doubles. Each record has 48 bytes in the byte order of the buffer.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class SensorRecords {

    static final int BYTES = 48;
    static final int KIND = 8;
    static final int VALUES = 16;

    /**
     * Passes the first count records to the listeners, which are ordered by the ordinal of the sensor. Records without
     * a listener are skipped, e.g., the last samples of a stopped sensor.
     */
    static void dispatch(ByteBuffer buffer, int count, SampleListener[] listeners) {
        for (int i = 0; i < count; i++) {
            int offset = i * BYTES;
            int kind = buffer.getInt(offset + KIND);
            SampleListener listener = kind >= 0 && kind < listeners.length ? listeners[kind] : null;
            if (listener == null) {
                continue;
            }
            try {
                listener.onSample(buffer.getLong(offset), buffer.getDouble(offset + VALUES), buffer.getDouble(offset + VALUES + 8),
                        buffer.getDouble(offset + VALUES + 16), buffer.getDouble(offset + VALUES + 24));
            } catch (RuntimeException e) {
                // If the listener of the app throws, the remaining records still have to be delivered.
                System.getLogger("mobile-sensors").log(System.Logger.Level.ERROR, "a sample listener threw", e);
            }
        }
    }

    private SensorRecords() {
    }

}
