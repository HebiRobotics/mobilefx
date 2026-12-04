package us.hebi.mobile.incubator.bluetooth;

/**
 * How BleConnection.write sends a value
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public enum WriteType {
    /** the device confirms the write */
    WITH_RESPONSE,
    /** the system accepts the value and the device does not answer */
    WITHOUT_RESPONSE
}
