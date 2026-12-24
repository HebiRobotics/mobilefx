package us.hebi.mobile.incubator.bluetooth;

/**
 * Whether the device confirms a value written by BleConnection.write
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public enum WriteType {
    /** The device confirms the write */
    WITH_RESPONSE,
    /** The device does not answer. The write is done once the system has accepted the value. */
    WITHOUT_RESPONSE
}
