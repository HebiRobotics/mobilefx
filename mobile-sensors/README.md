# mobile-sensors

The motion sensors of Android and iOS, accelerometer, linear acceleration, gyroscope, magnetometer, orientation and pressure, either to a listener or in batches that the app's own thread reads without allocating. `MobileSensors` starts and reads them, `SensorSamples` holds a batch. On the desktop no sensor is available.

[docs/services.md](../docs/services.md#mobilesensors) shows how to use it, the permissions the module brings and what differs between the two systems.
