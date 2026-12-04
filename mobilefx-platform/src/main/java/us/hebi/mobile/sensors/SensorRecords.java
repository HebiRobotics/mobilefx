package us.hebi.mobile.sensors;

import us.hebi.mobile.sensors.MobileSensors.SampleListener;

import java.nio.ByteBuffer;

/**
 * Reads the records written by the natives, see mobile_sensors.h: the timestamp, the sensor's
 * ordinal, and four doubles, 48 bytes each in the buffer's byte order.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class SensorRecords {

    static final int BYTES = 48;
    static final int KIND = 8;
    static final int VALUES = 16;

    /**
     * Calls the listener of each of the first count records, by the sensor's ordinal. A record whose
     * sensor has no listener is skipped, as are the last samples of a stopped sensor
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
                // The app's exception. The records after this one still go out
                System.getLogger("mobile-sensors").log(System.Logger.Level.ERROR, "a sample listener threw", e);
            }
        }
    }

    private SensorRecords() {
    }

}
